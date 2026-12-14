package com.plagiarism.persistence.IntegrationTest;

import com.plagiarism.persistence.MySqlIntegrationSupport;
import com.plagiarism.persistence.DatabaseConnection;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseConnectionTest extends MySqlIntegrationSupport {

    @Test
    void connectsToProjectDatabase() throws SQLException {
        try (Connection connection = DatabaseConnection.open();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT DATABASE()")) {
            assertTrue(result.next());
            assertEquals("plagiarism_detector", result.getString(1));
        }
    }
}