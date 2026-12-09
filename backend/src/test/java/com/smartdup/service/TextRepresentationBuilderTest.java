package com.smartdup.service;

import com.smartdup.entity.Customer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextRepresentationBuilderTest {

    private final TextRepresentationBuilder builder = new TextRepresentationBuilder();

    @Test
    void buildsCanonicalTextInStableFieldOrder() {
        Customer customer = new Customer(
                "  Lucie   Marie ",
                " Lucie.Marie@Laposte.NET ",
                "02 28 17 94 13",
                "chemin de Moulin",
                "Paris",
                false,
                null);

        assertThat(builder.build(customer)).isEqualTo(String.join("\n",
                "name: lucie marie",
                "email: lucie.marie@laposte.net",
                "phone: 0228179413",
                "address: chemin de moulin",
                "city: paris"));
    }

    @Test
    void omitsNullFieldsSafely() {
        Customer customer = new Customer("Lina Benali", null, null, null, null, false, null);

        assertThat(builder.build(customer)).isEqualTo("name: lina benali");
    }

    @Test
    void omitsBlankFields() {
        Customer customer = new Customer("  Arthur   Martinez ", "   ", "", "  ", null, false, null);

        assertThat(builder.build(customer)).isEqualTo("name: arthur martinez");
    }

    @Test
    void normalizesInternationalPhoneAndAddressPunctuation() {
        Customer customer = new Customer(
                "Hind Alaoui",
                "hind@example.ma",
                "+212 7 73 24 90 08",
                "59, rue Rocher.",
                "Kénitra",
                false,
                null);

        assertThat(builder.build(customer))
                .contains("phone: +212773249008")
                .contains("address: 59 rue rocher")
                .contains("city: kénitra");
    }

    @Test
    void normalizesAccentsWithoutDroppingThem() {
        Customer customer = new Customer("Élodie Noël", null, null, null, "Saint-Étienne", false, null);

        assertThat(builder.build(customer))
                .contains("name: élodie noël")
                .contains("city: saint-étienne");
    }
}
