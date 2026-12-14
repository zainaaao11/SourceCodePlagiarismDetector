package com.plagiarism.ui;

import com.plagiarism.domain.ComparisonResult;
import com.plagiarism.domain.Submission;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

@SuppressWarnings("serial")
final class SimilarityGraph extends JPanel {
    private static final int NODE_RADIUS = 9;
    private static final int LABEL_WIDTH = 144;
    private final Map<Long, Submission> nodes = new LinkedHashMap<>();
    private List<ComparisonResult> edges = List.of();
    private Function<Submission, String> names = submission -> "#" + submission.id();
    private long selectedId;

    SimilarityGraph(Consumer<ComparisonResult> onSelect) {
        setBackground(WorkspaceStyle.WHITE);
        setToolTipText("");
        getAccessibleContext().setAccessibleName("Similarity graph");
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                ComparisonResult edge = nearbyEdge(event);
                if (edge != null) {
                    onSelect.accept(edge);
                }
            }
        });
    }

    void showResults(List<ComparisonResult> all, List<ComparisonResult> visible, Function<Submission, String> names) {
        nodes.clear();
        for (ComparisonResult result : all) {
            nodes.putIfAbsent(result.submissionA().id(), result.submissionA());
            nodes.putIfAbsent(result.submissionB().id(), result.submissionB());
        }
        this.names = names;
        this.edges = visible.stream().filter(result -> result.similarity() > 0).toList();
        int side = (int) Math.ceil(nodes.size() * 60 / Math.PI);
        setPreferredSize(new Dimension(Math.max(560, side + 2 * LABEL_WIDTH), Math.max(320, side + 110)));
        revalidate();
        repaint();
    }

    void select(long resultId) {
        selectedId = resultId;
        repaint();
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        Map<Long, Point2D.Double> positions = positions();
        for (Map.Entry<Long, Point2D.Double> node : positions.entrySet()) {
            if (node.getValue().distance(event.getPoint()) <= NODE_RADIUS + 3) {
                return names.apply(nodes.get(node.getKey()));
            }
        }
        ComparisonResult edge = nearbyEdge(event);
        return edge == null ? null : names.apply(edge.submissionA()) + " ↔ " + names.apply(edge.submissionB())
                + " · " + percentage(edge);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            canvas.setFont(WorkspaceStyle.BODY.deriveFont(12f));
            if (nodes.isEmpty()) {
                canvas.setColor(WorkspaceStyle.MUTED);
                canvas.drawString("Run an analysis with at least two submissions to see the graph.", 22, 32);
                return;
            }

            Map<Long, Point2D.Double> positions = positions();
            ComparisonResult selected = null;
            for (ComparisonResult edge : edges) {
                if (edge.id() == selectedId) {
                    selected = edge;
                } else {
                    canvas.setColor(new Color(96, 128, 159, 125));
                    canvas.setStroke(new BasicStroke(0.8f + (float) edge.similarity() / 32));
                    canvas.draw(segment(edge, positions));
                }
            }
            if (selected != null) {
                canvas.setColor(WorkspaceStyle.TEAL);
                canvas.setStroke(new BasicStroke(3.5f));
                Line2D line = segment(selected, positions);
                canvas.draw(line);
                drawScore(canvas, line, percentage(selected));
            }

            for (Map.Entry<Long, Point2D.Double> node : positions.entrySet()) {
                boolean active = selected != null
                        && (selected.submissionA().id() == node.getKey() || selected.submissionB().id() == node.getKey());
                drawNode(canvas, node.getValue(), names.apply(nodes.get(node.getKey())), active);
            }
        } finally {
            canvas.dispose();
        }
    }

    private void drawScore(Graphics2D canvas, Line2D line, String score) {
        FontMetrics metrics = canvas.getFontMetrics();
        int x = (int) ((line.getX1() + line.getX2()) / 2);
        int y = (int) ((line.getY1() + line.getY2()) / 2);
        int width = metrics.stringWidth(score);
        canvas.setColor(WorkspaceStyle.WASH);
        canvas.fillRoundRect(x - width / 2 - 6, y - 11, width + 12, 22, 12, 12);
        canvas.setColor(WorkspaceStyle.TEAL);
        canvas.drawString(score, x - width / 2, y + 4);
    }

    private void drawNode(Graphics2D canvas, Point2D.Double center, String name, boolean active) {
        int x = (int) center.x;
        int y = (int) center.y;
        canvas.setColor(active ? WorkspaceStyle.TEAL : WorkspaceStyle.INK);
        canvas.fillOval(x - NODE_RADIUS, y - NODE_RADIUS, NODE_RADIUS * 2, NODE_RADIUS * 2);
        canvas.setFont(WorkspaceStyle.BODY.deriveFont(active ? Font.BOLD : Font.PLAIN, 12f));
        FontMetrics metrics = canvas.getFontMetrics();
        String label = name;
        while (metrics.stringWidth(label) > LABEL_WIDTH) {
            label = label.substring(0, label.offsetByCodePoints(label.length(), -2)) + "…";
        }
        int textX = x - metrics.stringWidth(label) / 2;
        canvas.setColor(WorkspaceStyle.WHITE);
        canvas.fillRect(textX - 3, y + NODE_RADIUS + 5, metrics.stringWidth(label) + 6, metrics.getHeight());
        canvas.setColor(WorkspaceStyle.INK);
        canvas.drawString(label, textX, y + NODE_RADIUS + 5 + metrics.getAscent());
    }

    private Map<Long, Point2D.Double> positions() {
        Map<Long, Point2D.Double> positions = new LinkedHashMap<>();
        List<Long> ids = new ArrayList<>(nodes.keySet());
        for (int i = 0; i < ids.size(); i++) {
            double offset = ids.size() == 2 ? Math.PI : -Math.PI / 2;
            double angle = offset + 2 * Math.PI * i / ids.size();
            double x = getWidth() / 2.0 + Math.cos(angle) * Math.max(0, (getWidth() - 225) / 2.0);
            double y = getHeight() / 2.0 + Math.sin(angle) * Math.max(0, (getHeight() - 115) / 2.0);
            positions.put(ids.get(i), new Point2D.Double(x, y));
        }
        return positions;
    }

    private Line2D segment(ComparisonResult edge, Map<Long, Point2D.Double> positions) {
        return new Line2D.Double(positions.get(edge.submissionA().id()), positions.get(edge.submissionB().id()));
    }

    private ComparisonResult nearbyEdge(MouseEvent event) {
        Map<Long, Point2D.Double> positions = positions();
        double limit = 8;
        ComparisonResult closest = null;
        for (ComparisonResult edge : edges) {
            double distance = segment(edge, positions).ptSegDist(event.getPoint());
            if (distance < limit) {
                limit = distance;
                closest = edge;
            }
        }
        return closest;
    }

    private String percentage(ComparisonResult edge) {
        return String.format(Locale.ROOT, "%.1f%%", edge.similarity());
    }
}
