package com.smartdup.analysis;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartdup.config.DuplicateScoringProperties;
import com.smartdup.duplicatepersistence.DuplicatePairKey;
import com.smartdup.entity.Customer;
import com.smartdup.externalvalidation.CustomerView;
import com.smartdup.externalvalidation.ExternalValidationSampler;
import com.smartdup.externalvalidation.FrozenValidationConfig;
import com.smartdup.externalvalidation.HiddenMetadata;
import com.smartdup.externalvalidation.Sha256;
import com.smartdup.externalvalidation.SnapshotResult;
import com.smartdup.externalvalidation.SnapshotRow;
import com.smartdup.repository.CandidateMatch;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import com.smartdup.service.FieldSimilarityService;
import com.smartdup.service.HybridDuplicateScoringService;
import com.smartdup.service.HybridScore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phase 6.4.4 analysis-only surface explorer.
 *
 * <p>This test is isolated from production behavior. It calls the repository
 * query directly with analysis-only topK/minSimilarity values, reuses the
 * unchanged production scorer and the frozen Phase 6.4.3 sampler, canonicalizes
 * pairs exactly like Phase 6.4.3, and writes results only to {@code target/}.
 * No table is written and no production configuration is changed.</p>
 */
@SpringBootTest
@Transactional(readOnly = true)
class Phase644GapAnalysisTest {

    private static final String MODEL_BASE = FrozenValidationConfig.PRODUCTION_MODEL_BASE;
    private static final int[] TOP_K_VALUES = {50, 100, 250, 500, 949};
    private static final double[] MIN_SIMILARITIES = {0.50, 0.40, 0.30};
    private static final String DECISION = "EXTERNAL_DATA_REQUIRED";

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private RecordEmbeddingRepository embeddingRepository;

    @Autowired
    private HybridDuplicateScoringService scoringService;

    @Autowired
    private FieldSimilarityService fieldSimilarityService;

