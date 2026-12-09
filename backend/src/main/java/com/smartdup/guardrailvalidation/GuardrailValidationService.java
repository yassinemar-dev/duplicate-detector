package com.smartdup.guardrailvalidation;

import com.smartdup.calibration.CalibrationDataset;
import com.smartdup.calibration.CalibrationDatasetBuilder;
import com.smartdup.calibration.CalibrationPair;
import com.smartdup.calibration.EmbeddingCoverage;
import com.smartdup.calibration.ProxyEmbeddingService;
import com.smartdup.config.DuplicatePersistenceProperties;
import com.smartdup.config.DuplicateScoringProperties;
import com.smartdup.dto.CandidateCustomerResponse;
import com.smartdup.dto.CandidateSearchResponse;
import com.smartdup.duplicatepersistence.DuplicateDecisionEvaluator;
import com.smartdup.duplicatepersistence.DuplicatePairKey;
import com.smartdup.duplicatepersistence.QualifyingDuplicatePair;
import com.smartdup.entity.Customer;
import com.smartdup.entity.RecordEmbedding;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import com.smartdup.service.CandidateRetrievalService;
import com.smartdup.service.FieldSimilarityService;
import com.smartdup.service.HybridDuplicateScoringService;
import com.smartdup.service.HybridScore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Read-only Phase 6.4.1 validation of the proposed duplicate guardrail.
 *
 * <p>All customer scores come from the existing candidate retrieval and hybrid
 * scoring services. Positive/negative labels and deterministic seeds come from
 * the existing calibration dataset builder. This service never calls Ollama,
 * never regenerates embeddings, and never writes to a table.</p>
 */
@Service
@Transactional(readOnly = true)
public class GuardrailValidationService {

    public static final List<Long> NEGATIVE_SEEDS = List.of(42L, 43L, 44L, 45L, 46L);
    public static final int NEGATIVE_COUNT_PER_SEED = 300;
    public static final List<Double> ADDRESS_GRID = List.of(0.50, 0.60, 0.65, 0.70, 0.75, 0.80);
    public static final double PROPOSED_ADDRESS_THRESHOLD = 0.70;
    public static final double HIGHER_THRESHOLD = 0.76;

    private final CandidateRetrievalService candidateRetrievalService;
    private final CustomerRepository customerRepository;
    private final RecordEmbeddingRepository embeddingRepository;
    private final CalibrationDatasetBuilder datasetBuilder;
    private final ProxyEmbeddingService vectorMath;
    private final FieldSimilarityService fieldSimilarityService;
    private final HybridDuplicateScoringService productionScoring;
    private final DuplicateScoringProperties scoringProperties;
    private final DuplicatePersistenceProperties persistenceProperties;
    private final String model;
    private final int expectedDimensions;

    public GuardrailValidationService(CandidateRetrievalService candidateRetrievalService,
                                      CustomerRepository customerRepository,
                                      RecordEmbeddingRepository embeddingRepository,
                                      CalibrationDatasetBuilder datasetBuilder,
                                      ProxyEmbeddingService vectorMath,
                                      FieldSimilarityService fieldSimilarityService,
                                      HybridDuplicateScoringService productionScoring,
                                      DuplicateScoringProperties scoringProperties,
                                      DuplicatePersistenceProperties persistenceProperties,
                                      @Value("${app.embedding.model}") String model,
                                      @Value("${app.embedding.dimensions}") int expectedDimensions) {
        this.candidateRetrievalService = candidateRetrievalService;
        this.customerRepository = customerRepository;
        this.embeddingRepository = embeddingRepository;
        this.datasetBuilder = datasetBuilder;
        this.vectorMath = vectorMath;
        this.fieldSimilarityService = fieldSimilarityService;
        this.productionScoring = productionScoring;
        this.scoringProperties = scoringProperties;
        this.persistenceProperties = persistenceProperties;
        this.model = model;
        this.expectedDimensions = expectedDimensions;
    }

