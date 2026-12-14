package com.smartdup;

import com.smartdup.config.ApiSecurityProperties;
import com.smartdup.config.DuplicateDetectProperties;
import com.smartdup.config.DuplicatePersistenceProperties;
import com.smartdup.config.DuplicateScoringProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({
        DuplicateScoringProperties.class,
        DuplicatePersistenceProperties.class,
        DuplicateDetectProperties.class,
        ApiSecurityProperties.class
})
public class SmartDupApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartDupApplication.class, args);
    }
}
