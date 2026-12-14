package com.plagiarism.ui;

import com.plagiarism.detection.MatchBlock;
import com.plagiarism.detection.MatchLocator;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.persistence.dao.JdbcWorkspaceDAO;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutionException;

@SuppressWarnings("serial")
final class CodeComparisonPanel extends JPanel {
    private static final DefaultHighlighter.DefaultHighlightPainter HIGHLIGHT =
            new DefaultHighlighter.DefaultHighlightPainter(new Color(0xD0F2E5));
    private static final DefaultHighlighter.DefaultHighlightPainter ACTIVE_HIGHLIGHT =
            new DefaultHighlighter.DefaultHighlightPainter(new Color(0x8ED8C1));

    private final JdbcWorkspaceDAO data;
    private final MatchLocator locator = new MatchLocator();
    private final JLabel message = WorkspaceStyle.label("", WorkspaceStyle.BODY, WorkspaceStyle.MUTED);
    private final JButton previous = WorkspaceStyle.button("Previous passage", false);
    private final JButton next = WorkspaceStyle.button("Next passage", false);
    private final FilePanel left = new FilePanel("Submission A");
    private final FilePanel right = new FilePanel("Submission B");
    private AnalysisRun run;
    private ComparisonResult pair;
    private SwingWorker<List<MatchBlock>, Void> worker;
    private List<MatchBlock> blocks = List.of();
    private int current;
    private boolean changingFiles;