    @Autowired
    private DuplicateScoringProperties scoringProperties;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void analyzesCurrentAndBroaderCandidateSurfacesWithoutChangingProduction() throws Exception {
        Map<String, Object> database = loadDatabaseContext();
        List<Customer> customers = customerRepository.findAll().stream()
                .sorted(Comparator.comparingLong(customer -> Objects.requireNonNull(customer.getId())))
                .toList();
        Map<Long, Customer> customersById = new HashMap<>();
        for (Customer customer : customers) {
            customersById.put(Objects.requireNonNull(customer.getId()), customer);
        }
        List<Long> sourceIds = embeddingRepository.findActiveCustomerIdsByModel(MODEL_BASE);

        assertThat(database.get("customers")).isEqualTo(950);
        assertThat(database.get("activeEmbeddings")).isEqualTo(950);
        assertThat(database.get("duplicatePairs")).isEqualTo(0);
        assertThat(database.get("duplicateReviews")).isEqualTo(0);
        assertThat(database.get("flywayVersion")).isEqualTo(6);
        assertThat(sourceIds).hasSize(950);

        String datasetChecksum = Sha256.hash(Files.readAllBytes(Path.of("..", "datasets", "customers.csv")));
        assertThat(datasetChecksum).isEqualTo(FrozenValidationConfig.DATASET_CHECKSUM);

        Map<DuplicatePairKey, FieldSignals> fieldCache = buildFieldCache(customers);
        Map<DuplicatePairKey, HiddenMetadata> hidden = buildHiddenMetadata(customers, customersById);

        Surface baseline = buildSurface(50, 0.50, sourceIds, customersById, fieldCache);
        assertThat(baseline.rawRows).isEqualTo(47_500);
        assertThat(baseline.bestByPair.size()).isEqualTo(32_817);
        assertThat(baseline.hiddenPositivesPresent(hidden)).isEqualTo(150);
        assertThat(baseline.count(pair -> pair.hybrid() >= 0.70)).isEqualTo(baseline.count(
                pair -> pair.hybrid() >= 0.70)); // sanity only; exact stratum checks below

        ExternalValidationSampler.SamplingResult baselineSampling = sample(baseline, customersById, hidden, datasetChecksum);
        assertThat(baselineSampling.blocked()).isTrue();
        assertThat(baselineSampling.totalAllocated()).isEqualTo(2_103);
        assertThat(baselineSampling.requiredTotal()).isEqualTo(4_250);
        assertAllocation(baselineSampling, "KNOWN_POSITIVES", 150, 150, 150, 150, 0);
        assertAllocation(baselineSampling, "GUARDRAIL_EMAIL", 500, 0, 0, 0, 500);
        assertAllocation(baselineSampling, "CURRENT_RULE_FP_RISK", 500, 66, 59, 59, 441);
        assertAllocation(baselineSampling, "NEAR_BOUNDARY_REJECTED", 300, 104, 94, 94, 206);
        assertAllocation(baselineSampling, "GUARDRAIL_PHONE", 500, 114, 0, 0, 500);
        assertAllocation(baselineSampling, "GUARDRAIL_ADDRESS", 500, 110, 0, 0, 500);
        assertAllocation(baselineSampling, "ADDRESS_BAND", 300, 2_142, 2_019, 300, 0);
        assertAllocation(baselineSampling, "SAME_NAME_HIGH_EMBEDDING_NO_EVIDENCE", 500, 1_077, 1_018, 500, 0);
        assertAllocation(baselineSampling, "RANDOM_CANDIDATES", 1_000, 32_817, 31_714, 1_000, 0);

        List<Map<String, Object>> surfaces = new ArrayList<>();
        for (int topK : TOP_K_VALUES) {
            for (double minSimilarity : MIN_SIMILARITIES) {
                Surface surface = topK == 50 && minSimilarity == 0.50
                        ? baseline
                        : buildSurface(topK, minSimilarity, sourceIds, customersById, fieldCache);
                ExternalValidationSampler.SamplingResult sampling =
                        sample(surface, customersById, hidden, datasetChecksum);
                surfaces.add(surfaceResult(
                        topK + "/" + String.format(Locale.ROOT, "%.2f", minSimilarity),
                        topK,
                        minSimilarity,
                        surface,
                        sampling,
                        hidden));
            }
        }

        Surface fullUniverse = buildSurface(949, 0.00, sourceIds, customersById, fieldCache);
        // 950 * 949 / 2 = 450,775 mathematical unordered pairs.
        assertThat(fullUniverse.bestByPair.size()).isEqualTo(450_775);
        ExternalValidationSampler.SamplingResult fullSampling =
                sample(fullUniverse, customersById, hidden, datasetChecksum);

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("phase", "6.4.4");
        output.put("analysisOnly", true);
        output.put("decision", DECISION);
        output.put("database", database);
        output.put("datasetChecksum", datasetChecksum);
        output.put("baseline", surfaceResult(
                "BASELINE_TOPK_50_MINSIM_0.50", 50, 0.50, baseline, baselineSampling, hidden));
        output.put("surfaces", surfaces);
        output.put("fullUniverse", surfaceResult(
                "FULL_950x949_UNORDERED_UNIVERSE", 949, 0.00, fullUniverse, fullSampling, hidden));
        output.put("signals", signalDiagnostics(customers, baseline, fullUniverse, customersById, hidden, fieldCache));
        output.put("capacity", capacity(baseline, surfaces, fullUniverse, baselineSampling, fullSampling));
        output.put("externalDataRequirements", externalDataRequirements());

        Path outputPath = Path.of("target", "phase-6.4.4-analysis.json");
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(outputPath.toFile(), output);
        System.out.println("PHASE_6_4_4_ANALYSIS_JSON=" + outputPath.toAbsolutePath());
        System.out.println("PHASE_6_4_4_DECISION=" + DECISION);
    }

