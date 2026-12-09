package com.smartdup.duplicatepersistence;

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
 * Opt-in CLI runner for Phase 6.4. Disabled in normal application runs.
 *
 * <pre>
 * java -jar backend/target/smartdup-backend-0.1.0-SNAPSHOT.jar \
 *   --spring.main.web-application-type=none \
 *   --app.duplicate.persistence.enabled=true \
 *   --app.duplicate.persistence.mode=dry-run \
 *   --app.duplicate.persistence.output=docs/duplicate-persistence-report.md
 *
 * java -jar backend/target/smartdup-backend-0.1.0-SNAPSHOT.jar \
 *   --spring.main.web-application-type=none \
 *   --app.duplicate.persistence.enabled=true \
 *   --app.duplicate.persistence.mode=persist \
 *   --app.duplicate.persistence.output=docs/duplicate-persistence-report.md
 * </pre>
 *
 * <p>The runner always evaluates and reports a dry-run first. The database is
 * written only in {@code persist} mode, and only after validation succeeds.</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.duplicate.persistence", name = "enabled", havingValue = "true")
public class DuplicatePersistenceRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DuplicatePersistenceRunner.class);

    private final DuplicatePersistenceService persistenceService;
    private final DuplicatePersistenceReportWriter reportWriter;
    private final DuplicatePersistenceMode mode;
    private final String outputPath;

    public DuplicatePersistenceRunner(DuplicatePersistenceService persistenceService,
                                      DuplicatePersistenceReportWriter reportWriter,
                                      @Value("${app.duplicate.persistence.mode:dry-run}") String mode,
                                      @Value("${app.duplicate.persistence.output:target/duplicate-persistence-report.md}")
                                      String outputPath) {
        this.persistenceService = persistenceService;
        this.reportWriter = reportWriter;
        this.mode = DuplicatePersistenceMode.parse(mode);
        this.outputPath = outputPath;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        DuplicatePersistenceResult dryRun = persistenceService.dryRun();
        DuplicatePersistenceResult persistence = null;
        if (mode == DuplicatePersistenceMode.PERSIST) {
            persistence = persistenceService.persist();
        }

        String markdown = reportWriter.toMarkdown(dryRun, persistence);
        System.out.println(markdown);

        if (outputPath != null && !outputPath.isBlank()) {
            Path output = Path.of(outputPath);
            Path parent = output.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(output, markdown, StandardCharsets.UTF_8);
            log.info("Duplicate persistence report written to {}", output.toAbsolutePath());
        }
    }
}
