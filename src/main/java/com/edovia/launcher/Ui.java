package com.edovia.launcher;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** The launcher's own painted controls, drawn in the server's theme. */
final class Ui {

    private Ui() {
    }

    static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g2;
    }

    /** A label with plain text, shown as it is even if it looks like HTML. */
    static JLabel label(String text, Font font, Color color) {
        JLabel l = new Text(text);
        l.setFont(Theme.covering(font, text));
        l.setForeground(color);
        return l;
    }

    /** How wide a text is, the same at every display scale. */
    static int width(Font font, String text) {
        return text == null || text.isEmpty() ? 0 : (int) Math.ceil(font.getStringBounds(text, METRICS).getWidth());
    }

    private static final java.awt.font.FontRenderContext METRICS = new java.awt.font.FontRenderContext(null, true, true);

    /**
     * One line of plain text, ending in "…" when it doesn't fit. Swing's own label measures whole
     * pixels, so on a scaled display its text can be cut off or sit off centre.
     */
    private static final class Text extends JLabel {
        private static final long serialVersionUID = 1L;

        Text(String text) {
            // A server's text is never read as HTML.
            putClientProperty("html.disable", Boolean.TRUE);
            setText(text);
        }

        @Override
        public Dimension getPreferredSize() {
            Insets in = getInsets();
            FontMetrics fm = getFontMetrics(getFont());
            return new Dimension(width(getFont(), getText()) + in.left + in.right + 1, fm.getHeight() + in.top + in.bottom);
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }

        @Override
        public Dimension getMaximumSize() {
            return isMaximumSizeSet() ? super.getMaximumSize() : getPreferredSize();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            Insets in = getInsets();
            int room = getWidth() - in.left - in.right;
            String text = getText() == null ? "" : getText();
            if (width(getFont(), text) > room) {
                while (!text.isEmpty() && width(getFont(), text + "…") > room) {
                    text = text.substring(0, text.length() - 1);
                }
                text = text.stripTrailing() + "…";
            }
            int x = in.left + (getHorizontalAlignment() == RIGHT ? room - width(getFont(), text) : 0);
            FontMetrics fm = g2.getFontMetrics(getFont());
            int height = getHeight() - in.top - in.bottom;
            g2.setFont(getFont());
            g2.setColor(getForeground());
            g2.drawString(text, x, in.top + (height - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }

    /** A label with text that wraps at a width; its line breaks are kept. */
    static JLabel paragraph(String text, int width, Font font, Color color) {
        JLabel l = new JLabel("<html><div style='width:" + width + "px'>" + escapeHtml(text.strip()).replace("\n", "<br>") + "</div></html>");
        l.setFont(Theme.covering(font, text));
        l.setForeground(color);
        return l;
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** A note for the player: an amber card with wrapped text. */
    static JPanel noticeCard(Theme theme, String text, int textWidth) {
        Color amber = new Color(0xf59e0b);
        Card card = new Card(theme, Theme.mix(amber, theme.light() ? Color.WHITE : theme.surface(), 0.86));
        card.setLayout(new java.awt.BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(11, 15, 12, 15));
        card.add(paragraph(text, textWidth, theme.body(13f, Font.PLAIN), theme.text()), java.awt.BorderLayout.CENTER);
        return card;
    }

    static JPanel clear(java.awt.LayoutManager layout) {
        JPanel p = layout == null ? new JPanel() : new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    /**
     * A card as on the website: framed with a fine inner line for Nightfall, with an accent edge at
     * the left for Arena, and rounded with a warm border for Daybreak.
     */
    static class Card extends JPanel {
        private static final long serialVersionUID = 1L;
        private final transient Theme theme;
        private Color fill;
        private boolean highlighted;

        Card(Theme theme) {
            this(theme, theme.surface());
        }

        Card(Theme theme, Color fill) {
            this.theme = theme;
            this.fill = fill;
            setOpaque(false);
        }

        void setFill(Color fill) {
            this.fill = fill;
            repaint();
        }

        void setHighlighted(boolean highlighted) {
            this.highlighted = highlighted;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            paintCard(g2, theme, fill, highlighted, getWidth(), getHeight());
            g2.dispose();
        }
    }

    /** The outline of a card. */
    static Shape cardShape(Theme theme, float w, float h) {
        float arc = theme.radius() * 2f;
        return new RoundRectangle2D.Float(0, 0, w, h, arc, arc);
    }

    static void paintCard(Graphics2D g2, Theme theme, Color fill, boolean highlighted, int w, int h) {
        g2.setColor(fill);
        g2.fill(cardShape(theme, w, h));
        paintCardEdge(g2, theme, highlighted, w, h);
    }

    /** The card's border, on its own so that a picture can go under it. */
    static void paintCardEdge(Graphics2D g2, Theme theme, boolean highlighted, int w, int h) {
        Color edge = highlighted ? Theme.mix(theme.accent(), theme.border(), 0.25) : theme.border();
        if (theme.light()) {
            float arc = theme.radius() * 2f - 2;
            g2.setColor(edge);
            g2.setStroke(new BasicStroke(2f));
            g2.draw(new RoundRectangle2D.Float(1, 1, w - 2f, h - 2f, arc, arc));
            return;
        }
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(edge);
        g2.draw(new java.awt.geom.Rectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f));
        if ("arena".equals(theme.key())) {
            g2.setColor(highlighted ? theme.accent() : Theme.mix(theme.accent(), theme.surface(), 0.35));
            g2.fillRect(0, 0, 4, h);
        } else {
            g2.setColor(new Color(255, 255, 255, 15));
            g2.draw(new java.awt.geom.Rectangle2D.Float(5.5f, 5.5f, w - 11f, h - 11f));
        }
    }

    /** Draws a picture so that it fills a box, cut off at the edges. {@code focusX} and {@code focusY} say which part stays. */
    static void cover(Graphics2D g2, java.awt.Image image, int x, int y, int w, int h, double focusX, double focusY) {
        int iw = image.getWidth(null);
        int ih = image.getHeight(null);
        double scale = Math.max((double) w / iw, (double) h / ih);
        int bw = (int) Math.ceil(iw * scale);
        int bh = (int) Math.ceil(ih * scale);
        Graphics2D part = (Graphics2D) g2.create();
        part.clipRect(x, y, w, h);
        part.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        part.drawImage(image, x - (int) ((bw - w) * focusX), y - (int) ((bh - h) * focusY), bw, bh, null);
        part.dispose();
    }

    /** Breaks a text into lines of at most {@code width} pixels. A text that needs more than {@code max} lines ends in "…". */
    static java.util.List<String> wrap(String text, FontMetrics fm, int width, int max) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (String paragraph : text.strip().split("\\R", -1)) {
            String line = "";
            for (String word : paragraph.strip().split("\\s+")) {
                String longer = line.isEmpty() ? word : line + " " + word;
                if (fm.stringWidth(longer) <= width) {
                    line = longer;
                    continue;
                }
                if (!line.isEmpty()) {
                    lines.add(line);
                }
                while (fm.stringWidth(word) > width && word.length() > 1) {
                    int fits = word.length() - 1;
                    while (fits > 1 && fm.stringWidth(word.substring(0, fits)) > width) {
                        fits--;
                    }
                    lines.add(word.substring(0, fits));
                    word = word.substring(fits);
                }
                line = word;
            }
            lines.add(line);
        }
        if (lines.size() <= max) {
            return lines;
        }
        String last = lines.get(max - 1);
        while (!last.isEmpty() && fm.stringWidth(last + "…") > width) {
            last = last.substring(0, last.length() - 1);
        }
        java.util.List<String> cut = new java.util.ArrayList<>(lines.subList(0, max - 1));
        cut.add(last.stripTrailing() + "…");
        return cut;
    }

    /** The big Play button, shaped like the website's buttons. */
    static class PlayButton extends JButton {
        private static final long serialVersionUID = 1L;
        private final transient Theme theme;
        private boolean hover;

        PlayButton(Theme theme, String text) {
            super(text);
            this.theme = theme;
            setFont(theme.display(20f));
            setForeground(theme.onAccent());
            trackFocus(this);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        @Override
        public void setText(String text) {
            super.setText(theme == null ? text : theme.heading(text));
        }

        private Shape shape(int w, int h) {
            switch (theme.button()) {
                case SLANTED:
                    int s = 14;
                    return new Polygon(new int[] {s, w, w - s, 0}, new int[] {0, 0, h, h}, 4);
                case RAISED:
                    return new RoundRectangle2D.Float(0, 0, w, h, 32, 32);
                default:
                    return new RoundRectangle2D.Float(0, 0, w, h, 4, 4);
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth();
            boolean raised = theme.button() == Theme.ButtonShape.RAISED;
            int h = getHeight() - (raised ? 4 : 0);
            boolean enabled = isEnabled();
            boolean pressed = getModel().isPressed();
            // Only ever darker than the resting colour, so the text stays readable.
            Color base = pressed ? Theme.mix(theme.fill(), Color.BLACK, 0.2)
                    : hover && enabled ? Theme.mix(theme.fill(), Color.BLACK, 0.1) : theme.fill();
            Color label = getForeground();
            if (!enabled) {
                base = Theme.mix(theme.chrome(), theme.text(), theme.light() ? 0.08 : 0.12);
                label = theme.readable(theme.muted(), base);
            }
            if (raised) {
                g2.translate(0, pressed ? 3 : 0);
                if (!pressed) {
                    g2.setColor(Theme.mix(base, Color.BLACK, enabled ? 0.3 : 0.1));
                    g2.fill(new RoundRectangle2D.Float(0, 4, w, h, 32, 32));
                }
            }
            g2.setColor(base);
            g2.fill(shape(w, h));
            if (theme.button() == Theme.ButtonShape.FRAMED) {
                g2.setColor(new Color(255, 255, 255, 64));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f, 4, 4));
            }
            if (keyboardFocus(this)) {
                g2.setColor(label);
                g2.setStroke(new BasicStroke(2f));
                g2.translate(4, 4);
                g2.draw(shape(w - 8, h - 8));
                g2.translate(-4, -4);
            }
            g2.setFont(Theme.covering(getFont(), getText()));
            g2.setColor(label);
            String text = getText();
            g2.drawString(text, (w - width(g2.getFont(), text)) / 2, baseline(g2.getFont(), h));
            g2.dispose();
        }
    }

    /** Whether a control has the focus and the player got there with the keyboard, so it should show. */
    static boolean keyboardFocus(JComponent c) {
        return c.isFocusOwner() && Boolean.TRUE.equals(c.getClientProperty("keyboard"));
    }

    /** Notes how a control gets the focus, for {@link #keyboardFocus}. */
    static void trackFocus(JComponent c) {
        c.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent e) {
                c.putClientProperty("keyboard", e.getCause().name().startsWith("TRAVERSAL"));
                c.repaint();
            }

            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                c.repaint();
            }
        });
    }

    /** Where to draw capitals so that they sit in the middle of a box, whatever the font's own spacing. */
    static int baseline(Font font, int height) {
        java.awt.font.FontRenderContext frc = new java.awt.font.FontRenderContext(null, true, true);
        double cap = font.createGlyphVector(frc, "H").getVisualBounds().getHeight();
        return (int) Math.round((height + cap) / 2);
    }

    /** A small button that looks like a link or a quiet outline button. */
    static class QuietButton extends JButton {
        private static final long serialVersionUID = 1L;
        private final transient Theme theme;
        private final boolean outline;
        private boolean hover;

        QuietButton(Theme theme, String text, boolean outline) {
            super(text);
            this.theme = theme;
            this.outline = outline;
            trackFocus(this);
            setFont(theme.body(13f, Font.BOLD));
            setForeground(theme.text());
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
            setPreferredSize(new Dimension(width(getFont(), text) + 30, 34));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int r = theme.light() ? 24 : 2;
            if (outline || hover) {
                g2.setColor(hover ? theme.raised() : theme.surface());
                g2.fill(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, r, r));
                g2.setColor(keyboardFocus(this) ? theme.text() : Theme.mix(theme.border(), theme.muted(), 0.25));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, r, r));
            }
            g2.setFont(getFont());
            g2.setColor(isEnabled() ? getForeground() : theme.muted());
            g2.drawString(getText(), (getWidth() - width(getFont(), getText())) / 2, baseline(getFont(), getHeight()));
            g2.dispose();
        }
    }

    /** A checkbox with a painted box and check in the accent colour. */
    static class Toggle extends JCheckBox {
        private static final long serialVersionUID = 1L;
        private final transient Theme theme;

        Toggle(Theme theme, String text, boolean selected) {
            super(text, selected);
            this.theme = theme;
            setOpaque(false);
            setFocusPainted(false);
            setFont(theme.body(13f, Font.PLAIN));
            setForeground(theme.text());
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setIcon(new javax.swing.Icon() {
                @Override
                public void paintIcon(java.awt.Component c, Graphics g, int x, int y) {
                    Graphics2D g2 = smooth(g);
                    int s = 18;
                    float r = Toggle.this.theme.light() ? 8 : 2;
                    Shape box = new RoundRectangle2D.Float(x, y, s - 1, s - 1, r, r);
                    if (isSelected()) {
                        g2.setColor(Toggle.this.theme.fill());
                        g2.fill(box);
                        g2.setColor(Toggle.this.theme.onAccent());
                        g2.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        Path2D check = new Path2D.Float();
                        check.moveTo(x + 4.5, y + 9);
                        check.lineTo(x + 7.5, y + 12);
                        check.lineTo(x + 13, y + 5.5);
                        g2.draw(check);
                    } else {
                        g2.setColor(Toggle.this.theme.surface());
                        g2.fill(box);
                        g2.setColor(Toggle.this.theme.muted());
                        g2.setStroke(new BasicStroke(1.4f));
                        g2.draw(box);
                    }
                    g2.dispose();
                }

                @Override
                public int getIconWidth() {
                    return 18;
                }

                @Override
                public int getIconHeight() {
                    return 18;
                }
            });
            setIconTextGap(8);
        }
    }

    /** A slim progress bar. */
    static class Progress extends JComponent {
        private static final long serialVersionUID = 1L;
        private final transient Theme theme;
        private double value;

        Progress(Theme theme) {
            this.theme = theme;
            setPreferredSize(new Dimension(100, 6));
        }

        void setValue(double fraction) {
            value = Math.max(0, Math.min(1, fraction));
            repaint();
        }

        double value() {
            return value;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int h = getHeight();
            float r = theme.light() ? h : 0;
            g2.setColor(theme.light() ? new Color(0xe9dcc4) : new Color(255, 255, 255, 40));
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), h, r, r));
            if (value > 0) {
                int w = (int) Math.max(h, getWidth() * value);
                g2.setColor(theme.accent());
                g2.fill(new RoundRectangle2D.Float(0, 0, w, h, r, r));
            }
            g2.dispose();
        }
    }

    /** The online status pill, like the website's. */
    static class StatusPill extends JComponent {
        private static final long serialVersionUID = 1L;
        private final transient Theme theme;
        private final String text;
        private final Color dot;
        private final Color tint;

        StatusPill(Theme theme, String text, Color dot) {
            this.theme = theme;
            this.text = theme.heading(text);
            this.dot = dot;
            this.tint = Theme.mix(dot, theme.light() ? Color.WHITE : theme.background(), 0.86);
            setFont(theme.body(12.5f, Font.BOLD));
            setPreferredSize(new Dimension(width(getFont(), this.text) + 37, 27));
            setMaximumSize(getPreferredSize());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int h = getHeight();
            float r = theme.light() ? h : 2;
            g2.setColor(tint);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, h - 1, r, r));
            g2.setColor(new Color(dot.getRed(), dot.getGreen(), dot.getBlue(), 90));
            g2.draw(new RoundRectangle2D.Float(0, 0, getWidth() - 1, h - 1, r, r));
            g2.setColor(dot);
            g2.fill(new Ellipse2D.Float(11, h / 2f - 3.5f, 7, 7));
            g2.setFont(getFont());
            g2.setColor(theme.readable(dot, tint));
            g2.drawString(text, 24, baseline(getFont(), h));
            g2.dispose();
        }
    }

    /** Title bar buttons, drawn as simple glyphs. */
    static class IconButton extends JButton {
        private static final long serialVersionUID = 1L;

        enum Glyph { GEAR, MINIMIZE, CLOSE, BACK }

        private final transient Theme theme;
        private final Glyph glyph;
        private boolean hover;

        IconButton(Theme theme, Glyph glyph, String tooltip) {
            this.theme = theme;
            this.glyph = glyph;
            setToolTipText(tooltip);
            setPreferredSize(new Dimension(42, 34));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(tooltip);
            trackFocus(this);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth();
            int h = getHeight();
            if (keyboardFocus(this)) {
                g2.setColor(theme.muted());
                g2.drawRoundRect(3, 3, w - 7, h - 7, 6, 6);
            }
            if (hover) {
                g2.setColor(glyph == Glyph.CLOSE ? new Color(0xdc2626) : (theme.light() ? new Color(0, 0, 0, 14) : new Color(255, 255, 255, 18)));
                g2.fillRect(0, 0, w, h);
            }
            g2.setColor(hover && glyph == Glyph.CLOSE ? Color.WHITE : theme.muted());
            g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int cx = w / 2;
            int cy = h / 2;
            switch (glyph) {
                case MINIMIZE:
                    g2.drawLine(cx - 5, cy, cx + 5, cy);
                    break;
                case CLOSE:
                    g2.drawLine(cx - 5, cy - 5, cx + 5, cy + 5);
                    g2.drawLine(cx + 5, cy - 5, cx - 5, cy + 5);
                    break;
                case BACK:
                    g2.drawLine(cx + 3, cy - 5, cx - 3, cy);
                    g2.drawLine(cx - 3, cy, cx + 3, cy + 5);
                    break;
                default:
                    java.awt.geom.Area gear = new java.awt.geom.Area(new Ellipse2D.Float(cx - 6f, cy - 6f, 12f, 12f));
                    for (int i = 0; i < 6; i++) {
                        java.awt.geom.AffineTransform t = java.awt.geom.AffineTransform.getRotateInstance(Math.PI / 3 * i, cx, cy);
                        gear.add(new java.awt.geom.Area(t.createTransformedShape(new RoundRectangle2D.Float(cx - 2f, cy - 8.5f, 4f, 5f, 1.5f, 1.5f))));
                    }
                    gear.subtract(new java.awt.geom.Area(new Ellipse2D.Float(cx - 2.6f, cy - 2.6f, 5.2f, 5.2f)));
                    g2.fill(gear);
            }
            g2.dispose();
        }
    }

    /** Lets the window be dragged by these components, since it has no system title bar. */
    static void draggable(java.awt.Window window, java.awt.Component... handles) {
        MouseAdapter drag = new MouseAdapter() {
            private java.awt.Point offset;

            @Override
            public void mousePressed(MouseEvent e) {
                java.awt.Point at = e.getLocationOnScreen();
                offset = new java.awt.Point(at.x - window.getX(), at.y - window.getY());
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (offset != null) {
                    java.awt.Point at = e.getLocationOnScreen();
                    window.setLocation(at.x - offset.x, at.y - offset.y);
                }
            }
        };
        for (java.awt.Component c : handles) {
            c.addMouseListener(drag);
            c.addMouseMotionListener(drag);
        }
    }

    /** Rounds an undecorated window's corners where the system allows it. */
    static void roundCorners(java.awt.Window window, int radius) {
        window.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                try {
                    window.setShape(new RoundRectangle2D.Double(0, 0, window.getWidth(), window.getHeight(), radius, radius));
                } catch (RuntimeException ignored) {
                    // Square corners where the system can't shape windows.
                }
            }
        });
    }

    static Insets insets(int all) {
        return new Insets(all, all, all, all);
    }
}