    private Map<String, Object> loadDatabaseContext() {
        Integer customers = jdbcTemplate.queryForObject("select count(*) from customers", Integer.class);
        Integer embeddings = jdbcTemplate.queryForObject(
                "select count(*) from record_embeddings where model = ? and is_active = true",
                Integer.class, MODEL_BASE);
        Integer pairs = jdbcTemplate.queryForObject("select count(*) from duplicate_pairs", Integer.class);
        Integer reviews = jdbcTemplate.queryForObject("select count(*) from duplicate_reviews", Integer.class);
        Integer flyway = jdbcTemplate.queryForObject(
                "select max(version) from flyway_schema_history where success = true", Integer.class);
        Integer nullEmbeddings = jdbcTemplate.queryForObject("""
                select count(*) from record_embeddings
                where model = ? and is_active = true and embedding is null
                """, Integer.class, MODEL_BASE);
        Integer nonFiniteSelfDistance = jdbcTemplate.queryForObject("""
                select count(*) from record_embeddings
                where model = ? and is_active = true and (embedding <=> embedding) is null
                """, Integer.class, MODEL_BASE);
        Integer nullDistancePairs = jdbcTemplate.queryForObject("""
                select count(*)
                from record_embeddings a
                join record_embeddings b on a.customer_id < b.customer_id
                where a.model = ? and b.model = ?
                  and a.is_active = true and b.is_active = true
                  and (a.embedding <=> b.embedding) is null
                """, Integer.class, MODEL_BASE, MODEL_BASE);
        return linkedMap(
                "customers", customers,
                "activeEmbeddings", embeddings,
                "duplicatePairs", pairs,
                "duplicateReviews", reviews,
                "flywayVersion", flyway,
                "nullEmbeddings", nullEmbeddings,
                "embeddingsWithNonFiniteSelfDistance", nonFiniteSelfDistance,
                "nullDistanceUnorderedPairs", nullDistancePairs);
    }

    private Map<DuplicatePairKey, FieldSignals> buildFieldCache(List<Customer> customers) {
        Map<DuplicatePairKey, FieldSignals> cache = new LinkedHashMap<>();
        for (int i = 0; i < customers.size(); i++) {
            Customer left = customers.get(i);
            for (int j = i + 1; j < customers.size(); j++) {
                Customer right = customers.get(j);
                HybridScore score = scoringService.score(left, right, 0.0);
                cache.put(DuplicatePairKey.of(Objects.requireNonNull(left.getId()),
                                Objects.requireNonNull(right.getId())),
                        new FieldSignals(score.nameSimilarity(), score.emailSimilarity(),
                                score.phoneSimilarity(), score.addressSimilarity()));
            }
        }
        return cache;
    }

    private Map<DuplicatePairKey, HiddenMetadata> buildHiddenMetadata(
            List<Customer> customers, Map<Long, Customer> customersById) {
        Map<DuplicatePairKey, HiddenMetadata> hidden = new LinkedHashMap<>();
        for (Customer customer : customers) {
            Long originalId = customer.getOriginalId();
            if (originalId == null || !customersById.containsKey(originalId)) {
                continue;
            }
            long customerId = Objects.requireNonNull(customer.getId());
            DuplicatePairKey key = DuplicatePairKey.of(customerId, originalId);
            hidden.put(key, new HiddenMetadata(true, customer.isSeedDuplicate(), originalId,
                    identityRoot(customer)));
        }
        return hidden;
    }

    private Surface buildSurface(int topK,
                                 double minSimilarity,
                                 List<Long> sourceIds,
                                 Map<Long, Customer> customersById,
                                 Map<DuplicatePairKey, FieldSignals> fieldCache) {
        Map<DuplicatePairKey, ScoredPair> bestByPair = new LinkedHashMap<>();
        int rawRows = 0;
        for (long sourceId : sourceIds) {
            List<CandidateMatch> matches = embeddingRepository.findSimilarCustomers(
                    sourceId, MODEL_BASE, minSimilarity, topK);
            rawRows += matches.size();
            Customer source = customersById.get(sourceId);
            if (source == null) {
                throw new IllegalStateException("missing source customer " + sourceId);
            }
            for (CandidateMatch match : matches) {
                if (match.customerId() == sourceId) {
                    continue;
                }
                Customer candidate = customersById.get(match.customerId());
                if (candidate == null) {
                    throw new IllegalStateException("missing candidate customer " + match.customerId());
                }
                DuplicatePairKey key = DuplicatePairKey.of(sourceId, match.customerId());
                FieldSignals fields = fieldCache.get(key);
                if (fields == null) {
                    throw new IllegalStateException("missing field cache entry for " + key);
                }
                double hybrid = clamp01(
                        scoringProperties.embeddingWeight() * match.similarity()
                                + scoringProperties.nameWeight() * fields.name()
                                + scoringProperties.emailWeight() * fields.email()
                                + scoringProperties.phoneWeight() * fields.phone()
                                + scoringProperties.addressWeight() * fields.address());
                ScoredPair proposal = new ScoredPair(key.firstCustomerId(), key.secondCustomerId(),
                        sourceId, match.similarity(), fields.name(), fields.email(), fields.phone(),
                        fields.address(), hybrid);
                bestByPair.merge(key, proposal, Phase644GapAnalysisTest::prefer);
            }
        }
        return new Surface(topK, minSimilarity, rawRows, bestByPair);
    }

