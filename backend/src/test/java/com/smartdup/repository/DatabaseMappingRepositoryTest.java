package com.smartdup.repository;

import com.smartdup.entity.Customer;
import com.smartdup.entity.DuplicatePair;
import com.smartdup.entity.DuplicateReview;
import com.smartdup.entity.DuplicateStatus;
import com.smartdup.entity.Product;
import com.smartdup.entity.RecordEmbedding;
import com.smartdup.entity.ReviewDecision;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Repository tests run against the real PostgreSQL/pgvector schema (never an
 * H2 substitute) and are transactional, so every inserted row is rolled back.
 *
 * <p>They verify that the JPA mappings match the Flyway-managed columns,
 * including the pgvector {@code vector(768)} column and the CHAR columns.
 * The database must be running:</p>
 *
 * <pre>docker compose up -d db</pre>
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.hbm2ddl.auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class DatabaseMappingRepositoryTest {

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private RecordEmbeddingRepository recordEmbeddingRepository;

    @Autowired
    private DuplicatePairRepository duplicatePairRepository;

    @Autowired
    private DuplicateReviewRepository duplicateReviewRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void customerMappingRoundTripsWithDatabaseTimestamps() {
        Customer customer = customerRepository.saveAndFlush(new Customer(
                "Test Customer", "test.customer@example.fr", "0600000000",
                "1 rue de Test", "Paris", false, null));

        entityManager.clear();
        Customer loaded = customerRepository.findById(customer.getId()).orElseThrow();

        assertThat(loaded.getFullName()).isEqualTo("Test Customer");
        assertThat(loaded.getEmail()).isEqualTo("test.customer@example.fr");
        assertThat(loaded.isSeedDuplicate()).isFalse();
        assertThat(loaded.getOriginalId()).isNull();
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getUpdatedAt()).isNotNull();
    }

    @Test
    void productMappingRoundTrips() {
        Product product = productRepository.saveAndFlush(new Product(
                "TEST-" + UUID.randomUUID(), "Test product", "Description",
                "Test brand", "Test category", new BigDecimal("19.99"), "EUR", true));

        entityManager.clear();
        Product loaded = productRepository.findById(product.getId()).orElseThrow();

        assertThat(loaded.getName()).isEqualTo("Test product");
        assertThat(loaded.getCurrency()).isEqualTo("EUR");
        assertThat(loaded.getPrice()).isEqualByComparingTo("19.99");
        assertThat(loaded.isActive()).isTrue();
        assertThat(loaded.getCreatedAt()).isNotNull();
    }

    @Test
    void recordEmbeddingMapsPgvectorColumn() {
        Customer customer = customerRepository.saveAndFlush(new Customer(
                "Vector Customer", "vector.customer@example.fr", "0611111111",
                "2 rue de Test", "Lyon", false, null));

        float[] vector = new float[768];
        vector[0] = 1.0f;
        RecordEmbedding embedding = recordEmbeddingRepository.saveAndFlush(new RecordEmbedding(
                customer.getId(), null, "test-model", (short) 768,
                "a".repeat(64), 1L, true, vector));

        entityManager.clear();
        RecordEmbedding loaded = recordEmbeddingRepository.findById(embedding.getId()).orElseThrow();

        assertThat(loaded.getCustomerId()).isEqualTo(customer.getId());
        assertThat(loaded.getProductId()).isNull();
        assertThat(loaded.getModel()).isEqualTo("test-model");
        assertThat(loaded.getDimensions()).isEqualTo((short) 768);
        assertThat(loaded.getContentHash()).isEqualTo("a".repeat(64));
        assertThat(loaded.getEmbedding()).hasSize(768);
        assertThat(loaded.getEmbedding()[0]).isEqualTo(1.0f);
        assertThat(loaded.getEmbedding()[1]).isZero();
    }

    @Test
    void duplicatePairAndReviewMappingRoundTrips() {
        Customer first = customerRepository.saveAndFlush(new Customer(
                "Pair One", "pair.one@example.fr", "0622222222",
                "3 rue de Test", "Nantes", false, null));
        Customer second = customerRepository.saveAndFlush(new Customer(
                "Pair Two", "pair.two@example.fr", "0633333333",
                "4 rue de Test", "Lille", false, null));

        DuplicatePair pair = duplicatePairRepository.saveAndFlush(new DuplicatePair(
                first.getId(), second.getId(), null, null, 0.87, DuplicateStatus.PENDING));

        DuplicateReview review = duplicateReviewRepository.saveAndFlush(new DuplicateReview(
                pair.getId(), "reviewer@example.fr", ReviewDecision.CONFIRMED, "Same person"));

        entityManager.clear();

        DuplicatePair loadedPair = duplicatePairRepository.findById(pair.getId()).orElseThrow();
        DuplicateReview loadedReview = duplicateReviewRepository.findById(review.getId()).orElseThrow();

        assertThat(loadedPair.isCustomerPair()).isTrue();
        assertThat(loadedPair.getProductAId()).isNull();
        assertThat(loadedPair.getSimilarity()).isEqualTo(0.87);
        assertThat(loadedPair.getStatus()).isEqualTo(DuplicateStatus.PENDING);
        assertThat(loadedPair.getCreatedAt()).isNotNull();

        assertThat(loadedReview.getDuplicatePairId()).isEqualTo(pair.getId());
        assertThat(loadedReview.getDecision()).isEqualTo(ReviewDecision.CONFIRMED);
        assertThat(loadedReview.getCreatedAt()).isNotNull();
    }
}