    public GuardrailValidationResult validate() {
        List<Customer> customers = customerRepository.findAll();
        Map<Long, Customer> customersById = new HashMap<>();
        for (Customer customer : customers) {
            customersById.put(customer.getId(), customer);
        }

        Set<DuplicatePairKey> positiveKeys = positiveKeys(customers);
        EmbeddingSnapshot snapshot = loadActiveVectors(customers);
        if (!snapshot.coverage().complete()) {
            throw new IllegalStateException(
                    "guardrail validation embedding coverage check failed: " + snapshot.coverage());
        }

        CandidatePopulation candidatePopulation = buildCandidatePopulation(positiveKeys);
        double scoreThreshold = persistenceProperties.decisionThreshold();

        GuardrailRule productionRule = GuardrailRule.scoreOnly(
                "PRODUCTION RULE", scoreThreshold);
        GuardrailRule proposedRule = GuardrailRule.proposed(
                "EVALUATED RULE", scoreThreshold, PROPOSED_ADDRESS_THRESHOLD);
        GuardrailRule higherRule = GuardrailRule.scoreOnly(
                "EVALUATED RULE: higher threshold", HIGHER_THRESHOLD);

        RuleEvaluation current = GuardrailEvaluator.evaluate(candidatePopulation.pairs(), productionRule);
        RuleEvaluation proposed = GuardrailEvaluator.evaluate(candidatePopulation.pairs(), proposedRule);
        RuleEvaluation higher = GuardrailEvaluator.evaluate(candidatePopulation.pairs(), higherRule);

        List<SeedEvaluation> seedEvaluations = NEGATIVE_SEEDS.stream()
                .map(seed -> evaluateSeed(customers, customersById, positiveKeys,
                        snapshot.vectors(), seed, scoreThreshold))
                .toList();

        return new GuardrailValidationResult(
                config(),
                snapshot.coverage(),
                candidatePopulation.universe(),
                current,
                proposed,
                higher,
                GuardrailEvaluator.addressSweep(
                        candidatePopulation.pairs(), scoreThreshold, ADDRESS_GRID),
                GuardrailEvaluator.ablations(
                        candidatePopulation.pairs(), scoreThreshold, PROPOSED_ADDRESS_THRESHOLD),
                signalMeans(candidatePopulation.pairs(), productionRule),
                seedEvaluations,
                stability(seedEvaluations),
                edgeCases(candidatePopulation.pairs(), positiveKeys, proposedRule));
    }

    private ValidationConfig config() {
        return new ValidationConfig(
                model,
                expectedDimensions,
                scoringProperties.embeddingWeight(),
                scoringProperties.nameWeight(),
                scoringProperties.emailWeight(),
                scoringProperties.phoneWeight(),
                scoringProperties.addressWeight(),
                scoringProperties.highThreshold(),
                scoringProperties.mediumThreshold(),
                persistenceProperties.decisionThreshold(),
                persistenceProperties.topK(),
                persistenceProperties.minSimilarity(),
                PROPOSED_ADDRESS_THRESHOLD,
                ADDRESS_GRID,
                NEGATIVE_SEEDS,
                NEGATIVE_COUNT_PER_SEED);
    }

    private CandidatePopulation buildCandidatePopulation(Set<DuplicatePairKey> positiveKeys) {
        List<Long> sourceIds = embeddingRepository.findActiveCustomerIdsByModel(model);
        Map<DuplicatePairKey, QualifyingDuplicatePair> canonical = new LinkedHashMap<>();
        int rawRows = 0;

        for (Long sourceId : sourceIds) {
            CandidateSearchResponse response = candidateRetrievalService.findCandidates(
                    sourceId,
                    persistenceProperties.topK(),
                    persistenceProperties.minSimilarity());
            rawRows += response.results().size();

            // threshold 0.0 keeps every retrieved candidate so true negatives
            // are represented. The existing evaluator still handles canonical
            // pair identity and the production direction-preference rule.
            Map<DuplicatePairKey, QualifyingDuplicatePair> fromSource =
                    DuplicateDecisionEvaluator.decide(sourceId, response.results(), 0.0);
            fromSource.forEach((key, pair) ->
                    canonical.merge(key, pair, DuplicateDecisionEvaluator::prefer));
        }

        List<GuardrailPair> pairs = canonical.values().stream()
                .map(pair -> toPair(pair, positiveKeys))
                .sorted(Comparator
                        .comparingLong(GuardrailPair::leftId)
                        .thenComparingLong(GuardrailPair::rightId))
                .toList();

        long positivesPresent = pairs.stream().filter(GuardrailPair::positive).count();
        CandidateUniverse universe = new CandidateUniverse(
                sourceIds.size(),
                rawRows,
                pairs.size(),
                positiveKeys.size(),
                (int) positivesPresent);

        return new CandidatePopulation(pairs, universe);
    }

