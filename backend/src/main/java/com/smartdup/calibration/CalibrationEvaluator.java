package com.smartdup.calibration;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

/**
 * Pure calibration evaluator. It consumes pre-computed pair signals and does
 * not read the database, generate embeddings or mutate any configuration.
 *
 * <p>The first weight configuration is treated as the current production
 * configuration for the threshold and distribution tables.</p>
 */
@Component
public class CalibrationEvaluator {

    public static final List<Double> THRESHOLDS = List.of(
            0.50, 0.55, 0.60, 0.65, 0.70, 0.75, 0.80, 0.85, 0.90, 0.95);

    public CalibrationReport evaluate(List<PairSignals> signals,
                                      List<WeightConfiguration> configurations,
                                      int totalCustomers,
                                      int labelledDuplicates,
                                      long seed,
                                      String embeddingMode,
                                      double reviewThreshold) {
        if (signals == null || signals.isEmpty()) {
            throw new IllegalArgumentException("signals must not be empty");
        }
        if (configurations == null || configurations.isEmpty()) {
            throw new IllegalArgumentException("configurations must not be empty");
        }
        boolean hasPositive = signals.stream().anyMatch(PairSignals::positive);
        boolean hasNegative = signals.stream().anyMatch(signal -> !signal.positive());
        if (!hasPositive || !hasNegative) {
            throw new IllegalArgumentException(
                    "calibration requires at least one positive and one negative pair");
        }

        List<WeightEvaluation> evaluations = new ArrayList<>();
        for (WeightConfiguration configuration : configurations) {
            evaluations.add(evaluateConfiguration(signals, configuration, reviewThreshold));
        }

        WeightEvaluation current = evaluations.get(0);
        ThresholdEvaluation bestF1 = bestBy(current.thresholds(),
                Comparator.comparingDouble((ThresholdEvaluation evaluation) -> evaluation.metrics().f1())
                        .thenComparingDouble(evaluation -> evaluation.metrics().precision())
                        .thenComparingDouble(ThresholdEvaluation::threshold));
        ThresholdEvaluation bestPrecision = bestBy(current.thresholds(),
                Comparator.comparingDouble((ThresholdEvaluation evaluation) -> evaluation.metrics().precision())
                        .thenComparingDouble(evaluation -> evaluation.metrics().recall())
                        .thenComparingDouble(ThresholdEvaluation::threshold));
        ThresholdEvaluation bestRecall = bestBy(current.thresholds(),
                Comparator.comparingDouble((ThresholdEvaluation evaluation) -> evaluation.metrics().recall())
                        .thenComparingDouble(evaluation -> evaluation.metrics().precision())
                        .thenComparingDouble(ThresholdEvaluation::threshold));

        List<ScoredPair> scoredCurrent = score(signals, current.configuration().weights());
        ScoreDistribution positiveDistribution = ScoreDistribution.of(
                scoredCurrent.stream().filter(ScoredPair::positive).map(ScoredPair::score).toList());
        ScoreDistribution negativeDistribution = ScoreDistribution.of(
                scoredCurrent.stream().filter(pair -> !pair.positive()).map(ScoredPair::score).toList());

        List<FieldDistributions> fields = List.of(
                field("embeddingSimilarity", signals, PairSignals::embeddingSimilarity),
                field("nameSimilarity", signals, PairSignals::nameSimilarity),
                field("emailSimilarity", signals, PairSignals::emailSimilarity),
                field("phoneSimilarity", signals, PairSignals::phoneSimilarity),
                field("addressSimilarity", signals, PairSignals::addressSimilarity),
                new FieldDistributions("hybridScore", positiveDistribution, negativeDistribution));

        WeightEvaluation bestWeight = evaluations.get(0);
        for (WeightEvaluation candidate : evaluations) {
            if (compareBestWeight(candidate, bestWeight) > 0) {
                bestWeight = candidate;
            }
        }

        return new CalibrationReport(
                totalCustomers,
                labelledDuplicates,
                (int) signals.stream().filter(PairSignals::positive).count(),
                (int) signals.stream().filter(signal -> !signal.positive()).count(),
                seed,
                embeddingMode,
                reviewThreshold,
                evaluations,
                current,
                bestF1,
                bestPrecision,
                bestRecall,
                positiveDistribution,
                negativeDistribution,
                overlapRegion(positiveDistribution, negativeDistribution),
                fields,
                bestWeight);
    }

    private WeightEvaluation evaluateConfiguration(List<PairSignals> signals,
                                                   WeightConfiguration configuration,
                                                   double reviewThreshold) {
        List<ScoredPair> scored = score(signals, configuration.weights());
        List<ThresholdEvaluation> thresholds = THRESHOLDS.stream()
                .map(threshold -> new ThresholdEvaluation(
                        threshold, ClassificationMetrics.from(scored, threshold)))
                .toList();
        ThresholdEvaluation bestF1 = bestBy(thresholds,
                Comparator.comparingDouble((ThresholdEvaluation evaluation) -> evaluation.metrics().f1())
                        .thenComparingDouble(evaluation -> evaluation.metrics().precision())
                        .thenComparingDouble(ThresholdEvaluation::threshold));
        ThresholdEvaluation atReview = new ThresholdEvaluation(
                reviewThreshold, ClassificationMetrics.from(scored, reviewThreshold));
        return new WeightEvaluation(configuration, thresholds, bestF1, atReview);
    }

    private static List<ScoredPair> score(List<PairSignals> signals, CalibrationWeights weights) {
        return signals.stream()
                .map(signal -> new ScoredPair(signal.positive(), weights.hybrid(signal)))
                .toList();
    }

    private static FieldDistributions field(String name,
                                            List<PairSignals> signals,
                                            ToDoubleFunction<PairSignals> extractor) {
        List<Double> positive = signals.stream()
                .filter(PairSignals::positive)
                .map(signal -> extractor.applyAsDouble(signal))
                .toList();
        List<Double> negative = signals.stream()
                .filter(signal -> !signal.positive())
                .map(signal -> extractor.applyAsDouble(signal))
                .toList();
        return new FieldDistributions(name,
                ScoreDistribution.of(positive), ScoreDistribution.of(negative));
    }

    private static ThresholdEvaluation bestBy(List<ThresholdEvaluation> thresholds,
                                              Comparator<ThresholdEvaluation> comparator) {
        return thresholds.stream().max(comparator)
                .orElseThrow(() -> new IllegalArgumentException("thresholds must not be empty"));
    }

    private static int compareBestWeight(WeightEvaluation left, WeightEvaluation right) {
        int comparison = Double.compare(
                left.bestF1().metrics().f1(), right.bestF1().metrics().f1());
        if (comparison != 0) {
            return comparison;
        }
        comparison = Double.compare(
                left.bestF1().metrics().precision(), right.bestF1().metrics().precision());
        if (comparison != 0) {
            return comparison;
        }
        return Double.compare(
                left.bestF1().metrics().recall(), right.bestF1().metrics().recall());
    }

    private static String overlapRegion(ScoreDistribution positive,
                                        ScoreDistribution negative) {
        if (positive.count() == 0 || negative.count() == 0) {
            return "not available";
        }
        double lower = Math.max(positive.min(), negative.min());
        double upper = Math.min(positive.max(), negative.max());
        if (lower > upper) {
            return "none";
        }
        return String.format(Locale.ROOT, "[%.4f, %.4f]", lower, upper);
    }
}
