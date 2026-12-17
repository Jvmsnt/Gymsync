package swing;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.*;

@SuppressWarnings("serial")
public final class SwingUi {
    private SwingUi() {}

    public static boolean darkMode;
    public static Color BG_OBSIDIAN;
    public static Color BG_SURFACE;
    public static Color CARD_SURFACE;
    public static Color CARD_HIGHLIGHT;
    public static Color BORDER_SUBTLE;
    public static Color INPUT_BG;
    public static Color TEXT_PRIMARY;
    public static Color TEXT_SECONDARY;
    public static Color TEXT_MUTED;
    public static Color NEON_EMERALD;
    public static Color CYBER_CYAN;
    public static Color ELECTRIC_INDIGO;
    public static Color VIOLET_GLOW;
    public static Color CORAL_RED;
    public static Color AMBER_GOLD;
    public static Color TABLE_EVEN_ROW;
    public static Color TABLE_ALT_ROW;
    public static Color TABLE_SELECT;
    public static Color TABLE_SELECT_FG;

    static {
        setPalette(false);
    }

    private static void setPalette(boolean dark) {
        darkMode = dark;
        BG_OBSIDIAN = dark ? new Color(13, 17, 23) : new Color(248, 250, 252);
        BG_SURFACE = dark ? new Color(22, 27, 34) : new Color(255, 255, 255);
        CARD_SURFACE = dark ? new Color(22, 27, 34) : new Color(255, 255, 255);
        CARD_HIGHLIGHT = dark ? new Color(33, 38, 45) : new Color(241, 245, 249);
        BORDER_SUBTLE = dark ? new Color(48, 54, 61) : new Color(226, 232, 240);
        INPUT_BG = dark ? new Color(13, 17, 23) : new Color(255, 255, 255);
        TEXT_PRIMARY = dark ? new Color(240, 246, 252) : new Color(15, 23, 42);
        TEXT_SECONDARY = dark ? new Color(139, 148, 158) : new Color(71, 85, 105);
        TEXT_MUTED = dark ? new Color(110, 118, 129) : new Color(100, 116, 139);
        NEON_EMERALD = dark ? new Color(16, 185, 129) : new Color(5, 150, 105);
        CYBER_CYAN = dark ? new Color(20, 184, 166) : new Color(13, 148, 136);
        ELECTRIC_INDIGO = dark ? new Color(56, 139, 253) : new Color(37, 99, 235);
        VIOLET_GLOW = dark ? new Color(139, 148, 158) : new Color(100, 116, 139);
        CORAL_RED = dark ? new Color(248, 81, 73) : new Color(225, 29, 72);
        AMBER_GOLD = dark ? new Color(210, 153, 34) : new Color(217, 119, 6);
        TABLE_EVEN_ROW = dark ? new Color(13, 17, 23) : new Color(255, 255, 255);
        TABLE_ALT_ROW = dark ? new Color(22, 27, 34) : new Color(248, 250, 252);
        TABLE_SELECT = dark ? new Color(19, 47, 38) : new Color(236, 253, 245);
        TABLE_SELECT_FG = dark ? new Color(236, 253, 245) : new Color(6, 95, 70);
    }

