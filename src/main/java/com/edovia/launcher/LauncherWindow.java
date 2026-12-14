package com.edovia.launcher;

import com.edovia.core.ClientInstaller;
import com.edovia.core.ClientManifest;
import com.edovia.core.EdoviaClient;
import com.edovia.core.EdoviaManifestException;
import com.edovia.core.InstallProgress;
import com.edovia.core.LauncherBranding;
import com.edovia.core.LauncherClient;
import com.edovia.core.LauncherInfo;
import com.edovia.core.NewsItem;
import com.edovia.core.ServerStatus;
import com.edovia.core.TrustedKey;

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
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;

/**
 * The launcher window: draws the server's template, lists its clients and news, and installs,
 * updates and starts the chosen client. All network and disk work runs off the Swing thread.
 */
public final class LauncherWindow extends JFrame {

    private static final long serialVersionUID = 1L;

    private final transient LauncherConfig config;
    private final transient EdoviaClient edovia;
    private final transient TrustedKey trustedKey;
    private final transient Images images = new Images();
    private final transient LocalState state;
    private final transient Map<String, ClientManifest> ready = new ConcurrentHashMap<>();
    private boolean offline;

    private transient LauncherInfo info;
    private transient Theme theme;
    private transient BufferedImage logo;
    private transient BufferedImage background;
    private transient LauncherClient selected;

    private final JLabel statusLine = new JLabel(" ");
    private final JProgressBar progress = new JProgressBar(0, 1000);
    private final JButton play = new JButton("Play");
    private final JPanel whatsNew = new JPanel(new BorderLayout()) {
        private static final long serialVersionUID = 1L;

        @Override
        public Dimension getMaximumSize() {
            // Never stretch taller than its text in a BoxLayout.
            return new Dimension(super.getMaximumSize().width, getPreferredSize().height);
        }
    };
    private boolean busy;

