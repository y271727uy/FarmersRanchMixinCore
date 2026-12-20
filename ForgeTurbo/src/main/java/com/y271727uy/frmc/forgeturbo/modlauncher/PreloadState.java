package com.y271727uy.frmc.forgeturbo.modlauncher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class PreloadState {
    static final String RUNNING_MARKER = "preload-running.txt";
    static final String JAR_CACHE_FILE = "preload-jars.txt";
    static final String STATE_FILE = "preload-state.txt";
    static final int UNCLEAN_LIMIT = 2;
    static final int DEFAULT_RECORD_EVERY = 20;
    static final long CAP_FLOOR_SECONDS = 120L;
    static final long CAP_CEILING_SECONDS = 600L;

    private PreloadState() {
    }

    static int uncleanStreak(Path dir, String fingerprint) {
        if (dir == null || fingerprint == null) {
            return 0;
        }
        Path file = dir.resolve(RUNNING_MARKER);
        if (!Files.isRegularFile(file)) {
            return 0;
        }
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            if (lines.size() < 2 || !fingerprint.equals(lines.get(0).trim())) {
                return 0;
            }
            return Integer.parseInt(lines.get(1).trim());
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    static void markRunning(Path dir, String fingerprint, int nextStreak) {
        if (dir == null || fingerprint == null) {
            return;
        }
        try {
            Files.createDirectories(dir);
            writeAtomically(dir.resolve(RUNNING_MARKER), fingerprint + "\n" + nextStreak + "\n");
        } catch (IOException | RuntimeException ignored) {
        }
    }

    static void clearRunning(Path dir) {
        if (dir == null) {
            return;
        }
        try {
            Files.deleteIfExists(dir.resolve(RUNNING_MARKER));
        } catch (IOException | RuntimeException ignored) {
        }
    }

    static long computeCapSeconds(int configuredSeconds, long recordedStartupMillis) {
        if (configuredSeconds > 0) {
            return Math.max(10L, Math.min(3600L, configuredSeconds));
        }
        long scaled = recordedStartupMillis > 0 ? (recordedStartupMillis * 3L / 2L + 999L) / 1000L : 0L;
        return Math.max(CAP_FLOOR_SECONDS, Math.min(CAP_CEILING_SECONDS, scaled));
    }

    static final class LaunchState {
        String fingerprint = "";
        int launchesSinceRecord;
        long recordedStartupMillis;
        boolean staleLastReplay;

        boolean shouldReRecord(String currentFingerprint, int recordEvery) {
            if (currentFingerprint == null || !currentFingerprint.equals(fingerprint)) {
                return false;
            }
            if (staleLastReplay) {
                return true;
            }
            return recordEvery > 0 && launchesSinceRecord >= recordEvery;
        }
    }

    static LaunchState readLaunchState(Path dir) {
        LaunchState s = new LaunchState();
        if (dir == null) {
            return s;
        }
        Path file = dir.resolve(STATE_FILE);
        if (!Files.isRegularFile(file)) {
            return s;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                switch (k) {
                    case "fingerprint" -> s.fingerprint = v;
                    case "launches" -> s.launchesSinceRecord = Integer.parseInt(v);
                    case "startupMillis" -> s.recordedStartupMillis = Long.parseLong(v);
                    case "stale" -> s.staleLastReplay = Boolean.parseBoolean(v);
                    default -> {
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
            return new LaunchState();
        }
        return s;
    }

    static void writeLaunchState(Path dir, LaunchState s) {
        if (dir == null || s == null) {
            return;
        }
        String text = "# ForgeTurbo classPreload state\n"
                + "fingerprint=" + (s.fingerprint == null ? "" : s.fingerprint) + "\n"
                + "launches=" + s.launchesSinceRecord + "\n"
                + "startupMillis=" + s.recordedStartupMillis + "\n"
                + "stale=" + s.staleLastReplay + "\n";
        try {
            Files.createDirectories(dir);
            writeAtomically(dir.resolve(STATE_FILE), text);
        } catch (IOException | RuntimeException ignored) {
        }
    }

    static final class JarSetFingerprint {
        private final Path[] jars;
        private final long[] sizes;
        private final long[] mtimes;
        private final String[] contentIds;
        private volatile boolean dirty;

        private JarSetFingerprint(List<Path> jarPaths) {
            int n = jarPaths.size();
            this.jars = jarPaths.toArray(new Path[0]);
            this.sizes = new long[n];
            this.mtimes = new long[n];
            this.contentIds = new String[n];
        }

        static JarSetFingerprint capture(List<Path> jarPaths, Path stateDir) {
            JarSetFingerprint fp = new JarSetFingerprint(jarPaths);
            Map<String, String[]> cache = readJarCache(stateDir);
            for (int i = 0; i < fp.jars.length; i++) {
                Path p = fp.jars[i];
                fp.sizes[i] = -1L;
                fp.mtimes[i] = -1L;
                try {
                    BasicFileAttributes attrs = Files.readAttributes(p, BasicFileAttributes.class);
                    fp.sizes[i] = attrs.size();
                    fp.mtimes[i] = attrs.lastModifiedTime().toMillis();
                } catch (IOException | RuntimeException e) {
                    continue;
                }
                String[] cached = cache.get(normalizeKey(p));
                if (cached == null || Long.parseLong(cached[1]) != fp.sizes[i]) {
                    fp.dirty = true;
                    continue;
                }
                if (Long.parseLong(cached[2]) == fp.mtimes[i]) {
                    fp.contentIds[i] = cached[0];
                    continue;
                }
                fp.contentIds[i] = computeZipDirectoryDigest(p);
                fp.dirty = true;
            }
            return fp;
        }

        void completeAndSave(Path stateDir) {
            for (int i = 0; i < jars.length; i++) {
                if (contentIds[i] != null || sizes[i] < 0) {
                    continue;
                }
                try {
                    BasicFileAttributes before = Files.readAttributes(jars[i], BasicFileAttributes.class);
                    if (before.size() == sizes[i] && before.lastModifiedTime().toMillis() == mtimes[i]) {
                        String id = computeZipDirectoryDigest(jars[i]);
                        BasicFileAttributes after = Files.readAttributes(jars[i], BasicFileAttributes.class);
                        if (id != null && after.size() == sizes[i] && after.lastModifiedTime().toMillis() == mtimes[i]) {
                            contentIds[i] = id;
                            dirty = true;
                        }
                    }
                } catch (IOException | RuntimeException ignored) {
                }
            }
            saveCache(stateDir);
        }

        void saveCache(Path stateDir) {
            if (!dirty || stateDir == null) {
                return;
            }
            StringBuilder sb = new StringBuilder("# ForgeTurbo jar content ids\n");
            for (int i = 0; i < jars.length; i++) {
                if (contentIds[i] != null) {
                    sb.append(contentIds[i]).append('\t')
                            .append(sizes[i]).append('\t')
                            .append(mtimes[i]).append('\t')
                            .append(normalizeKey(jars[i])).append('\n');
                }
            }
            try {
                Files.createDirectories(stateDir);
                writeAtomically(stateDir.resolve(JAR_CACHE_FILE), sb.toString());
                dirty = false;
            } catch (IOException | RuntimeException ignored) {
            }
        }

        String digest() {
            MessageDigest md = sha256();
            String head = "forgeturbo-preload-v2|java-" + Runtime.version().feature() + "\n";
            md.update(head.getBytes(StandardCharsets.UTF_8));
            for (int i = 0; i < jars.length; i++) {
                Path fn = jars[i].getFileName();
                String name = fn != null ? fn.toString() : jars[i].toString();
                String idPart = contentIds[i] != null ? ("c:" + contentIds[i]) : ("u:" + mtimes[i]);
                String line = name + "|" + sizes[i] + "|" + idPart + "\n";
                md.update(line.getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(md.digest(), 0, 16);
        }
    }

    static String computeZipDirectoryDigest(Path jar) {
        MessageDigest md = sha256();
        byte[] meta = new byte[13];
        try (ZipFile zf = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                md.update(e.getName().getBytes(StandardCharsets.UTF_8));
                long crc = e.getCrc();
                long sz = e.getSize();
                meta[0] = 0;
                for (int k = 0; k < 4; k++) {
                    meta[1 + k] = (byte) (crc >>> (8 * k));
                }
                for (int k = 0; k < 8; k++) {
                    meta[5 + k] = (byte) (sz >>> (8 * k));
                }
                md.update(meta);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static Map<String, String[]> readJarCache(Path dir) {
        Map<String, String[]> map = new HashMap<>();
        if (dir == null) {
            return map;
        }
        Path file = dir.resolve(JAR_CACHE_FILE);
        if (!Files.isRegularFile(file)) {
            return map;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\t", 4);
                if (parts.length == 4 && parts[0].length() == 64) {
                    Long.parseLong(parts[1]);
                    Long.parseLong(parts[2]);
                    map.put(parts[3], new String[]{parts[0], parts[1], parts[2]});
                }
            }
        } catch (IOException | RuntimeException e) {
            map.clear();
        }
        return map;
    }

    private static String normalizeKey(Path p) {
        return p.toAbsolutePath().normalize().toString();
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static void writeAtomically(Path target, String content) throws IOException {
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.writeString(tmp, content, StandardCharsets.UTF_8);
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
