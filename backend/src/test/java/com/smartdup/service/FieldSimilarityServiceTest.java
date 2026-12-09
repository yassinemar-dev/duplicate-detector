package com.smartdup.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FieldSimilarityServiceTest {

    private final FieldSimilarityService service = new FieldSimilarityService();

    // ---------------------------------------------------------------- names

    @Test
    void identicalNamesScoreOne() {
        assertThat(service.nameSimilarity("Ahmed Benali", "Ahmed Benali")).isEqualTo(1.0);
    }

    @Test
    void nameCaseIsIgnored() {
        assertThat(service.nameSimilarity("Ahmed Benali", "AHMED BENALI")).isEqualTo(1.0);
    }

    @Test
    void nameWhitespaceIsCollapsed() {
        assertThat(service.nameSimilarity("  Ahmed   Benali ", "Ahmed Benali")).isEqualTo(1.0);
    }

    @Test
    void nameUnicodeFormsAreNormalized() {
        assertThat(service.nameSimilarity("Jose\u0301", "José")).isEqualTo(1.0);
    }

    @Test
    void namePunctuationNoiseIsIgnored() {
        assertThat(service.nameSimilarity("O'Brien", "O Brien")).isEqualTo(1.0);
    }

    @Test
    void nameWithSmallTypoStillScoresHigh() {
        assertThat(service.nameSimilarity("Ahmed Benali", "Ahmed Ben Ali"))
                .isGreaterThanOrEqualTo(0.90);
        assertThat(service.nameSimilarity("Ahmed Benali", "Ahmed Benaly"))
                .isGreaterThanOrEqualTo(0.90);
    }

    @Test
    void clearlyDifferentNamesScoreLow() {
        assertThat(service.nameSimilarity("Ahmed Benali", "Zineb Ouazzani"))
                .isLessThan(0.50);
    }

    @Test
    void nullNamesScoreZero() {
        assertThat(service.nameSimilarity(null, null)).isZero();
        assertThat(service.nameSimilarity(null, "Ahmed Benali")).isZero();
        assertThat(service.nameSimilarity("Ahmed Benali", null)).isZero();
    }

    @Test
    void blankNamesScoreZero() {
        assertThat(service.nameSimilarity("", "")).isZero();
        assertThat(service.nameSimilarity("   ", "Ahmed Benali")).isZero();
    }

    // --------------------------------------------------------------- emails

    @Test
    void identicalNormalizedEmailsScoreOne() {
        assertThat(service.emailSimilarity(" User@Example.COM ", "user@example.com"))
                .isEqualTo(1.0);
    }

    @Test
    void differentEmailsScoreZero() {
        assertThat(service.emailSimilarity("ahmed@example.ma", "ahmed@example.fr")).isZero();
        assertThat(service.emailSimilarity("ahmed@example.ma", "ahmed.benali@example.ma")).isZero();
    }

    @Test
    void nullOrBlankEmailsScoreZero() {
        assertThat(service.emailSimilarity(null, null)).isZero();
        assertThat(service.emailSimilarity(null, "user@example.com")).isZero();
        assertThat(service.emailSimilarity("user@example.com", null)).isZero();
        assertThat(service.emailSimilarity("", "user@example.com")).isZero();
        assertThat(service.emailSimilarity("   ", "   ")).isZero();
    }

    // --------------------------------------------------------------- phones

    @Test
    void moroccanCountryPrefixAndNationalFormMatch() {
        assertThat(service.phoneSimilarity("+212612345678", "0612345678")).isEqualTo(1.0);
    }

    @Test
    void phoneSpacesAndHyphensAreIgnored() {
        assertThat(service.phoneSimilarity("06 12 34 56 78", "0612345678")).isEqualTo(1.0);
        assertThat(service.phoneSimilarity("06-12-34-56-78", "0612345678")).isEqualTo(1.0);
    }

    @Test
    void phoneParenthesesAndDoubleZeroPrefixAreNormalized() {
        assertThat(service.phoneSimilarity("(212) 612-345-678", "+212612345678")).isEqualTo(1.0);
        assertThat(service.phoneSimilarity("00212612345678", "+212612345678")).isEqualTo(1.0);
    }

    @Test
    void differentPhonesScoreZero() {
        assertThat(service.phoneSimilarity("+212612345678", "+212698765432")).isZero();
        assertThat(service.phoneSimilarity("0612345678", "0698765432")).isZero();
    }

    @Test
    void nullOrBlankPhonesScoreZero() {
        assertThat(service.phoneSimilarity(null, null)).isZero();
        assertThat(service.phoneSimilarity(null, "+212612345678")).isZero();
        assertThat(service.phoneSimilarity("+212612345678", null)).isZero();
        assertThat(service.phoneSimilarity("", "+212612345678")).isZero();
        assertThat(service.phoneSimilarity("---", "---")).isZero();
    }

    // ------------------------------------------------------------- addresses

    @Test
    void identicalNormalizedAddressesScoreOne() {
        assertThat(service.addressSimilarity(
                "12 Rue Atlas, Casablanca", "12 rue atlas casablanca")).isEqualTo(1.0);
    }

    @Test
    void addressFormattingNoiseIsIgnored() {
        assertThat(service.addressSimilarity(
                "12, Rue Atlas; Casablanca.", "12 Rue Atlas Casablanca")).isEqualTo(1.0);
    }

    @Test
    void addressWithSmallVariationScoresHigh() {
        assertThat(service.addressSimilarity(
                "12 Rue Atlas Casablanca", "12 Rue Atlas Casablanka"))
                .isGreaterThanOrEqualTo(0.90);
    }

    @Test
    void clearlyDifferentAddressesScoreLow() {
        assertThat(service.addressSimilarity(
                "12 Rue Atlas Casablanca", "45 Avenue Hassan II Rabat"))
                .isLessThan(0.50);
    }

    @Test
    void nullOrBlankAddressesScoreZero() {
        assertThat(service.addressSimilarity(null, null)).isZero();
        assertThat(service.addressSimilarity(null, "12 Rue Atlas Casablanca")).isZero();
        assertThat(service.addressSimilarity("12 Rue Atlas Casablanca", null)).isZero();
        assertThat(service.addressSimilarity("   ", "12 Rue Atlas Casablanca")).isZero();
    }
}
