package com.plagiarism.ui;

import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.Submission;
import javafx.animation.PauseTransition;
import javafx.concurrent.Task;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

final class FxSimilarityGraph extends Pane {
    private static final double PADDING = 30;
    private final Canvas surface = new Canvas();
    private final Label empty = FxWorkspace.label("Run an analysis to display the similarity graph.", "muted");
    private final Tooltip tooltip = new Tooltip();
    private final PauseTransition updateDelay = new PauseTransition(Duration.millis(100));

    private List<String> labels = List.of();
    private List<Edge> edges = List.of();
    private List<ForceDirectedLayout.Point> points = List.of();
    private Task<List<ForceDirectedLayout.Point>> pending;
    private ComparisonResult selected;

    FxSimilarityGraph(Consumer<ComparisonResult> open) {
        getStyleClass().add("graph");
        setMinSize(300, 235);
        setPrefSize(680, 400);
        setFocusTraversable(true);
        setAccessibleText("Similarity graph. Select a line or open a comparison from Results.");
        getChildren().addAll(surface, empty);
        updateDelay.setOnFinished(event -> simulate());
        Tooltip.install(surface, tooltip);
        tooltip.setShowDelay(Duration.ZERO);
        surface.setOnMouseClicked(event -> {
            Edge edge = edgeAt(event.getX(), event.getY());
            if (edge != null) {
                open.accept(edge.result());
            }
        });
        surface.setOnMouseMoved(event -> {
            if (edges.size() <= 5000) {
                Edge edge = edgeAt(event.getX(), event.getY());
                tooltip.setText(edge == null ? "" : describe(edge));
            }
        });
        setOnKeyPressed(event -> {
            if (selected != null && event.getCode() == KeyCode.ENTER) {
                open.accept(selected);
                event.consume();
            }
        });
    }

    void showResults(List<ComparisonResult> all, List<ComparisonResult> visible, Function<Submission, String> name) {
        updateDelay.stop();
        if (pending != null) {
            pending.cancel();
            pending = null;
        }
        Map<Long, Integer> ids = new LinkedHashMap<>();
        List<String> names = new ArrayList<>();
        for (ComparisonResult pair : all) {
            addVertex(pair.submissionA(), name, ids, names);
            addVertex(pair.submissionB(), name, ids, names);
        }
        List<Edge> nextEdges = new ArrayList<>();
        for (ComparisonResult pair : visible) {
            if (pair.similarity() > 0) {
                nextEdges.add(new Edge(pair, ids.get(pair.submissionA().id()), ids.get(pair.submissionB().id())));
            }
        }

        if (!labels.equals(names)) {
            points = List.of();
        }
        labels = List.copyOf(names);
        edges = List.copyOf(nextEdges);
        selected = null;
        empty.setText(labels.isEmpty() ? "Run an analysis to display the similarity graph." : "Arranging the similarity graph…");
        empty.setVisible(points.isEmpty());
        requestLayout();
        redraw();
        if (!labels.isEmpty()) {
            updateDelay.playFromStart();
        }
    }

    private void addVertex(Submission submission, Function<Submission, String> name, Map<Long, Integer> ids,
                           List<String> names) {
        ids.computeIfAbsent(submission.id(), ignored -> {
            names.add(name.apply(submission));
            return names.size() - 1;
        });
    }

    private void simulate() {
        int size = labels.size();
        List<Edge> current = edges;
        Task<List<ForceDirectedLayout.Point>> task = new Task<>() {
            @Override
            protected List<ForceDirectedLayout.Point> call() {
                var links = current.stream().map(edge -> new ForceDirectedLayout.Link(edge.from(), edge.to(),
                        0.35 + 0.65 * edge.result().similarity() / 100)).toList();
                return ForceDirectedLayout.place(size, links, this::isCancelled);
            }
        };
        pending = task;
        task.setOnSucceeded(event -> {
            if (pending == task) {
                pending = null;
                points = task.getValue();
                empty.setVisible(false);
                redraw();
            }
        });
        task.setOnFailed(event -> {
            if (pending == task) {
                pending = null;
                empty.setText("Graph unavailable. Open comparisons from Results.");
                empty.setVisible(true);
                requestLayout();
            }
        });
        FxWorkspace.start(task, "plagiarism-graph-layout");
    }