    private static GuardrailPair toPair(QualifyingDuplicatePair pair,
                                        Set<DuplicatePairKey> positiveKeys) {
        DuplicatePairKey key = pair.pairKey();
        return new GuardrailPair(
                key.firstCustomerId(),
                key.secondCustomerId(),
                positiveKeys.contains(key),
                pair.embeddingSimilarity(),
                pair.nameSimilarity(),
                pair.emailSimilarity(),
                pair.phoneSimilarity(),
                pair.addressSimilarity(),
                pair.hybridScore());
    }

    private static Set<DuplicatePairKey> positiveKeys(List<Customer> customers) {
        Set<DuplicatePairKey> keys = new HashSet<>();
        for (Customer customer : customers) {
            if (customer.getOriginalId() != null) {
                keys.add(DuplicatePairKey.of(customer.getId(), customer.getOriginalId()));
            }
        }
        return Set.copyOf(keys);
    }

    private SeedEvaluation evaluateSeed(List<Customer> allCustomers,
                                        Map<Long, Customer> customersById,
                                        Set<DuplicatePairKey> positiveKeys,
                                        Map<Long, float[]> vectors,
                                        long seed,
                                        double scoreThreshold) {
        CalibrationDataset dataset = datasetBuilder.build(
                allCustomers, NEGATIVE_COUNT_PER_SEED, seed);

        List<GuardrailPair> pairs = dataset.all().stream()
                .map(pair -> toPair(pair, customersById, positiveKeys, vectors))
                .toList();

        return new SeedEvaluation(
                seed,
                dataset.positiveCount(),
                dataset.negativeCount(),
                GuardrailEvaluator.evaluate(pairs, GuardrailRule.scoreOnly(
                        "PRODUCTION RULE", scoreThreshold)),
                GuardrailEvaluator.evaluate(pairs, GuardrailRule.proposed(
                        "EVALUATED RULE", scoreThreshold, PROPOSED_ADDRESS_THRESHOLD)));
    }

    private GuardrailPair toPair(CalibrationPair pair,
                                 Map<Long, Customer> customersById,
                                 Set<DuplicatePairKey> positiveKeys,
                                 Map<Long, float[]> vectors) {
        float[] leftVector = vectors.get(pair.leftId());
        float[] rightVector = vectors.get(pair.rightId());
        if (leftVector == null || rightVector == null) {
            throw new IllegalStateException(
                    "missing active vector for pair " + pair.pairKey());
        }

        double embeddingSimilarity = vectorMath.similarity(leftVector, rightVector);
        HybridScore score = productionScoring.score(pair.left(), pair.right(), embeddingSimilarity);
        DuplicatePairKey key = DuplicatePairKey.of(pair.leftId(), pair.rightId());
        return new GuardrailPair(
                key.firstCustomerId(),
                key.secondCustomerId(),
                positiveKeys.contains(key) || pair.positive(),
                score.embeddingSimilarity(),
                score.nameSimilarity(),
                score.emailSimilarity(),
                score.phoneSimilarity(),
                score.addressSimilarity(),
                score.hybridScore());
    }

    private static SignalMeans signalMeans(List<GuardrailPair> pairs, GuardrailRule productionRule) {
        List<GuardrailPair> truePositives = pairs.stream()
                .filter(pair -> pair.positive() && productionRule.matches(pair))
                .toList();
        List<GuardrailPair> falsePositives = pairs.stream()
                .filter(pair -> !pair.positive() && productionRule.matches(pair))
                .toList();

        return new SignalMeans(
                mean(truePositives, GuardrailPair::embeddingSimilarity),
                mean(falsePositives, GuardrailPair::embeddingSimilarity),
                mean(truePositives, GuardrailPair::nameSimilarity),
                mean(falsePositives, GuardrailPair::nameSimilarity),
                mean(truePositives, GuardrailPair::emailSimilarity),
                mean(falsePositives, GuardrailPair::emailSimilarity),
                mean(truePositives, GuardrailPair::phoneSimilarity),
                mean(falsePositives, GuardrailPair::phoneSimilarity),
                mean(truePositives, GuardrailPair::addressSimilarity),
                mean(falsePositives, GuardrailPair::addressSimilarity),
                mean(truePositives, GuardrailPair::hybridScore),
                mean(falsePositives, GuardrailPair::hybridScore),
                truePositives.stream().filter(pair -> pair.emailSimilarity() > 0.0).count(),
                falsePositives.stream().filter(pair -> pair.emailSimilarity() > 0.0).count(),
                truePositives.stream().filter(pair -> pair.phoneSimilarity() > 0.0).count(),
                falsePositives.stream().filter(pair -> pair.phoneSimilarity() > 0.0).count());
    }

