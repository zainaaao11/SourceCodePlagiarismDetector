package com.plagiarism.ui;

import com.plagiarism.application.AnalysisService;
import com.plagiarism.application.ImportService;
import com.plagiarism.application.ImportService.ImportEntry;
import com.plagiarism.application.ReportService;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.Submission;
import com.plagiarism.domain.Student;
import com.plagiarism.persistence.dao.JdbcWorkspaceDAO;
import com.plagiarism.persistence.dao.JdbcWorkspaceDAO.AssignmentChoice;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.Slider;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

final class FxWorkspace extends BorderPane {
    private final Stage stage;
    private final JdbcWorkspaceDAO data;
    private final ImportService importer;
    private final AnalysisService analysis;
    private final ReportService reports = new ReportService();

    private final ComboBox<AssignmentChoice> assignments = new ComboBox<>();
    private final Spinner<Integer> k = new Spinner<>(1, Integer.MAX_VALUE, 5);
    private final Spinner<Integer> w = new Spinner<>(1, Integer.MAX_VALUE, 4);
    private final Slider threshold = new Slider(0, 100, 0);
    private final Button newAssignment = button("New assignment…", "secondary");
    private final Button refresh = button("Refresh", "secondary");
    private final Button folder = button("Choose folder…", "secondary");
    private final Button zip = button("Choose ZIP…", "secondary");
    private final Button importButton = button("Import submissions", "secondary");
    private final Button analyzeButton = button("Run analysis", "primary");
    private final Button export = button("Export PDF…", "secondary");
    private final Button review = button("Open matching code", "secondary");
    private final Label assignmentDetails = label("", "sidebar-muted");
    private final Label inputLabel = label("No input selected", "sidebar-muted");
    private final Label submissionCount = label("—", "metric-value");
    private final Label fileCount = label("—", "metric-value");
    private final Label pairCount = label("—", "metric-value");
    private final Label connection = label("Checking MySQL…", "connection");
    private final Label runInfo = label("No analysis run", "muted");
    private final Label status = label("Loading assignments…", "muted");
    private final ProgressIndicator progress = new ProgressIndicator();
    private final TableView<ComparisonResult> table = new TableView<>();
    private final TabPane tabs = new TabPane();
    private final FxSimilarityGraph graph = new FxSimilarityGraph(this::openEdge);
    private final FxMatchView code;
    private final Tab codeTab;

