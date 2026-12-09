package com.smartdup.externalvalidation;

import com.smartdup.config.DuplicatePersistenceProperties;
import com.smartdup.config.DuplicateScoringProperties;
import com.smartdup.dto.CandidateCustomerResponse;
import com.smartdup.dto.CandidateSearchResponse;
import com.smartdup.duplicatepersistence.DuplicatePairKey;
import com.smartdup.entity.Customer;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import com.smartdup.service.CandidateRetrievalService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Builds the Phase 6.4.3 candidate snapshot without calling Ollama or writing
 * to any database table.
 */
@Service
@Transactional(readOnly = true)
public class ExternalValidationSnapshotService {

    private static final String STATUS_UNAVAILABLE = "unavailable";

    private final CandidateRetrievalService candidateRetrievalService;
    private final CustomerRepository customerRepository;
    private final RecordEmbeddingRepository embeddingRepository;
    private final DuplicateScoringProperties scoringProperties;
    private final DuplicatePersistenceProperties persistenceProperties;
    private final String configuredModel;
    private final int configuredDimensions;
    private final FrozenValidationConfig frozenConfig;

    public ExternalValidationSnapshotService(
            CandidateRetrievalService candidateRetrievalService,
            CustomerRepository customerRepository,
            RecordEmbeddingRepository embeddingRepository,
            DuplicateScoringProperties scoringProperties,
            DuplicatePersistenceProperties persistenceProperties,
            @Value("${app.embedding.model}") String configuredModel,
            @Value("${app.embedding.dimensions}") int configuredDimensions) {
        this.candidateRetrievalService = candidateRetrievalService;
        this.customerRepository = customerRepository;
        this.embeddingRepository = embeddingRepository;
        this.scoringProperties = scoringProperties;
        this.persistenceProperties = persistenceProperties;
        this.configuredModel = configuredModel;
        this.configuredDimensions = configuredDimensions;
        this.frozenConfig = FrozenValidationConfig.production();
    }

    public SnapshotResult buildSnapshot() {
        frozenConfig.assertMatchesProduction(
                configuredModel, configuredDimensions, scoringProperties, persistenceProperties);

        String actualDatasetChecksum = readDatasetChecksum();
        if (!frozenConfig.datasetChecksum().equals(actualDatasetChecksum)) {
            throw new IllegalStateException(
                    "dataset checksum changed: " + actualDatasetChecksum);
        }

        Map<Long, Customer> customersById = new HashMap<>();
        for (Customer customer : customerRepository.findAll()) {
            customersById.put(customer.getId(), customer);
        }

        List<Long> sourceIds = embeddingRepository.findActiveCustomerIdsByModel(
                FrozenValidationConfig.PRODUCTION_MODEL_BASE);
        String timestamp = OffsetDateTime.now(ZoneOffset.UTC).toString();
        String snapshotHashMaterial = frozenConfig.configurationFingerprint();

        int rawRows = 0;
        Map<DuplicatePairKey, BestCandidate> bestByPair = new LinkedHashMap<>();
        for (long sourceId : sourceIds) {
            CandidateSearchResponse response = candidateRetrievalService.findCandidates(
                    sourceId, frozenConfig.topK(), frozenConfig.minSimilarity());
            rawRows += response.results().size();

            for (int index = 0; index < response.results().size(); index++) {
                CandidateCustomerResponse candidate = response.results().get(index);
                if (candidate.customerId() == sourceId) {
                    continue;
                }
                DuplicatePairKey key = DuplicatePairKey.of(sourceId, candidate.customerId());
                BestCandidate proposal = new BestCandidate(
                        sourceId, candidate, index + 1);
                bestByPair.merge(key, proposal, BestCandidate::prefer);
            }
        }

        List<SnapshotRow> rows = new ArrayList<>();
        Map<DuplicatePairKey, HiddenMetadata> hidden = new LinkedHashMap<>();
        List<Map.Entry<DuplicatePairKey, BestCandidate>> sorted =
                new ArrayList<>(bestByPair.entrySet());
        sorted.sort(Comparator
                .comparingLong((Map.Entry<DuplicatePairKey, BestCandidate> entry) ->
                        entry.getKey().firstCustomerId())
                .thenComparingLong(entry -> entry.getKey().secondCustomerId()));

        int pairNumber = 1;
        for (Map.Entry<DuplicatePairKey, BestCandidate> entry : sorted) {
            DuplicatePairKey key = entry.getKey();
            BestCandidate best = entry.getValue();
            Customer source = requireCustomer(customersById, best.sourceId());
            Customer candidate = requireCustomer(customersById, best.candidate().customerId());
            String pairId = String.format(Locale.ROOT, "EV-%06d", pairNumber++);

            SnapshotRow row = new SnapshotRow(
                    pairId,
                    best.sourceId(),
                    best.candidate().customerId(),
                    key.firstCustomerId(),
                    key.secondCustomerId(),
                    best.retrievalRank(),
                    best.candidate().cosineDistance(),
                    best.candidate().embeddingSimilarity(),
                    best.candidate().nameSimilarity(),
                    best.candidate().emailSimilarity(),
                    best.candidate().phoneSimilarity(),
                    best.candidate().addressSimilarity(),
                    best.candidate().hybridScore(),
                    best.candidate().confidence().name(),
                    best.candidate().hybridScore() >= frozenConfig.decisionThreshold(),
                    best.candidate().hybridScore() >= frozenConfig.decisionThreshold()
                            && (best.candidate().phoneSimilarity() > 0.0
                            || best.candidate().emailSimilarity() > 0.0
                            || best.candidate().addressSimilarity()
                            >= frozenConfig.guardrailAddressThreshold()),
                    frozenConfig.embeddingModel(),
                    frozenConfig.configurationFingerprint(),
                    actualDatasetChecksum,
                    toView(source),
                    toView(candidate));
            rows.add(row);
            snapshotHashMaterial += "\n" + canonicalRow(row);
            hidden.put(key, toHidden(source, candidate, key));
        }

        SnapshotResult.CandidateUniverse universe = new SnapshotResult.CandidateUniverse(
                sourceIds.size(),
                rawRows,
                rows.size(),
                sourceIds.size());

        return new SnapshotResult(
                frozenConfig,
                List.copyOf(rows),
                Map.copyOf(hidden),
                universe,
                Sha256.hash(snapshotHashMaterial),
                timestamp,
                gitRevision(),
                actualDatasetChecksum);
    }