    void select(ComparisonResult pair) {
        selected = pair;
        redraw();
    }

    @Override
    protected void layoutChildren() {
        surface.setWidth(getWidth());
        surface.setHeight(getHeight());
        empty.autosize();
        empty.relocate(Math.max(8, (getWidth() - empty.getWidth()) / 2),
                (getHeight() - empty.getHeight()) / 2);
        redraw();
    }

    private void redraw() {
        var graphics = surface.getGraphicsContext2D();
        graphics.clearRect(0, 0, surface.getWidth(), surface.getHeight());
        if (points.size() != labels.size() || points.isEmpty()) {
            return;
        }
        Edge active = null;
        graphics.setStroke(Color.rgb(161, 149, 234, edges.size() > 2500 ? 0.10 : 0.55));
        graphics.setLineWidth(edges.size() > 2500 ? 0.65 : 1.25);
        for (Edge link : edges) {
            if (selected != null && link.result().id() == selected.id()) {
                active = link;
            } else {
                drawLink(link);
            }
        }
        if (active != null) {
            graphics.setStroke(Color.web("#EEE8FF"));
            graphics.setLineWidth(2.5);
            drawLink(active);
        }

        graphics.setTextAlign(TextAlignment.CENTER);
        graphics.setTextBaseline(VPos.TOP);
        for (int index = 0; index < labels.size(); index++) {
            boolean focused = active != null && (active.from() == index || active.to() == index);
            double radius = focused ? 6 : labels.size() > 80 ? 2.8 : 4.5;
            var point = points.get(index);
            double x = toX(point);
            double y = toY(point);
            graphics.setFill(focused ? Color.WHITE : Color.web("#9883FF"));
            graphics.fillOval(x - radius, y - radius, radius * 2, radius * 2);
            if (labels.size() <= 25 || focused) {
                graphics.setFill(Color.web("#EDE8FF"));
                graphics.fillText(labels.get(index), x, y + 8, Math.max(85, getWidth() / 3));
            }
        }
    }

    private void drawLink(Edge edge) {
        var a = points.get(edge.from());
        var b = points.get(edge.to());
        surface.getGraphicsContext2D().strokeLine(toX(a), toY(a), toX(b), toY(b));
    }

    private Edge edgeAt(double mouseX, double mouseY) {
        if (points.size() != labels.size() || points.isEmpty()) {
            return null;
        }
        Edge best = null;
        double nearest = 36;
        for (Edge edge : edges) {
            var a = points.get(edge.from());
            var b = points.get(edge.to());
            double x = toX(a);
            double y = toY(a);
            double dx = toX(b) - x;
            double dy = toY(b) - y;
            double length = dx * dx + dy * dy;
            double projection = length == 0 ? 0 : ((mouseX - x) * dx + (mouseY - y) * dy) / length;
            projection = Math.max(0, Math.min(1, projection));
            double differenceX = mouseX - (x + projection * dx);
            double differenceY = mouseY - (y + projection * dy);
            double distance = differenceX * differenceX + differenceY * differenceY;
            if (distance < nearest || (distance == nearest && best != null
                    && edge.result().similarity() > best.result().similarity())) {
                nearest = distance;
                best = edge;
            }
        }
        return best;
    }

    private double toX(ForceDirectedLayout.Point point) {
        return PADDING + point.x() * Math.max(0, surface.getWidth() - 2 * PADDING);
    }

    private double toY(ForceDirectedLayout.Point point) {
        return PADDING + point.y() * Math.max(0, surface.getHeight() - 2 * PADDING);
    }

    private String describe(Edge edge) {
        return String.format(java.util.Locale.ROOT, "%s and %s · %.2f%%",
                labels.get(edge.from()), labels.get(edge.to()), edge.result().similarity());
    }

    private record Edge(ComparisonResult result, int from, int to) {}
}
