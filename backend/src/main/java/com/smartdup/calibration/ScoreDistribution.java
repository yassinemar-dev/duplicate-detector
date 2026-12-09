package com.smartdup.calibration;

import java.util.List;

/**
 * Summary statistics for one group of scores. Percentiles use linear
 * interpolation between adjacent sorted values.
 */
public record ScoreDistribution(int count,
                                double min,
                                double max,
                                double mean,
                                double median,
                                double p25,
                                double p75) {

    public static ScoreDistribution of(List<Double> values) {
        if (values == null || values.isEmpty()) {
            return new ScoreDistribution(0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
        }
        List<Double> sorted = values.stream().sorted().toList();
        double sum = 0.0;
        for (double value : sorted) {
            sum += value;
        }
        return new ScoreDistribution(
                sorted.size(),
                sorted.get(0),
                sorted.get(sorted.size() - 1),
                sum / sorted.size(),
                percentile(sorted, 0.50),
                percentile(sorted, 0.25),
                percentile(sorted, 0.75));
    }

    static double percentile(List<Double> sorted, double percentile) {
        if (sorted.isEmpty()) {
            return 0.0;
        }
        double rank = percentile * (sorted.size() - 1);
        int lower = (int) Math.floor(rank);
        int upper = (int) Math.ceil(rank);
        if (lower == upper) {
            return sorted.get(lower);
        }
        double weight = rank - lower;
        return sorted.get(lower) * (1.0 - weight) + sorted.get(upper) * weight;
    }
}
