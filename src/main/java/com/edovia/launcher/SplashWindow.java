package com.edovia.launcher;

import com.edovia.core.ClientManifest;
import com.edovia.core.EdoviaManifestException;
import com.edovia.core.InstallProgress;
import com.edovia.core.LauncherBranding;
import com.edovia.core.LauncherClient;
import com.edovia.core.LauncherInfo;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.image.BufferedImage;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The small window the launcher opens with. It shows the server's look while Edovia is asked for
 * the launcher info, then either hands over to the full {@link LauncherWindow} or, for the compact
 * layout, stays as it is: it checks for updates, downloads them and starts the game by itself,
 * with no buttons unless something goes wrong.
 */
public final class SplashWindow extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final int WIDTH = 480;
    private static final int HEIGHT = 300;

    private final transient Updater updater;
    private transient Theme theme;
    private transient BufferedImage logo;
    private transient Backdrop backdrop;
    private String title;
    private String tagline;
    private transient LaunchNotice notice;

    private final JLabel statusLine = Ui.label(" ", Theme.FALLBACK, Color.WHITE);
    private transient Ui.Progress progress;
    private final JPanel bottom = Ui.clear(new BorderLayout(0, 10));
    private transient LauncherWindow full;

    /**
     * Creates the window in the look last seen for this server, or a neutral one on the first run.
     *
     * @param config which server this launcher is for
     */
    public SplashWindow(LauncherConfig config) {
        super("Launcher");
        this.updater = new Updater(config, new LocalState(config.dataFolder()));
        LauncherBranding cached = updater.state().cachedBranding();
        LauncherBranding look = cached != null ? cached
                : new LauncherBranding("full", "nightfall", "Launcher", null, null, null, null, null, true, true);
        theme = Theme.of(look);
        backdrop = new Backdrop(theme, null, true);
        title = look.title();
        tagline = look.tagline();
        setTitle(title);
        setIconImages(Images.edoviaIcons());
        setUndecorated(true);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(WIDTH, HEIGHT);
        setLocationRelativeTo(null);
        Ui.roundCorners(this, 16);
        render();
    }

    /** Asks Edovia for the launcher and carries on from there. */
    public void start() {
        status("Connecting…");
        progress.setValue(0);
        updater.load().whenComplete((loaded, error) -> SwingUtilities.invokeLater(() -> {
            if (error == null) {
                if (loaded.info().branding().compact()) {
                    restyle(loaded);
                    updateAndPlay(loaded.info());
                } else {
                    openFull(loaded, false);
                }
                return;
            }
            LauncherInfo cached = updater.state().offlineInfo(updater.serverId());
            if (cached == null) {
                fail("Couldn't reach the server. Check your connection.");
            } else if (cached.branding().compact()) {
                playOffline(cached, "You're offline. Starting your installed game…");
            } else {
                openFull(Updater.Loaded.offline(cached), true);
            }
        }));
    }

    /** For tests: the full window once it took over, or {@code null}. */
    LauncherWindow full() {
        return full;
    }

    private void openFull(Updater.Loaded loaded, boolean offline) {
        full = new LauncherWindow(updater);
        full.setLocation(getX() + getWidth() / 2 - full.getWidth() / 2, getY() + getHeight() / 2 - full.getHeight() / 2);
        full.open(loaded, offline);
        full.setVisible(true);
        dispose();
    }

    private void restyle(Updater.Loaded loaded) {
        LauncherBranding b = loaded.info().branding();
        theme = Theme.of(b);
        title = b.title();
        tagline = b.tagline();
        logo = loaded.logo();
        backdrop = new Backdrop(theme, loaded.background(), true);
        notice = loaded.extras().notice();
        setTitle(title);
        if (loaded.icon() != null || loaded.logo() != null) {
            setIconImage(loaded.icon() != null ? loaded.icon() : loaded.logo());
        }
        render();
    }

    // ------------------------------------------------------------------ compact flow

    private void updateAndPlay(LauncherInfo info) {
        LauncherClient client = info.defaultClient();
        if (client == null) {
            fail("This server hasn't published a game yet.");
            return;
        }
        status("Checking for updates…");
        updater.update(client, this::onProgress).whenComplete((manifest, error) -> SwingUtilities.invokeLater(() -> {
            if (error == null) {
                progress.setValue(1);
                play(manifest);
                return;
            }
            Throwable cause = Updater.cause(error);
            if (cause instanceof EdoviaManifestException) {
                fail("A file failed its security check, so it wasn't installed.");
                return;
            }
            ClientManifest installed = updater.offline(client.id());
            if (installed != null) {
                status("Couldn't check for updates. Starting anyway…");
                play(installed);
            } else {
                fail("Couldn't download the game. Check your connection.");
            }
        }));
    }

    private void playOffline(LauncherInfo info, String message) {
        restyle(Updater.Loaded.offline(info));
        LauncherClient client = info.defaultClient();
        ClientManifest installed = client == null ? null : updater.offline(client.id());
        if (installed == null) {
            fail("Couldn't reach the server. Check your connection.");
            return;
        }
        status(message);
        progress.setValue(1);
        play(installed);
    }

    private void play(ClientManifest manifest) {
        LaunchNotice.countDown(notice, left -> status("Starting in " + left + " s"), () -> launch(manifest));
    }

    private void launch(ClientManifest manifest) {
        status("Starting " + manifest.name() + "…");
        updater.launch(manifest).whenComplete((ok, error) -> SwingUtilities.invokeLater(() -> {
            if (error != null) {
                fail("Couldn't start the game: " + Updater.cause(error).getMessage());
                return;
            }
            status("Have fun!");
            Timer close = new Timer(1200, e -> {
                dispose();
                updater.exit();
            });
            close.setRepeats(false);
            close.start();
        }));
    }

    private void onProgress(InstallProgress p) {
        SwingUtilities.invokeLater(() -> {
            progress.setValue(p.fraction());
            if (p.downloading()) {
                status("Downloading update  ·  " + LauncherWindow.size(p.doneBytes()) + " of "
                        + LauncherWindow.size(p.totalBytes()));
            }
        });
    }

    // ------------------------------------------------------------------ drawing

    private void status(String text) {
        statusLine.setFont(Theme.covering(theme.body(13f, Font.BOLD), text));
        statusLine.setText(text);
    }

    /** Swaps the status and progress for Try again and Close, the only buttons this window has. */
    private void fail(String message) {
        bottom.removeAll();
        JLabel l = Ui.label(message, theme.body(13f, Font.BOLD), theme.light() ? new Color(0xb91c1c) : new Color(0xfca5a5));
        bottom.add(l, BorderLayout.NORTH);
        JPanel buttons = Ui.clear(new FlowLayout(FlowLayout.LEFT, 0, 0));
        Ui.QuietButton retry = new Ui.QuietButton(theme, "Try again", true);
        retry.addActionListener(e -> {
            render();
            start();
        });
        Ui.QuietButton close = new Ui.QuietButton(theme, "Close", false);
        close.setForeground(textOnArt(false));
        close.addActionListener(e -> System.exit(0));
        buttons.add(retry);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(close);
        bottom.add(buttons, BorderLayout.SOUTH);
        bottom.revalidate();
        bottom.repaint();
    }

    private Color textOnArt(boolean muted) {
        return muted ? (theme.light() ? theme.muted() : new Color(0xe4e4e7)) : theme.text();
    }

    private void render() {
        progress = new Ui.Progress(theme);
        JPanel root = new JPanel(new BorderLayout()) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = Ui.smooth(g);
                backdrop.paint(g2, getWidth(), getHeight());
                g2.setColor(theme.border());
                g2.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
            }
        };
        root.setBorder(BorderFactory.createEmptyBorder(0, 32, 26, 32));

        JPanel middle = Ui.clear(new GridBagLayout());
        JPanel brand = Ui.clear(null);
        brand.setLayout(new BoxLayout(brand, BoxLayout.Y_AXIS));
        if (logo != null) {
            JLabel l = new JLabel(new ImageIcon(Images.fit(logo, 320, 96)));
            l.setAlignmentX(Component.CENTER_ALIGNMENT);
            brand.add(l);
        } else {
            String name = theme.heading(title);
            float size = 40f;
            while (size > 20f && Ui.width(Theme.covering(theme.display(size), name), name) > WIDTH - 70) {
                size -= 2f;
            }
            JLabel t = Ui.label(name, theme.display(size), textOnArt(false));
            t.setAlignmentX(Component.CENTER_ALIGNMENT);
            brand.add(t);
        }
        if (tagline != null && !tagline.isBlank()) {
            JLabel tag = Ui.label(tagline, theme.body(14.5f, Font.PLAIN), textOnArt(true));
            tag.setAlignmentX(Component.CENTER_ALIGNMENT);
            tag.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
            brand.add(tag);
        }
        middle.add(brand, new GridBagConstraints());
        root.add(middle, BorderLayout.CENTER);

        bottom.removeAll();
        JPanel line = Ui.clear(new BorderLayout(12, 0));
        statusLine.setFont(theme.body(13f, Font.BOLD));
        statusLine.setForeground(textOnArt(false));
        line.add(statusLine, BorderLayout.CENTER);
        JLabel version = Ui.label("v" + Main.version(), theme.body(12f, Font.PLAIN), textOnArt(true));
        line.add(version, BorderLayout.EAST);
        if (notice == null) {
            bottom.add(line, BorderLayout.NORTH);
        } else {
            JPanel lines = Ui.clear(new BorderLayout(0, 12));
            lines.add(Ui.noticeCard(theme, notice.text(), 290), BorderLayout.NORTH);
            lines.add(line, BorderLayout.SOUTH);
            bottom.add(lines, BorderLayout.NORTH);
        }
        progress.setPreferredSize(new Dimension(100, 5));
        bottom.add(progress, BorderLayout.SOUTH);
        root.add(bottom, BorderLayout.SOUTH);

        setContentPane(root);
        Ui.draggable(this, root);
        revalidate();
        repaint();
    }
}
