package com.y271727uy.frmc.forgeturbo;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.function.Consumer;

/** Immutable snapshot taken before the first Forge worker is created. Zero inherits the host value. */
record SmoothBootSettings(int modCount, int reloadCount, int mainCount, int bootstrapCount,
                          int mod, int reload, int main, int bootstrap, int io, int game, int integrated) {
    static SmoothBootSettings load(Path instance, Properties overrides, Consumer<String> log) {
        JsonObject root = new JsonObject();
        if (instance != null) {
            Path path = instance.resolve("config/smoothboot.json");
            try {
                if (Files.isRegularFile(path)) {
                    root = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                } else log.accept("SmoothBoot: no config, inheriting defaults unless overridden");
            } catch (IOException | RuntimeException ex) {
                log.accept("SmoothBoot: ignoring invalid config: " + ex);
            }
        }
        Reader r = new Reader(root, overrides, log);
        return new SmoothBootSettings(r.count("modLoading"), r.count("resourceReload"), r.count("main"),
                r.count("bootstrap"), r.priority("modLoading"), r.priority("resourceReload"), r.priority("main"),
                r.priority("bootstrap"), r.priority("io"), r.priority("game"), r.priority("integratedServer"));
    }

    private record Reader(JsonObject root, Properties overrides, Consumer<String> log) {
        int count(String key) { return value("threadCount", key, key + "Threads", 256); }
        int priority(String key) {
            return value("threadPriority", key, key.equals("modLoading") ? key : key + "Priority", 10);
        }
        int value(String group, String key, String property, int max) {
            String raw = overrides.getProperty("frmc.smoothboot." + property);
            try {
                if (raw == null) {
                    if (!root.has(group)) return 0;
                    JsonElement entry = root.getAsJsonObject(group).get(key);
                    if (entry == null) return 0;
                    raw = entry.getAsJsonPrimitive().getAsString();
                }
                int n = Integer.parseInt(raw.trim());
                if (n >= 0 && n <= max) return n;
            } catch (RuntimeException ignored) {
                // An invalid option must not discard the rest of the configuration.
            }
            log.accept("SmoothBoot: invalid " + group + "." + key + ", retaining original value");
            return 0;
        }
    }
}
