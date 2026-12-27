package com.edovia.launcher;

import com.edovia.core.NewsItem;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import javax.swing.JButton;

/**
 * A news post, as on the website: its picture, title, date and the start of its text. The whole
 * card opens the post in the browser, with the mouse or the keyboard.
 */
final class NewsCard extends JButton {

    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH);
    private static final int PAD = 18;

    private final transient Theme theme;
    private final transient NewsItem item;
    private final boolean wide;
    private final boolean pictured;
    private final int width;
    private transient BufferedImage picture;

    /**
     * Creates the card at a fixed width.
     *
     * @param wide whether the picture goes beside the text (the first post) or above it
     * @param pictured whether to leave room for a picture; until it's set, the theme's own shows
     */
    NewsCard(Theme theme, NewsItem item, int width, boolean wide, boolean pictured) {
        this.theme = theme;
        this.item = item;
        this.width = width;
        this.wide = wide;
        this.pictured = pictured;
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        Ui.trackFocus(this);
        setCursor(Cursor.getPredefinedCursor(item.url() == null ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
        getAccessibleContext().setAccessibleName(item.title());
        Dimension size = new Dimension(width, height());
        setPreferredSize(size);
        setMinimumSize(size);
        setMaximumSize(size);
    }

    void setPicture(BufferedImage picture) {
        this.picture = picture;
        repaint();
    }

    private int pictureWidth() {
        return !pictured ? 0 : wide ? width * 9 / 20 : width;
    }

    private int pictureHeight() {
        return !pictured || wide ? 0 : width * 2 / 5;
    }

    private int height() {
        int text = PAD * 2 + 20 + (wide ? 2 : 1) * lineHeight(titleFont()) + 6 + (wide ? 3 : 2) * lineHeight(textFont());
        return pictureHeight() + text;
    }

    private Font titleFont() {
        return Theme.covering(theme.display(wide ? 21f : 17f), theme.heading(item.title()));
    }

    private Font textFont() {
        return Theme.covering(theme.body(13.5f, Font.PLAIN), item.summary());
    }

    private static int lineHeight(Font font) {
        return Math.round(font.getSize2D() * 1.35f);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Ui.smooth(g);
        int w = getWidth();
        int h = getHeight();
        boolean over = getModel().isRollover() && item.url() != null;
        Color fill = over ? theme.raised() : theme.surface();
        g2.setColor(fill);
        g2.fill(Ui.cardShape(theme, w, h));

        int pw = pictureWidth();
        int ph = wide ? h : pictureHeight();
        if (pictured) {
            paintPicture(g2, w, h, pw, ph);
        }
        Ui.paintCardEdge(g2, theme, over || Ui.keyboardFocus(this), w, h);

        int x = (wide ? pw : 0) + PAD + ("arena".equals(theme.key()) && !(wide && pictured) ? 4 : 0);
        int room = w - x - PAD;
        FontMetrics title = g2.getFontMetrics(titleFont());
        FontMetrics text = g2.getFontMetrics(textFont());
        List<String> titleLines = Ui.wrap(theme.heading(item.title()), title, room, wide ? 2 : 1);
        List<String> textLines = item.summary() == null || item.summary().isBlank() ? List.of()
                : Ui.wrap(item.summary(), text, room, wide ? 3 : 2);
        int top = (wide ? 0 : ph) + PAD;
        if (wide) {
            int used = 20 + titleLines.size() * lineHeight(titleFont()) + 6 + textLines.size() * lineHeight(textFont());
            top = (h - used) / 2;
        }

        g2.setFont(theme.body(12.5f, Font.BOLD));
        g2.setColor(theme.accentText(fill));
        g2.drawString(when(), x, top + 11);
        int y = top + 20;
        g2.setFont(title.getFont());
        g2.setColor(theme.text());
        for (String line : titleLines) {
            y += lineHeight(title.getFont());
            g2.drawString(line, x, y - 6);
        }
        y += 4;
        g2.setFont(text.getFont());
        g2.setColor(theme.muted());
        for (String line : textLines) {
            y += lineHeight(text.getFont());
            g2.drawString(line, x, y - 4);
        }
        g2.dispose();
    }

    private void paintPicture(Graphics2D g2, int w, int h, int pw, int ph) {
        BufferedImage shown = picture != null ? picture : Backdrop.art(theme);
        if (shown == null) {
            return;
        }
        // Drawn on its own layer, so that rounded corners stay smooth.
        double scale = Math.max(1, g2.getTransform().getScaleX());
        BufferedImage layer = new BufferedImage((int) Math.ceil(pw * scale), (int) Math.ceil(ph * scale), BufferedImage.TYPE_INT_ARGB);
        Graphics2D l = Ui.smooth(layer.getGraphics());
        l.scale(scale, scale);
        l.setColor(Color.BLACK);
        l.fill(Ui.cardShape(theme, w, h));
        l.setComposite(java.awt.AlphaComposite.SrcIn);
        Ui.cover(l, shown, 0, 0, pw, ph, 0.5, 0.4);
        l.dispose();
        g2.drawImage(layer, 0, 0, pw, ph, null);
    }

    private String when() {
        String date = item.publishedAt() == null ? "" : DATE.format(item.publishedAt().atZone(ZoneId.systemDefault()));
        return item.pinned() ? (date.isEmpty() ? "Pinned" : "Pinned  ·  " + date) : date;
    }
}
