package com.y271727uy.FRMC.integration.untamed_wilds;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SpeciesDataAccessTest {
    @Test
    void concurrentLookupsSeeCompleteVariants() throws Exception {
        var server = new HashMap<Integer, Integer>();
        var client = new HashMap<Integer, Integer>();
        var registrations = new AtomicInteger();
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(8);
        try {
            var tasks = new ArrayList<Future<?>>();
            for (int i = 0; i < 8; i++) {
                tasks.add(pool.submit(() -> {
                    start.await();
                    for (int index = 0; index < 256; index++) {
                        int key = index;
                        SpeciesDataAccess.lookup(() -> {
                            if (!server.containsKey(key)) {
                                SpeciesDataAccess.register(server, client, key, () -> {
                                    registrations.incrementAndGet();
                                    server.put(key, key);
                                    Thread.yield();
                                    client.put(key, key);
                                    return key;
                                });
                            }
                            assertEquals(key, client.get(key));
                            return server.get(key);
                        });
                        SpeciesDataAccess.applySync(() -> client.put(key, key));
                    }
                    return null;
                }));
            }
            start.countDown();
            for (var task : tasks) task.get(10, TimeUnit.SECONDS);
            assertEquals(256, registrations.get());
            assertEquals(server, client);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedFirstRegistrationCanRetryWithoutDiscardingSyncedData() {
        var server = new HashMap<String, String>();
        var client = new HashMap<String, String>();
        client.put("synced", "original");
        for (String key : new String[]{"new", "synced"}) {
            assertThrows(IllegalStateException.class, () -> SpeciesDataAccess.register(server, client, key, () -> {
                server.put(key, "partial");
                client.putIfAbsent(key, "partial");
                throw new IllegalStateException();
            }));
            assertFalse(server.containsKey(key));
        }
        assertFalse(client.containsKey("new"));
        assertEquals("original", client.get("synced"));
        SpeciesDataAccess.register(server, client, "new", () -> server.put("new", "ready"));
        assertEquals("ready", server.get("new"));
    }
}
