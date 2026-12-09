package com.smartdup.service;

import com.smartdup.dto.CandidateCustomerResponse;
import com.smartdup.dto.CandidateSearchResponse;
import com.smartdup.dto.DuplicateConfidence;
import com.smartdup.entity.Customer;
import com.smartdup.entity.RecordEmbedding;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * Exercises candidate retrieval and hybrid scoring against the real PostgreSQL
 * schema and the pgvector {@code <=>} operator.
 *
 * <p>The configured model is overridden with a test-only name so the single
 * real {@code nomic-embed-text} embedding for customer 1 is never read, changed
 * or removed. Every test runs inside a transaction that is rolled back, so the
 * 950 development customers are untouched.</p>
 */
@SpringBootTest(properties = "app.embedding.model=test-candidate-model")
@Transactional
class CandidateRetrievalIntegrationTest {

    private static final String MODEL = "test-candidate-model";
    private static final String OTHER_MODEL = "other-test-model";
    private static final double EPSILON = 1e-5;

    @Autowired
    private CandidateRetrievalService candidateRetrievalService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private RecordEmbeddingRepository embeddingRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void forceExactScan() {
        // The dataset is tiny; disable index scans so the HNSW index cannot make
        // the expected ordering non-deterministic within this transaction.
        jdbcTemplate.execute("SET LOCAL enable_indexscan = off");
    }

    @Test
    void identicalAndOrthogonalVectorsProduceExpectedSimilarity() {
        Customer source = customer("Candidate Source");
        Customer identical = customer("Candidate Identical");
        Customer orthogonal = customer("Candidate Orthogonal");
        embed(source.getId(), MODEL, basis(0), 1, true);
        embed(identical.getId(), MODEL, basis(0), 1, true);
        embed(orthogonal.getId(), MODEL, basis(1), 1, true);

        CandidateSearchResponse response =
                candidateRetrievalService.findCandidates(source.getId(), 10, 0.0);

        assertThat(response.sourceCustomerId()).isEqualTo(source.getId());
        assertThat(response.model()).isEqualTo(MODEL);
        assertThat(response.totalCandidates()).isEqualTo(2);
        assertThat(response.results()).extracting(CandidateCustomerResponse::customerId)
                .containsExactly(identical.getId(), orthogonal.getId());

        Map<Long, CandidateCustomerResponse> byId = response.results().stream()
                .collect(Collectors.toMap(CandidateCustomerResponse::customerId, Function.identity()));

        CandidateCustomerResponse same = byId.get(identical.getId());
        assertThat(same.embeddingSimilarity()).isCloseTo(1.0, within(EPSILON));
        assertThat(same.cosineDistance()).isCloseTo(0.0, within(EPSILON));
        assertThat(same.embeddingModel()).isEqualTo(MODEL);

        CandidateCustomerResponse orthogonalResult = byId.get(orthogonal.getId());
        assertThat(orthogonalResult.embeddingSimilarity()).isCloseTo(0.0, within(EPSILON));
        assertThat(orthogonalResult.cosineDistance()).isCloseTo(1.0, within(EPSILON));

        assertThat(response.results()).extracting(CandidateCustomerResponse::customerId)
                .doesNotContain(source.getId());
    }

    @Test
    void minimumSimilarityExcludesDistantCandidates() {
        Customer source = customer("Threshold Source");
        Customer near = customer("Threshold Near");
        Customer far = customer("Threshold Far");
        embed(source.getId(), MODEL, basis(0), 1, true);
        embed(near.getId(), MODEL, composed(0.6, 0.8), 1, true);
        embed(far.getId(), MODEL, composed(0.4, Math.sqrt(1.0 - 0.16)), 1, true);

        CandidateSearchResponse filtered =
                candidateRetrievalService.findCandidates(source.getId(), 10, 0.5);

        assertThat(filtered.results()).extracting(CandidateCustomerResponse::customerId)
                .containsExactly(near.getId());
        assertThat(filtered.results().get(0).embeddingSimilarity())
                .isCloseTo(0.6, within(EPSILON));

        CandidateSearchResponse unfiltered =
                candidateRetrievalService.findCandidates(source.getId(), 10, 0.0);

        assertThat(unfiltered.results()).extracting(CandidateCustomerResponse::customerId)
                .containsExactly(near.getId(), far.getId());
        assertThat(unfiltered.results().get(1).embeddingSimilarity())
                .isCloseTo(0.4, within(EPSILON));
    }

    @Test
    void inactiveAndOtherModelEmbeddingsAreExcluded() {
        Customer source = customer("Exclusion Source");
        Customer inactive = customer("Exclusion Inactive");
        Customer otherModel = customer("Exclusion Other Model");
        embed(source.getId(), MODEL, basis(0), 1, true);
        embed(inactive.getId(), MODEL, basis(0), 1, false);
        embed(otherModel.getId(), OTHER_MODEL, basis(0), 1, true);

        CandidateSearchResponse response =
                candidateRetrievalService.findCandidates(source.getId(), 10, 0.0);

        assertThat(response.results()).isEmpty();
        assertThat(response.totalCandidates()).isZero();
    }

    @Test
    void topKIsRespected() {
        Customer source = customer("TopK Source");
        Customer high = customer("TopK High");
        Customer middle = customer("TopK Middle");
        Customer low = customer("TopK Low");
        embed(source.getId(), MODEL, basis(0), 1, true);
        embed(high.getId(), MODEL, composed(0.9, Math.sqrt(1.0 - 0.81)), 1, true);
        embed(middle.getId(), MODEL, composed(0.8, 0.6), 1, true);
        embed(low.getId(), MODEL, composed(0.7, Math.sqrt(1.0 - 0.49)), 1, true);

        CandidateSearchResponse response =
                candidateRetrievalService.findCandidates(source.getId(), 2, 0.0);

        assertThat(response.results()).hasSize(2);
        assertThat(response.totalCandidates()).isEqualTo(2);
        assertThat(response.results()).extracting(CandidateCustomerResponse::customerId)
                .containsExactly(high.getId(), middle.getId());
    }