    private static double mean(List<GuardrailPair> pairs,
                               java.util.function.ToDoubleFunction<GuardrailPair> extractor) {
        return pairs.isEmpty()
                ? 0.0
                : pairs.stream().mapToDouble(extractor).average().orElse(0.0);
    }

    private static SeedStability stability(List<SeedEvaluation> seedEvaluations) {
        int count = seedEvaluations.size();
        double meanPrecision = seedEvaluations.stream()
                .mapToDouble(seed -> seed.guardrail().metrics().precision())
                .average().orElse(0.0);
        double meanRecall = seedEvaluations.stream()
                .mapToDouble(seed -> seed.guardrail().metrics().recall())
                .average().orElse(0.0);
        double meanF1 = seedEvaluations.stream()
                .mapToDouble(seed -> seed.guardrail().metrics().f1())
                .average().orElse(0.0);
        long minFp = seedEvaluations.stream()
                .mapToLong(seed -> seed.guardrail().metrics().falsePositives())
                .min().orElse(0L);
        long maxFp = seedEvaluations.stream()
                .mapToLong(seed -> seed.guardrail().metrics().falsePositives())
                .max().orElse(0L);
        long totalFp = seedEvaluations.stream()
                .mapToLong(seed -> seed.guardrail().metrics().falsePositives())
                .sum();
        long minTp = seedEvaluations.stream()
                .mapToLong(seed -> seed.guardrail().metrics().truePositives())
                .min().orElse(0L);
        long maxTp = seedEvaluations.stream()
                .mapToLong(seed -> seed.guardrail().metrics().truePositives())
                .max().orElse(0L);
        return new SeedStability(count, meanPrecision, meanRecall, meanF1,
                minFp, maxFp, totalFp, minTp, maxTp);
    }

    private List<EdgeCase> edgeCases(List<GuardrailPair> pairs,
                                     Set<DuplicatePairKey> positiveKeys,
                                     GuardrailRule rule) {
        double threshold = rule.hybridScoreThreshold();
        List<EdgeCase> cases = new java.util.ArrayList<>();

        cases.add(realCase("A",
                "Same name, different phone/email/address",
                "observed candidate pair",
                findWorst(pairs, pair -> pair.hybridScore() >= threshold
                        && pair.nameSimilarity() > 0.999
                        && pair.phoneSimilarity() == 0.0
                        && pair.emailSimilarity() == 0.0
                        && pair.addressSimilarity() < PROPOSED_ADDRESS_THRESHOLD,
                        Comparator.comparingDouble(GuardrailPair::hybridScore)),
                positiveKeys, rule));

        Customer template = customerRepository.findAll().stream()
                .filter(customer -> customer.getFullName() != null)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no customer available for edge case"));

        GuardrailPair sameNameSamePhone = syntheticPair("B", template,
                template.getFullName(), "edge-b-left@example.test", template.getPhone(),
                "aaa", template.getFullName(), "edge-b-right@example.test",
                template.getPhone(), "zzz", 0.95);
        cases.add(syntheticCase("B",
                "Same name and same phone",
                "in-memory construction from production field-similarity services",
                sameNameSamePhone, null, rule));

        cases.add(syntheticCase("C",
                "Same name and same address but different phone/email",
                "not observed in the candidate set; in-memory construction",
                syntheticPair("C", template,
                        template.getFullName(), "edge-c-left@example.test", "0100000001",
                        template.getAddress(), template.getFullName(), "edge-c-right@example.test",
                        "0100000002", template.getAddress(), 0.95),
                null, rule));

        cases.add(realCase("D",
                "Different name and same phone",
                "observed candidate pair",
                findBest(pairs, pair -> pair.hybridScore() >= threshold
                        && pair.nameSimilarity() < 1.0
                        && pair.phoneSimilarity() > 0.0,
                        Comparator.comparingDouble(GuardrailPair::hybridScore)),
                positiveKeys, rule));

        Customer leftE = new Customer("Case E Left", "edge-case-e@example.test",
                "0100000003", "aaa", template.getCity(), false, null);
        Customer rightE = new Customer("Case E Right", "edge-case-e@example.test",
                "0100000004", "zzz", template.getCity(), false, null);
        double verifiedEmail = fieldSimilarityService.emailSimilarity(
                leftE.getEmail(), rightE.getEmail());
        if (verifiedEmail != 1.0) {
            throw new IllegalStateException("case E email similarity verification failed");
        }
        HybridScore scoreE = productionScoring.score(leftE, rightE, 1.0);
        GuardrailPair emailCase = new GuardrailPair(-1L, -2L, false,
                scoreE.embeddingSimilarity(), scoreE.nameSimilarity(), scoreE.emailSimilarity(),
                scoreE.phoneSimilarity(), scoreE.addressSimilarity(), scoreE.hybridScore());
        cases.add(syntheticCase("E",
                "Different name and same email",
                "in-memory construction; no real email match exists in this dataset",
                emailCase, null, rule));

        cases.add(realCase("F",
                "Very high embedding similarity with no contact/address evidence",
                "observed candidate pair",
                findBest(pairs, pair -> pair.hybridScore() >= threshold
                        && pair.embeddingSimilarity() >= 0.90
                        && pair.phoneSimilarity() == 0.0
                        && pair.emailSimilarity() == 0.0
                        && pair.addressSimilarity() < PROPOSED_ADDRESS_THRESHOLD,
                        Comparator.comparingDouble(GuardrailPair::embeddingSimilarity)),
                positiveKeys, rule));

        return cases;
    }