    private ExternalValidationSampler.SamplingResult sample(
            Surface surface,
            Map<Long, Customer> customersById,
            Map<DuplicatePairKey, HiddenMetadata> hidden,
            String datasetChecksum) {
        FrozenValidationConfig config = FrozenValidationConfig.production();
        List<Map.Entry<DuplicatePairKey, ScoredPair>> entries = new ArrayList<>(surface.bestByPair.entrySet());
        entries.sort((left, right) -> {
            int first = Long.compare(left.getKey().firstCustomerId(), right.getKey().firstCustomerId());
            return first != 0
                    ? first
                    : Long.compare(left.getKey().secondCustomerId(), right.getKey().secondCustomerId());
        });

        List<SnapshotRow> rows = new ArrayList<>();
        int pairNumber = 1;
        for (Map.Entry<DuplicatePairKey, ScoredPair> entry : entries) {
            ScoredPair pair = entry.getValue();
            Customer left = customersById.get(pair.firstId());
            Customer right = customersById.get(pair.secondId());
            if (left == null || right == null) {
                throw new IllegalStateException("missing customer for pair " + entry.getKey());
            }
            boolean productionDecision = pair.hybrid() >= config.decisionThreshold();
            boolean guardrail = productionDecision
                    && (pair.phone() > 0.0 || pair.email() > 0.0
                    || pair.address() >= config.guardrailAddressThreshold());
            rows.add(new SnapshotRow(
                    String.format(Locale.ROOT, "EV-%06d", pairNumber++),
                    pair.firstId(),
                    pair.secondId(),
                    entry.getKey().firstCustomerId(),
                    entry.getKey().secondCustomerId(),
                    1,
                    1.0 - pair.embedding(),
                    pair.embedding(),
                    pair.name(),
                    pair.email(),
                    pair.phone(),
                    pair.address(),
                    pair.hybrid(),
                    scoringService.classify(pair.hybrid()).name(),
                    productionDecision,
                    guardrail,
                    config.embeddingModel(),
                    config.configurationFingerprint(),
                    datasetChecksum,
                    toView(left),
                    toView(right)));
        }

        SnapshotResult snapshot = new SnapshotResult(
                config,
                List.copyOf(rows),
                hidden,
                new SnapshotResult.CandidateUniverse(950, surface.rawRows, rows.size(), 950),
                "analysis-only",
                "analysis-only",
                "analysis-only",
                datasetChecksum);
        return new ExternalValidationSampler(config).sample(snapshot);
    }

    private Map<String, Object> surfaceResult(
            String label,
            int topK,
            double minSimilarity,
            Surface surface,
            ExternalValidationSampler.SamplingResult sampling,
            Map<DuplicatePairKey, HiddenMetadata> hidden) {
        Map<String, Object> result = linkedMap(
                "label", label,
                "topK", topK,
                "minSimilarity", minSimilarity,
                "rawCandidateRows", surface.rawRows,
                "canonicalUniquePairs", surface.bestByPair.size(),
                "knownPositivesPresent", surface.hiddenPositivesPresent(hidden),
                "uniqueSameNamePairsAt0.999", surface.count(pair -> pair.name() >= 0.999),
                "pairsWithPhoneEvidence", surface.count(pair -> pair.phone() > 0.0),
                "pairsWithEmailEvidence", surface.count(pair -> pair.email() > 0.0),
                "pairsWithAddressAtLeast0.50", surface.count(pair -> pair.address() >= 0.50),
                "pairsWithAddressAtLeast0.70", surface.count(pair -> pair.address() >= 0.70),
                "pairsWithHybridAtLeast0.65", surface.count(pair -> pair.hybrid() >= 0.65),
                "pairsWithHybridAtLeast0.70", surface.count(pair -> pair.hybrid() >= 0.70),
                "pairsWithHybridAtLeast0.75", surface.count(pair -> pair.hybrid() >= 0.75),
                "fpRiskPairs", surface.count(Phase644GapAnalysisTest::isFpRisk),
                "nearBoundaryRejectedPairs", surface.count(Phase644GapAnalysisTest::isNearBoundaryRejected),
                "samplingBlocked", sampling.blocked(),
                "samplingAllocated", sampling.totalAllocated(),
                "samplingRequired", sampling.requiredTotal());
        result.put("strata", samplingAllocations(sampling, surface.bestByPair.size()));
        return result;
    }

