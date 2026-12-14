package com.plagiarism.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.border.Border;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;

final class WorkspaceStyle {
    static final Color CANVAS = new Color(0xF3F6FA);
    static final Color WHITE = Color.WHITE;
    static final Color INK = new Color(0x172538);
    static final Color MUTED = new Color(0x4B5D73);
    static final Color LINE = new Color(0xD5DFEA);
    static final Color TEAL = new Color(0x116C62);
    static final Color WASH = new Color(0xE0F4EE);
    static final Color ERROR = new Color(0x9D263C);
    static final Font BODY = new Font(Font.SANS_SERIF, Font.PLAIN, 14);

    private WorkspaceStyle() {}

    static JLabel label(String text, Font font, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(font);
        label.setForeground(color);
        return label;
    }

    static JButton button(String text, boolean primary) {
        JButton button = new JButton(text);
        button.setFont(BODY.deriveFont(Font.BOLD, 13f));
        button.setBackground(primary ? TEAL : WHITE);
        button.setForeground(primary ? WHITE : INK);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(primary ? TEAL : LINE),
                BorderFactory.createEmptyBorder(7, 13, 7, 13)));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    static JPanel card(int inset) {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(WHITE);
        Border edge = BorderFactory.createLineBorder(LINE);
        panel.setBorder(BorderFactory.createCompoundBorder(edge,
                BorderFactory.createEmptyBorder(inset, inset, inset, inset)));
        return panel;
    }

    static JScrollPane scroll(java.awt.Component view) {
        JScrollPane scroll = new JScrollPane(view);
        scroll.setBorder(BorderFactory.createLineBorder(LINE));
        scroll.getViewport().setBackground(WHITE);
        return scroll;
    }
}