    /**
     * Creates the window. Call {@link #start()} to load the server.
     *
     * @param config which server this launcher is for
     */
    public LauncherWindow(LauncherConfig config) {
        super("Launcher");
        this.config = config;
        this.edovia = EdoviaClient.builder().baseUrl(config.apiUrl()).build();
        this.trustedKey = TrustedKey.of(config.trustedKey());
        this.state = new LocalState(config.dataFolder());
        whatsNew.setOpaque(false);
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(820, 520));
        setSize(960, 600);
        setLocationRelativeTo(null);
        showMessage("Loading…", null);
    }

    /** Loads the server's launcher info and draws it. */
    public void start() {
        showMessage("Loading…", null);
        CompletableFuture.supplyAsync(() -> {
            LauncherInfo loaded = edovia.launcher().info(config.serverId());
            LauncherBranding b = loaded.branding();
            logo = images.load(b.logoUrl());
            background = images.load(b.backgroundUrl());
            BufferedImage icon = images.load(b.iconUrl());
            SwingUtilities.invokeLater(() -> {
                if (icon != null) {
                    setIconImage(icon);
                }
            });
            return loaded;
        }).whenComplete((loaded, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                LauncherInfo cached = state.offlineInfo(config.serverId());
                if (cached == null) {
                    showMessage("Couldn't reach the server. Check your connection.", this::start);
                    return;
                }
                offline = true;
                show(cached, null, null);
                statusLine.setText("You're offline, so updates can't be checked. You can still play.");
                return;
            }
            offline = false;
            state.remember(loaded);
            info = loaded;
            theme = Theme.of(loaded.branding());
            selected = loaded.defaultClient();
            setTitle(loaded.branding().title());
            render();
            checkForUpdates(selected, false);
        }));
    }

    // ------------------------------------------------------------------ layout

    private void render() {
        JPanel root = new Backdrop();
        root.setLayout(new BorderLayout());
        if ("minimal".equals(theme.template())) {
            root.add(minimal(), BorderLayout.CENTER);
        } else {
            root.add(sidebar(), BorderLayout.WEST);
            root.add(main(), BorderLayout.CENTER);
        }
        if (offline) {
            root.add(banner("Offline: Edovia can't be reached right now.", new Color(0x3f3f46), new Color(0xe4e4e7)), BorderLayout.NORTH);
        } else if (info.status() != null && info.status().maintenance()) {
            root.add(banner("The server is in maintenance. You may not be able to log in yet.", new Color(0x92400e), new Color(0xfef3c7)), BorderLayout.NORTH);
        }
        refreshWhatsNew();
        setContentPane(root);
        refreshPlay();
        revalidate();
        repaint();
    }

    /** Modern Dark and Gaming: client list on the left. */
    private JComponent sidebar() {
        JPanel side = panel(new BorderLayout());
        side.setPreferredSize(new Dimension(240, 0));
        side.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, theme.border()),
                BorderFactory.createEmptyBorder(20, 16, 16, 16)));
        side.setOpaque(true);
        side.setBackground(theme.surface());

        JLabel heading = label(gaming() ? info.branding().title().toUpperCase(Locale.ROOT) : "Clients", gaming() ? 15f : 12f,
                gaming() ? Font.BOLD : Font.PLAIN, gaming() ? theme.text() : theme.muted());
        heading.setBorder(BorderFactory.createEmptyBorder(0, 4, 12, 0));
        side.add(heading, BorderLayout.NORTH);

        JList<LauncherClient> list = new JList<>(info.clients().toArray(new LauncherClient[0]));
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setOpaque(false);
        list.setCellRenderer(new ClientCell());
        if (selected != null) {
            list.setSelectedValue(selected, false);
        }
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && list.getSelectedValue() != null) {
                selected = list.getSelectedValue();
                refreshWhatsNew();
                refreshPlay();
                checkForUpdates(selected, false);
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(null);
        side.add(scroll, BorderLayout.CENTER);

        if (info.branding().showStatus()) {
            side.add(statusDot(), BorderLayout.SOUTH);
        }
        return side;
    }

    private JComponent main() {
        JPanel main = panel(new BorderLayout());
        main.setBorder(BorderFactory.createEmptyBorder(28, 32, 24, 32));

        JPanel header = panel(null);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        if (logo != null) {
            JLabel l = new JLabel(new ImageIcon(Images.fit(logo, 320, 72)));
            l.setAlignmentX(Component.LEFT_ALIGNMENT);
            header.add(l);
            header.add(Box.createVerticalStrut(10));
        } else {
            String title = gaming() ? info.branding().title().toUpperCase(Locale.ROOT) : info.branding().title();
            JLabel t = label(title, gaming() ? 30f : 26f, Font.BOLD, theme.text());
            if (gaming()) {
                t.setFont(t.getFont().deriveFont(Font.BOLD | Font.ITALIC));
            }
            header.add(t);
        }
        if (info.branding().tagline() != null) {
            header.add(label(info.branding().tagline(), 13f, Font.PLAIN, theme.muted()));
        }
        main.add(header, BorderLayout.NORTH);

        JPanel news = panel(null);
        news.setLayout(new BoxLayout(news, BoxLayout.Y_AXIS));
        news.setBorder(BorderFactory.createEmptyBorder(20, 0, 12, 0));
        whatsNew.setAlignmentX(Component.LEFT_ALIGNMENT);
        news.add(whatsNew);
        {
            List<NewsItem> items = info.branding().showNews() ? info.news() : List.of();
            for (NewsItem item : items) {
                news.add(newsCard(item));
                news.add(Box.createVerticalStrut(8));
            }
            JScrollPane scroll = new JScrollPane(news);
            scroll.setOpaque(false);
            scroll.getViewport().setOpaque(false);
            scroll.setBorder(null);
            scroll.getVerticalScrollBar().setUnitIncrement(16);
            main.add(scroll, BorderLayout.CENTER);
        }

        main.add(footer(), BorderLayout.SOUTH);
        return main;
    }

    /** Minimal: one centred column. */
    private JComponent minimal() {
        JPanel column = panel(new GridBagLayout());
        JPanel box = panel(null);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setPreferredSize(new Dimension(360, 440));

        if (logo != null) {
            box.add(centered(new JLabel(new ImageIcon(Images.fit(logo, 260, 80)))));
        } else {
            box.add(centered(label(info.branding().title(), 26f, Font.BOLD, theme.text())));
        }
        if (info.branding().tagline() != null) {
            box.add(centered(label(info.branding().tagline(), 13f, Font.PLAIN, theme.muted())));
        }
        box.add(Box.createVerticalStrut(24));

        if (info.clients().size() > 1) {
            JComboBox<LauncherClient> combo = new JComboBox<>(info.clients().toArray(new LauncherClient[0]));
            combo.setSelectedItem(selected);
            combo.setRenderer(new DefaultListCellRenderer() {
                private static final long serialVersionUID = 1L;

                @Override
                public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean sel, boolean focus) {
                    LauncherClient c = (LauncherClient) value;
                    return super.getListCellRendererComponent(list, c == null ? "" : c.name() + "   " + c.version(), index, sel, focus);
                }
            });
            combo.addActionListener(e -> {
                selected = (LauncherClient) combo.getSelectedItem();
                refreshWhatsNew();
                refreshPlay();
                checkForUpdates(selected, false);
            });
            combo.setMaximumSize(new Dimension(360, 36));
            combo.setBackground(theme.surface());
            combo.setForeground(theme.text());
            combo.setBorder(BorderFactory.createLineBorder(theme.border()));
            box.add(combo);
            box.add(Box.createVerticalStrut(12));
        } else if (selected != null) {
            box.add(centered(label(selected.name() + "  ·  " + selected.version(), 13f, Font.PLAIN, theme.muted())));
            box.add(Box.createVerticalStrut(12));
        }

        play.setMaximumSize(new Dimension(360, 44));
        play.setAlignmentX(Component.CENTER_ALIGNMENT);
        stylePlay();
        box.add(play);
        box.add(Box.createVerticalStrut(12));
        progress.setMaximumSize(new Dimension(360, 6));
        styleProgress();
        box.add(progress);
        box.add(Box.createVerticalStrut(8));
        statusLine.setForeground(theme.muted());
        box.add(centered(statusLine));
        box.add(Box.createVerticalStrut(12));
        whatsNew.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(whatsNew);
        box.add(Box.createVerticalStrut(8));
        box.add(centered(settingsLink()));
        if (info.branding().showStatus()) {
            box.add(Box.createVerticalStrut(8));
            JComponent dot = statusDot();
            box.add(centered(dot));
        }
        column.add(box);
        return column;
    }

    private JComponent footer() {
        JPanel footer = panel(new BorderLayout(16, 0));
        footer.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
        JPanel left = panel(new BorderLayout(0, 6));
        styleProgress();
        statusLine.setForeground(theme.muted());
        JPanel top = panel(new BorderLayout(12, 0));
        top.add(statusLine, BorderLayout.CENTER);
        top.add(settingsLink(), BorderLayout.EAST);
        left.add(top, BorderLayout.NORTH);
        left.add(progress, BorderLayout.SOUTH);
        footer.add(left, BorderLayout.CENTER);
        play.setPreferredSize(new Dimension(gaming() ? 170 : 150, gaming() ? 52 : 44));
        stylePlay();
        footer.add(play, BorderLayout.EAST);
        return footer;
    }

    private JComponent newsCard(NewsItem item) {
        JPanel card = new Rounded(theme.surface(), 10);
        card.setLayout(new BorderLayout(0, 4));
        card.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        card.add(label(item.title(), 14f, Font.BOLD, theme.text()), BorderLayout.NORTH);
        if (item.summary() != null && !item.summary().isBlank()) {
            card.add(label("<html>" + escape(item.summary()) + "</html>", 12f, Font.PLAIN, theme.muted()), BorderLayout.CENTER);
        }
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
        if (item.url() != null) {
            card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            card.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    openLink(item.url());
                }
            });
        }
        return card;
    }

    private JComponent statusDot() {
        ServerStatus s = info.status();
        boolean online = s != null && s.online();
        String text = online ? s.onlinePlayers() + (s.onlinePlayers() == 1 ? " player online" : " players online") : "Server offline";
        JLabel label = label("●  " + text, 12f, Font.PLAIN, theme.muted());
        label.setForeground(online ? new Color(0x34d399) : theme.muted());
        label.setBorder(BorderFactory.createEmptyBorder(8, 4, 0, 0));
        return label;
    }

    private JComponent banner(String text, Color background, Color foreground) {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.CENTER));
        bar.setBackground(background);
        JLabel l = label(text, 12f, Font.BOLD, foreground);
        bar.add(l);
        return bar;
    }

    private void showMessage(String text, Runnable retry) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(new Color(0x111114));
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        JLabel l = new JLabel(text);
        l.setForeground(new Color(0xd4d4d8));
        l.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(l);
        if (retry != null) {
            JButton again = new JButton("Try again");
            again.setAlignmentX(Component.CENTER_ALIGNMENT);
            again.addActionListener(e -> retry.run());
            box.add(Box.createVerticalStrut(12));
            box.add(again);
        }
        p.add(box, new GridBagConstraints());
        setContentPane(p);
        revalidate();
        repaint();
    }

    // ------------------------------------------------------------------ play

    private Path folderFor(LauncherClient client) {
        return folderFor(client.id());
    }

    private Path folderFor(String clientId) {
        return config.dataFolder().resolve("clients").resolve(clientId);
    }

    private void refreshPlay() {
        for (var l : play.getActionListeners()) {
            play.removeActionListener(l);
        }
        play.addActionListener(e -> playSelected());
        if (selected == null) {
            play.setText("No clients yet");
            play.setEnabled(false);
            statusLine.setText("This server hasn't published a client yet.");
            return;
        }
        play.setEnabled(!busy);
        play.setText(busy ? "Updating…" : "Play");
    }

    /**
     * Brings a client up to date in the background, like the launcher does when it opens: fetch and
     * verify its manifest, then download what changed.
     */
    private void checkForUpdates(LauncherClient client, boolean thenPlay) {
        if (client == null || offline || busy) {
            return;
        }
        busy = true;
        refreshPlay();
        status("Checking for updates…", false);
        progress.setValue(0);
        ClientInstaller installer = new ClientInstaller(folderFor(client));

        CompletableFuture.supplyAsync(() -> {
            ClientManifest manifest = edovia.launcher().manifest(config.serverId(), client.id(), trustedKey);
            if (!installer.isUpToDate(manifest)) {
                installer.install(manifest, this::onProgress);
            }
            state.remember(manifest);
            return manifest;
        }).whenComplete((manifest, error) -> SwingUtilities.invokeLater(() -> {
            busy = false;
            refreshPlay();
            boolean current = client.equals(selected);
            if (error == null) {
                ready.put(client.id(), manifest);
                if (current) {
                    progress.setValue(1000);
                    status(client.name() + " " + manifest.version() + " is up to date. Ready to play!", false);
                }
                if (thenPlay && current) {
                    launch(manifest);
                }
                return;
            }
            Throwable cause = error.getCause() != null ? error.getCause() : error;
            if (!current) {
                return;
            }
            progress.setValue(0);
            if (cause instanceof EdoviaManifestException) {
                status("A file failed its security check, so it wasn't installed. Try again later.", true);
            } else if (installer.installedVersionId() != null) {
                status("Couldn't check for updates. Ready to play anyway.", false);
            } else {
                status("Couldn't download the game: " + cause.getMessage(), true);
            }
        }));
    }

    private void playSelected() {
        LauncherClient client = selected;
        if (client == null || busy) {
            return;
        }
        ClientManifest manifest = ready.get(client.id());
        if (manifest == null && new ClientInstaller(folderFor(client)).installedVersionId() != null) {
            // Installed before, but this run couldn't check for updates: start what's there.
            manifest = state.offlineManifest(config.serverId(), client.id());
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
        status("Starting " + manifest.name() + "…", false);
        ClientInstaller installer = new ClientInstaller(folderFor(manifest.clientId()));

        CompletableFuture.runAsync(() -> {
            try {
                installer.launch(manifest);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }).whenComplete((ok, error) -> SwingUtilities.invokeLater(() -> {
            busy = false;
            refreshPlay();
            if (error != null) {
                Throwable cause = error.getCause() != null ? error.getCause() : error;
                status("Couldn't start the game: " + cause.getMessage(), true);
                return;
            }
            afterLaunch();
        }));
    }

    /** Closes (with a countdown), minimizes or stays, as the player chose in Settings. */
    private void afterLaunch() {
        switch (state.afterLaunch()) {
            case KEEP:
                status("The game is running.", false);
                break;
            case MINIMIZE:
                status("The game is running.", false);
                setState(JFrame.ICONIFIED);
                break;
            default:
                int[] left = {5};
                status("The game is running. Closing in " + left[0] + "…", false);
                Timer timer = new Timer(1000, null);
                timer.addActionListener(e -> {
                    left[0]--;
                    if (left[0] <= 0) {
                        timer.stop();
                        dispose();
                        System.exit(0);
                    }
                    status("The game is running. Closing in " + left[0] + "…", false);
                });
                timer.start();
        }
    }

    private JComponent settingsLink() {
        JButton settings = new JButton("Settings");
        settings.setBorderPainted(false);
        settings.setContentAreaFilled(false);
        settings.setFocusPainted(false);
        settings.setForeground(theme.muted());
        settings.setFont(settings.getFont().deriveFont(Font.PLAIN, 12f));
        settings.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        settings.addActionListener(e -> {
            Object choice = JOptionPane.showInputDialog(this, "When the game starts:", "Settings",
                    JOptionPane.PLAIN_MESSAGE, null, LocalState.AfterLaunch.values(), state.afterLaunch());
            if (choice instanceof LocalState.AfterLaunch) {
                state.setAfterLaunch((LocalState.AfterLaunch) choice);
            }
        });
        return settings;
    }

    /** Shows the selected client's release notes, if it has any. */
    private void refreshWhatsNew() {
        whatsNew.removeAll();
        if (selected != null && selected.notes() != null && !selected.notes().isBlank()) {
            JPanel card = new Rounded(Theme.mix(theme.accent(), theme.surface(), 0.82), 10);
            card.setLayout(new BorderLayout(0, 4));
            card.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
            card.add(label("What's new in " + selected.version(), 13f, Font.BOLD, theme.text()), BorderLayout.NORTH);
            String notes = escape(selected.notes().strip()).replace("\n", "<br>");
            card.add(label("<html>" + notes + "</html>", 12f, Font.PLAIN, theme.muted()), BorderLayout.CENTER);
            whatsNew.add(card, BorderLayout.CENTER);
            whatsNew.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        }
        whatsNew.revalidate();
        whatsNew.repaint();
    }

    private void status(String text, boolean error) {
        statusLine.setText(text);
        statusLine.setForeground(error ? new Color(0xf87171) : theme.muted());
    }

    private void onProgress(InstallProgress p) {
        SwingUtilities.invokeLater(() -> {
            progress.setValue((int) Math.round(p.fraction() * 1000));
            if (p.currentFile() != null && p.downloading()) {
                status("Downloading update  ·  " + size(p.doneBytes()) + " of " + size(p.totalBytes()), false);
            }
        });
    }
    // ------------------------------------------------------------------ helpers

    private boolean gaming() {
        return "gaming".equals(theme.template());
    }

    private void stylePlay() {
        play.setBackground(theme.accent());
        play.setForeground(theme.onAccent());
        play.setFocusPainted(false);
        play.setBorderPainted(false);
        play.setOpaque(true);
        play.setFont(play.getFont().deriveFont(Font.BOLD, gaming() ? 18f : 15f));
        play.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    private void styleProgress() {
        progress.setForeground(theme.accent());
        progress.setBackground(theme.border());
        progress.setBorderPainted(false);
        progress.setPreferredSize(new Dimension(100, 6));
        progress.setMinimumSize(new Dimension(10, 6));
    }

    private static JPanel panel(java.awt.LayoutManager layout) {
        JPanel p = layout == null ? new JPanel() : new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    private static JLabel label(String text, float size, int style, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(style, size));
        l.setForeground(color);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private static JComponent centered(JComponent c) {
        c.setAlignmentX(Component.CENTER_ALIGNMENT);
        if (c instanceof JLabel) {
            ((JLabel) c).setHorizontalAlignment(SwingConstants.CENTER);
        }
        return c;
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

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static void openLink(String url) {
        if (!(url.startsWith("https://") || url.startsWith("http://"))) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (Exception ignored) {
            // Nothing useful to do if the system has no browser.
        }
    }

    /** Paints the template background, and the server's background image for Gaming and Modern Dark. */
    private final class Backdrop extends JPanel {
        private static final long serialVersionUID = 1L;

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setColor(theme.background());
            g2.fillRect(0, 0, getWidth(), getHeight());
            if (background != null && !"minimal".equals(theme.template())) {
                double scale = Math.max((double) getWidth() / background.getWidth(), (double) getHeight() / background.getHeight());
                int w = (int) (background.getWidth() * scale);
                int h = (int) (background.getHeight() * scale);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.drawImage(background, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
                g2.setColor(new Color(0, 0, 0, gaming() ? 140 : 190));
                g2.fillRect(0, 0, getWidth(), getHeight());
            } else if (gaming()) {
                g2.setPaint(new java.awt.GradientPaint(0, 0, Theme.mix(theme.accent(), theme.background(), 0.75f),
                        0, getHeight(), theme.background()));
                g2.fillRect(0, 0, getWidth(), getHeight());
            }
            g2.dispose();
        }
    }

    private static final class Rounded extends JPanel {
        private static final long serialVersionUID = 1L;
        private final Color fill;
        private final int radius;

        Rounded(Color fill, int radius) {
            this.fill = fill;
            this.radius = radius;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
            g2.dispose();
        }
    }

    private final class ClientCell extends JPanel implements javax.swing.ListCellRenderer<LauncherClient> {
        private static final long serialVersionUID = 1L;
        private final JLabel name = new JLabel();
        private final JLabel version = new JLabel();
        private boolean selectedRow;

        ClientCell() {
            setLayout(new BorderLayout(0, 2));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
            add(name, BorderLayout.NORTH);
            add(version, BorderLayout.SOUTH);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends LauncherClient> list, LauncherClient value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            selectedRow = isSelected;
            name.setText(value.name());
            name.setFont(name.getFont().deriveFont(Font.BOLD, 13f));
            name.setForeground(theme.text());
            version.setText(value.version());
            version.setFont(version.getFont().deriveFont(Font.PLAIN, 11f));
            version.setForeground(isSelected ? Theme.mix(theme.accent(), Color.WHITE, 0.4) : theme.muted());
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (selectedRow) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(theme.accent().getRed(), theme.accent().getGreen(), theme.accent().getBlue(), 50));
                g2.fillRoundRect(0, 2, getWidth(), getHeight() - 4, 10, 10);
                g2.setColor(theme.accent());
                g2.fillRoundRect(0, 8, 3, getHeight() - 16, 3, 3);
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    /** For tests and screenshots: the info shown, or {@code null} before it loads. */
    LauncherInfo info() {
        return info;
    }

    /** For tests and screenshots: draw already-loaded info without the network. */
    void show(LauncherInfo loaded, BufferedImage logoImage, BufferedImage backgroundImage) {
        info = loaded;
        theme = Theme.of(loaded.branding());
        logo = logoImage;
        background = backgroundImage;
        selected = loaded.defaultClient();
        setTitle(loaded.branding().title());
        render();
    }
}
