package com.smartdup.service;

import com.smartdup.config.DuplicateScoringProperties;
import com.smartdup.dto.DuplicateConfidence;
import com.smartdup.entity.Customer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HybridDuplicateScoringServiceTest {

    private static final DuplicateScoringProperties DEFAULT_PROPERTIES =
            new DuplicateScoringProperties(0.60, 0.15, 0.10, 0.10, 0.05, 0.85, 0.70);

    @Mock
    private FieldSimilarityService fieldSimilarityService;

    private HybridDuplicateScoringService service;
    private Customer source;
    private Customer candidate;

    @BeforeEach
    void setUp() {
        service = new HybridDuplicateScoringService(fieldSimilarityService, DEFAULT_PROPERTIES);
        source = new Customer("Ahmed Benali", "ahmed@example.ma", "+212612345678",
                "12 Rue Atlas", "Casablanca", false, null);
        candidate = new Customer("Ahmed Benali", "ahmed@example.ma", "0612345678",
                "12 Rue Atlas", "Casablanca", true, 1L);
    }

    @Test
    void allSignalsAtOneProduceScoreOne() {
        stubFieldSimilarities(1.0, 1.0, 1.0, 1.0);

        HybridScore score = service.score(source, candidate, 1.0);

        assertThat(score.embeddingSimilarity()).isEqualTo(1.0);
        assertThat(score.nameSimilarity()).isEqualTo(1.0);
        assertThat(score.emailSimilarity()).isEqualTo(1.0);
        assertThat(score.phoneSimilarity()).isEqualTo(1.0);
        assertThat(score.addressSimilarity()).isEqualTo(1.0);
        assertThat(score.hybridScore()).isCloseTo(1.0, within(1e-9));
        assertThat(score.confidence()).isEqualTo(DuplicateConfidence.HIGH);
    }

    @Test
    void allSignalsAtZeroProduceScoreZero() {
        stubFieldSimilarities(0.0, 0.0, 0.0, 0.0);

        HybridScore score = service.score(source, candidate, 0.0);

        assertThat(score.embeddingSimilarity()).isZero();
        assertThat(score.nameSimilarity()).isZero();
        assertThat(score.emailSimilarity()).isZero();
        assertThat(score.phoneSimilarity()).isZero();
        assertThat(score.addressSimilarity()).isZero();
        assertThat(score.hybridScore()).isZero();
        assertThat(score.confidence()).isEqualTo(DuplicateConfidence.LOW);
    }

    @Test
    void appliesConfiguredWeightsExplicitly() {
        stubFieldSimilarities(0.9, 1.0, 1.0, 0.6);

        HybridScore score = service.score(source, candidate, 0.8);

        // 0.60*0.8 + 0.15*0.9 + 0.10*1.0 + 0.10*1.0 + 0.05*0.6 = 0.845
        double expected = 0.60 * 0.8
                + 0.15 * 0.9
                + 0.10 * 1.0
                + 0.10 * 1.0
                + 0.05 * 0.6;
        assertThat(expected).isCloseTo(0.845, within(1e-9));
        assertThat(score.embeddingSimilarity()).isEqualTo(0.8);
        assertThat(score.nameSimilarity()).isEqualTo(0.9);
        assertThat(score.emailSimilarity()).isEqualTo(1.0);
        assertThat(score.phoneSimilarity()).isEqualTo(1.0);
        assertThat(score.addressSimilarity()).isEqualTo(0.6);
        assertThat(score.hybridScore()).isCloseTo(0.845, within(1e-9));
        // 0.845 is below the default 0.85 high threshold, so it is MEDIUM.
        assertThat(score.confidence()).isEqualTo(DuplicateConfidence.MEDIUM);
    }

    @Test
    void classifiesScoresUsingConfiguredBands() {
        assertThat(service.classify(0.90)).isEqualTo(DuplicateConfidence.HIGH);
        assertThat(service.classify(0.85)).isEqualTo(DuplicateConfidence.HIGH);
        assertThat(service.classify(0.75)).isEqualTo(DuplicateConfidence.MEDIUM);
        assertThat(service.classify(0.70)).isEqualTo(DuplicateConfidence.MEDIUM);
        assertThat(service.classify(0.6999)).isEqualTo(DuplicateConfidence.LOW);
        assertThat(service.classify(0.50)).isEqualTo(DuplicateConfidence.LOW);
    }

    @Test
    void clampsEmbeddingSimilarityToUnitRange() {
        stubFieldSimilarities(0.0, 0.0, 0.0, 0.0);

        assertThat(service.score(source, candidate, 1.7).embeddingSimilarity()).isEqualTo(1.0);
        assertThat(service.score(source, candidate, -0.3).embeddingSimilarity()).isZero();
    }

    private void stubFieldSimilarities(double name,
                                       double email,
                                       double phone,
                                       double address) {
        when(fieldSimilarityService.nameSimilarity(anyString(), anyString())).thenReturn(name);
        when(fieldSimilarityService.emailSimilarity(anyString(), anyString())).thenReturn(email);
        when(fieldSimilarityService.phoneSimilarity(anyString(), anyString())).thenReturn(phone);
        when(fieldSimilarityService.addressSimilarity(anyString(), anyString())).thenReturn(address);
    }
}
