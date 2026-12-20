package com.y271727uy.frmc.forgeturbo.modlauncher;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class PreloadStateTest {
    @TempDir
    Path tmp;

    private static void writeJar(Path path, String entryName, String content) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(path))) {
            ZipEntry e = new ZipEntry(entryName);
            e.setTime(1_700_000_000_000L);
            zos.putNextEntry(e);
            zos.write(content.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
    }

    @Test
    void uncleanMarkerTracksConsecutiveIncompleteLaunchesPerFingerprint() {
        assertEquals(0, PreloadState.uncleanStreak(tmp, "fpA"));
        PreloadState.markRunning(tmp, "fpA", 1);
        assertEquals(1, PreloadState.uncleanStreak(tmp, "fpA"));
        assertEquals(0, PreloadState.uncleanStreak(tmp, "fpB"));

        PreloadState.markRunning(tmp, "fpA", 2);
        assertEquals(2, PreloadState.uncleanStreak(tmp, "fpA"));

        PreloadState.clearRunning(tmp);
        assertEquals(0, PreloadState.uncleanStreak(tmp, "fpA"));
    }

    @Test
    void zipDirectoryFingerprintIgnoresMtimeRewriteWithIdenticalContents() throws Exception {
        Path jar = tmp.resolve("example-mod.jar");
        writeJar(jar, "com/example/A.class", "same-bytes-v1");

        PreloadState.JarSetFingerprint fp1 = PreloadState.JarSetFingerprint.capture(List.of(jar), tmp);
        fp1.completeAndSave(tmp);
        String digest1 = fp1.digest();

        writeJar(jar, "com/example/A.class", "same-bytes-v1");
        Files.setLastModifiedTime(jar, FileTime.fromMillis(System.currentTimeMillis() + 60_000L));

        PreloadState.JarSetFingerprint fp2 = PreloadState.JarSetFingerprint.capture(List.of(jar), tmp);
        assertEquals(digest1, fp2.digest());

        writeJar(jar, "com/example/A.class", "same-bytes-v2");
        Files.setLastModifiedTime(jar, FileTime.fromMillis(System.currentTimeMillis() + 120_000L));
        PreloadState.JarSetFingerprint fp3 = PreloadState.JarSetFingerprint.capture(List.of(jar), tmp);
        assertNotEquals(digest1, fp3.digest());
    }

    @Test
    void launchStateAndDynamicCapSecondsWorkAsExpected() {
        PreloadState.LaunchState st = new PreloadState.LaunchState();
        st.fingerprint = "fp1";
        st.launchesSinceRecord = 19;
        st.recordedStartupMillis = 200_000L;
        st.staleLastReplay = false;
        PreloadState.writeLaunchState(tmp, st);

        PreloadState.LaunchState loaded = PreloadState.readLaunchState(tmp);
        assertEquals("fp1", loaded.fingerprint);
        assertEquals(19, loaded.launchesSinceRecord);
        assertEquals(200_000L, loaded.recordedStartupMillis);
        assertFalse(loaded.shouldReRecord("fp1", 20));
        loaded.launchesSinceRecord = 20;
        assertTrue(loaded.shouldReRecord("fp1", 20));
        loaded.launchesSinceRecord = 1;
        loaded.staleLastReplay = true;
        assertTrue(loaded.shouldReRecord("fp1", 20));

        assertEquals(120L, PreloadState.computeCapSeconds(0, 10_000L));
        assertEquals(300L, PreloadState.computeCapSeconds(0, 200_000L));
        assertEquals(600L, PreloadState.computeCapSeconds(0, 900_000L));
        assertEquals(45L, PreloadState.computeCapSeconds(45, 200_000L));
    }
}