    private Path input;
    private AnalysisRun run;
    private List<ComparisonResult> results = List.of();
    private Map<Long, String> names = Map.of();
    private boolean busy;
    private boolean loadingChoices;
    private boolean updatingResults;
    FxWorkspace(Stage stage, JdbcWorkspaceDAO data, ImportService importer, AnalysisService analysis) {
        this.stage = stage;
        this.data = data;
        this.importer = importer;
        this.analysis = analysis;
        code = new FxMatchView(data);
        codeTab = new Tab("Matching code", code);
        getStyleClass().add("workspace");
        setLeft(sidebar());
        setCenter(analysisArea());
        wireActions();
        updateActions();
    }
    private Node sidebar() {
        assignments.setMaxWidth(Double.MAX_VALUE);
        assignments.setPromptText("Select an assignment");
        assignments.setAccessibleText("Assignment");
        assignments.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(AssignmentChoice choice, boolean empty) {
                super.updateItem(choice, empty);
                setText(empty || choice == null ? assignments.getPromptText() : choice.assignment().title());
            }
        });
        assignmentDetails.setWrapText(true);
        assignmentDetails.managedProperty().bind(assignmentDetails.textProperty().isNotEmpty());
        inputLabel.setMaxWidth(245);
        newAssignment.setMaxWidth(Double.MAX_VALUE);
        importButton.setMaxWidth(Double.MAX_VALUE);
        analyzeButton.setMaxWidth(Double.MAX_VALUE);
        k.setTooltip(new Tooltip("Tokens in each k-gram"));
        w.setTooltip(new Tooltip("Hashes in each winnowing window"));
        HBox parameters = new HBox(10, sidebarField("k-gram size", k), sidebarField("Window size", w));
        Region space = new Region();
        VBox.setVgrow(space, Priority.ALWAYS);
        VBox sidebar = new VBox(17, label("Analysis setup", "sidebar-title"),
                new VBox(8, new HBox(8, label("Assignment", "sidebar-label"), spacer(), refresh),
                        assignments, assignmentDetails, newAssignment),
                new VBox(9, label("Submissions input", "sidebar-label"), new HBox(8, folder, zip), inputLabel, importButton),
                new VBox(10, label("Fingerprint settings", "sidebar-label"), parameters, analyzeButton),
                space, connection);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(292);
        return sidebar;
    }
    private static VBox sidebarField(String caption, Spinner<?> control) {
        control.setMaxWidth(Double.MAX_VALUE);
        Label label = label(caption, "sidebar-muted");
        label.setLabelFor(control);
        VBox field = new VBox(5, label, control);
        HBox.setHgrow(field, Priority.ALWAYS);
        return field;
    }
    private Node analysisArea() {
        Label title = label("Source Code Plagiarism Detector", "page-title");
        VBox heading = new VBox(5, title, runInfo);
        HBox header = new HBox(14, heading, spacer(), export);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox metrics = new HBox(12, metric("Submissions", submissionCount),
                metric("Source files", fileCount), metric("Comparisons shown", pairCount));

        threshold.setPrefWidth(155);
        threshold.setBlockIncrement(1);
        Label thresholdValue = label("", "muted");
        thresholdValue.textProperty().bind(threshold.valueProperty().asString("%.1f%%"));
        Label thresholdLabel = label("Minimum similarity (%)", "muted");
        thresholdLabel.setLabelFor(threshold);
        HBox actions = new HBox(10, thresholdLabel, threshold, thresholdValue, spacer(), review);
        actions.getStyleClass().add("results-toolbar");
        actions.setAlignment(Pos.CENTER_LEFT);
        configureTable();

        ScrollPane graphScroll = new ScrollPane(graph);
        graphScroll.setFitToWidth(true);
        graphScroll.setFitToHeight(true);
        graphScroll.getStyleClass().add("graph-scroll");
        VBox graphContent = new VBox(9, label("Select a connection to review the matching source.", "muted"), graphScroll);
        VBox.setVgrow(graphScroll, Priority.ALWAYS);
        graphContent.getStyleClass().add("graph-content");
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().addAll(new Tab("Results", table), new Tab("Similarity graph", graphContent), codeTab);
        VBox resultsCard = new VBox(actions, tabs);
        resultsCard.getStyleClass().add("results-card");
        VBox.setVgrow(tabs, Priority.ALWAYS);
        VBox.setVgrow(resultsCard, Priority.ALWAYS);

        progress.setPrefSize(16, 16);
        progress.setMaxSize(16, 16);
        progress.setVisible(false);
        progress.managedProperty().bind(progress.visibleProperty());
        status.setWrapText(true);
        HBox footer = new HBox(9, progress, status);
        footer.setAlignment(Pos.CENTER_LEFT);
        VBox content = new VBox(17, header, metrics, resultsCard, footer);
        content.getStyleClass().add("content");
        return content;
    }
    private void configureTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setAccessibleText("Similarity results");
        table.setPlaceholder(label("Run an analysis to see comparisons.", "muted"));
        TableColumn<ComparisonResult, String> left = new TableColumn<>("Submission A");
        left.setCellValueFactory(cell -> new ReadOnlyStringWrapper(name(cell.getValue().submissionA())));
        TableColumn<ComparisonResult, String> right = new TableColumn<>("Submission B");
        right.setCellValueFactory(cell -> new ReadOnlyStringWrapper(name(cell.getValue().submissionB())));
        TableColumn<ComparisonResult, Double> score = new TableColumn<>("Similarity");
        score.setMinWidth(109);
        score.setMaxWidth(145);
        score.setSortType(TableColumn.SortType.DESCENDING);
        score.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().similarity()));
        score.setCellFactory(column -> new TableCell<>() {
            private final Label badge = label("", "score");

            @Override
            protected void updateItem(Double value, boolean empty) {
                super.updateItem(value, empty);
                setAlignment(Pos.CENTER_RIGHT);
                if (empty || value == null) {
                    setGraphic(null);
                    return;
                }
                badge.setText(String.format(Locale.ROOT, "%.2f%%", value));
                setGraphic(badge);
            }
        });
        table.getColumns().add(left);
        table.getColumns().add(right);
        table.getColumns().add(score);
        table.getSortOrder().add(score);
        table.setRowFactory(view -> {
            TableRow<ComparisonResult> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    openEdge(row.getItem());
                }
            });
            return row;
        });
    }
    private static VBox metric(String caption, Label value) {
        VBox card = new VBox(5, label(caption, "metric-label"), value);
        card.getStyleClass().add("metric");
        card.setPrefWidth(220);
        card.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }
    private void wireActions() {
        newAssignment.setOnAction(event -> createAssignment());
        refresh.setOnAction(event -> {
            input = null;
            inputLabel.setText("No input selected");
            inputLabel.setTooltip(null);
            loadAssignments(selectedAssignment(), "Assignments refreshed.");
        });
        assignments.valueProperty().addListener((property, previous, selected) -> {
            assignmentDetails.setText(selected == null ? ""
                    : selected.courseName() + "  ·  " + selected.assignment().academicYear());
            if (!loadingChoices) {
                clearRun();
                loadCounts("Assignment selected.");
            }
        });
        folder.setOnAction(event -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle("Choose the parent submissions folder");
            useInput(chooser.showDialog(stage));
        });
        zip.setOnAction(event -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Choose a submissions ZIP");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("ZIP archives", "*.zip", "*.ZIP"));
            useInput(chooser.showOpenDialog(stage));
        });
        importButton.setOnAction(event -> importSubmissions());
        analyzeButton.setOnAction(event -> analyze());
        export.setOnAction(event -> chooseReport());
        review.setOnAction(event -> openEdge(table.getSelectionModel().getSelectedItem()));
        threshold.valueProperty().addListener((property, previous, value) -> {
            if (!threshold.isValueChanging()) {
                refreshResults();
            }
        });
        threshold.valueChangingProperty().addListener((property, previous, changing) -> {
            if (!changing) {
                refreshResults();
            }
        });
        table.getSelectionModel().selectedItemProperty().addListener((property, previous, selected) -> {
            if (!updatingResults) {
                selectResult(selected);
            }
        });
    }
    private void createAssignment() {
        Assignment selected = selectedAssignment();
        long preferredCourseId = selected == null ? 0 : selected.courseId();
        task("Loading courses…", "Could not load courses", data::findCourses, courses -> {
            var dialog = new FxAssignmentDialog(stage, data, courses, preferredCourseId);
            dialog.showAndWait().ifPresentOrElse(
                    saved -> loadAssignments(saved, "Assignment created. Choose a folder or ZIP to import."),
                    () -> showStatus(selected == null ? "Create an assignment to import submissions." : "Ready.", false));
        }, () -> {});
    }

    void loadAssignments() {
        loadAssignments(selectedAssignment(), "Ready.");
    }
    private void loadAssignments(Assignment preferred, String done) {
        task("Loading assignments…", "Could not load assignments", data::findAssignments, choices -> {
            connection.setText("MySQL connected");
            connection.getStyleClass().remove("connection-error");
            loadingChoices = true;
            assignments.getItems().setAll(choices);
            assignments.setValue(choices.stream()
                    .filter(choice -> preferred != null && choice.assignment().id() == preferred.id())
                    .findFirst().orElse(choices.isEmpty() ? null : choices.get(0)));
            loadingChoices = false;
            if (run != null && (selectedAssignment() == null || selectedAssignment().id() != run.assignment().id())) {
                clearRun();
            }
            loadCounts(done);
        }, () -> {
            connection.setText("MySQL unavailable");
            if (!connection.getStyleClass().contains("connection-error")) {
                connection.getStyleClass().add("connection-error");
            }
        });
    }
    private void loadCounts(String done) {
        Assignment assignment = selectedAssignment();
        submissionCount.setText("—");
        fileCount.setText("—");
        if (assignment == null) {
            showStatus("Create an assignment to import submissions.", false);
            return;
        }
        task("Reading submissions…", "Could not read submission totals",
                () -> data.countSubmissions(assignment.id()), counts -> {
                    submissionCount.setText(Long.toString(counts.submissions()));
                    fileCount.setText(Long.toString(counts.files()));
                    showStatus(done, false);
                }, () -> {});
    }
    private void useInput(File selected) {
        if (selected != null) {
            setInput(selected.toPath());
        }
    }
    void setInput(Path path) {
        input = path.toAbsolutePath().normalize();
        inputLabel.setText(input.getFileName() == null ? input.toString() : input.getFileName().toString());
        inputLabel.setTooltip(new Tooltip(input.toString()));
        Assignment assignment = selectedAssignment();
        showStatus(assignment == null
                ? "Input selected. Choose or create an assignment before importing."
                : "Input selected. Click Import submissions to save it to " + assignment.title() + ".", false);
        updateActions();
    }
    private void importSubmissions() {
        Path selected = input;
        Assignment assignment = selectedAssignment();
        task("Preparing submissions for " + assignment.title() + "…", "Could not prepare import",
                () -> new ImportReview(importer.prepareImport(selected), data.findStudents()), review -> {
                    FxImportDialog dialog = new FxImportDialog(stage, review.entries(), review.students());
                    dialog.showAndWait().ifPresentOrElse(
                            students -> saveReviewed(assignment, review.entries(), students),
                            () -> showStatus("Import cancelled.", false));
                }, () -> {});
    }

    private void saveReviewed(Assignment assignment, List<ImportEntry> entries, List<Student> students) {
        task("Importing submissions into " + assignment.title() + "…", "Import failed", () -> {
            importer.importReviewed(entries, students, assignment);
            return null;
        }, ignored -> {
            clearRun();
            loadCounts("Import complete for " + assignment.title() + ". Click Run analysis.");
        }, () -> {});
    }

    private record ImportReview(List<ImportEntry> entries, List<Student> students) {}

    private void analyze() {
        Assignment assignment = selectedAssignment();
        int gramSize = k.getValue();
        int window = w.getValue();
        task("Running analysis…", "Could not complete analysis",
                () -> analysis.analyze(assignment, gramSize, window), completed ->
                        task("Loading saved results…", "The run was saved, but its results could not be loaded",
                                () -> loadResults(completed), this::showRun, () -> {}), () -> {});
    }
    private LoadedResults loadResults(AnalysisRun completed) throws Exception {
        List<ComparisonResult> comparisons = analysis.getResults(completed, 0);
        Set<Long> students = new HashSet<>();
        for (ComparisonResult pair : comparisons) {
            students.add(pair.submissionA().studentId());
            students.add(pair.submissionB().studentId());
        }
        return new LoadedResults(completed, comparisons, data.findStudentNames(students));
    }
    private void showRun(LoadedResults loaded) {
        run = loaded.run();
        results = loaded.results();
        names = loaded.names();
        refreshResults();
        tabs.getSelectionModel().select(0);
        showStatus(results.isEmpty() ? "Analysis complete. No eligible submission pairs were found."
                : "Analysis complete. Select a comparison to review the matching code.", false);
    }

    private void clearRun() {
        run = null;
        results = List.of();
        names = Map.of();
        refreshResults();
    }

    private void refreshResults() {
        ComparisonResult selected = table.getSelectionModel().getSelectedItem();
        double minimum = threshold.getValue();
        List<ComparisonResult> visible = results.stream().filter(pair -> pair.similarity() >= minimum).toList();
        updatingResults = true;
        table.getItems().setAll(visible);
        table.sort();
        if (selected != null && visible.contains(selected)) {
            table.getSelectionModel().select(selected);
        } else {
            table.getSelectionModel().selectFirst();
        }
        updatingResults = false;
        table.setPlaceholder(label(run == null ? "Run an analysis to see comparisons."
                : results.isEmpty() ? "No eligible submission pairs." : "No comparisons meet the filter.", "muted"));
        graph.showResults(results, visible, this::name);
        pairCount.setText(run == null ? "—" : visible.size() + " / " + results.size());
        runInfo.setText(run == null ? "No analysis run" : "Run #" + run.id() + "    ·    k " + run.k() + "    ·    w " + run.w());
        selectResult(table.getSelectionModel().getSelectedItem());
        updateActions();
    }

    private void selectResult(ComparisonResult pair) {
        review.setDisable(pair == null);
        graph.select(pair);
        code.showPair(run, pair, pair == null ? "" : name(pair.submissionA()), pair == null ? "" : name(pair.submissionB()));
    }

    private void openEdge(ComparisonResult pair) {
        if (pair != null) {
            table.getSelectionModel().select(pair);
            table.scrollTo(pair);
            tabs.getSelectionModel().select(codeTab);
        }
    }

    private void chooseReport() {
        FileChooser picker = new FileChooser();
        picker.setTitle("Save similarity report");
        picker.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF report", "*.pdf"));
        picker.setInitialFileName("similarity-run-" + run.id() + ".pdf");
        File chosen = picker.showSaveDialog(stage);
        if (chosen == null) {
            return;
        }
        Path destination = chosen.toPath();
        String name = chosen.getName();
        if (!name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            destination = destination.resolveSibling(name + ".pdf");
            if (Files.exists(destination)) {
                Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "Replace " + destination.getFileName() + "?");
                confirm.initOwner(stage);
                if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
                    return;
                }
            }
        }
        saveReport(destination);
    }

    void saveReport(Path destination) {
        AnalysisRun completed = run;
        List<ComparisonResult> visible = List.copyOf(table.getItems());
        Map<Long, String> studentNames = names;
        double minimum = threshold.getValue();
        task("Writing PDF…", "Could not export the PDF", () -> {
            reports.exportPdf(completed, visible, destination, studentNames, minimum);
            return null;
        }, ignored -> showStatus("Saved " + destination.toAbsolutePath(), false), () -> {});
    }

    private Assignment selectedAssignment() {
        AssignmentChoice choice = assignments.getValue();
        return choice == null ? null : choice.assignment();
    }

    private String name(Submission submission) {
        return names.getOrDefault(submission.studentId(), "Student #" + submission.studentId()) + "  ·  #" + submission.id();
    }

    private <T> void task(String working, String failed, Callable<T> action, Consumer<T> success, Runnable onFailure) {
        if (busy) {
            return;
        }
        busy = true;
        updateActions();
        showStatus(working, false);
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return action.call();
            }
        };
        task.setOnSucceeded(event -> {
            busy = false;
            try {
                success.accept(task.getValue());
            } finally {
                updateActions();
            }
        });
        task.setOnFailed(event -> {
            busy = false;
            onFailure.run();
            showStatus(failed + ". " + errorMessage(task.getException()), true);
            updateActions();
        });
        start(task, "plagiarism-workspace");
    }

    private void updateActions() {
        boolean selected = selectedAssignment() != null;
        progress.setVisible(busy);
        refresh.setDisable(busy);
        newAssignment.setDisable(busy);
        assignments.setDisable(busy || assignments.getItems().isEmpty());
        folder.setDisable(busy);
        zip.setDisable(busy);
        importButton.setDisable(busy || !selected || input == null);
        analyzeButton.setDisable(busy || !selected);
        k.setDisable(busy);
        w.setDisable(busy);
        threshold.setDisable(run == null);
        export.setDisable(busy || run == null);
        review.setDisable(table.getSelectionModel().getSelectedItem() == null);
    }

    private void showStatus(String text, boolean error) {
        status.setText(text);
        status.getStyleClass().setAll("label", error ? "status-error" : "muted");
    }

    static void start(Task<?> task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }

    static String errorMessage(Throwable failure) {
        Throwable detail = failure;
        while (detail.getCause() != null && detail.getCause() != detail) {
            detail = detail.getCause();
        }
        String message = detail.getMessage();
        return message == null || message.isBlank() ? detail.getClass().getSimpleName() : message;
    }

    static Label label(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    static Button button(String text, String styleClass) {
        Button button = new Button(text);
        button.getStyleClass().add(styleClass);
        return button;
    }

    static Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    private record LoadedResults(AnalysisRun run, List<ComparisonResult> results, Map<Long, String> names) {}
}



