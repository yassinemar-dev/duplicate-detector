package com.smartdup.calibration;

import com.smartdup.entity.Customer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CalibrationDatasetBuilderTest {

    private final CalibrationDatasetBuilder builder = new CalibrationDatasetBuilder();

    @Test
    void usesOriginalIdForPositivePairs() {
        CalibrationDataset dataset = builder.build(customers(), 10, 42L);

        assertThat(dataset.positiveCount()).isEqualTo(3);
        assertThat(dataset.positives()).allSatisfy(pair -> {
            assertThat(pair.positive()).isTrue();
            assertThat(pair.left().isSeedDuplicate()).isTrue();
            assertThat(pair.right().getId()).isEqualTo(pair.left().getOriginalId());
        });
        assertThat(dataset.positives()).extracting(CalibrationPair::leftId)
                .containsExactly(101L, 102L, 103L);
    }

    @Test
    void negativesExcludeSelfSameIdentityAndKnownPositives() {
        CalibrationDataset dataset = builder.build(customers(), 20, 42L);
        Set<String> positiveKeys = new HashSet<>();
        for (CalibrationPair positive : dataset.positives()) {
            positiveKeys.add(positive.pairKey());
        }

        Set<String> negativeKeys = new HashSet<>();
        for (CalibrationPair negative : dataset.negatives()) {
            assertThat(negative.positive()).isFalse();
            assertThat(negative.leftId()).isNotEqualTo(negative.rightId());
            assertThat(builder.identityKey(negative.left()))
                    .isNotEqualTo(builder.identityKey(negative.right()));
            assertThat(positiveKeys).doesNotContain(negative.pairKey());
            assertThat(negativeKeys.add(negative.pairKey())).isTrue();
        }
        assertThat(dataset.negatives()).hasSize(20);
    }

    @Test
    void negativeSamplingIsReproducibleWithFixedSeed() {
        CalibrationDataset first = builder.build(customers(), 20, 42L);
        CalibrationDataset second = builder.build(customers(), 20, 42L);

        assertThat(first.negatives()).extracting(CalibrationPair::pairKey)
                .containsExactlyElementsOf(second.negatives().stream()
                        .map(CalibrationPair::pairKey).toList());
        assertThat(first.seed()).isEqualTo(42L);
    }

    @Test
    void rejectsMissingOrSelfReferencingOriginal() {
        List<Customer> customers = new ArrayList<>(customers());
        customers.add(customer(104, true, 999L));
        assertThatThrownBy(() -> builder.build(customers, 5, 42L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("missing original_id");

        List<Customer> self = new ArrayList<>(customers());
        self.add(customer(105, true, 105L));
        assertThatThrownBy(() -> builder.build(self, 5, 42L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("references itself");
    }

    @Test
    void handlesZeroNegativeCount() {
        CalibrationDataset dataset = builder.build(customers(), 0, 42L);

        assertThat(dataset.negativeCount()).isZero();
        assertThat(dataset.positiveCount()).isEqualTo(3);
    }

    @Test
    void rejectsImpossibleNegativeSample() {
        List<Customer> tiny = List.of(customer(1, false, null), customer(2, false, null));

        assertThatThrownBy(() -> builder.build(tiny, 5, 42L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("could not sample");
    }

    private static List<Customer> customers() {
        return List.of(
                customer(1, false, null),
                customer(2, false, null),
                customer(3, false, null),
                customer(4, false, null),
                customer(5, false, null),
                customer(6, false, null),
                customer(101, true, 1L),
                customer(102, true, 2L),
                customer(103, true, 3L));
    }

    private static Customer customer(long id, boolean seedDuplicate, Long originalId) {
        Customer customer = mock(Customer.class);
        when(customer.getId()).thenReturn(id);
        when(customer.isSeedDuplicate()).thenReturn(seedDuplicate);
        when(customer.getOriginalId()).thenReturn(originalId);
        return customer;
    }
}
