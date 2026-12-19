package com.edovia.launcher;

import java.util.Locale;
import java.util.Properties;

/**
 * Whether this is the launcher a server's Windows installer put on the computer, or the plain
 * jar. The installer build starts it with {@code -Dedovia.edition=windows}. Installers made
 * before that option are known by the property jpackage sets for every app it makes.
 */
final class Edition {

    private Edition() {
    }

    static boolean windowsInstaller() {
        return windowsInstaller(System.getProperties());
    }

    static boolean windowsInstaller(Properties system) {
        String edition = system.getProperty("edovia.edition");
        if (edition != null) {
            return "windows".equalsIgnoreCase(edition.trim());
        }
        return system.getProperty("jpackage.app-path") != null
                && system.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }
}
