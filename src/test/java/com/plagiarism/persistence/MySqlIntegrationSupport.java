package com.plagiarism.persistence;

import org.junit.jupiter.api.BeforeAll;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

public abstract class MySqlIntegrationSupport {
    private static MySQLContainer<?> container;

    @BeforeAll
    protected static synchronized void configureMySql() {
        String password = System.getenv("PLAGIARISM_DB_PASSWORD");
        if (password != null && !password.isBlank()) {
            return;
        }
        if (container == null) {
            boolean dockerAvailable = DockerClientFactory.instance().isDockerAvailable();
            if (Boolean.getBoolean("plagiarism.requireDocker") && !dockerAvailable) {
                throw new IllegalStateException("CI requires Docker for the MySQL integration tests");
            }
            assumeTrue(dockerAvailable, "Start Docker or configure an isolated MySQL database");
            MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4");
            mysql.withDatabaseName("plagiarism_detector");
            mysql.withUsername("plagiarism_app");
            mysql.withPassword("integration-only");
            mysql.withInitScript("database/schema.sql");
            try {
                mysql.start();
            } catch (RuntimeException failure) {
                mysql.close();
                throw failure;
            }
            container = mysql;
            Runtime.getRuntime().addShutdownHook(new Thread(mysql::close, "mysql-test-shutdown"));
        }
        System.setProperty("plagiarism.db.url", container.getJdbcUrl());
        System.setProperty("plagiarism.db.user", container.getUsername());
        System.setProperty("plagiarism.db.password", container.getPassword());
    }
}