    public static void installLookAndFeel(boolean dark) {
        setPalette(dark);
        try {
            String[] candidates = dark
                    ? new String[]{
                        "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatGitHubDarkIJTheme",
                        "com.formdev.flatlaf.FlatDarkLaf"
                    }
                    : new String[]{
                        "com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatGitHubIJTheme",
                        "com.formdev.flatlaf.FlatLightLaf"
                    };
            boolean loaded = false;
            for (String cls : candidates) {
                try {
                    Object ok = Class.forName(cls).getMethod("setup").invoke(null);
                    if (Boolean.TRUE.equals(ok)) {
                        loaded = true;
                        break;
                    }
                } catch (ReflectiveOperationException ignored) {}
            }
            if (!loaded) {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } else {
                UIManager.put("Component.arc", 8);
                UIManager.put("Button.arc", 8);
                UIManager.put("TextComponent.arc", 8);
                UIManager.put("ProgressBar.arc", 999);
                UIManager.put("Component.focusWidth", 1);
                UIManager.put("Component.focusColor", NEON_EMERALD);
                UIManager.put("Component.focusedBorderColor", NEON_EMERALD);
                UIManager.put("Component.borderColor", BORDER_SUBTLE);
                UIManager.put("ScrollBar.width", 10);
                UIManager.put("ScrollBar.showButtons", false);
                UIManager.put("ScrollBar.thumbArc", 999);
                UIManager.put("ScrollBar.track", BG_OBSIDIAN);
                UIManager.put("ScrollBar.thumb", BORDER_SUBTLE);
                UIManager.put("Table.showHorizontalLines", true);
                UIManager.put("Table.showVerticalLines", false);
                UIManager.put("Table.gridColor", BORDER_SUBTLE);
                UIManager.put("Table.selectionBackground", TABLE_SELECT);
                UIManager.put("Table.selectionForeground", TABLE_SELECT_FG);
                UIManager.put("SplitPane.dividerSize", 6);
                UIManager.put("SplitPaneDivider.gripDotCount", 0);
            }
            UIManager.put("Panel.background", BG_OBSIDIAN);
            UIManager.put("OptionPane.background", CARD_SURFACE);
            UIManager.put("OptionPane.messageForeground", TEXT_PRIMARY);
            UIManager.put("Label.foreground", TEXT_PRIMARY);
        } catch (Exception ex) {
            System.err.println("[UI] LookAndFeel setup warning: " + ex.getMessage());
        }
    }

    public static String hex(Color c) {
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }


