package com.y271727uy.frmc.forgeturbo.modlauncher.fixture;

public class FixtureA {
    static {
        if (Boolean.getBoolean("forgeturbo.test.fixtureInitFails")) {
            throw new IllegalStateException("static init must not run during preload");
        }
    }
}
