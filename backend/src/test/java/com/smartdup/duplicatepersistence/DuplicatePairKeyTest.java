package com.smartdup.duplicatepersistence;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DuplicatePairKeyTest {

    @Test
    void normalizesPairOrdering() {
        DuplicatePairKey ascending = DuplicatePairKey.of(101L, 902L);
        DuplicatePairKey descending = DuplicatePairKey.of(902L, 101L);

        assertThat(ascending).isEqualTo(descending);
        assertThat(ascending.firstCustomerId()).isEqualTo(101L);
        assertThat(ascending.secondCustomerId()).isEqualTo(902L);
    }

    @Test
    void rejectsSelfPairs() {
        assertThatThrownBy(() -> DuplicatePairKey.of(42L, 42L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Self-pairs");
    }

    @Test
    void rejectsNonPositiveIds() {
        assertThatThrownBy(() -> DuplicatePairKey.of(0L, 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");
    }

    @Test
    void exposesPairMembershipAndOpposite() {
        DuplicatePairKey key = DuplicatePairKey.of(7L, 9L);

        assertThat(key.contains(7L)).isTrue();
        assertThat(key.contains(9L)).isTrue();
        assertThat(key.contains(8L)).isFalse();
        assertThat(key.other(7L)).isEqualTo(9L);
        assertThat(key.other(9L)).isEqualTo(7L);
    }
}