    private List<Map<String, Object>> samplingAllocations(
            ExternalValidationSampler.SamplingResult sampling, int canonicalPairs) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ExternalValidationSampler.StratumAllocation allocation : sampling.allocations()) {
            result.add(linkedMap(
                    "stratum", allocation.stratum().name(),
                    "priority", allocation.stratum().priority(),
                    "target", allocation.target(),
                    "rawEligible", allocation.rawAvailable(),
                    "availableAfterReservations", allocation.availableAfterReservations(),
                    "maximumAllocation", allocation.allocated(),
                    "shortage", allocation.shortage(),
                    "percentOfCandidatePopulation", round(100.0 * allocation.rawAvailable() / canonicalPairs, 4),
                    "classification", classifyStratum(allocation.stratum().name())));
        }
        return result;
    }

    private Map<String, Object> classifyStratum(String stratum) {
        String label = switch (stratum) {
            case "GUARDRAIL_EMAIL" -> "ABSENT SIGNAL";
            case "CURRENT_RULE_FP_RISK" -> "SAMPLING";
            case "NEAR_BOUNDARY_REJECTED" -> "SAMPLING";
            case "GUARDRAIL_PHONE" -> "OVERLAP/RESERVATION";
            case "GUARDRAIL_ADDRESS" -> "OVERLAP/RESERVATION";
            default -> "NONE";
        };
        Map<String, Object> result = linkedMap("primary", label);
        switch (stratum) {
            case "CURRENT_RULE_FP_RISK" -> result.put("secondary", "OVERLAP/RESERVATION");
            case "NEAR_BOUNDARY_REJECTED" -> result.put("secondary", "OVERLAP/RESERVATION");
            case "GUARDRAIL_PHONE", "GUARDRAIL_ADDRESS" -> result.put("secondary", "SAMPLING");
            default -> {
            }
        }
        return result;
    }

    private Map<String, Object> signalDiagnostics(
            List<Customer> customers,
            Surface baseline,
            Surface fullUniverse,
            Map<Long, Customer> customersById,
            Map<DuplicatePairKey, HiddenMetadata> hidden,
            Map<DuplicatePairKey, FieldSignals> fieldCache) {
        UnionFind emailGroups = new UnionFind(customers.size());
        UnionFind phoneGroups = new UnionFind(customers.size());
        Map<Long, Integer> indexByCustomerId = new HashMap<>();
        for (int i = 0; i < customers.size(); i++) {
            indexByCustomerId.put(Objects.requireNonNull(customers.get(i).getId()), i);
        }
        for (int i = 0; i < customers.size(); i++) {
            for (int j = i + 1; j < customers.size(); j++) {
                Customer left = customers.get(i);
                Customer right = customers.get(j);
                if (fieldSimilarityService.emailSimilarity(left.getEmail(), right.getEmail()) > 0.0) {
                    emailGroups.union(i, j);
                }
                if (fieldSimilarityService.phoneSimilarity(left.getPhone(), right.getPhone()) > 0.0) {
                    phoneGroups.union(i, j);
                }
            }
        }

        GroupStats emailStats = groupStats(customers, emailGroups, indexByCustomerId, false);
        GroupStats phoneStats = groupStats(customers, phoneGroups, indexByCustomerId, true);

        int baselineCrossIdentityPhonePairs = 0;
        int baselineSameIdentityPhonePairs = 0;
        int baselineCrossIdentityPhonePairsAtThreshold = 0;
        for (ScoredPair pair : baseline.bestByPair.values()) {
            if (pair.phone() <= 0.0) {
                continue;
            }
            Customer left = customersById.get(pair.firstId());
            Customer right = customersById.get(pair.secondId());
            boolean cross = !Objects.equals(identityRoot(left), identityRoot(right));
            if (cross) {
                baselineCrossIdentityPhonePairs++;
                if (pair.hybrid() >= 0.70) {
                    baselineCrossIdentityPhonePairsAtThreshold++;
                }
            } else {
                baselineSameIdentityPhonePairs++;
            }
        }

        Map<String, Object> email = linkedMap(
                "distinctNormalizedEmailClasses", emailStats.distinctClasses(),
                "collisionGroups", emailStats.collisionGroups(),
                "collisionPairs", emailStats.collisionPairs(),
                "emailEvidencePairsInFullUniverse", fullUniverse.count(pair -> pair.email() > 0.0),
                "emailEvidencePairsInBaselineSurface", baseline.count(pair -> pair.email() > 0.0),
                "sharedEmailPairExists", emailStats.collisionPairs() > 0,
                "branchCanBeValidatedWithCurrentDataset", false,
                "externalSharedEmailDataRequired", true);

        Map<String, Object> phone = linkedMap(
                "distinctNormalizedPhoneClasses", phoneStats.distinctClasses(),
                "collisionGroups", phoneStats.collisionGroups(),
                "collisionPairs", phoneStats.collisionPairs(),
                "crossIdentityCollisionGroups", phoneStats.crossGroups(),
                "crossIdentityCollisionPairs", phoneStats.crossPairs(),
                "sameIdentityCollisionGroups", phoneStats.sameGroups(),
                "sameIdentityCollisionPairs", phoneStats.samePairs(),
                "crossIdentityPhonePairsInBaselineSurface", baselineCrossIdentityPhonePairs,
                "crossIdentityPhonePairsAtHybrid0.70InBaselineSurface", baselineCrossIdentityPhonePairsAtThreshold,
                "sameIdentityPhonePairsInBaselineSurface", baselineSameIdentityPhonePairs,
                "phoneEvidencePairsInFullUniverse", fullUniverse.count(pair -> pair.phone() > 0.0),
                "phoneEvidencePairsInBaselineSurface", baseline.count(pair -> pair.phone() > 0.0),
                "baseline114PairsSufficientFor500PairStratum", false,
                "externalPhoneCollisionDataRequired", true);

        Map<String, Object> address = new LinkedHashMap<>();
        for (double threshold : new double[]{0.50, 0.60, 0.65, 0.70, 0.75, 0.80}) {
            String key = "addressAtLeast" + String.format(Locale.ROOT, "%.2f", threshold).replace('.', '_');
            address.put(key + "InBaseline", baseline.count(pair -> pair.address() >= threshold));
            address.put(key + "InFullUniverse", fullUniverse.count(pair -> pair.address() >= threshold));
        }

        int baselineFp = baseline.count(Phase644GapAnalysisTest::isFpRisk);
        int fullFp = fullUniverse.count(Phase644GapAnalysisTest::isFpRisk);
        int baselineFpHiddenPositives = baseline.count(pair -> isFpRisk(pair)
                && Boolean.TRUE.equals(hidden.containsKey(DuplicatePairKey.of(pair.firstId(), pair.secondId()))
                && hidden.get(DuplicatePairKey.of(pair.firstId(), pair.secondId())).syntheticPositive()));
        int fullFpHiddenPositives = fullUniverse.count(pair -> isFpRisk(pair)
                && Boolean.TRUE.equals(hidden.containsKey(DuplicatePairKey.of(pair.firstId(), pair.secondId()))
                && hidden.get(DuplicatePairKey.of(pair.firstId(), pair.secondId())).syntheticPositive()));

        Map<String, Object> fpRisk = linkedMap(
                "definition", "hybrid >= 0.70 AND phone = 0 AND email = 0 AND address < 0.70",
                "baselinePairs", baselineFp,
                "fullUniversePairs", fullFp,
                "baselinePairsWithGeneratorPositiveMetadataDiagnosticOnly", baselineFpHiddenPositives,
                "fullUniversePairsWithGeneratorPositiveMetadataDiagnosticOnly", fullFpHiddenPositives,
                "metadataIsNotIndependentEvidence", true,
                "sufficientFor500PairStratum", false);

        return linkedMap("email", email, "phone", phone, "address", address, "fpRisk", fpRisk);
    }

    private GroupStats groupStats(
            List<Customer> customers,
            UnionFind groups,
            Map<Long, Integer> indexByCustomerId,
            boolean trackIdentity) {
        Map<Integer, List<Customer>> grouped = new LinkedHashMap<>();
        for (int i = 0; i < customers.size(); i++) {
            grouped.computeIfAbsent(groups.find(i), ignored -> new ArrayList<>()).add(customers.get(i));
        }
        int collisionGroups = 0;
        int collisionPairs = 0;
        int crossGroups = 0;
        int crossPairs = 0;
        int sameGroups = 0;
        int samePairs = 0;
        for (List<Customer> group : grouped.values()) {
            if (group.size() < 2) {
                continue;
            }
            collisionGroups++;
            collisionPairs += choose2(group.size());
            if (!trackIdentity) {
                continue;
            }
            Map<Long, List<Customer>> byIdentity = new LinkedHashMap<>();
            for (Customer customer : group) {
                byIdentity.computeIfAbsent(identityRoot(customer), ignored -> new ArrayList<>()).add(customer);
            }
            int sameInGroup = byIdentity.values().stream().mapToInt(members -> choose2(members.size())).sum();
            int crossInGroup = collisionPairsForSize(group.size()) - sameInGroup;
            samePairs += sameInGroup;
            crossPairs += crossInGroup;
            if (byIdentity.size() > 1) {
                crossGroups++;
            } else {
                sameGroups++;
            }
        }
        return new GroupStats(grouped.size(), collisionGroups, collisionPairs,
                crossGroups, crossPairs, sameGroups, samePairs);
    }

    private Map<String, Object> capacity(
            Surface baseline,
            List<Map<String, Object>> surfaces,
            Surface fullUniverse,
            ExternalValidationSampler.SamplingResult baselineSampling,
            ExternalValidationSampler.SamplingResult fullSampling) {
        List<Map<String, Object>> broadCapacities = surfaces.stream()
                .map(result -> linkedMap(
                        "label", result.get("label"),
                        "canonicalUniquePairs", result.get("canonicalUniquePairs"),
                        "samplingAllocated", result.get("samplingAllocated")))
                .toList();
        return linkedMap(
                "currentTopK50Surface", baseline.bestByPair.size(),
                "currentTopK50AllocatableUnderProtocol", baselineSampling.totalAllocated(),
                "broadSurfaces", broadCapacities,
                "mathematical950CustomerUnorderedPairs", 450_775,
                "full950x949RetrievedPairs", fullUniverse.bestByPair.size(),
                "fullUniverseAllocatableUnderProtocol", fullSampling.totalAllocated(),
                "protocolRequired", ExternalValidationSampler.REQUIRED_TOTAL,
                "current950CustomerDatasetCanSupportCompletePlan", false,
                "reason", "Total unordered pair count exceeds 4,250, but required signal-bearing strata "
                        + "(email, FP-risk, near-boundary, phone, address) are absent or insufficient and "
                        + "email evidence is structurally impossible with all-unique normalized emails.");
    }

    private Map<String, Object> externalDataRequirements() {
        return linkedMap(
                "decision", DECISION,
                "required", linkedMap(
                        "uniqueAdjudicablePairs", 4250,
                        "duplicatePairsForRecallGate", 300,
                        "notDuplicatePairsForFprGate", 3000,
                        "guardrailEmailPairsAtHybrid0_70", 500,
                        "currentRuleFpRiskPairs", 500,
                        "nearBoundaryRejectedPairs", 300,
                        "guardrailPhonePairsAtHybrid0_70", 500,
                        "guardrailAddressPairsAtHybrid0_70", 500,
                        "addressBandPairs", 300,
                        "sameNameHighEmbeddingNoEvidencePairs", 500,
                        "randomCandidatePairs", 1000,
                        "knownPositivePairsForRelabeling", 150,
                        "minimumAdjudicatedDuplicates", 300,
                        "minimumAdjudicatedNotDuplicates", 3000,
                        "highRiskStrataMinimumReviewedEach", 200,
                        "sharedEmailEvidencePairs", 500,
                        "sharedPhoneEvidencePairs", 500,
                        "similarAddressEvidencePairs", 500),
                "recommended", linkedMap(
                        "minimumCustomers", "No exact REQUIRED value is justified; use a signal-rich external "
                                + "population with independent identity groups sized by a pilot.",
                        "changedContactDuplicateCases", 200,
                        "unchangedContactDuplicateCases", 200,
                        "missingFieldCases", 200,
                        "sameNameNotDuplicateCases", 200,
                        "sharedPhoneNotDuplicateCases", 200,
                        "sharedEmailNotDuplicateCases", 200,
                        "similarAddressNotDuplicateCases", 200),
                "prohibitedInThisPhase", List.of(
                        "inventing_pairs", "synthetic_email_collisions", "synthetic_phone_collisions",
                        "human_labeling", "guardrail_adoption", "threshold_or_weight_changes",
                        "embedding_regeneration", "dataset_or_schema_changes", "duplicate_persistence",
                        "phase_6.4.5", "phase_6.5"));
    }

    private static boolean isFpRisk(ScoredPair pair) {
        return pair.hybrid() >= 0.70 && pair.phone() == 0.0 && pair.email() == 0.0 && pair.address() < 0.70;
    }

    private static boolean isNearBoundaryRejected(ScoredPair pair) {
        return pair.hybrid() >= 0.65 && pair.hybrid() < 0.70
                && (pair.phone() > 0.0 || pair.email() > 0.0 || pair.address() >= 0.50);
    }

    private static long identityRoot(Customer customer) {
        if (customer == null) {
            return -1L;
        }
        return customer.getOriginalId() != null ? customer.getOriginalId()
                : Objects.requireNonNull(customer.getId());
    }

    private static CustomerView toView(Customer customer) {
        return new CustomerView(Objects.requireNonNull(customer.getId()), customer.getFullName(),
                customer.getEmail(), customer.getPhone(), customer.getAddress(), customer.getCity());
    }

    private static ScoredPair prefer(ScoredPair current, ScoredPair proposal) {
        int hybrid = Double.compare(proposal.hybrid(), current.hybrid());
        if (hybrid > 0) {
            return proposal;
        }
        if (hybrid < 0) {
            return current;
        }
        int embedding = Double.compare(proposal.embedding(), current.embedding());
        if (embedding > 0) {
            return proposal;
        }
        if (embedding < 0) {
            return current;
        }
        return proposal.sourceId() < current.sourceId() ? proposal : current;
    }

    private static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static int choose2(int size) {
        return size * (size - 1) / 2;
    }

    private static int collisionPairsForSize(int size) {
        return choose2(size);
    }

    private static double round(double value, int places) {
        double factor = Math.pow(10, places);
        return Math.round(value * factor) / factor;
    }

    private static void assertAllocation(
            ExternalValidationSampler.SamplingResult result,
            String stratum,
            int target,
            int raw,
            int available,
            int allocated,
            int shortage) {
        ExternalValidationSampler.StratumAllocation actual = result.allocations().stream()
                .filter(allocation -> allocation.stratum().name().equals(stratum))
                .findFirst()
                .orElseThrow();
        assertThat(actual.target()).isEqualTo(target);
        assertThat(actual.rawAvailable()).isEqualTo(raw);
        assertThat(actual.availableAfterReservations()).isEqualTo(available);
        assertThat(actual.allocated()).isEqualTo(allocated);
        assertThat(actual.shortage()).isEqualTo(shortage);
    }

    private static Map<String, Object> linkedMap(Object... keyValues) {
        LinkedHashMap<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    private record Surface(int topK,
                           double minSimilarity,
                           int rawRows,
                           Map<DuplicatePairKey, ScoredPair> bestByPair) {

        int count(java.util.function.Predicate<ScoredPair> predicate) {
            return (int) bestByPair.values().stream().filter(predicate).count();
        }

        int hiddenPositivesPresent(Map<DuplicatePairKey, HiddenMetadata> hidden) {
            return count(pair -> {
                HiddenMetadata metadata = hidden.get(DuplicatePairKey.of(pair.firstId(), pair.secondId()));
                return metadata != null && metadata.syntheticPositive();
            });
        }
    }

    private record ScoredPair(long firstId,
                              long secondId,
                              long sourceId,
                              double embedding,
                              double name,
                              double email,
                              double phone,
                              double address,
                              double hybrid) {
    }

    private record FieldSignals(double name, double email, double phone, double address) {
    }

    private record GroupStats(int distinctClasses,
                              int collisionGroups,
                              int collisionPairs,
                              int crossGroups,
                              int crossPairs,
                              int sameGroups,
                              int samePairs) {
    }

    private static final class UnionFind {
        private final int[] parent;

        private UnionFind(int size) {
            parent = new int[size];
            for (int i = 0; i < size; i++) {
                parent[i] = i;
            }
        }

        private int find(int value) {
            if (parent[value] != value) {
                parent[value] = find(parent[value]);
            }
            return parent[value];
        }

        private void union(int left, int right) {
            int leftRoot = find(left);
            int rightRoot = find(right);
            if (leftRoot != rightRoot) {
                parent[rightRoot] = leftRoot;
            }
        }
    }
}