    private GuardrailPair syntheticPair(String caseId,
                                        Customer template,
                                        String leftName, String leftEmail, String leftPhone,
                                        String leftAddress,
                                        String rightName, String rightEmail, String rightPhone,
                                        String rightAddress,
                                        double embeddingSimilarity) {
        Customer left = new Customer(leftName, leftEmail, leftPhone, leftAddress,
                template.getCity(), false, null);
        Customer right = new Customer(rightName, rightEmail, rightPhone, rightAddress,
                template.getCity(), false, null);
        HybridScore score = productionScoring.score(left, right, embeddingSimilarity);
        return new GuardrailPair(-1L, -2L, false,
                score.embeddingSimilarity(), score.nameSimilarity(), score.emailSimilarity(),
                score.phoneSimilarity(), score.addressSimilarity(), score.hybridScore());
    }

    private static EdgeCase realCase(String caseId,
                                     String description,
                                     String source,
                                     GuardrailPair pair,
                                     Set<DuplicatePairKey> positiveKeys,
                                     GuardrailRule rule) {
        Boolean known = positiveKeys.contains(DuplicatePairKey.of(pair.leftId(), pair.rightId()));
        return toEdge(caseId, description, source, pair, known, rule);
    }

    private static EdgeCase syntheticCase(String caseId,
                                          String description,
                                          String source,
                                          GuardrailPair pair,
                                          Boolean known,
                                          GuardrailRule rule) {
        return toEdge(caseId, description, source, pair, known, rule);
    }

    private static EdgeCase toEdge(String caseId,
                                   String description,
                                   String source,
                                   GuardrailPair pair,
                                   Boolean known,
                                   GuardrailRule rule) {
        boolean predicted = rule.matches(pair);
        return new EdgeCase(
                caseId,
                description,
                source,
                pair.leftId(),
                pair.rightId(),
                known,
                pair.hybridScore(),
                pair.embeddingSimilarity(),
                pair.nameSimilarity(),
                pair.emailSimilarity(),
                pair.phoneSimilarity(),
                pair.addressSimilarity(),
                predicted,
                rationale(rule, pair, predicted));
    }

