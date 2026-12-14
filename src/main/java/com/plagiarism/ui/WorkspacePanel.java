package com.plagiarism.ui;

import com.plagiarism.application.AnalysisService;
import com.plagiarism.application.ImportService;
import com.plagiarism.application.ReportService;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.Submission;
import com.plagiarism.persistence.dao.JdbcWorkspaceDAO;
import com.plagiarism.persistence.dao.JdbcWorkspaceDAO.AssignmentChoice;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

@SuppressWarnings("serial")
final class WorkspacePanel extends JPanel {
    private final JdbcWorkspaceDAO data;
    private final ImportService importer;
    private final AnalysisService analysis;
    private final ReportService reports = new ReportService();
    private final JComboBox<AssignmentChoice> assignments = new JComboBox<>();
    private final JTextField folder = new JTextField();
    private final JButton refresh = WorkspaceStyle.button("Refresh", false);
    private final JButton choose = WorkspaceStyle.button("Choose folder or ZIP…", false);
    private final JButton importButton = WorkspaceStyle.button("Import submissions", true);
    private final JButton analyze = WorkspaceStyle.button("Run analysis", true);
    private final JButton reviewCode = WorkspaceStyle.button("Open matching code", false);
    private final JButton export = WorkspaceStyle.button("Export PDF…", false);
    private final JSpinner k = new JSpinner(new SpinnerNumberModel(5, 1, Integer.MAX_VALUE, 1));
    private final JSpinner w = new JSpinner(new SpinnerNumberModel(4, 1, Integer.MAX_VALUE, 1));
    private final JSpinner threshold = new JSpinner(new SpinnerNumberModel(0.0, 0.0, 100.0, 1.0));
    private final JLabel assignmentCounts = WorkspaceStyle.label(" ", WorkspaceStyle.BODY, WorkspaceStyle.MUTED);
    private final JLabel runSummary = WorkspaceStyle.label("No analysis run selected", WorkspaceStyle.BODY, WorkspaceStyle.MUTED);
    private final JLabel status = WorkspaceStyle.label(" ", WorkspaceStyle.BODY, WorkspaceStyle.MUTED);
    private final JTabbedPane tabs = new JTabbedPane();
    private final ResultTable rows = new ResultTable();
    private final JTable table = new JTable(rows);
    private final SimilarityGraph graph = new SimilarityGraph(this::openEdge);
    private final CodeComparisonPanel code;

    private Path selectedInput;
    private boolean busy;
    private boolean changingAssignments;
    private boolean changingResults;
    private AnalysisRun run;
    private List<ComparisonResult> results = List.of();
    private Map<Long, String> names = Map.of();

    WorkspacePanel(JdbcWorkspaceDAO data, ImportService importer, AnalysisService analysis) {
        super(new BorderLayout(0, 14));
        this.data = data;
        this.importer = importer;
        this.analysis = analysis;
        code = new CodeComparisonPanel(data);
        setBackground(WorkspaceStyle.CANVAS);
        setBorder(BorderFactory.createEmptyBorder(18, 22, 14, 22));
        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.setOpaque(false);
        top.add(WorkspaceStyle.label("Source code plagiarism detector",
                WorkspaceStyle.BODY.deriveFont(Font.BOLD, 26f), WorkspaceStyle.INK), BorderLayout.NORTH);
        top.add(buildControls(), BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        add(buildResults(), BorderLayout.CENTER);
        status.getAccessibleContext().setAccessibleName("Operation status");
        add(status, BorderLayout.SOUTH);
        wireActions();
        updateActions();
        loadAssignments();
    }

    private JPanel buildControls() {
        JPanel card = WorkspaceStyle.card(13);
        JPanel fields = new JPanel(new GridLayout(0, 1, 0, 9));
        fields.setOpaque(false);
        fields.add(formRow("Assignment", assignments, actionRow(refresh)));
        folder.setEditable(false);
        folder.setBackground(WorkspaceStyle.WHITE);
        folder.setFont(WorkspaceStyle.BODY);
        fields.add(formRow("Submissions input", folder, actionRow(choose, importButton)));
        card.add(fields, BorderLayout.CENTER);

        JPanel runControls = new JPanel(new BorderLayout(12, 0));
        runControls.setOpaque(false);
        runControls.add(assignmentCounts, BorderLayout.CENTER);
        JPanel parameters = actionRow(spinnerLabel("k", k), k, spinnerLabel("w", w), w, analyze);
        k.setToolTipText("Number of normalized tokens in a k-gram");
        w.setToolTipText("Number of hashes in a winnowing window");
        runControls.add(parameters, BorderLayout.EAST);
        card.add(runControls, BorderLayout.SOUTH);
        return card;
    }

    private JPanel buildResults() {
        JPanel resultCard = WorkspaceStyle.card(12);
        JPanel heading = new JPanel(new BorderLayout(8, 0));
        heading.setOpaque(false);
        heading.add(runSummary, BorderLayout.CENTER);
        heading.add(actionRow(spinnerLabel("Minimum similarity (%)", threshold), threshold), BorderLayout.EAST);
        resultCard.add(heading, BorderLayout.NORTH);

        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(32);
        table.setFont(WorkspaceStyle.BODY);
        table.setSelectionBackground(WorkspaceStyle.WASH);
        table.setSelectionForeground(WorkspaceStyle.INK);
        table.setGridColor(WorkspaceStyle.LINE);
        table.setShowVerticalLines(false);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setFont(WorkspaceStyle.BODY.deriveFont(Font.BOLD));
        table.getColumnModel().getColumn(2).setPreferredWidth(105);
        table.getColumnModel().getColumn(2).setMaxWidth(135);
        table.getColumnModel().getColumn(2).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            protected void setValue(Object value) {
                setHorizontalAlignment(RIGHT);
                setText(String.format(Locale.ROOT, "%.2f%%   ", value));
            }
        });
        table.getAccessibleContext().setAccessibleName("Similarity results");
        JPanel resultsTab = WorkspaceStyle.card(12);
        resultsTab.add(WorkspaceStyle.scroll(table), BorderLayout.CENTER);
        resultsTab.add(actionRow(reviewCode, export), BorderLayout.SOUTH);
        tabs.addTab("Results", resultsTab);

