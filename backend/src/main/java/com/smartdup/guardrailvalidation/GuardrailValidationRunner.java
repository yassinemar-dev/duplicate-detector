package com.smartdup.guardrailvalidation;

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
 * Opt-in CLI runner for read-only Phase 6.4.1 validation.
 *
 * <p>Disabled in normal application runs. It never calls the persistence
 * workflow and writes only the requested report file.</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.guardrail-validation", name = "enabled", havingValue = "true")
public class GuardrailValidationRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(GuardrailValidationRunner.class);

    private final GuardrailValidationService validationService;
    private final GuardrailValidationReportWriter reportWriter;
    private final String outputPath;

    public GuardrailValidationRunner(GuardrailValidationService validationService,
                                     GuardrailValidationReportWriter reportWriter,
                                     @Value("${app.guardrail-validation.output:target/duplicate-guardrail-validation.md}")
                                     String outputPath) {
        this.validationService = validationService;
        this.reportWriter = reportWriter;
        this.outputPath = outputPath;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        GuardrailValidationResult result = validationService.validate();
        String markdown = reportWriter.toMarkdown(result);
        System.out.println(markdown);

        if (outputPath != null && !outputPath.isBlank()) {
            Path output = Path.of(outputPath);
            Path parent = output.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(output, markdown, StandardCharsets.UTF_8);
            log.info("Guardrail validation report written to {}", output.toAbsolutePath());
        }
    }
}
