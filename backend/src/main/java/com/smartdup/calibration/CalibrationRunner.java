package com.smartdup.calibration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Opt-in CLI runner for read-only calibration. It is disabled by default and
 * never writes to the database.
 *
 * <p>Run without the web server:</p>
 *
 * <pre>
 * java -jar backend/target/smartdup-backend-0.1.0-SNAPSHOT.jar \
 *   --spring.main.web-application-type=none \
 *   --app.calibration.enabled=true \
 *   --app.calibration.embedding-source=real \
 *   --app.calibration.output=docs/calibration-report.md
 * </pre>
 *
 * <p>The default source remains {@code proxy}, preserving the Phase 5.3
 * report. Setting {@code real} adds the Phase 6.2 evaluation and a direct
 * proxy-vs-real comparison; it does not change production scoring config.</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.calibration", name = "enabled", havingValue = "true")
public class CalibrationRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CalibrationRunner.class);

    private final CalibrationService proxyCalibrationService;
    private final RealEmbeddingCalibrationService realCalibrationService;
    private final CalibrationReportWriter reportWriter;
    private final RealCalibrationReportWriter realReportWriter;
    private final CalibrationComparisonWriter comparisonWriter;
    private final int negativeCount;
    private final long seed;
    private final String outputPath;
    private final String embeddingSource;

    public CalibrationRunner(CalibrationService proxyCalibrationService,
                             RealEmbeddingCalibrationService realCalibrationService,
                             CalibrationReportWriter reportWriter,
                             RealCalibrationReportWriter realReportWriter,
                             CalibrationComparisonWriter comparisonWriter,
                             @Value("${app.calibration.negative-count:300}") int negativeCount,
                             @Value("${app.calibration.seed:42}") long seed,
                             @Value("${app.calibration.output:target/calibration-report.md}")
                             String outputPath,
                             @Value("${app.calibration.embedding-source:proxy}") String embeddingSource) {
        this.proxyCalibrationService = proxyCalibrationService;
        this.realCalibrationService = realCalibrationService;
        this.reportWriter = reportWriter;
        this.realReportWriter = realReportWriter;
        this.comparisonWriter = comparisonWriter;
        this.negativeCount = negativeCount;
        this.seed = seed;
        this.outputPath = outputPath;
        this.embeddingSource = embeddingSource;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        String markdown;
        if ("real".equalsIgnoreCase(embeddingSource)) {
            RealCalibrationResult real = realCalibrationService.evaluate(negativeCount, seed);
            CalibrationReport proxy = proxyCalibrationService.evaluate(negativeCount, seed);
            markdown = realReportWriter.toMarkdown(real)
                    + "\n" + comparisonWriter.toMarkdown(proxy, real.report());
        } else if ("proxy".equalsIgnoreCase(embeddingSource)) {
            markdown = reportWriter.toMarkdown(
                    proxyCalibrationService.evaluate(negativeCount, seed));
        } else {
            throw new IllegalArgumentException(
                    "app.calibration.embedding-source must be proxy or real, got " + embeddingSource);
        }

        System.out.println(markdown);

        if (outputPath != null && !outputPath.isBlank()) {
            Path output = Path.of(outputPath);
            Path parent = output.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(output, markdown, StandardCharsets.UTF_8);
            log.info("Calibration report written to {}", output.toAbsolutePath());
        }
    }
}
