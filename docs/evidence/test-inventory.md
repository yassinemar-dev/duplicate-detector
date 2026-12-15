# Test inventory (backend, DB-independent + DB-dependent)

Generated 2026-12-15 from `backend/src/test/java` using grep of `@Test` / `@ParameterizedTest`.

| Package | Test classes | `@Test` methods | `@ParameterizedTest` methods | Classes |
| --- | ---: | ---: | ---: | --- |
| `com.smartdup.analysis` | 1 | 1 | 0 | `Phase644GapAnalysisTest.java` |
| `com.smartdup.calibration` | 11 | 39 | 0 | `CalibrationComparisonWriterTest.java`, `CalibrationDatasetBuilderTest.java`, `CalibrationEvaluatorTest.java`, `CalibrationReportWriterTest.java`, `CalibrationServiceIntegrationTest.java`, `CalibrationWeightsTest.java`, `ClassificationMetricsTest.java`, `ProxyEmbeddingServiceTest.java`, `RealCalibrationReportWriterTest.java`, `RealEmbeddingCalibrationServiceIntegrationTest.java`, `ScoreDistributionTest.java` |
| `com.smartdup.candidaterecall` | 3 | 4 | 0 | `CandidateRecallEvaluatorTest.java`, `CandidateRecallReportWriterTest.java`, `CandidateRecallServiceIntegrationTest.java` |
| `com.smartdup.config` | 3 | 10 | 0 | `DuplicatePersistencePropertiesTest.java`, `DuplicateScoringPropertiesTest.java`, `OpenApiConfigTest.java` |
| `com.smartdup.controller` | 6 | 40 | 0 | `CustomerControllerTest.java`, `DuplicateControllerTest.java`, `DuplicateDetectionControllerTest.java`, `DuplicateReviewControllerTest.java`, `EmbeddingControllerTest.java`, `HealthControllerTest.java` |
| `com.smartdup.duplicatepersistence` | 5 | 17 | 0 | `DuplicateDecisionEvaluatorTest.java`, `DuplicatePairKeyTest.java`, `DuplicatePairRepositoryIntegrationTest.java`, `DuplicatePersistenceServiceIntegrationTest.java`, `DuplicateValidationEvaluatorTest.java` |
| `com.smartdup.externalvalidation` | 3 | 6 | 0 | `ExternalValidationPacketGenerationTest.java`, `ExternalValidationPacketWriterTest.java`, `ExternalValidationSamplerTest.java` |
| `com.smartdup.guardrailvalidation` | 2 | 6 | 0 | `GuardrailEvaluatorTest.java`, `GuardrailValidationServiceIntegrationTest.java` |
| `com.smartdup.repository` | 2 | 7 | 0 | `DatabaseMappingRepositoryTest.java`, `RecordEmbeddingRepositoryTest.java` |
| `com.smartdup.security` | 1 | 4 | 0 | `ApiKeyAuthFilterTest.java` |
| `com.smartdup.service` | 16 | 87 | 3 | `CandidateRetrievalIntegrationTest.java`, `CandidateRetrievalServiceTest.java`, `ContentHashServiceTest.java`, `CustomerServiceTest.java`, `DuplicateDetectionServiceTest.java`, `DuplicateReviewPolicyTest.java`, `DuplicateReviewServiceTest.java`, `DuplicateServiceTest.java`, `EmbeddingBatchServiceTest.java`, `EmbeddingGenerationIntegrationTest.java`, `EmbeddingGenerationServiceTest.java`, `EmbeddingServiceTest.java`, `FieldSimilarityServiceTest.java`, `HybridDuplicateScoringServiceTest.java`, `OllamaEmbeddingIntegrationTest.java`, `TextRepresentationBuilderTest.java` |
| `com.smartdup.util` | 1 | 6 | 0 | `PaginationUtilsTest.java` |
| **TOTAL** | **54** | **227** | **3** | |

Total test classes: **54**
Total `@Test` methods: **227**
Total `@ParameterizedTest` methods: **3**
Total test methods (both annotations): **230**

Note: the DB-independent Maven selection runs a subset of these classes;
DB-dependent classes (`*IntegrationTest`, `*RepositoryTest`, `Phase644GapAnalysisTest`,
`ExternalValidationPacketGenerationTest`) are excluded from CI.