    private static HiddenMetadata toHidden(Customer left, Customer right, DuplicatePairKey key) {
        boolean positive = pointsTo(left, right.getId()) || pointsTo(right, left.getId());
        boolean seedDuplicate = left.isSeedDuplicate() || right.isSeedDuplicate();
        Long originalId = left.getOriginalId() != null ? left.getOriginalId() : right.getOriginalId();
        long identityGroupId = left.getOriginalId() != null
                ? left.getOriginalId()
                : right.getOriginalId() != null ? right.getOriginalId() : key.firstCustomerId();
        return new HiddenMetadata(positive, seedDuplicate, originalId, identityGroupId);
    }

    private static boolean pointsTo(Customer customer, long otherId) {
        return customer.getOriginalId() != null && customer.getOriginalId() == otherId;
    }

    private static CustomerView toView(Customer customer) {
        return new CustomerView(
                customer.getId(),
                customer.getFullName(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getAddress(),
                customer.getCity());
    }

    private static Customer requireCustomer(Map<Long, Customer> customersById, long id) {
        Customer customer = customersById.get(id);
        if (customer == null) {
            throw new IllegalStateException("missing customer row for id " + id);
        }
        return customer;
    }

    private static String readDatasetChecksum() {
        try {
            Path path = Path.of("..", "datasets", "customers.csv");
            return Sha256.hash(Files.readAllBytes(path));
        } catch (IOException exception) {
            throw new IllegalStateException("could not read dataset checksum source", exception);
        }
    }

    private static String gitRevision() {
        try {
            Process process = new ProcessBuilder("git", "rev-parse", "HEAD")
                    .redirectErrorStream(true)
                    .start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line = reader.readLine();
                if (process.waitFor() == 0 && line != null && !line.isBlank()) {
                    return line.trim();
                }
            }
        } catch (IOException | InterruptedException exception) {
            Thread.currentThread().interrupt();
            return STATUS_UNAVAILABLE;
        }
        return STATUS_UNAVAILABLE;
    }

    private static String canonicalRow(SnapshotRow row) {
        StringBuilder out = new StringBuilder();
        append(out, row.pairId());
        append(out, Long.toString(row.sourceCustomerId()));
        append(out, Long.toString(row.candidateCustomerId()));
        append(out, Long.toString(row.canonicalFirstId()));
        append(out, Long.toString(row.canonicalSecondId()));
        append(out, Integer.toString(row.retrievalRank()));
        append(out, String.format(Locale.ROOT, "%.12f", row.cosineDistance()));
        append(out, String.format(Locale.ROOT, "%.12f", row.embeddingSimilarity()));
        append(out, String.format(Locale.ROOT, "%.12f", row.nameSimilarity()));
        append(out, String.format(Locale.ROOT, "%.12f", row.emailSimilarity()));
        append(out, String.format(Locale.ROOT, "%.12f", row.phoneSimilarity()));
        append(out, String.format(Locale.ROOT, "%.12f", row.addressSimilarity()));
        append(out, String.format(Locale.ROOT, "%.12f", row.hybridScore()));
        append(out, row.confidence());
        append(out, Boolean.toString(row.productionDecision()));
        append(out, Boolean.toString(row.guardrailDecision()));
        append(out, row.modelNameVersion());
        append(out, row.scoringConfigurationVersion());
        append(out, row.datasetChecksum());
        appendView(out, row.source());
        appendView(out, row.candidate());
        return out.toString();
    }

    private static void appendView(StringBuilder out, CustomerView view) {
        append(out, Long.toString(view.customerId()));
        append(out, view.fullName());
        append(out, view.email());
        append(out, view.phone());
        append(out, view.address());
        append(out, view.city());
    }

    private static void append(StringBuilder out, String value) {
        String safe = Objects.toString(value, "");
        out.append(safe.length()).append(':').append(safe).append('|');
    }

    private record BestCandidate(long sourceId, CandidateCustomerResponse candidate, int retrievalRank) {

        static BestCandidate prefer(BestCandidate current, BestCandidate proposal) {
            int score = Double.compare(
                    proposal.candidate().hybridScore(), current.candidate().hybridScore());
            if (score > 0) {
                return proposal;
            }
            if (score < 0) {
                return current;
            }
            int embedding = Double.compare(
                    proposal.candidate().embeddingSimilarity(), current.candidate().embeddingSimilarity());
            if (embedding > 0) {
                return proposal;
            }
            if (embedding < 0) {
                return current;
            }
            return proposal.sourceId() < current.sourceId() ? proposal : current;
        }
    }
}
