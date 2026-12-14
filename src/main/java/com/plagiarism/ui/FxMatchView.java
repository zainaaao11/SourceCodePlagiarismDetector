package com.plagiarism.ui;

import com.plagiarism.detection.MatchBlock;
import com.plagiarism.detection.MatchLocator;
import com.plagiarism.domain.AnalysisRun;
import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.persistence.dao.JdbcWorkspaceDAO;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

final class FxMatchView extends VBox {
    private final JdbcWorkspaceDAO data;
    private final MatchLocator locator = new MatchLocator();
    private final FileView left = new FileView("Submission A");
    private final FileView right = new FileView("Submission B");
    private final Label message = FxWorkspace.label("", "muted");
    private final Button previous = FxWorkspace.button("Previous", "secondary");
    private final Button next = FxWorkspace.button("Next", "secondary");
    private AnalysisRun run;
    private ComparisonResult pair;
    private Task<List<MatchBlock>> pending;
    private List<MatchBlock> matches = List.of();
    private int activeIndex;
    private boolean updatingFiles;

    FxMatchView(JdbcWorkspaceDAO data) {
        this.data = data;
        getStyleClass().add("match-view");
        HBox toolbar = new HBox(8, message, FxWorkspace.spacer(), previous, next);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        SplitPane split = new SplitPane(left, right);
        split.setDividerPositions(0.5);
        VBox.setVgrow(split, Priority.ALWAYS);
        getChildren().addAll(toolbar, split);
        left.files.valueProperty().addListener((property, previousFile, file) -> load());
        right.files.valueProperty().addListener((property, previousFile, file) -> load());
        previous.setOnAction(event -> highlight(activeIndex - 1));
        next.setOnAction(event -> highlight(activeIndex + 1));
        load();
    }

    void showPair(AnalysisRun run, ComparisonResult pair, String nameA, String nameB) {
        if (this.run == run && this.pair == pair) {
            return;
        }
        this.run = run;
        this.pair = pair;
        updatingFiles = true;
        left.show(nameA, pair == null ? List.of() : pair.submissionA().files());
        right.show(nameB, pair == null ? List.of() : pair.submissionB().files());
        updatingFiles = false;
        load();
    }

    private void load() {
        if (updatingFiles) {
            return;
        }
        if (pending != null) {
            pending.cancel();
            pending = null;
        }
        matches = List.of();
        activeIndex = -1;
        previous.setDisable(true);
        next.setDisable(true);
        message.getStyleClass().remove("status-error");
        SourceFile a = left.source();
        SourceFile b = right.source();
        left.loadText(a);
        right.loadText(b);
        if (run == null || pair == null || a == null || b == null) {
            message.setText(pair == null ? "Select a comparison to review its source." : "Source files are required on both sides.");
            return;
        }

        AnalysisRun selectedRun = run;
        ComparisonResult selectedPair = pair;
        message.setText("Finding verified passages…");
        Task<List<MatchBlock>> task = new Task<>() {
            @Override
            protected List<MatchBlock> call() throws Exception {
                return locator.locate(a, selectedPair.submissionA().language(), b, selectedPair.submissionB().language(),
                                selectedRun, data.findSharedFileFingerprints(selectedRun.id(), a.id(), b.id()))
                        .stream().sorted(Comparator.comparingInt(FxMatchView::spanLength).reversed()
                                .thenComparingInt(MatchBlock::startOffsetA)).toList();
            }
        };
        pending = task;
        task.setOnSucceeded(event -> {
            if (pending == task) {
                pending = null;
                matches = task.getValue();
                if (matches.isEmpty()) {
                    message.setText("No verified passages in these files. Choose another file to compare.");
                } else {
                    highlight(0);
                }
            }
        });
        task.setOnFailed(event -> {
            if (pending == task) {
                pending = null;
                message.getStyleClass().add("status-error");
                message.setText("Could not highlight matches. " + FxWorkspace.errorMessage(task.getException()));
            }
        });
        FxWorkspace.start(task, "plagiarism-matching-code");
    }

    private void highlight(int index) {
        if (index < 0 || index >= matches.size()) {
            return;
        }
        activeIndex = index;
        previous.setDisable(index == 0);
        next.setDisable(index == matches.size() - 1);
        message.setText("Verified passage " + (index + 1) + " of " + matches.size());
        for (MatchBlock block : matches) {
            left.mark(block.startOffsetA(), block.endOffsetA(), "match");
            right.mark(block.startOffsetB(), block.endOffsetB(), "match");
        }
        MatchBlock current = matches.get(index);
        left.mark(current.startOffsetA(), current.endOffsetA(), "active-match");
        right.mark(current.startOffsetB(), current.endOffsetB(), "active-match");
        left.reveal(current.startOffsetA());
        right.reveal(current.startOffsetB());
    }

    private static int spanLength(MatchBlock block) {
        return Math.min(block.endOffsetA() - block.startOffsetA(), block.endOffsetB() - block.startOffsetB());
    }

    private static final class FileView extends VBox {
        private final String fallback;
        private final Label name = FxWorkspace.label("", "file-title");
        private final ComboBox<FileChoice> files = new ComboBox<>();
        private final CodeArea area = new CodeArea();
        private final List<Integer> removedCarriageReturns = new ArrayList<>();

        FileView(String side) {
            fallback = side;
            name.setText(side);
            files.setMaxWidth(Double.MAX_VALUE);
            files.setAccessibleText(side + " file");
            files.setDisable(true);
            area.setAccessibleText(side + " source code");
            area.setEditable(false);
            area.setParagraphGraphicFactory(LineNumberFactory.get(area));
            area.getStyleClass().add("source-code");
            VirtualizedScrollPane<CodeArea> scroll = new VirtualizedScrollPane<>(area);
            VBox.setVgrow(scroll, Priority.ALWAYS);
            setMinWidth(230);
            getStyleClass().add("file-view");
            getChildren().addAll(name, files, scroll);
        }

        void show(String title, List<SourceFile> sourceFiles) {
            name.setText(title.isBlank() ? fallback : title);
            files.getItems().setAll(sourceFiles.stream().map(FileChoice::new).toList());
            files.setDisable(sourceFiles.isEmpty());
            files.getSelectionModel().selectFirst();
        }

        SourceFile source() {
            FileChoice choice = files.getValue();
            return choice == null ? null : choice.file();
        }

        void loadText(SourceFile file) {
            String source = file == null ? "" : file.content();
            removedCarriageReturns.clear();
            for (int index = source.indexOf("\r\n"); index >= 0; index = source.indexOf("\r\n", index + 2)) {
                removedCarriageReturns.add(index);
            }
            area.replaceText(source.replace("\r\n", "\n").replace('\r', '\n'));
            area.clearStyle(0, area.getLength());
            reveal(0);
        }

        void mark(int start, int end, String style) {
            start = displayOffset(start);
            end = displayOffset(end);
            if (start >= 0 && end > start && end <= area.getLength()) {
                area.setStyleClass(start, end, style);
            }
        }

        void reveal(int offset) {
            area.moveTo(displayOffset(offset));
            area.requestFollowCaret();
        }
        // RichTextFX displays CRLF as one character while matches use the persisted source offsets.
        private int displayOffset(int sourceOffset) {
            int index = Collections.binarySearch(removedCarriageReturns, sourceOffset);
            int removedBefore = index >= 0 ? index : -index - 1;
            return sourceOffset - removedBefore;
        }
    }

    private record FileChoice(SourceFile file) {
        @Override
        public String toString() {
            return file.relativePath();
        }
    }
}
