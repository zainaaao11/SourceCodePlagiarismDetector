package com.plagiarism.ui;

import com.plagiarism.application.AnalysisService;
import com.plagiarism.application.ImportService;
import com.plagiarism.persistence.dao.JdbcAnalysisRunDAO;
import com.plagiarism.persistence.dao.JdbcComparisonResultDAO;
import com.plagiarism.persistence.dao.JdbcFingerprintDAO;
import com.plagiarism.persistence.dao.JdbcImportTransaction;
import com.plagiarism.persistence.dao.JdbcSubmissionDAO;
import com.plagiarism.persistence.dao.JdbcWorkspaceDAO;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.util.Objects;

public final class PlagiarismApp {
    public static void main(String[] args) {
        Application.launch(FxApplication.class, args);
    }
    public static final class FxApplication extends Application {
        @Override
        public void start(Stage stage) {
            FxWorkspace workspace = new FxWorkspace(
                    stage,
                    new JdbcWorkspaceDAO(),
                    new ImportService(new JdbcImportTransaction()),
                    new AnalysisService(
                            new JdbcSubmissionDAO(),
                            new JdbcAnalysisRunDAO(),
                            new JdbcFingerprintDAO(),
                            new JdbcComparisonResultDAO()));

            Scene scene = new Scene(workspace, 1180, 810);
            scene.getStylesheets().add(Objects.requireNonNull(
                    PlagiarismApp.class.getResource("workspace.css"),
                    "Missing stylesheet at src/main/resources/com/plagiarism/ui/workspace.css"
            ).toExternalForm());

            stage.setTitle("Source Code Plagiarism Detector");
            stage.setMinWidth(980);
            stage.setMinHeight(730);
            stage.setScene(scene);
            stage.show();
            workspace.loadAssignments();
        }
    }
}