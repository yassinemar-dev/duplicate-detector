package com.smartdup.candidaterecall;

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
 * Opt-in CLI runner for Phase 6.3. Disabled in normal application runs.
 *
 * <pre>
 * java -jar backend/target/smartdup-backend-0.1.0-SNAPSHOT.jar \
 *   --spring.main.web-application-type=none \
 *   --app.candidate-recall.enabled=true \
 *   --app.candidate-recall.output=docs/candidate-recall-report.md
 * </pre>
 *
 * <p>The runner is read-only except for writing the requested Markdown report
 * file. It never calls Ollama and never writes to the database.</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.candidate-recall", name = "enabled", havingValue = "true")
public class CandidateRecallRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CandidateRecallRunner.class);

    private final CandidateRecallService evaluationService;
    private final CandidateRecallReportWriter reportWriter;
    private final String outputPath;

    public CandidateRecallRunner(CandidateRecallService evaluationService,
                                 CandidateRecallReportWriter reportWriter,
                                 @Value("${app.candidate-recall.output:target/candidate-recall-report.md}")
                                 String outputPath) {
        this.evaluationService = evaluationService;
        this.reportWriter = reportWriter;
        this.outputPath = outputPath;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        CandidateRecallResult result = evaluationService.evaluate();
        String markdown = reportWriter.toMarkdown(result);

        System.out.println(markdown);

        if (outputPath != null && !outputPath.isBlank()) {
            Path output = Path.of(outputPath);
            Path parent = output.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(output, markdown, StandardCharsets.UTF_8);
            log.info("Candidate recall report written to {}", output.toAbsolutePath());
        }
    }
}
