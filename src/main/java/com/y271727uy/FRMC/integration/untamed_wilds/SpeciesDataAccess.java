package com.y271727uy.FRMC.integration.untamed_wilds;

import java.util.Map;
import java.util.function.Supplier;

/** Registration mutates several shared maps, even for unrelated entity types. */
public final class SpeciesDataAccess {
    private SpeciesDataAccess() {}

    public static synchronized <T> T lookup(Supplier<T> lookup) {
        return lookup.get();
    }

    public static synchronized void applySync(Runnable update) {
        update.run();
    }

    public static synchronized <K, V> V register(Map<K, V> entities, Map<K, ?> clients, K type, Supplier<V> registration) {
        // processData publishes the server entry before skins and variants are ready.
        boolean newEntity = !entities.containsKey(type);
        boolean newClient = !clients.containsKey(type);
        try {
            return registration.get();
        } catch (RuntimeException | Error failure) {
            if (newEntity) entities.remove(type);
            if (newClient) clients.remove(type);
            throw failure;
        }
    }
}
