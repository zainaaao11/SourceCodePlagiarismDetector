package com.plagiarism.persistence;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DatabaseConnection {
    private DatabaseConnection() {}

    public static Connection open() throws SQLException {
        String url = configuration("plagiarism.db.url", "PLAGIARISM_DB_URL",
                "jdbc:mysql://127.0.0.1:3307/plagiarism_detector");
        String user = configuration("plagiarism.db.user", "PLAGIARISM_DB_USER", "plagiarism_app");
        String password = configuration("plagiarism.db.password", "PLAGIARISM_DB_PASSWORD", "");

        if (password == null || password.isBlank()) {
            throw new IllegalStateException("Set the PLAGIARISM_DB_PASSWORD environment variable");
        }

        return DriverManager.getConnection(url, user, password);
    }

    private static String configuration(String property, String environment, String defaultValue) {
        return System.getProperty(property, System.getenv().getOrDefault(environment, defaultValue));
    }
}