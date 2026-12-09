package com.smartdup.calibration;

import com.smartdup.config.DuplicateScoringProperties;
import com.smartdup.entity.Customer;
import com.smartdup.entity.RecordEmbedding;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import com.smartdup.service.FieldSimilarityService;
import com.smartdup.service.HybridDuplicateScoringService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Read-only Phase 6.2 evaluation over the stored production embeddings.
 *
 * <p>This service never calls Ollama, never generates or mutates an embedding,
 * and never writes to any table. It reads the active pgvector rows produced by
 * Phase 6.1 and reuses the Phase 5.3 dataset builder, field similarities,
 * hybrid weights and evaluator.</p>
 */
@Service
@Transactional(readOnly = true)
public class RealEmbeddingCalibrationService {

    private final CustomerRepository customerRepository;
    private final RecordEmbeddingRepository embeddingRepository;
    private final CalibrationDatasetBuilder datasetBuilder;
    private final FieldSimilarityService fieldSimilarityService;
    private final ProxyEmbeddingService vectorMath;
    private final CalibrationEvaluator evaluator;
    private final HybridDuplicateScoringService productionScoring;
    private final DuplicateScoringProperties productionProperties;
    private final String model;
    private final int expectedDimensions;
    private final String embeddingMode;

    public RealEmbeddingCalibrationService(CustomerRepository customerRepository,
                                           RecordEmbeddingRepository embeddingRepository,
                                           CalibrationDatasetBuilder datasetBuilder,
                                           FieldSimilarityService fieldSimilarityService,
                                           ProxyEmbeddingService vectorMath,
                                           CalibrationEvaluator evaluator,
                                           HybridDuplicateScoringService productionScoring,
                                           DuplicateScoringProperties productionProperties,
                                           @Value("${app.embedding.model}") String model,
                                           @Value("${app.embedding.dimensions}") int expectedDimensions) {
        this.customerRepository = customerRepository;
        this.embeddingRepository = embeddingRepository;
        this.datasetBuilder = datasetBuilder;
        this.fieldSimilarityService = fieldSimilarityService;
        this.vectorMath = vectorMath;
        this.evaluator = evaluator;
        this.productionScoring = productionScoring;
        this.productionProperties = productionProperties;
        this.model = model;
        this.expectedDimensions = expectedDimensions;
        this.embeddingMode = "REAL_PRODUCTION_EMBEDDINGS (" + model + ", " + expectedDimensions
                + " dims; active stored pgvector rows, CALIBRATION_PROXY NOT used)";
    }

    public RealCalibrationResult evaluate(int negativeCount, long seed) {
        List<Customer> customers = customerRepository.findAll();
        CalibrationDataset dataset = datasetBuilder.build(customers, negativeCount, seed);

        EmbeddingSnapshot snapshot = loadActiveVectors(customers);
        if (!snapshot.coverage().complete()) {
            throw new IllegalStateException(
                    "real production embedding coverage check failed: " + snapshot.coverage());
        }

        List<PairSignals> signals = dataset.all().stream()
                .map(pair -> toSignals(pair, snapshot.vectors()))
                .toList();

        List<WeightConfiguration> configurations =
                CalibrationWeightConfigurations.from(productionProperties);

        int labelledDuplicates = (int) customers.stream()
                .filter(Customer::isSeedDuplicate)
                .count();

        CalibrationReport report = evaluator.evaluate(
                signals,
                configurations,
                customers.size(),
                labelledDuplicates,
                seed,
                embeddingMode,
                productionProperties.mediumThreshold());

        CalibrationWeights currentWeights = configurations.get(0).weights();
        ConfidenceCounts positiveConfidence = ConfidenceCounts.of(
                signals.stream()
                        .filter(PairSignals::positive)
                        .map(currentWeights::hybrid)
                        .toList(),
                productionScoring);
        ConfidenceCounts negativeConfidence = ConfidenceCounts.of(
                signals.stream()
                        .filter(signal -> !signal.positive())
                        .map(currentWeights::hybrid)
                        .toList(),
                productionScoring);

        return new RealCalibrationResult(
                report,
                positiveConfidence,
                negativeConfidence,
                productionProperties.highThreshold(),
                productionProperties.mediumThreshold(),
                snapshot.coverage());
    }

    private PairSignals toSignals(CalibrationPair pair, Map<Long, float[]> vectors) {
        double embedding = vectorMath.similarity(
                vectors.get(pair.leftId()), vectors.get(pair.rightId()));
        return CalibrationPairSignals.of(pair, embedding, fieldSimilarityService);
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

    private record EmbeddingSnapshot(Map<Long, float[]> vectors, EmbeddingCoverage coverage) {
    }
}
