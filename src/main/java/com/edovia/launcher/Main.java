package com.edovia.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Properties;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Starts the launcher. */
public final class Main {

    private Main() {
    }

    /**
     * Entry point.
     *
     * @param args ignored
     */
    public static void main(String[] args) {
        if (!SelfUpdate.handedOver() && runUpdated(args)) {
            return;
        }
        System.setProperty("awt.useSystemAAFontSettings", "on");
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
                // The default look is fine.
            }
            LauncherConfig config;
            try {
                config = LauncherConfig.load();
            } catch (IllegalStateException e) {
                JOptionPane.showMessageDialog(null, e.getMessage(), "Launcher", JOptionPane.ERROR_MESSAGE);
                System.exit(1);
                return;
            }
            SplashWindow window = new SplashWindow(config);
            window.setVisible(true);
            window.start();
            SelfUpdate.of(config).opened();
        });
    }

    /** Hands over to a newer launcher downloaded before, if there is one that works. */
    private static boolean runUpdated(String[] args) {
        try {
            SelfUpdate update = SelfUpdate.of(LauncherConfig.load());
            Path jar = update.next();
            return jar != null && update.handOver(jar, args);
        } catch (IllegalStateException e) {
            return false; // No valid settings: the normal start explains that.
        }
    }

    /**
     * Returns this launcher's version.
     *
     * @return the version, or {@code dev}
     */
    public static String version() {
        try (InputStream in = Main.class.getResourceAsStream("version.properties")) {
            Properties p = new Properties();
            if (in != null) {
                p.load(in);
            }
            String v = p.getProperty("version", "dev");
            return v.startsWith("$") ? "dev" : v;
        } catch (IOException e) {
            return "dev";
        }
    }
}