    CodeComparisonPanel(JdbcWorkspaceDAO data) {
        super(new BorderLayout(0, 12));
        this.data = data;
        setBackground(WorkspaceStyle.WHITE);
        setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));

        JPanel toolbar = new JPanel(new BorderLayout());
        toolbar.setOpaque(false);
        toolbar.add(message, BorderLayout.CENTER);
        JPanel navigation = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
        navigation.setOpaque(false);
        navigation.add(previous);
        navigation.add(next);
        toolbar.add(navigation, BorderLayout.EAST);
        add(toolbar, BorderLayout.NORTH);

        JSplitPane files = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left.panel, right.panel);
        files.setResizeWeight(0.5);
        files.setDividerSize(8);
        files.setBorder(BorderFactory.createEmptyBorder());
        add(files, BorderLayout.CENTER);

        left.selector.addActionListener(event -> loadMatches());
        right.selector.addActionListener(event -> loadMatches());
        previous.addActionListener(event -> selectPassage(current - 1));
        next.addActionListener(event -> selectPassage(current + 1));
        showPair(null, null, "", "");
    }

    void showPair(AnalysisRun run, ComparisonResult pair, String nameA, String nameB) {
        if (this.pair == pair && this.run == run && pair != null) {
            return;
        }
        this.run = run;
        this.pair = pair;
        changingFiles = true;
        left.setFiles(pair == null ? List.of() : pair.submissionA().files(), nameA, "Submission A");
        right.setFiles(pair == null ? List.of() : pair.submissionB().files(), nameB, "Submission B");
        changingFiles = false;
        loadMatches();
    }

    private void loadMatches() {
        if (changingFiles) {
            return;
        }
        if (worker != null) {
            worker.cancel(true);
            worker = null;
        }
        blocks = List.of();
        current = -1;
        previous.setEnabled(false);
        next.setEnabled(false);
        SourceFile a = left.selectedFile();
        SourceFile b = right.selectedFile();
        left.showFile(a);
        right.showFile(b);
        message.setForeground(WorkspaceStyle.MUTED);
        if (pair == null || run == null) {
            message.setText("Select a comparison to review the source code.");
            return;
        }
        if (a == null || b == null) {
            message.setText("Source files are required on both sides.");
            return;
        }

        AnalysisRun selectedRun = run;
        ComparisonResult selectedPair = pair;
        message.setText("Finding matching passages…");
        worker = new SwingWorker<>() {
            @Override
            protected List<MatchBlock> doInBackground() throws Exception {
                return locator.locate(a, selectedPair.submissionA().language(), b, selectedPair.submissionB().language(),
                        selectedRun, data.findSharedFileFingerprints(selectedRun.id(), a.id(), b.id()));
            }

            @Override
            protected void done() {
                if (worker != this || isCancelled()) {
                    return;
                }
                worker = null;
                try {
                    blocks = get().stream().sorted(Comparator.comparingInt(CodeComparisonPanel::spanLength).reversed()
                            .thenComparingInt(MatchBlock::startOffsetA)).toList();
                    if (blocks.isEmpty()) {
                        message.setText("No verified passages for these files. Choose another file to compare.");
                    } else {
                        selectPassage(0);
                    }
                } catch (ExecutionException exception) {
                    message.setForeground(WorkspaceStyle.ERROR);
                    message.setText("Could not highlight matches. " + WorkspacePanel.errorMessage(exception.getCause()));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        worker.execute();
    }

    private void selectPassage(int index) {
        if (index < 0 || index >= blocks.size()) {
            return;
        }
        this.current = index;
        message.setText("Verified passage " + (index + 1) + " of " + blocks.size());
        previous.setEnabled(index > 0);
        next.setEnabled(index + 1 < blocks.size());

        left.text.getHighlighter().removeAllHighlights();
        right.text.getHighlighter().removeAllHighlights();
        MatchBlock active = blocks.get(index);
        highlight(left.text, active.startOffsetA(), active.endOffsetA(), ACTIVE_HIGHLIGHT);
        highlight(right.text, active.startOffsetB(), active.endOffsetB(), ACTIVE_HIGHLIGHT);
        for (MatchBlock block : blocks) {
            if (block != active) {
                highlight(left.text, block.startOffsetA(), block.endOffsetA(), HIGHLIGHT);
                highlight(right.text, block.startOffsetB(), block.endOffsetB(), HIGHLIGHT);
            }
        }
        left.text.setCaretPosition(active.startOffsetA());
        right.text.setCaretPosition(active.startOffsetB());
    }

    private static int spanLength(MatchBlock block) {
        return Math.min(block.endOffsetA() - block.startOffsetA(), block.endOffsetB() - block.startOffsetB());
    }

    private void highlight(JTextArea source, int start, int end, DefaultHighlighter.DefaultHighlightPainter painter) {
        try {
            source.getHighlighter().addHighlight(start, end, painter);
        } catch (BadLocationException exception) {
            throw new IllegalStateException("A matching range was outside the source", exception);
        }
    }

    private static final class FilePanel {
        private final JPanel panel = WorkspaceStyle.card(10);
        private final JLabel name;
        private final JComboBox<FileChoice> selector = new JComboBox<>();
        private final JTextArea text = new JTextArea();

        FilePanel(String title) {
            name = WorkspaceStyle.label(title, WorkspaceStyle.BODY.deriveFont(Font.BOLD), WorkspaceStyle.INK);
            JPanel header = new JPanel(new BorderLayout(0, 6));
            header.setOpaque(false);
            header.add(name, BorderLayout.NORTH);
            header.add(selector, BorderLayout.CENTER);
            panel.add(header, BorderLayout.NORTH);
            selector.getAccessibleContext().setAccessibleName(title + " file");
            text.getAccessibleContext().setAccessibleName(title + " source code");
            text.setEditable(false);
            text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
            text.setForeground(WorkspaceStyle.INK);
            text.setBackground(WorkspaceStyle.WHITE);
            text.setBorder(BorderFactory.createEmptyBorder(9, 10, 9, 10));
            text.setTabSize(4);
            panel.add(WorkspaceStyle.scroll(text), BorderLayout.CENTER);
        }

        void setFiles(List<SourceFile> files, String label, String fallback) {
            name.setText(label.isBlank() ? fallback : label);
            selector.removeAllItems();
            for (SourceFile file : files) {
                selector.addItem(new FileChoice(file));
            }
            selector.setEnabled(!files.isEmpty());
        }

        SourceFile selectedFile() {
            FileChoice selected = (FileChoice) selector.getSelectedItem();
            return selected == null ? null : selected.file();
        }

        void showFile(SourceFile file) {
            text.getHighlighter().removeAllHighlights();
            text.setText(file == null ? "" : file.content());
            text.setCaretPosition(0);
        }
    }

    private record FileChoice(SourceFile file) {
        @Override
        public String toString() {
            return file.relativePath();
        }
    }
}
