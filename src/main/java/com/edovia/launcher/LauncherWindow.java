package com.edovia.launcher;

import com.edovia.core.ClientManifest;
import com.edovia.core.EdoviaManifestException;
import com.edovia.core.InstallProgress;
import com.edovia.core.LauncherClient;
import com.edovia.core.LauncherInfo;
import com.edovia.core.NewsItem;
import com.edovia.core.ServerStatus;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.plaf.basic.BasicScrollBarUI;

/**
 * The full launcher window, drawn in the server's website theme (Nightfall, Arena or Daybreak)
 * inside its own frame. It keeps the chosen game up to date as it opens and starts it. All
 * network and disk work runs off the Swing thread.
 */
public final class LauncherWindow extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final int WIDTH = 1120;
    private static final int HEIGHT = 700;
    static final int SIDEBAR = 248;
    private static final int GAP = 16;
    /** The width of the cards in the main area: what's left of the games list, the margins and the scroll bar. */
    private static final int FEED = WIDTH - SIDEBAR - 2 * 28;

    private final transient Updater updater;
    private final transient LocalState state;
    private final transient Map<String, ClientManifest> ready = new ConcurrentHashMap<>();

    private transient LauncherInfo info;
    private transient Theme theme;
    private transient BufferedImage logo;
    private transient Backdrop backdrop;
    private transient Map<String, String> newsPictures = Map.of();
    private transient BufferedImage icon;
    private transient LauncherClient selected;
    private transient LaunchNotice notice;
    private boolean offline;
    private boolean busy;
    private boolean autoLaunchPending;

    private final JLabel statusLine = Ui.label(" ", Theme.FALLBACK, Color.WHITE);
    private transient Ui.Progress progress;
    private transient Ui.PlayButton play;
    private final transient List<Ui.Toggle> autoLaunchToggles = new ArrayList<>();
    private final transient List<Ui.Toggle> autoCloseToggles = new ArrayList<>();
    private final transient List<ClientRow> rows = new ArrayList<>();
    private final JPanel whatsNew = new JPanel(new BorderLayout()) {
        private static final long serialVersionUID = 1L;

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(FEED, getPreferredSize().height);
        }
    };

    LauncherWindow(Updater updater) {
        super("Launcher");
        this.updater = updater;
        this.state = updater.state();
        whatsNew.setOpaque(false);
        setIconImages(Images.edoviaIcons());
        setUndecorated(true);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(WIDTH, HEIGHT);
        Ui.roundCorners(this, 14);
    }

    /**
     * Shows loaded info and, when online, starts checking the selected game for updates.
     *
     * @param loaded the info and images
     * @param offlineMode whether Edovia couldn't be reached and this is the remembered info
     */
    void open(Updater.Loaded loaded, boolean offlineMode) {
        info = loaded.info();
        theme = Theme.of(info.branding());
        logo = loaded.logo();
        backdrop = new Backdrop(theme, loaded.background(), false);
        newsPictures = loaded.extras().newsPictures();
        icon = loaded.icon() != null ? loaded.icon() : loaded.logo();
        notice = loaded.extras().notice();
        offline = offlineMode;
        autoLaunchPending = !offline && state.autoLaunch();
        selected = info.defaultClient();
        setTitle(info.branding().title());
        if (icon != null) {
            setIconImage(icon);
        }
        render();
        if (offline) {
            status("You're offline, so updates can't be checked. You can still play.", false);
        } else {
            checkForUpdates(selected, false);
        }
    }

    /** For tests and screenshots: the info shown. */
    LauncherInfo info() {
        return info;
    }

    // ------------------------------------------------------------------ layout

    private void render() {
        rows.clear();
        autoLaunchToggles.clear();
        autoCloseToggles.clear();
        progress = new Ui.Progress(theme);
        play = new Ui.PlayButton(theme, "Play now");
        play.addActionListener(e -> playSelected());

        JPanel root = new JPanel(new BorderLayout()) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                backdrop.paint((Graphics2D) g, getWidth(), getHeight());
            }

            @Override
            protected void paintChildren(Graphics g) {
                super.paintChildren(g);
                g.setColor(theme.border());
                g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
            }
        };
        root.add(titleBar(), BorderLayout.NORTH);

        JPanel body = Ui.clear(new BorderLayout());
        body.add(sidebar(), BorderLayout.WEST);
        body.add(content(), BorderLayout.CENTER);
        root.add(body, BorderLayout.CENTER);
        root.add(footer(), BorderLayout.SOUTH);

        setContentPane(root);
        setGlassPane(new SettingsOverlay());
        refreshWhatsNew();
        refreshPlay();
        revalidate();
        repaint();
        play.requestFocusInWindow();
    }

    private JComponent titleBar() {
        JPanel bar = new JPanel(new BorderLayout()) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(theme.chrome());
                g.fillRect(0, 0, getWidth(), getHeight());
                // Arena's header stands on a thick accent line, as on its website.
                int line = "arena".equals(theme.key()) ? 3 : 1;
                g.setColor(line > 1 ? theme.accent() : theme.border());
                g.fillRect(0, getHeight() - line, getWidth(), line);
            }
        };
        bar.setPreferredSize(new Dimension(0, 44));

        JPanel left = Ui.clear(new FlowLayout(FlowLayout.LEFT, 10, 11));
        if (icon != null) {
            left.add(new JLabel(new ImageIcon(Images.fit(icon, 20, 20))));
        } else {
            left.add(accentMark());
        }
        left.add(Ui.label(theme.heading(info.branding().title()), theme.display(14.5f), theme.text()));
        bar.add(left, BorderLayout.WEST);

        JPanel right = Ui.clear(new FlowLayout(FlowLayout.RIGHT, 0, 4));
        Ui.IconButton settings = new Ui.IconButton(theme, Ui.IconButton.Glyph.GEAR, "Settings");
        settings.addActionListener(e -> getGlassPane().setVisible(true));
        Ui.IconButton minimize = new Ui.IconButton(theme, Ui.IconButton.Glyph.MINIMIZE, "Minimize");
        minimize.addActionListener(e -> setState(ICONIFIED));
        Ui.IconButton close = new Ui.IconButton(theme, Ui.IconButton.Glyph.CLOSE, "Close");
        close.addActionListener(e -> {
            dispose();
            System.exit(0);
        });
        right.add(settings);
        right.add(minimize);
        right.add(close);
        bar.add(right, BorderLayout.EAST);
        Ui.draggable(this, bar, left);
        return bar;
    }

    /** The games list's fill: see-through, so that the picture carries on behind it. */
    private Color glass() {
        Color c = theme.chrome();
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), theme.light() ? 225 : 205);
    }

    private JComponent accentMark() {
        JComponent mark = new JComponent() {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = Ui.smooth(g);
                g2.setColor(theme.fill());
                int r = theme.light() ? 10 : 3;
                g2.fillRoundRect(0, 0, 20, 20, r, r);
                g2.setColor(theme.onAccent());
                g2.setFont(theme.display(12f));
                String t = info.branding().title();
                String letter = t == null || t.isEmpty() ? "E" : t.substring(0, 1).toUpperCase(Locale.ROOT);
                java.awt.FontMetrics fm = g2.getFontMetrics();
                g2.drawString(letter, (20 - fm.stringWidth(letter)) / 2, (20 - fm.getHeight()) / 2 + fm.getAscent());
                g2.dispose();
            }
        };
        mark.setPreferredSize(new Dimension(20, 20));
        return mark;
    }

    private JComponent sidebar() {
        JPanel side = new JPanel(new BorderLayout()) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(glass());
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(theme.border());
                g.drawLine(getWidth() - 1, 0, getWidth() - 1, getHeight());
            }
        };
        side.setPreferredSize(new Dimension(SIDEBAR, 0));
        side.setBorder(BorderFactory.createEmptyBorder(22, 18, 18, 18));

        JLabel heading = Ui.label(theme.heading("Games"), theme.display(17f), theme.text());
        heading.setBorder(BorderFactory.createEmptyBorder(0, 4, 12, 0));
        side.add(heading, BorderLayout.NORTH);

        JPanel list = Ui.clear(null);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        for (LauncherClient client : info.clients()) {
            ClientRow row = new ClientRow(client);
            rows.add(row);
            list.add(row);
            list.add(Box.createVerticalStrut(10));
        }
        if (info.clients().isEmpty()) {
            list.add(Ui.label("No games to install yet.", theme.body(13f, Font.PLAIN), theme.muted()));
        }
        JPanel top = Ui.clear(new BorderLayout());
        top.add(list, BorderLayout.NORTH);
        side.add(scroll(top), BorderLayout.CENTER);

        if (info.websiteUrl() != null) {
            Ui.QuietButton site = new Ui.QuietButton(theme, theme.heading("Visit website"), true);
            site.addActionListener(e -> openLink(info.websiteUrl()));
            JPanel bottom = Ui.clear(new BorderLayout());
            bottom.add(site, BorderLayout.CENTER);
            side.add(bottom, BorderLayout.SOUTH);
        }
        return side;
    }

    /** The main area, straight on the large picture: the server's name, then news and what's new, scrolling together. */
    private JComponent content() {
        JPanel feed = Ui.clear(null);
        feed.setLayout(new BoxLayout(feed, BoxLayout.Y_AXIS));
        feed.setBorder(BorderFactory.createEmptyBorder(0, 28, 20, 20));
        feed.add(left(new Hero()));
        if (notice != null) {
            JComponent card = Ui.noticeCard(theme, notice.text(), 500);
            card.setMaximumSize(new Dimension(FEED, card.getPreferredSize().height));
            feed.add(left(card));
            feed.add(Box.createVerticalStrut(GAP));
        }

        List<NewsItem> news = info.branding().showNews() ? info.news() : List.of();
        boolean pictured = news.stream().anyMatch(item -> newsPictures.containsKey(item.url()));
        if (!news.isEmpty()) {
            feed.add(left(newsCard(news.get(0), FEED, true, pictured)));
            feed.add(Box.createVerticalStrut(GAP));
        }
        feed.add(left(whatsNew));
        for (int i = 1; i < news.size(); i += 2) {
            boolean pair = i + 1 < news.size();
            JPanel row = Ui.clear(null);
            row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
            int width = pair ? (FEED - GAP) / 2 : FEED;
            row.add(newsCard(news.get(i), width, !pair, pictured));
            if (pair) {
                row.add(Box.createHorizontalStrut(GAP));
                row.add(newsCard(news.get(i + 1), width, false, pictured));
            }
            feed.add(left(row));
            feed.add(Box.createVerticalStrut(GAP));
        }
        JPanel holder = Ui.clear(new BorderLayout());
        holder.add(feed, BorderLayout.NORTH);
        return scroll(holder);
    }

    private static JComponent left(JComponent c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

    private JComponent footer() {
        JPanel bar = new JPanel(new GridBagLayout()) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(theme.chrome());
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(theme.border());
                g.drawLine(0, 0, getWidth(), 0);
            }
        };
        bar.setBorder(BorderFactory.createEmptyBorder(16, 24, 16, 24));

        JPanel left = Ui.clear(new BorderLayout(0, 10));
        statusLine.setFont(theme.body(14f, Font.BOLD));
        statusLine.setForeground(theme.text());
        left.add(statusLine, BorderLayout.NORTH);
        left.add(progress, BorderLayout.SOUTH);

        JPanel toggles = Ui.clear(null);
        toggles.setLayout(new BoxLayout(toggles, BoxLayout.Y_AXIS));
        toggles.add(autoLaunchToggle());
        toggles.add(Box.createVerticalStrut(6));
        toggles.add(autoCloseToggle());

        play.setPreferredSize(new Dimension(230, 62));

        GridBagConstraints c = new GridBagConstraints();
        c.gridy = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        bar.add(left, c);
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        c.insets = new Insets(0, 28, 0, 22);
        bar.add(toggles, c);
        c.insets = new Insets(0, 0, 0, 0);
        bar.add(play, c);
        return bar;
    }

    private Ui.Toggle autoLaunchToggle() {
        Ui.Toggle t = new Ui.Toggle(theme, "Auto-launch", state.autoLaunch());
        t.setToolTipText("Start the game by itself once it's up to date");
        t.addActionListener(e -> {
            state.setAutoLaunch(t.isSelected());
            autoLaunchToggles.forEach(o -> o.setSelected(t.isSelected()));
        });
        autoLaunchToggles.add(t);
        return t;
    }

    private Ui.Toggle autoCloseToggle() {
        Ui.Toggle t = new Ui.Toggle(theme, "Auto-close", state.autoClose());
        t.setToolTipText("Close the launcher once the game has started");
        t.addActionListener(e -> {
            state.setAutoClose(t.isSelected());
            autoCloseToggles.forEach(o -> o.setSelected(t.isSelected()));
        });
        autoCloseToggles.add(t);
        return t;
    }

    private NewsCard newsCard(NewsItem item, int width, boolean wide, boolean pictured) {
        NewsCard card = new NewsCard(theme, item, width, wide, pictured);
        card.addActionListener(e -> openLink(item.url()));
        String picture = newsPictures.get(item.url());
        if (picture != null) {
            updater.picture(picture).thenAccept(image -> SwingUtilities.invokeLater(() -> card.setPicture(image)));
        }
        return card;
    }

    private JComponent statusPill() {
        ServerStatus s = info.status();
        if (offline) {
            return new Ui.StatusPill(theme, "Offline mode", new Color(0xa1a1aa));
        }
        if (s == null || !s.online()) {
            return new Ui.StatusPill(theme, "Server offline", new Color(0xa1a1aa));
        }
        if (s.maintenance()) {
            return new Ui.StatusPill(theme, "Maintenance", new Color(0xf59e0b));
        }
        int n = s.onlinePlayers();
        return new Ui.StatusPill(theme, n + (n == 1 ? " player online" : " players online"), new Color(0x34d399));
    }

    // ------------------------------------------------------------------ play

    private void select(LauncherClient client) {
        if (client.equals(selected)) {
            return;
        }
        selected = client;
        rows.forEach(ClientRow::refresh);
        refreshWhatsNew();
        refreshPlay();
        status(" ", false);
        progress.setValue(0);
        checkForUpdates(selected, false);
    }

    private void refreshPlay() {
        if (selected == null) {
            play.setText("Play now");
            play.setEnabled(false);
            status("This server hasn't published a game yet.", false);
            return;
        }
        play.setEnabled(!busy);
        play.setText(busy ? "Updating" : "Play now");
    }

    private void checkForUpdates(LauncherClient client, boolean thenPlay) {
        if (client == null || offline || busy) {
            return;
        }
        busy = true;
        refreshPlay();
        status("Checking for updates…", false);
        progress.setValue(0);

        updater.update(client, this::onProgress).whenComplete((manifest, error) -> SwingUtilities.invokeLater(() -> {
            busy = false;
            refreshPlay();
            rows.forEach(ClientRow::refresh);
            boolean current = client.equals(selected);
            if (error == null) {
                ready.put(client.id(), manifest);
                if (current) {
                    progress.setValue(1);
                    status(client.name() + " " + manifest.version() + " is up to date. Ready to play!", false);
                    if (thenPlay || autoLaunchPending) {
                        autoLaunchPending = false;
                        launch(manifest);
                    }
                }
                return;
            }
            autoLaunchPending = false;
            if (!current) {
                return;
            }
            progress.setValue(0);
            Throwable cause = Updater.cause(error);
            if (cause instanceof EdoviaManifestException) {
                status("A file failed its security check, so it wasn't installed. Try again later.", true);
            } else if (updater.installedVersionId(client.id()) != null) {
                status("Couldn't check for updates. Ready to play anyway.", false);
            } else {
                status("Couldn't download the game. Check your connection.", true);
            }
        }));
    }

    private void playSelected() {
        LauncherClient client = selected;
        if (client == null || busy) {
            return;
        }
        ClientManifest manifest = ready.get(client.id());
        if (manifest == null) {
            manifest = updater.offline(client.id());
        }
        if (manifest == null) {
            checkForUpdates(client, true);
            return;
        }
        launch(manifest);
    }

    private void launch(ClientManifest manifest) {
        busy = true;
        play.setEnabled(false);
        LaunchNotice.countDown(notice, left -> {
            play.setText("Starting in " + left);
            status("Starting in " + left + " s", false);
        }, () -> start(manifest));
    }

    private void start(ClientManifest manifest) {
        play.setText("Starting");
        status("Starting " + manifest.name() + "…", false);

        updater.launch(manifest).whenComplete((ok, error) -> SwingUtilities.invokeLater(() -> {
            busy = false;
            refreshPlay();
            if (error != null) {
                status("Couldn't start the game: " + Updater.cause(error).getMessage(), true);
                return;
            }
            if (!state.autoClose()) {
                status("The game is running. Have fun!", false);
                return;
            }
            int[] left = {3};
            status("The game is running. Closing in " + left[0] + "…", false);
            Timer timer = new Timer(1000, null);
            timer.addActionListener(e -> {
                left[0]--;
                if (!state.autoClose()) {
                    timer.stop();
                    status("The game is running. Have fun!", false);
                } else if (left[0] <= 0) {
                    timer.stop();
                    dispose();
                    updater.exit();
                } else {
                    status("The game is running. Closing in " + left[0] + "…", false);
                }
            });
            timer.start();
        }));
    }

    private void repair() {
        LauncherClient client = selected;
        if (client == null || busy || offline) {
            return;
        }
        busy = true;
        refreshPlay();
        progress.setValue(0);
        status("Checking every file of " + client.name() + "…", false);
        updater.repair(client, this::onProgress).whenComplete((result, error) -> SwingUtilities.invokeLater(() -> {
            busy = false;
            refreshPlay();
            rows.forEach(ClientRow::refresh);
            if (error != null) {
                status("Repair failed. Try again later.", true);
                return;
            }
            progress.setValue(1);
            status(result.downloaded() == 0 ? "All files are fine. Ready to play!"
                    : "Repaired " + result.downloaded() + (result.downloaded() == 1 ? " file" : " files") + ". Ready to play!", false);
        }));
    }

    private void refreshWhatsNew() {
        whatsNew.removeAll();
        whatsNew.setBorder(null);
        if (selected != null && selected.notes() != null && !selected.notes().isBlank()) {
            Color fill = Theme.mix(theme.accent(), theme.surface(), 0.9);
            Ui.Card card = new Ui.Card(theme, fill);
            card.setLayout(new BorderLayout(0, 8));
            card.setBorder(BorderFactory.createEmptyBorder(16, 18, 18, 18));
            String head = "What's new in v" + selected.version();
            card.add(Ui.label(head, theme.body(13f, Font.BOLD), theme.accentText(fill)), BorderLayout.NORTH);
            card.add(Ui.paragraph(selected.notes(), 580, theme.body(14f, Font.PLAIN), theme.text()),
                    BorderLayout.CENTER);
            whatsNew.add(card, BorderLayout.CENTER);
            whatsNew.setBorder(BorderFactory.createEmptyBorder(0, 0, GAP, 0));
        }
        whatsNew.revalidate();
        whatsNew.repaint();
    }

    private void status(String text, boolean error) {
        statusLine.setFont(Theme.covering(theme.body(14f, Font.BOLD), text));
        statusLine.setText(text);
        statusLine.setForeground(error ? theme.readable(new Color(0xef4444), theme.chrome()) : theme.text());
    }

    private void onProgress(InstallProgress p) {
        SwingUtilities.invokeLater(() -> {
            progress.setValue(p.fraction());
            if (p.currentFile() != null && p.downloading()) {
                status("Downloading update  ·  " + size(p.doneBytes()) + " of " + size(p.totalBytes())
                        + "  ·  " + Math.round(p.fraction() * 100) + "%", false);
            }
        });
    }

    // ------------------------------------------------------------------ helpers

    private JScrollPane scroll(JComponent view) {
        JScrollPane scroll = new JScrollPane(view);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(null);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        JScrollBar bar = scroll.getVerticalScrollBar();
        bar.setUnitIncrement(18);
        bar.setOpaque(false);
        bar.setPreferredSize(new Dimension(8, 0));
        bar.setUI(new BasicScrollBarUI() {
            @Override
            protected void configureScrollBarColors() {
                thumbColor = theme.light() ? new Color(0, 0, 0, 70) : new Color(255, 255, 255, 80);
            }

            @Override
            protected JButton createDecreaseButton(int orientation) {
                return zero();
            }

            @Override
            protected JButton createIncreaseButton(int orientation) {
                return zero();
            }

            private JButton zero() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                return b;
            }

            @Override
            protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
                // Only the thumb shows.
            }

            @Override
            protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
                Graphics2D g2 = Ui.smooth(g);
                g2.setColor(thumbColor);
                g2.fillRoundRect(r.x + 1, r.y, r.width - 2, r.height, 6, 6);
                g2.dispose();
            }
        });
        return scroll;
    }

    static String size(long bytes) {
        if (bytes < 1024 * 1024) {
            return Math.max(1, bytes / 1024) + " KB";
        }
        if (bytes < 1024L * 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
        }
        return String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024 * 1024));
    }

    private static void openLink(String url) {
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (Exception ignored) {
            // No browser: nothing to open.
        }
    }

    /** The logo or title, the tagline and the server status, over the large picture. */
    private final class Hero extends JPanel {
        private static final long serialVersionUID = 1L;

        Hero() {
            boolean centered = "nightfall".equals(theme.key());
            boolean arena = "arena".equals(theme.key());
            float side = centered ? Component.CENTER_ALIGNMENT : Component.LEFT_ALIGNMENT;
            setOpaque(false);
            setLayout(new GridBagLayout());
            JPanel box = Ui.clear(null);
            box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
            String title = theme.heading(info.branding().title());
            if (logo != null) {
                add(box, side, new JLabel(new ImageIcon(Images.fit(logo, 420, 110))));
                box.add(Box.createVerticalStrut(8));
            } else {
                // The size that fits: long names get smaller, down to a point, then end in "…".
                float size = 58f;
                while (size > 26f && Ui.width(Theme.covering(theme.display(size), title), title) > FEED - 40) {
                    size -= 2f;
                }
                JLabel name = Ui.label(title, theme.display(size), theme.text());
                name.setMaximumSize(new Dimension(Math.min(FEED, name.getPreferredSize().width), name.getPreferredSize().height));
                add(box, side, name);
            }
            if (centered) {
                add(box, side, new Ornament());
            }
            String tagline = info.branding().tagline();
            if (tagline != null && !tagline.isBlank()) {
                JLabel tag = Ui.label(tagline, theme.body(16.5f, Font.PLAIN), theme.light() ? theme.muted() : new Color(0xe4e4e7));
                tag.setBorder(arena ? BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0),
                        BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 4, 0, 0, theme.accent()),
                                BorderFactory.createEmptyBorder(3, 12, 3, 0)))
                        : BorderFactory.createEmptyBorder(centered ? 8 : 2, 0, 0, 0));
                tag.setMaximumSize(new Dimension(Math.min(FEED, tag.getPreferredSize().width), tag.getPreferredSize().height));
                add(box, side, tag);
            }
            if (info.branding().showStatus() || offline) {
                box.add(Box.createVerticalStrut(GAP));
                add(box, side, statusPill());
            }
            GridBagConstraints c = new GridBagConstraints();
            c.weightx = 1;
            c.weighty = 1;
            c.anchor = centered ? GridBagConstraints.CENTER : GridBagConstraints.WEST;
            c.insets = new Insets(26, 0, 26, 0);
            add(box, c);
            c.fill = GridBagConstraints.NONE;
            Dimension d = new Dimension(FEED, Math.max(250, box.getPreferredSize().height + 52));
            setPreferredSize(d);
            setMaximumSize(d);
        }

        private void add(JPanel box, float side, JComponent c) {
            c.setAlignmentX(side);
            box.add(c);
        }
    }

    /** Two fine lines and an accent diamond under Nightfall's title, as on its website. */
    private final class Ornament extends JComponent {
        private static final long serialVersionUID = 1L;

        Ornament() {
            Dimension d = new Dimension(230, 22);
            setPreferredSize(d);
            setMaximumSize(d);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int cx = getWidth() / 2;
            int cy = getHeight() / 2;
            g2.setColor(new Color(255, 255, 255, 110));
            g2.drawLine(0, cy, cx - 16, cy);
            g2.drawLine(cx + 16, cy, getWidth(), cy);
            g2.setColor(theme.accent());
            g2.fillPolygon(new int[] {cx - 6, cx, cx + 6, cx}, new int[] {cy, cy - 6, cy, cy + 6}, 4);
            g2.dispose();
        }
    }

    /** One game in the sidebar. */
    private final class ClientRow extends Ui.Card {
        private static final long serialVersionUID = 1L;
        private final transient LauncherClient client;
        private final JLabel detail;
        private final JLabel tag;

        ClientRow(LauncherClient client) {
            super(theme);
            this.client = client;
            setLayout(new BorderLayout(10, 3));
            setBorder(BorderFactory.createEmptyBorder(13, 15, 15, 13));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            add(Ui.label(client.name(), theme.body(14.5f, Font.BOLD), theme.text()), BorderLayout.NORTH);
            detail = Ui.label("", theme.body(12.5f, Font.PLAIN), theme.muted());
            tag = Ui.label("", theme.body(12.5f, Font.BOLD), theme.muted());
            tag.setHorizontalAlignment(SwingConstants.RIGHT);
            add(detail, BorderLayout.CENTER);
            add(tag, BorderLayout.EAST);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    select(client);
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    if (!client.equals(selected)) {
                        setFill(theme.raised());
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    refresh();
                }
            });
            refresh();
            setMaximumSize(new Dimension(Integer.MAX_VALUE, getPreferredSize().height));
        }

        void refresh() {
            boolean on = client.equals(selected);
            setHighlighted(on);
            Color fill = on ? Theme.mix(theme.accent(), theme.surface(), 0.86) : theme.surface();
            setFill(fill);
            String installed = updater.installedVersionId(client.id());
            String size = client.size() > 0 ? "  ·  " + LauncherWindow.size(client.size()) : "";
            detail.setText("v" + client.version() + size);
            if (installed == null) {
                tag.setText("Install");
                tag.setForeground(theme.muted());
            } else if (!offline && !installed.equals(client.versionId())) {
                tag.setText("Update");
                tag.setForeground(theme.accentText(fill));
            } else {
                tag.setText("Ready");
                tag.setForeground(theme.readable(new Color(0x10b981), fill));
            }
        }
    }

    /** Settings, drawn over the window. */
    private final class SettingsOverlay extends JPanel {
        private static final long serialVersionUID = 1L;

        SettingsOverlay() {
            setOpaque(false);
            setLayout(new GridBagLayout());
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    setVisible(false);
                }
            });

            Ui.Card card = new Ui.Card(theme);
            card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
            card.setBorder(BorderFactory.createEmptyBorder(20, 26, 24, 22));
            card.addMouseListener(new MouseAdapter() {
                // Clicks inside the card don't close it.
            });
            card.setPreferredSize(new Dimension(500, 370));

            JPanel head = Ui.clear(new BorderLayout());
            head.setAlignmentX(Component.LEFT_ALIGNMENT);
            head.add(Ui.label(theme.heading("Settings"), theme.display(21f), theme.text()), BorderLayout.WEST);
            Ui.IconButton close = new Ui.IconButton(theme, Ui.IconButton.Glyph.CLOSE, "Close settings");
            close.addActionListener(e -> setVisible(false));
            head.add(close, BorderLayout.EAST);
            head.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
            card.add(head);
            card.add(Box.createVerticalStrut(14));

            card.add(section("Starting the game"));
            card.add(option(autoLaunchToggle(), "Start the game by itself once it's up to date."));
            card.add(Box.createVerticalStrut(12));
            card.add(option(autoCloseToggle(), "Close the launcher 3 seconds after the game starts."));
            card.add(Box.createVerticalStrut(20));
            card.add(section("Game files"));

            JPanel buttons = Ui.clear(new FlowLayout(FlowLayout.LEFT, 0, 0));
            buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
            Ui.QuietButton repair = new Ui.QuietButton(theme, "Repair game files", true);
            repair.setToolTipText("Check every file and download any that are missing or damaged");
            repair.setEnabled(!offline);
            repair.addActionListener(e -> {
                setVisible(false);
                repair();
            });
            Ui.QuietButton folder = new Ui.QuietButton(theme, "Open game folder", true);
            folder.addActionListener(e -> openFolder());
            buttons.add(repair);
            buttons.add(Box.createHorizontalStrut(10));
            buttons.add(folder);
            buttons.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            card.add(buttons);
            card.add(Box.createVerticalGlue());

            JLabel about = Ui.label("Launcher " + Main.version() + "  ·  Powered by Edovia", theme.body(12f, Font.PLAIN), theme.muted());
            about.setAlignmentX(Component.LEFT_ALIGNMENT);
            card.add(about);
            add(card);
        }

        private JComponent section(String text) {
            JLabel l = Ui.label(text, theme.body(13f, Font.BOLD), theme.muted());
            l.setAlignmentX(Component.LEFT_ALIGNMENT);
            l.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
            return l;
        }

        private JComponent option(Ui.Toggle toggle, String help) {
            JPanel p = Ui.clear(new BorderLayout(0, 2));
            p.setAlignmentX(Component.LEFT_ALIGNMENT);
            toggle.setFont(theme.body(14f, Font.BOLD));
            p.add(toggle, BorderLayout.NORTH);
            JLabel h = Ui.label(help, theme.body(12.5f, Font.PLAIN), theme.muted());
            h.setBorder(BorderFactory.createEmptyBorder(0, 30, 0, 0));
            p.add(h, BorderLayout.CENTER);
            p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
            return p;
        }

        private void openFolder() {
            Path folder = selected != null ? updater.folder(selected.id()) : updater.dataFolder();
            new Thread(() -> {
                try {
                    Files.createDirectories(folder);
                    Desktop.getDesktop().open(folder.toFile());
                } catch (Exception ignored) {
                    // No file manager: nothing to open.
                }
            }, "open-folder").start();
        }

        @Override
        protected void paintComponent(Graphics g) {
            g.setColor(new Color(0, 0, 0, theme.light() ? 90 : 150));
            g.fillRect(0, 0, getWidth(), getHeight());
        }
    }
}
