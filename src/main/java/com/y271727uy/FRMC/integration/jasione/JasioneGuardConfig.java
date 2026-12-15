package com.y271727uy.FRMC.integration.jasione;

import com.y271727uy.FRMC.config.FRMCConfigPaths;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** {@code config/frmc/frmc-jasione-guard.properties}，默认关闭，重启生效。 */
final class JasioneGuardConfig {
    private static final String FILE_NAME = "frmc-jasione-guard.properties";
    private static final String DEFAULT_CONTENT = """
        # FRMC Jasione snapshot guard. Read once at game start; restart to apply. Does nothing unless Jasione is installed.
        # It only checks and reports. It never changes Jasione, enums or any game behaviour.
        #
        # Jasione replaces Enum#values() with one cached copy per enum. This compares every cache Jasione has already
        # filled with the enum's real constants after mod loading, after the server starts and when joining a world.
        # A difference means either a mod added enum constants after Jasione cached them (that content would be
        # invisible to optimized code), or some code changed the shared cached array (a Jasione analysis bug).
        # Findings go to latest.log and, on the client, to chat. Fix: set enabled=false in config/jasione.toml.
        #
        # Diagnostic only: turn it on while investigating, then off again. It relies on sun.misc.Unsafe to look at
        # Jasione's caches without disturbing them; on Java 24+ the JDK prints a one-time deprecation warning for that
        # (silence it with --sun-misc-unsafe-memory-access=allow). If a future Java removes it, the check just turns off.
        enable=false
        """;

    private JasioneGuardConfig() {
    }

    static boolean enabled() {
        try {
            Path path = FRMCConfigPaths.resolve(FILE_NAME);
            if (!Files.exists(path)) {
                Files.createDirectories(path.getParent());
                Files.writeString(path, DEFAULT_CONTENT, StandardCharsets.UTF_8);
                return false;
            }
            Properties properties = new Properties();
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
            return Boolean.parseBoolean(properties.getProperty("enable", "false").trim());
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
