package com.smartdup.calibration;

import com.smartdup.config.DuplicateScoringProperties;
import com.smartdup.entity.Customer;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.service.FieldSimilarityService;
import com.smartdup.service.TextRepresentationBuilder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only calibration workflow over the existing labelled customers.
 *
 * <p>No production embedding is read or written and no Ollama call is made.
 * Embedding similarity comes from {@link ProxyEmbeddingService}; every report
 * produced here is explicitly marked as proxy-embedding calibration.</p>
 */
@Service
@Transactional(readOnly = true)
public class CalibrationService {

    static final String EMBEDDING_MODE =
            "CALIBRATION_PROXY (deterministic hashed lexical text embedding, 768 dims; NOT nomic-embed-text)";

    private final CustomerRepository customerRepository;
    private final CalibrationDatasetBuilder datasetBuilder;
    private final FieldSimilarityService fieldSimilarityService;
    private final TextRepresentationBuilder textRepresentationBuilder;
    private final ProxyEmbeddingService proxyEmbeddingService;
    private final CalibrationEvaluator evaluator;
    private final DuplicateScoringProperties productionProperties;

    public CalibrationService(CustomerRepository customerRepository,
                              CalibrationDatasetBuilder datasetBuilder,
                              FieldSimilarityService fieldSimilarityService,
                              TextRepresentationBuilder textRepresentationBuilder,
                              ProxyEmbeddingService proxyEmbeddingService,
                              CalibrationEvaluator evaluator,
                              DuplicateScoringProperties productionProperties) {
        this.customerRepository = customerRepository;
        this.datasetBuilder = datasetBuilder;
        this.fieldSimilarityService = fieldSimilarityService;
        this.textRepresentationBuilder = textRepresentationBuilder;
        this.proxyEmbeddingService = proxyEmbeddingService;
        this.evaluator = evaluator;
        this.productionProperties = productionProperties;
    }

    public CalibrationReport evaluate(int negativeCount, long seed) {
        List<Customer> customers = customerRepository.findAll();
        CalibrationDataset dataset = datasetBuilder.build(customers, negativeCount, seed);

        Map<Long, float[]> proxyVectors = new HashMap<>();
        for (Customer customer : customers) {
            proxyVectors.put(customer.getId(),
                    proxyEmbeddingService.embed(textRepresentationBuilder.build(customer)));
        }

        List<PairSignals> signals = dataset.all().stream()
                .map(pair -> toSignals(pair, proxyVectors))
                .toList();

        List<WeightConfiguration> configurations =
                CalibrationWeightConfigurations.from(productionProperties);

        int labelledDuplicates = (int) customers.stream()
                .filter(Customer::isSeedDuplicate)
                .count();

        return evaluator.evaluate(
                signals,
                configurations,
                customers.size(),
                labelledDuplicates,
                seed,
                EMBEDDING_MODE,
                productionProperties.mediumThreshold());
    }

    private PairSignals toSignals(CalibrationPair pair, Map<Long, float[]> proxyVectors) {
        double embedding = proxyEmbeddingService.similarity(
                proxyVectors.get(pair.leftId()), proxyVectors.get(pair.rightId()));
        return CalibrationPairSignals.of(pair, embedding, fieldSimilarityService);
    }
}