    private static String rationale(GuardrailRule rule,
                                    GuardrailPair pair,
                                    boolean predicted) {
        if (pair.hybridScore() < rule.hybridScoreThreshold()) {
            return String.format(Locale.ROOT,
                    "Non-duplicate: hybrid score %.4f is below %.2f.",
                    pair.hybridScore(), rule.hybridScoreThreshold());
        }
        List<String> evidence = new java.util.ArrayList<>();
        if (rule.phoneEvidence() && pair.phoneSimilarity() > 0.0) {
            evidence.add("phone evidence");
        }
        if (rule.emailEvidence() && pair.emailSimilarity() > 0.0) {
            evidence.add("email evidence");
        }
        if (rule.addressEvidence()
                && pair.addressSimilarity() >= rule.addressSimilarityThreshold()) {
            evidence.add(String.format(Locale.ROOT, "address >= %.2f",
                    rule.addressSimilarityThreshold()));
        }
        if (evidence.isEmpty()) {
            return String.format(Locale.ROOT,
                    "Non-duplicate: hybrid score %.4f passes, but phone=%.2f, email=%.2f and "
                            + "address=%.4f provide no enabled evidence branch.",
                    pair.hybridScore(), pair.phoneSimilarity(), pair.emailSimilarity(),
                    pair.addressSimilarity());
        }
        return String.format(Locale.ROOT,
                "Duplicate: hybrid score %.4f passes and %s is present.",
                pair.hybridScore(), String.join(" OR ", evidence));
    }

    private static GuardrailPair findBest(List<GuardrailPair> pairs,
                                          Predicate<GuardrailPair> predicate,
                                          Comparator<GuardrailPair> comparator) {
        return pairs.stream()
                .filter(predicate)
                .max(comparator)
                .orElseThrow(() -> new IllegalStateException("edge case has no representative pair"));
    }

    private static GuardrailPair findWorst(List<GuardrailPair> pairs,
                                           Predicate<GuardrailPair> predicate,
                                           Comparator<GuardrailPair> comparator) {
        return findBest(pairs, predicate, comparator.reversed());
    }

    private EmbeddingSnapshot loadActiveVectors(List<Customer> customers) {
        List<RecordEmbedding> rows = embeddingRepository.findAll();
        Set<Long> knownCustomerIds = new HashSet<>();
        for (Customer customer : customers) {
            knownCustomerIds.add(customer.getId());
        }

        Map<Long, float[]> vectors = new HashMap<>();
        int activeProductionRows = 0;
        int wrongModelRows = 0;
        int wrongDimensionRows = 0;
        int invalidVectorRows = 0;
        int invalidHashRows = 0;
        int duplicateActiveCustomers = 0;

        for (RecordEmbedding row : rows) {
            if (!row.isActive() || row.getCustomerId() == null
                    || !knownCustomerIds.contains(row.getCustomerId())) {
                continue;
            }
            if (!model.equals(row.getModel())) {
                wrongModelRows++;
                continue;
            }
            activeProductionRows++;
            boolean vectorValid = isValidVector(row.getEmbedding());
            boolean dimensionsValid = row.getDimensions() != null
                    && row.getDimensions() == expectedDimensions
                    && row.getEmbedding() != null
                    && row.getEmbedding().length == expectedDimensions;
            boolean hashValid = isValidHash(row.getContentHash());
            if (!dimensionsValid) {
                wrongDimensionRows++;
            }
            if (!vectorValid) {
                invalidVectorRows++;
            }
            if (!hashValid) {
                invalidHashRows++;
            }
            if (vectors.putIfAbsent(row.getCustomerId(), row.getEmbedding()) != null) {
                duplicateActiveCustomers++;
            }
        }

        int missing = 0;
        for (Customer customer : customers) {
            if (!vectors.containsKey(customer.getId())) {
                missing++;
            }
        }

        EmbeddingCoverage coverage = new EmbeddingCoverage(
                model,
                expectedDimensions,
                customers.size(),
                rows.size(),
                activeProductionRows,
                customers.size() - missing,
                missing,
                duplicateActiveCustomers,
                wrongModelRows,
                wrongDimensionRows,
                invalidVectorRows,
                invalidHashRows);
        return new EmbeddingSnapshot(vectors, coverage);
    }

    private boolean isValidVector(float[] vector) {
        if (vector == null || vector.length != expectedDimensions) {
            return false;
        }
        for (float value : vector) {
            if (!Float.isFinite(value)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isValidHash(String hash) {
        return hash != null && hash.matches("[0-9a-f]{64}");
    }

    private record CandidatePopulation(List<GuardrailPair> pairs, CandidateUniverse universe) {
    }

    private record EmbeddingSnapshot(Map<Long, float[]> vectors, EmbeddingCoverage coverage) {
    }
}