    public static JPanel tabPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 14));
        panel.setBackground(BG_OBSIDIAN);
        panel.setBorder(new EmptyBorder(16, 20, 16, 20));
        return panel;
    }

    public static JPanel transparentPanel(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    public static JLabel label(String text, int style, int size, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("SansSerif", style, size));
        label.setForeground(color);
        return label;
    }

    public static void onSearchChange(JTextField field, Runnable refresh) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refresh.run(); }
            @Override public void removeUpdate(DocumentEvent e) { refresh.run(); }
            @Override public void changedUpdate(DocumentEvent e) { refresh.run(); }
        });
    }

    public static JPanel createCardPanel(LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setBackground(CARD_SURFACE);
        p.setBorder(new LineBorder(BORDER_SUBTLE, 1, true));
        p.putClientProperty("FlatLaf.style",
                "background: " + hex(CARD_SURFACE) + "; border: 1,1,1,1," + hex(BORDER_SUBTLE) + ",1,10");
        return p;
    }

    public static JButton actionButton(String text, VectorIcon.Kind icon, Color iconColor, Color foreground, Color background) {
        JButton button = new JButton(text);
        if (icon != null) {
            button.setIcon(new VectorIcon(icon, 14, iconColor));
            button.setIconTextGap(7);
        }
        button.setFont(new Font("SansSerif", Font.BOLD, 12));
        button.setForeground(foreground);
        button.setBackground(background);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    public static JButton createPrimaryButton(String text, VectorIcon.Kind iconKind) {
        JButton b = actionButton(text, iconKind, Color.WHITE, Color.WHITE, NEON_EMERALD);
        b.putClientProperty("FlatLaf.style",
                "background: " + hex(NEON_EMERALD) + "; foreground: #ffffff; " +
                "hoverBackground: " + hex(NEON_EMERALD.darker()) + "; " +
                "pressedBackground: " + hex(NEON_EMERALD.darker().darker()) + "; " +
                "borderWidth: 0; arc: 8; margin: 7,14,7,14");
        return b;
    }

    public static JButton createSecondaryButton(String text, VectorIcon.Kind iconKind, Color iconColor) {
        return outlinedButton(text, iconKind, iconColor != null ? iconColor : TEXT_SECONDARY, TEXT_PRIMARY, CARD_HIGHLIGHT);
    }

    public static JButton createDangerButton(String text, VectorIcon.Kind iconKind) {
        Color hover = darkMode ? new Color(60, 24, 30) : new Color(255, 241, 242);
        return outlinedButton(text, iconKind, CORAL_RED, CORAL_RED, hover);
    }

    public static JButton outlinedButton(String text, VectorIcon.Kind icon, Color iconColor, Color foreground, Color hover) {
        JButton button = actionButton(text, icon, iconColor, foreground, CARD_SURFACE);
        button.putClientProperty("FlatLaf.style",
                "background: " + hex(CARD_SURFACE) + "; foreground: " + hex(foreground) + "; " +
                "hoverBackground: " + hex(hover) + "; " +
                "borderColor: " + hex(BORDER_SUBTLE) + "; borderWidth: 1; arc: 8; margin: 7,12,7,12");
        return button;
    }

    public static JToggleButton createFilterPill(String text, boolean selected) {
        JToggleButton tb = new JToggleButton(text, selected);
        tb.setFont(new Font("SansSerif", Font.BOLD, 12));
        tb.setFocusPainted(false);
        tb.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        tb.putClientProperty("FlatLaf.style",
                "background: " + hex(CARD_HIGHLIGHT) + "; foreground: " + hex(TEXT_SECONDARY) + "; " +
                "selectedBackground: " + hex(TEXT_PRIMARY) + "; selectedForeground: " + hex(BG_SURFACE) + "; " +
                "borderWidth: 0; arc: 8; margin: 5,11,5,11");
        return tb;
    }

    public static JTextField createStyledTextField(String text) {
        JTextField tf = new JTextField(text);
        tf.setFont(new Font("SansSerif", Font.PLAIN, 13));
        tf.putClientProperty("FlatLaf.style", "arc: 8; margin: 6,10,6,10");
        return tf;
    }

    public static JPasswordField createStyledPasswordField() {
        JPasswordField pf = new JPasswordField();
        pf.setFont(new Font("SansSerif", Font.PLAIN, 13));
        pf.putClientProperty("FlatLaf.style", "arc: 8; margin: 6,10,6,10; showRevealButton: true");
        return pf;
    }

    public static <T> JComboBox<T> createStyledComboBox(T[] items) {
        JComboBox<T> cb = new JComboBox<>(items);
        cb.setFont(new Font("SansSerif", Font.PLAIN, 13));
        cb.putClientProperty("FlatLaf.style", "arc: 8");
        return cb;
    }

    public static JScrollPane wrapTableScrollPane(JTable table) {
        JScrollPane sp = new JScrollPane(table);
        sp.setBorder(new LineBorder(BORDER_SUBTLE, 1, true));
        sp.getViewport().setBackground(TABLE_EVEN_ROW);
        return sp;
    }

    public static DefaultTableModel readOnlyModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    public static JTable styledTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setRowHeight(40);
        table.setFont(new Font("SansSerif", Font.PLAIN, 13));
        table.setForeground(TEXT_PRIMARY);
        table.setBackground(TABLE_EVEN_ROW);
        table.setSelectionBackground(TABLE_SELECT);
        table.setSelectionForeground(TABLE_SELECT_FG);
        table.setGridColor(BORDER_SUBTLE);
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setFillsViewportHeight(true);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.getTableHeader().setPreferredSize(new Dimension(0, 38));
        table.getTableHeader().setReorderingAllowed(false);

        DefaultTableCellRenderer headerRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value,
                                                           boolean isSelected, boolean hasFocus, int row, int col) {
                JLabel lbl = (JLabel) super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, col);
                lbl.setBackground(darkMode ? new Color(22, 27, 34) : new Color(248, 250, 252));
                lbl.setForeground(TEXT_MUTED);
                lbl.setFont(new Font("SansSerif", Font.BOLD, 11));
                lbl.setBorder(new CompoundBorder(
                        new MatteBorder(0, 0, 1, 0, BORDER_SUBTLE),
                        new EmptyBorder(6, 12, 6, 12)
                ));
                lbl.setOpaque(true);
                return lbl;
            }
        };
        table.getTableHeader().setDefaultRenderer(headerRenderer);

        DefaultTableCellRenderer rowRenderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value,
                                                           boolean isSelected, boolean hasFocus, int row, int col) {
                JLabel lbl = (JLabel) super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, col);
                lbl.setBorder(new EmptyBorder(0, 12, 0, 12));
                if (isSelected) {
                    lbl.setBackground(TABLE_SELECT);
                    lbl.setForeground(TABLE_SELECT_FG);
                } else {
                    lbl.setBackground(row % 2 == 0 ? TABLE_EVEN_ROW : TABLE_ALT_ROW);
                    lbl.setForeground(TEXT_PRIMARY);
                }
                return lbl;
            }
        };
        table.setDefaultRenderer(Object.class, rowRenderer);
        table.setDefaultRenderer(Integer.class, rowRenderer);
        return table;
    }

    public static JPanel createKpiStatCard(String label, String value, String subtext, Color accent, VectorIcon.Kind iconKind) {
        JPanel card = createCardPanel(new BorderLayout(10, 6));
        card.setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel topRow = transparentPanel(new BorderLayout());
        JLabel lbl = label(label, Font.BOLD, 11, TEXT_MUTED);

        JLabel iconBox = new JLabel(new VectorIcon(iconKind, 15, accent));
        topRow.add(lbl, BorderLayout.WEST);
        topRow.add(iconBox, BorderLayout.EAST);

        JLabel valLbl = label(value, Font.BOLD, 26, TEXT_PRIMARY);

        JLabel subLbl = label(subtext, Font.PLAIN, 12, TEXT_SECONDARY);

        card.add(topRow, BorderLayout.NORTH);
        card.add(valLbl, BorderLayout.CENTER);
        card.add(subLbl, BorderLayout.SOUTH);
        return card;
    }

    /**
     * 2D vector icons drawn with Graphics2D.
     */
    public static class VectorIcon implements Icon {
        public enum Kind { USERS, CHART, DUMBBELL, SHIELD, BELL, SEARCH, PLUS, REFRESH, EDIT, TRASH, DOWNLOAD, LOGOUT, SUN, MOON, CHECK }

        private final Kind kind;
        private final int size;
        private final Color color;

        public VectorIcon(Kind kind, int size, Color color) {
            this.kind = kind;
            this.size = size;
            this.color = color;
        }

        public static Kind forTab(String label) {
            String s = label != null ? label.toLowerCase(Locale.ROOT) : "";
            if (s.contains("analytics") || s.contains("report")) return Kind.CHART;
            if (s.contains("exercise") || s.contains("workout")) return Kind.DUMBBELL;
            if (s.contains("account") || s.contains("staff") || s.contains("admin")) return Kind.SHIELD;
            if (s.contains("alert") || s.contains("expiry")) return Kind.BELL;
            return Kind.USERS;
        }

        @Override public int getIconWidth() { return size; }
        @Override public int getIconHeight() { return size; }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.translate(x, y);
            g2.scale(size / 16.0, size / 16.0);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

            switch (kind) {
                case USERS:
                    g2.drawOval(3, 2, 5, 5);
                    g2.drawArc(1, 9, 9, 6, 0, 180);
                    g2.drawArc(9, 3, 4, 4, -90, 180);
                    g2.drawArc(10, 9, 5, 5, 0, 90);
                    break;
                case CHART:
                    g2.drawLine(2, 14, 14, 14);
                    g2.drawRect(3, 8, 2, 6);
                    g2.drawRect(7, 5, 2, 9);
                    g2.drawRect(11, 2, 2, 12);
                    break;
                case DUMBBELL:
                    g2.drawLine(4, 8, 12, 8);
                    g2.drawRoundRect(2, 4, 2, 8, 1, 1);
                    g2.drawRoundRect(12, 4, 2, 8, 1, 1);
                    g2.drawLine(1, 6, 1, 10);
                    g2.drawLine(15, 6, 15, 10);
                    break;
                case SHIELD:
                    java.awt.geom.Path2D sp = new java.awt.geom.Path2D.Double();
                    sp.moveTo(8, 1.5);
                    sp.lineTo(13.5, 3.8);
                    sp.lineTo(13.5, 8.2);
                    sp.curveTo(13.5, 11.5, 10.8, 13.5, 8, 14.5);
                    sp.curveTo(5.2, 13.5, 2.5, 11.5, 2.5, 8.2);
                    sp.lineTo(2.5, 3.8);
                    sp.closePath();
                    g2.draw(sp);
                    break;
                case BELL:
                    g2.drawArc(4, 2, 8, 9, 0, 180);
                    g2.drawLine(4, 6, 3, 11);
                    g2.drawLine(12, 6, 13, 11);
                    g2.drawLine(2, 11, 14, 11);
                    g2.draw(new java.awt.geom.Arc2D.Double(6.5, 12, 3, 2, 180, 180, java.awt.geom.Arc2D.OPEN));
                    break;
                case SEARCH:
                    g2.drawOval(2, 2, 9, 9);
                    g2.drawLine(10, 10, 14, 14);
                    break;
                case PLUS:
                    g2.drawLine(8, 3, 8, 13);
                    g2.drawLine(3, 8, 13, 8);
                    break;
                case REFRESH:
                    g2.draw(new java.awt.geom.Arc2D.Double(2.5, 2.5, 11, 11, 35, 290, java.awt.geom.Arc2D.OPEN));
                    g2.draw(new java.awt.geom.Line2D.Double(13.5, 2.5, 13.5, 6));
                    g2.draw(new java.awt.geom.Line2D.Double(10, 6, 13.5, 6));
                    break;
                case EDIT:
                    g2.draw(new java.awt.geom.Line2D.Double(10.5, 2.5, 13.5, 5.5));
                    g2.draw(new java.awt.geom.Line2D.Double(4, 12, 13.5, 2.5));
                    g2.draw(new java.awt.geom.Line2D.Double(2.5, 13.5, 4, 12));
                    g2.draw(new java.awt.geom.Line2D.Double(2.5, 13.5, 6, 13));
                    break;
                case TRASH:
                    g2.draw(new java.awt.geom.Line2D.Double(2.5, 4, 13.5, 4));
                    g2.drawLine(6, 2, 10, 2);
                    g2.drawRect(4, 4, 8, 10);
                    g2.draw(new java.awt.geom.Line2D.Double(6.5, 7, 6.5, 11));
                    g2.draw(new java.awt.geom.Line2D.Double(9.5, 7, 9.5, 11));
                    break;
                case DOWNLOAD:
                    g2.drawLine(8, 2, 8, 10);
                    g2.draw(new java.awt.geom.Line2D.Double(5, 7.5, 8, 10.5));
                    g2.draw(new java.awt.geom.Line2D.Double(11, 7.5, 8, 10.5));
                    g2.draw(new java.awt.geom.Line2D.Double(2.5, 13.5, 13.5, 13.5));
                    break;
                case LOGOUT:
                    g2.draw(new java.awt.geom.Line2D.Double(6, 2.5, 2.5, 2.5));
                    g2.draw(new java.awt.geom.Line2D.Double(2.5, 2.5, 2.5, 13.5));
                    g2.draw(new java.awt.geom.Line2D.Double(2.5, 13.5, 6, 13.5));
                    g2.draw(new java.awt.geom.Line2D.Double(6.5, 8, 13.5, 8));
                    g2.draw(new java.awt.geom.Line2D.Double(10.5, 5, 13.5, 8));
                    g2.draw(new java.awt.geom.Line2D.Double(10.5, 11, 13.5, 8));
                    break;
                case SUN:
                    g2.drawOval(5, 5, 6, 6);
                    g2.drawLine(8, 1, 8, 3);
                    g2.drawLine(8, 13, 8, 15);
                    g2.drawLine(1, 8, 3, 8);
                    g2.drawLine(13, 8, 15, 8);
                    break;
                case MOON:
                    g2.drawArc(3, 2, 10, 12, 70, 210);
                    g2.drawArc(6, 3, 7, 10, 100, 150);
                    break;
                case CHECK:
                    g2.draw(new java.awt.geom.Line2D.Double(3, 8.5, 6.5, 12));
                    g2.draw(new java.awt.geom.Line2D.Double(6.5, 12, 13, 4.5));
                    break;
            }
            g2.dispose();
        }
    }

    private record Badge(String text, Color ink, Color fill) {}

    private abstract static class BadgeRenderer extends JLabel implements javax.swing.table.TableCellRenderer {
        private final int inset;
        private final int arc;
        private Color fill;

        BadgeRenderer(int alignment, int inset, int arc) {
            super("", alignment);
            this.inset = inset;
            this.arc = arc;
            setFont(new Font("SansSerif", Font.BOLD, 11));
        }

        abstract Badge badge(String text);

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focus, int row, int column) {
            Badge style = badge(Objects.toString(value, ""));
            setText(style.text());
            setForeground(style.ink());
            fill = style.fill();
            setBackground(selected ? TABLE_SELECT : (row % 2 == 0 ? TABLE_EVEN_ROW : TABLE_ALT_ROW));
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D brush = (Graphics2D) g.create();
            brush.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            brush.setColor(getBackground());
            brush.fillRect(0, 0, getWidth(), getHeight());
            brush.setColor(fill);
            brush.fillRoundRect(inset, 7, getWidth() - 2 * inset, getHeight() - 14, arc, arc);
            brush.dispose();
            super.paintComponent(g);
        }
    }

    public static final class StatusBadgeRenderer extends BadgeRenderer {
        public StatusBadgeRenderer() { super(CENTER, 10, 12); }

        @Override
        Badge badge(String text) {
            String status = text.toLowerCase(Locale.ROOT);
            return switch (status) {
                case "active", "inside" -> new Badge(status.equals("active") ? "Active" : "Inside", NEON_EMERALD,
                        darkMode ? new Color(16, 185, 129, 36) : new Color(236, 253, 245));
                case "upgraded" -> new Badge("Upgraded", ELECTRIC_INDIGO,
                        darkMode ? new Color(59, 130, 246, 38) : new Color(239, 246, 255));
                case "checked out" -> new Badge("Checked Out", TEXT_SECONDARY, CARD_HIGHLIGHT);
                default -> status.contains("expiring")
                        ? new Badge("Expiring", AMBER_GOLD, darkMode ? new Color(245, 158, 11, 38) : new Color(254, 243, 199))
                        : new Badge("Expired", CORAL_RED, darkMode ? new Color(244, 63, 94, 38) : new Color(255, 241, 242));
            };
        }
    }

    public static final class MachineBadgeRenderer extends BadgeRenderer {
        public MachineBadgeRenderer() {
            super(LEFT, 6, 10);
            setBorder(new EmptyBorder(0, 14, 0, 12));
        }

        @Override
        Badge badge(String text) {
            String label = text.replace("⚙ ", "").replace("✓ ", "");
            return text.toLowerCase(Locale.ROOT).contains("machine") || text.startsWith("⚙")
                    ? new Badge(label, ELECTRIC_INDIGO, darkMode ? new Color(56, 139, 253, 30) : new Color(239, 246, 255))
                    : new Badge(label, NEON_EMERALD, darkMode ? new Color(16, 185, 129, 30) : new Color(236, 253, 245));
        }
    }
}
