package com.y271727uy.frmc.forgeturbo.boot;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarInputStream;
import java.util.jar.Manifest;

/** 把一个 jar 的全部条目读进内存。 */
record InMemoryJar(Manifest manifest, Map<String, byte[]> entries) {

    static InMemoryJar read(byte[] jarBytes) throws IOException {
        Map<String, byte[]> entries = new HashMap<>();
        try (JarInputStream in = new JarInputStream(new ByteArrayInputStream(jarBytes), false)) {
            JarEntry e;
            while ((e = in.getNextJarEntry()) != null) {
                if (!e.isDirectory()) {
                    entries.put(e.getName(), in.readAllBytes());
                }
            }
            return new InMemoryJar(in.getManifest(), entries);
        }
    }
}