    @Test
    void supersededVersionsDoNotReturnTheCandidateTwice() {
        Customer source = customer("Superseded Source");
        Customer candidate = customer("Superseded Candidate");
        embed(source.getId(), MODEL, basis(0), 1, true);
        embed(candidate.getId(), MODEL, basis(1), 1, false);
        embed(candidate.getId(), MODEL, basis(0), 2, true);

        CandidateSearchResponse response =
                candidateRetrievalService.findCandidates(source.getId(), 10, 0.0);

        assertThat(response.results()).hasSize(1);
        assertThat(response.results().get(0).customerId()).isEqualTo(candidate.getId());
        assertThat(response.results().get(0).embeddingSimilarity())
                .isCloseTo(1.0, within(EPSILON));
    }

    @Test
    void hybridScoringUsesFieldSignalsAndSortsByHybridScore() {
        Customer source = customer(
                "Amina El Idrissi", "amina@example.ma",
                "+212612345678", "12 Rue Atlas, Casablanca");
        Customer exactFields = customer(
                "Amina El Idrissi", "amina@example.ma",
                "0612345678", "12 rue Atlas Casablanca");
        Customer medium = customer(
                "Amina El Idrissi", "amina.other@example.ma",
                "0612345678", "12 rue Atlas Casablanca");
        Customer embeddingStrong = customer(
                "Zineb Ouazzani", "zineb@other.ma",
                "+212699999999", "45 Avenue Hassan II, Rabat");

        embed(source.getId(), MODEL, basis(0), 1, true);
        embed(exactFields.getId(), MODEL, composed(0.76, Math.sqrt(1.0 - 0.5776)), 1, true);
        embed(medium.getId(), MODEL, composed(0.80, 0.60), 1, true);
        embed(embeddingStrong.getId(), MODEL, composed(0.90, Math.sqrt(1.0 - 0.81)), 1, true);

        CandidateSearchResponse response =
                candidateRetrievalService.findCandidates(source.getId(), 10, 0.5);

        assertThat(response.totalCandidates()).isEqualTo(3);
        assertThat(response.results()).extracting(CandidateCustomerResponse::customerId)
                .containsExactly(exactFields.getId(), medium.getId(), embeddingStrong.getId());

        CandidateCustomerResponse exact = response.results().get(0);
        assertThat(exact.embeddingSimilarity()).isCloseTo(0.76, within(EPSILON));
        assertThat(exact.nameSimilarity()).isEqualTo(1.0);
        assertThat(exact.emailSimilarity()).isEqualTo(1.0);
        assertThat(exact.phoneSimilarity()).isEqualTo(1.0);
        assertThat(exact.addressSimilarity()).isEqualTo(1.0);
        assertThat(exact.hybridScore()).isCloseTo(0.856, within(EPSILON));
        assertThat(exact.confidence()).isEqualTo(DuplicateConfidence.HIGH);

        CandidateCustomerResponse mediumResult = response.results().get(1);
        assertThat(mediumResult.embeddingSimilarity()).isCloseTo(0.80, within(EPSILON));
        assertThat(mediumResult.emailSimilarity()).isZero();
        assertThat(mediumResult.hybridScore()).isCloseTo(0.78, within(EPSILON));
        assertThat(mediumResult.confidence()).isEqualTo(DuplicateConfidence.MEDIUM);

        CandidateCustomerResponse embeddingStrongResult = response.results().get(2);
        assertThat(embeddingStrongResult.embeddingSimilarity()).isCloseTo(0.90, within(EPSILON));
        assertThat(embeddingStrongResult.hybridScore()).isLessThan(exact.hybridScore());
        assertThat(embeddingStrongResult.confidence()).isEqualTo(DuplicateConfidence.LOW);

        // Explicit weighted formula check against the configured defaults.
        double expected = 0.60 * exact.embeddingSimilarity()
                + 0.15 * exact.nameSimilarity()
                + 0.10 * exact.emailSimilarity()
                + 0.10 * exact.phoneSimilarity()
                + 0.05 * exact.addressSimilarity();
        assertThat(exact.hybridScore()).isCloseTo(expected, within(1e-9));
    }

    @Test
    void rejectsCustomerWithoutEmbeddingForConfiguredModel() {
        Customer customer = customer("No Embedding Customer");

        assertThatThrownBy(() -> candidateRetrievalService.findCandidates(customer.getId(), 10, 0.5))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(String.valueOf(customer.getId()));
    }

    private Customer customer(String label) {
        return customer(label,
                label.toLowerCase().replace(' ', '.') + "@example.test",
                "0600000000",
                "1 rue de Test");
    }

    private Customer customer(String fullName, String email, String phone, String address) {
        return customerRepository.saveAndFlush(new Customer(
                fullName, email, phone, address, "Paris", false, null));
    }

    private RecordEmbedding embed(Long customerId,
                                  String model,
                                  float[] vector,
                                  long entityVersion,
                                  boolean active) {
        return embeddingRepository.saveAndFlush(new RecordEmbedding(
                customerId,
                null,
                model,
                (short) 768,
                String.format("%064x", customerId * 1000 + entityVersion),
                entityVersion,
                active,
                vector));
    }

    private static float[] basis(int axis) {
        float[] vector = new float[768];
        vector[axis] = 1.0f;
        return vector;
    }

    private static float[] composed(double first, double second) {
        float[] vector = new float[768];
        vector[0] = (float) first;
        vector[1] = (float) second;
        return vector;
    }
}
