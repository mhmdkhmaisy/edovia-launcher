package com.edovia.launcher;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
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
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g2;
    }

    static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    /** A note for the player: an amber card with wrapped text. */
    static JPanel noticeCard(Theme theme, String text, int textWidth) {
        Color amber = new Color(0xf59e0b);
        Card card = new Card(theme, Theme.mix(amber, theme.light() ? Color.WHITE : theme.surface(), 0.86));
        card.setLayout(new java.awt.BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(11, 15, 12, 15));
        card.add(label("<html><div style='width:" + textWidth + "px'>" + LauncherWindow.escapeHtml(text) + "</div></html>",
                theme.body(12.5f, Font.PLAIN), theme.text()), java.awt.BorderLayout.CENTER);
        return card;
    }

    static JPanel clear(java.awt.LayoutManager layout) {
        JPanel p = layout == null ? new JPanel() : new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    /** A card as on the website: rounded for Nightfall and Daybreak, sharp with an accent top edge for Arena. */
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
            int w = getWidth();
            int h = getHeight();
            int r = theme.radius();
            if (theme.light()) {
                for (int i = 3; i > 0; i--) {
                    g2.setColor(new Color(0, 0, 0, 6));
                    g2.fill(new RoundRectangle2D.Float(0, i, w, h - i, r, r));
                }
            }
            Shape shape = new RoundRectangle2D.Float(0, 0, w - 1, h - 3, r, r);
            g2.setColor(fill);
            g2.fill(shape);
            g2.setColor(highlighted ? theme.accent(theme.light() ? 140 : 110) : theme.border());
            g2.setStroke(new BasicStroke(1f));
            g2.draw(shape);
            if ("arena".equals(theme.key())) {
                g2.setColor(highlighted ? theme.accent() : theme.accent(170));
                g2.fillRect(0, 0, w, 2);
            }
            g2.dispose();
        }
    }

    /** The big Play button, shaped like the website's buttons. */
    static class PlayButton extends JButton {
        private static final long serialVersionUID = 1L;
        private final transient Theme theme;
        private boolean hover;

        PlayButton(Theme theme, String text) {
            super(text);
            this.theme = theme;
            setFont(theme.display(18f));
            setForeground(theme.onAccent());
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
                case PILL:
                    return new RoundRectangle2D.Float(0, 0, w, h, h, h);
                default:
                    return new RoundRectangle2D.Float(0, 0, w, h, 14, 14);
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth();
            int h = getHeight() - 6;
            boolean enabled = isEnabled();
            if (enabled && !theme.light() && theme.button() != Theme.ButtonShape.SLANTED) {
                for (int i = 6; i > 0; i--) {
                    g2.setColor(theme.accent(hover ? 14 : 9));
                    g2.fill(new RoundRectangle2D.Float(-i + 2, -i + 4, w + 2 * i - 4, h + 2 * i - 2, 20 + i, 20 + i));
                }
            }
            Color base = theme.accent();
            if (hover && enabled) {
                base = Theme.mix(base, Color.WHITE, 0.12);
            }
            if (getModel().isPressed()) {
                base = Theme.mix(base, Color.BLACK, 0.1);
            }
            if (!enabled) {
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f));
            }
            g2.translate(0, hover && enabled ? 1 : 3);
            g2.setPaint(new GradientPaint(0, 0, Theme.mix(base, Color.WHITE, 0.08), 0, h, base));
            g2.fill(shape(w, h));
            g2.setFont(getFont());
            g2.setColor(getForeground());
            FontMetrics fm = g2.getFontMetrics();
            String text = getText();
            g2.drawString(text, (w - fm.stringWidth(text)) / 2, (h - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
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
            setFont(theme.body(13f, Font.BOLD));
            setForeground(theme.text());
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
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
            int r = Math.min(theme.radius(), 10);
            if (outline || hover) {
                g2.setColor(hover ? theme.raised() : theme.surface());
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, r, r));
                g2.setColor(theme.border());
                g2.draw(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, r, r));
            }
            g2.dispose();
            super.paintComponent(g);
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
                    float r = "arena".equals(Toggle.this.theme.key()) ? 3 : 6;
                    Shape box = new RoundRectangle2D.Float(x, y, s - 1, s - 1, r, r);
                    if (isSelected()) {
                        g2.setColor(Toggle.this.theme.accent());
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
                        g2.setColor(Theme.mix(Toggle.this.theme.border(), Toggle.this.theme.muted(), 0.35));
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
            float r = "arena".equals(theme.key()) ? 0 : h;
            g2.setColor(theme.light() ? new Color(0xe4e4e7) : new Color(255, 255, 255, 18));
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), h, r, r));
            if (value > 0) {
                int w = (int) Math.max(h, getWidth() * value);
                g2.setPaint(new GradientPaint(0, 0, Theme.mix(theme.accent(), Color.WHITE, 0.25), w, 0, theme.accent()));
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
            this.tint = new Color(dot.getRed(), dot.getGreen(), dot.getBlue(), theme.light() ? 28 : 30);
            setFont(theme.body(12f, Font.BOLD));
            FontMetrics fm = getFontMetrics(getFont());
            setPreferredSize(new Dimension(fm.stringWidth(this.text) + 34, 26));
            setMaximumSize(getPreferredSize());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int h = getHeight();
            float r = "arena".equals(theme.key()) ? 3 : h;
            g2.setColor(tint);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, h - 1, r, r));
            g2.setColor(new Color(dot.getRed(), dot.getGreen(), dot.getBlue(), 90));
            g2.draw(new RoundRectangle2D.Float(0, 0, getWidth() - 1, h - 1, r, r));
            g2.setColor(dot);
            g2.fill(new Ellipse2D.Float(11, h / 2f - 3.5f, 7, 7));
            g2.setFont(getFont());
            g2.setColor(theme.light() ? Theme.mix(dot, Color.BLACK, 0.45) : Theme.mix(dot, Color.WHITE, 0.35));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, 24, (h - fm.getHeight()) / 2 + fm.getAscent());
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

    /**
     * The theme's banner art, as on the website's hero: the server's background image darkened for
     * text, or the theme's own glow (Nightfall), stripes and slant (Arena) or soft wash (Daybreak).
     */
    static void paintArt(Graphics2D g2, Theme theme, java.awt.image.BufferedImage background, int w, int h) {
        if (background != null) {
            double scale = Math.max((double) w / background.getWidth(), (double) h / background.getHeight());
            int bw = (int) (background.getWidth() * scale);
            int bh = (int) (background.getHeight() * scale);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(background, (w - bw) / 2, (h - bh) / 2, bw, bh, null);
            g2.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 70), 0, h, new Color(0, 0, 0, 210)));
            g2.fillRect(0, 0, w, h);
            g2.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 140), w * 0.7f, 0, new Color(0, 0, 0, 0)));
            g2.fillRect(0, 0, w, h);
        } else if ("arena".equals(theme.key())) {
            g2.setColor(theme.surface());
            g2.fillRect(0, 0, w, h);
            g2.setColor(new Color(255, 255, 255, 9));
            for (int x = -h; x < w; x += 26) {
                g2.drawLine(x, h, x + h, 0);
            }
            g2.setPaint(new GradientPaint(w * 0.45f, 0, theme.accent(0), w, 0, theme.accent(120)));
            g2.fillPolygon(new int[] {(int) (w * 0.58), w, w, (int) (w * 0.44)}, new int[] {0, 0, h, h}, 4);
            g2.setColor(theme.accent());
            g2.fillRect(0, 0, w, 3);
        } else if (theme.light()) {
            g2.setPaint(new GradientPaint(0, 0, Theme.mix(theme.accent(), Color.WHITE, 0.82), w, h, Color.WHITE));
            g2.fillRect(0, 0, w, h);
            g2.setPaint(new java.awt.RadialGradientPaint(w * 0.85f, h * 0.1f, Math.max(1, h * 1.3f),
                    new float[] {0f, 1f}, new Color[] {theme.accent(70), theme.accent(0)}));
            g2.fillRect(0, 0, w, h);
        } else {
            g2.setColor(theme.surface());
            g2.fillRect(0, 0, w, h);
            g2.setPaint(new java.awt.RadialGradientPaint(w * 0.15f, h * 1.05f, Math.max(1, w * 0.55f),
                    new float[] {0f, 1f}, new Color[] {theme.accent(130), theme.accent(0)}));
            g2.fillRect(0, 0, w, h);
            g2.setPaint(new java.awt.RadialGradientPaint(w * 0.9f, -h * 0.2f, Math.max(1, w * 0.4f),
                    new float[] {0f, 1f}, new Color[] {theme.accent(60), theme.accent(0)}));
            g2.fillRect(0, 0, w, h);
        }
    }

    /** Whether text over {@link #paintArt} should be light. */
    static boolean darkArt(Theme theme, java.awt.image.BufferedImage background) {
        return background != null || !theme.light();
    }

    static Insets insets(int all) {
        return new Insets(all, all, all, all);
    }
}