        JPanel graphTab = WorkspaceStyle.card(12);
        graphTab.add(WorkspaceStyle.label("Edges show positive scores at or above the filter. Click an edge to review the code.",
                WorkspaceStyle.BODY, WorkspaceStyle.MUTED), BorderLayout.NORTH);
        graphTab.add(WorkspaceStyle.scroll(graph), BorderLayout.CENTER);
        tabs.addTab("Similarity graph", graphTab);
        tabs.addTab("Matching code", code);
        resultCard.add(tabs, BorderLayout.CENTER);
        return resultCard;
    }

    private JPanel formRow(String title, javax.swing.JComponent input, JPanel actions) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        JLabel label = WorkspaceStyle.label(title, WorkspaceStyle.BODY, WorkspaceStyle.INK);
        label.setLabelFor(input);
        label.setPreferredSize(new Dimension(137, 26));
        row.add(label, BorderLayout.WEST);
        row.add(input, BorderLayout.CENTER);
        row.add(actions, BorderLayout.EAST);
        return row;
    }

    private static JPanel actionRow(java.awt.Component... components) {
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 7, 0));
        actions.setOpaque(false);
        for (java.awt.Component component : components) {
            actions.add(component);
        }
        return actions;
    }

    private JLabel spinnerLabel(String text, JSpinner spinner) {
        JLabel label = WorkspaceStyle.label(text, WorkspaceStyle.BODY, WorkspaceStyle.INK);
        label.setLabelFor(spinner);
        JSpinner.DefaultEditor editor = (JSpinner.DefaultEditor) spinner.getEditor();
        editor.getTextField().setColumns(4);
        return label;
    }

    private void wireActions() {
        refresh.addActionListener(event -> loadAssignments());
        choose.addActionListener(event -> {
            JFileChooser picker = new JFileChooser();
            picker.setDialogTitle("Choose a submissions folder or ZIP archive");
            picker.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
            picker.setAcceptAllFileFilterUsed(false);
            picker.setFileFilter(new FileNameExtensionFilter("ZIP archives (*.zip)", "zip"));
            if (selectedInput != null) {
                picker.setSelectedFile(selectedInput.toFile());
            }
            if (picker.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                useInput(picker.getSelectedFile().toPath());
            }
        });
        assignments.addActionListener(event -> {
            if (!changingAssignments) {
                run = null;
                results = List.of();
                names = Map.of();
                refreshResults();
                loadCounts("Assignment selected.");
            }
        });
        importButton.addActionListener(event -> importSubmissions());
        analyze.addActionListener(event -> analyze());
        export.addActionListener(event -> chooseReportDestination());
        threshold.addChangeListener(event -> refreshResults());
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && !changingResults) {
                refreshSelectedPair();
            }
        });
        reviewCode.addActionListener(event -> tabs.setSelectedComponent(code));
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && table.rowAtPoint(event.getPoint()) >= 0) {
                    tabs.setSelectedComponent(code);
                }
            }
        });
    }

    void useInput(Path path) {
        selectedInput = path.toAbsolutePath().normalize();
        folder.setText(selectedInput.toString());
        folder.setToolTipText(folder.getText());
        folder.setCaretPosition(0);
        updateActions();
    }

    private void loadAssignments() {
        Assignment previous = selectedAssignment();
        task("Loading assignments…", "Could not load assignments.", data::findAssignments, choices -> {
            changingAssignments = true;
            assignments.setModel(new DefaultComboBoxModel<>(choices.toArray(AssignmentChoice[]::new)));
            if (previous != null) {
                choices.stream().filter(choice -> choice.assignment().id() == previous.id()).findFirst()
                        .ifPresent(assignments::setSelectedItem);
            }
            changingAssignments = false;
            Assignment selected = selectedAssignment();
            if (run != null && (selected == null || selected.id() != run.assignment().id())) {
                run = null;
                results = List.of();
                names = Map.of();
                refreshResults();
            }
            if (choices.isEmpty()) {
                assignmentCounts.setText("No saved assignments");
                showStatus("Create an assignment in MySQL, then click Refresh.", false);
            } else {
                loadCounts("Ready to import or run analysis.");
            }
        });
    }

    private void loadCounts(String success) {
        Assignment assignment = selectedAssignment();
        if (assignment == null) {
            assignmentCounts.setText(" ");
            updateActions();
            return;
        }
        assignmentCounts.setText(" ");
        task("Reading assignment totals…", success + " Could not read assignment totals.",
                () -> data.countSubmissions(assignment.id()), counts -> {
                    assignmentCounts.setText(counts.submissions() + " submissions  ·  " + counts.files() + " source files");
                    showStatus(success, false);
                });
    }

    private void importSubmissions() {
        Assignment assignment = selectedAssignment();
        Path input = selectedInput;
        if (!busy && assignment != null && input != null) {
            task("Importing submissions…", "Import failed.", () -> {
                importer.importSubmissions(input, assignment);
                return null;
            }, ignored -> loadCounts("Import complete. Run analysis to compare the saved submissions."));
        }
    }

    private void chooseReportDestination() {
        if (run == null) {
            return;
        }
        try {
            threshold.commitEdit();
        } catch (java.text.ParseException exception) {
            showStatus("Enter a minimum similarity between 0 and 100 before exporting.", true);
            return;
        }
        JFileChooser picker = new JFileChooser();
        picker.setDialogTitle("Save similarity report");
        picker.setAcceptAllFileFilterUsed(false);
        picker.setFileFilter(new FileNameExtensionFilter("PDF report (*.pdf)", "pdf"));
        picker.setSelectedFile(new java.io.File("similarity-run-" + run.id() + ".pdf"));
        if (picker.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path destination = picker.getSelectedFile().toPath();
        String name = destination.getFileName().toString();
        if (!name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            destination = destination.resolveSibling(name + ".pdf");
        }
        if (Files.exists(destination) && JOptionPane.showConfirmDialog(this,
                "Replace " + destination.getFileName() + "?", "Replace PDF", JOptionPane.YES_NO_OPTION)
                != JOptionPane.YES_OPTION) {
            return;
        }
        saveReport(destination);
    }

    void saveReport(Path destination) {
        AnalysisRun completed = run;
        if (busy || completed == null) {
            return;
        }
        List<ComparisonResult> visible = rows.results;
        Map<Long, String> studentNames = names;
        double minimum = ((Number) threshold.getValue()).doubleValue();
        task("Writing PDF report…", "Could not export the PDF.", () -> {
            reports.exportPdf(completed, visible, destination, studentNames, minimum);
            return null;
        }, ignored -> showStatus("Saved " + destination.toAbsolutePath(), false));
    }

    private void analyze() {
        Assignment assignment = selectedAssignment();
        if (busy || assignment == null) {
            return;
        }
        try {
            k.commitEdit();
            w.commitEdit();
        } catch (java.text.ParseException exception) {
            showStatus("Enter positive whole numbers for k and w.", true);
            return;
        }
        int gramSize = ((Number) k.getValue()).intValue();
        int window = ((Number) w.getValue()).intValue();
        task("Running analysis…", "Could not complete analysis.", () -> analysis.analyze(assignment, gramSize, window),
                completed -> task("Loading run #" + completed.id() + "…",
                        "Analysis was saved, but results could not be displayed.", () -> loadResults(completed), loaded -> {
                            run = completed;
                            names = loaded.names();
                            results = loaded.results();
                            refreshResults();
                            tabs.setSelectedIndex(0);
                            showStatus(results.isEmpty() ? "Analysis complete. At least two submissions are needed for a comparison."
                                    : "Analysis complete. Select a pair to review the matching code.", false);
                        }));
    }

    private LoadedResults loadResults(AnalysisRun completed) throws Exception {
        List<ComparisonResult> comparisons = analysis.getResults(completed, 0);
        Set<Long> studentIds = new HashSet<>();
        for (ComparisonResult comparison : comparisons) {
            studentIds.add(comparison.submissionA().studentId());
            studentIds.add(comparison.submissionB().studentId());
        }
        return new LoadedResults(comparisons, data.findStudentNames(studentIds));
    }

    private void refreshResults() {
        ComparisonResult selected = selectedResult();
        double cutoff = ((Number) threshold.getValue()).doubleValue();
        List<ComparisonResult> visible = results.stream().filter(result -> result.similarity() >= cutoff).toList();
        changingResults = true;
        rows.results = visible;
        rows.fireTableDataChanged();
        graph.showResults(results, visible, this::submissionName);
        if (!visible.isEmpty()) {
            int index = selected == null ? 0 : Math.max(0, visible.indexOf(selected));
            table.setRowSelectionInterval(index, index);
        }
        changingResults = false;
        runSummary.setText(run == null ? "No analysis run selected"
                : "Run #" + run.id() + "  ·  k " + run.k() + "  ·  w " + run.w()
                + "  ·  " + visible.size() + " of " + results.size() + " comparisons");
        refreshSelectedPair();
    }

    private void refreshSelectedPair() {
        ComparisonResult selected = selectedResult();
        reviewCode.setEnabled(selected != null);
        graph.select(selected == null ? 0 : selected.id());
        code.showPair(run, selected, selected == null ? "" : submissionName(selected.submissionA()),
                selected == null ? "" : submissionName(selected.submissionB()));
    }

    private void openEdge(ComparisonResult result) {
        int index = rows.results.indexOf(result);
        if (index >= 0) {
            table.setRowSelectionInterval(index, index);
            tabs.setSelectedComponent(code);
        }
    }

    private ComparisonResult selectedResult() {
        int index = table.getSelectedRow();
        return index >= 0 && index < rows.results.size() ? rows.results.get(index) : null;
    }

    private Assignment selectedAssignment() {
        AssignmentChoice selected = (AssignmentChoice) assignments.getSelectedItem();
        return selected == null ? null : selected.assignment();
    }

    private String submissionName(Submission submission) {
        return names.getOrDefault(submission.studentId(), "Student #" + submission.studentId())
                + "  ·  #" + submission.id();
    }

    private <T> void task(String progress, String failure, Callable<T> action, Consumer<T> success) {
        busy = true;
        updateActions();
        showStatus(progress, false);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return action.call();
            }

            @Override
            protected void done() {
                busy = false;
                try {
                    success.accept(get());
                } catch (ExecutionException exception) {
                    showStatus(failure + " " + errorMessage(exception.getCause()), true);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showStatus(failure, true);
                } finally {
                    updateActions();
                }
            }
        }.execute();
    }

    private void updateActions() {
        boolean selected = selectedAssignment() != null;
        refresh.setEnabled(!busy);
        assignments.setEnabled(!busy && assignments.getItemCount() > 0);
        choose.setEnabled(!busy);
        importButton.setEnabled(!busy && selected && selectedInput != null);
        analyze.setEnabled(!busy && selected);
        k.setEnabled(!busy);
        w.setEnabled(!busy);
        threshold.setEnabled(run != null);
        export.setEnabled(!busy && run != null);
        reviewCode.setEnabled(selectedResult() != null);
    }

    private void showStatus(String text, boolean error) {
        status.setForeground(error ? WorkspaceStyle.ERROR : WorkspaceStyle.MUTED);
        status.setText(text);
        status.setToolTipText(text);
    }

    static String errorMessage(Throwable failure) {
        Throwable detail = failure;
        while (detail.getCause() != null && detail.getCause() != detail) {
            detail = detail.getCause();
        }
        String message = failure.getMessage();
        String specific = detail.getMessage();
        if (message == null || message.isBlank()) {
            return specific == null ? detail.getClass().getSimpleName() : specific;
        }
        return detail == failure || specific == null || message.equals(specific) ? message : message + " " + specific;
    }

    private record LoadedResults(List<ComparisonResult> results, Map<Long, String> names) {}

    private final class ResultTable extends AbstractTableModel {
        private final String[] columns = {"Submission A", "Submission B", "Similarity"};
        private List<ComparisonResult> results = List.of();

        @Override
        public int getRowCount() {
            return results.size();
        }

        @Override
        public int getColumnCount() {
            return columns.length;
        }

        @Override
        public String getColumnName(int column) {
            return columns[column];
        }

        @Override
        public Object getValueAt(int row, int column) {
            ComparisonResult result = results.get(row);
            return switch (column) {
                case 0 -> submissionName(result.submissionA());
                case 1 -> submissionName(result.submissionB());
                case 2 -> result.similarity();
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
