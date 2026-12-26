package com.arengineering.migrationcompanion;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MigrationCompanionApplication {
    public static void main(String[] args) {
        SpringApplication.run(MigrationCompanionApplication.class, args);
    }
}
