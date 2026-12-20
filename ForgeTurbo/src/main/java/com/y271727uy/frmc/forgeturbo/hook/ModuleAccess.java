package com.y271727uy.frmc.forgeturbo.hook;

import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandles;
import java.util.Collections;

public final class ModuleAccess {
    private ModuleAccess() {
    }

    public static MethodHandles.Lookup openAndLookup(Instrumentation inst, Class<?> target) throws IllegalAccessException {
        Module targetMod = target.getModule();
        Module ownMod = ModuleAccess.class.getModule();
        String pkg = target.getPackageName();
        if (inst != null && targetMod != null && targetMod.isNamed() && !pkg.isEmpty()
                && !targetMod.isOpen(pkg, ownMod) && inst.isModifiableModule(targetMod)) {
            inst.redefineModule(
                    targetMod,
                    Collections.emptySet(),
                    Collections.emptyMap(),
                    Collections.singletonMap(pkg, Collections.singleton(ownMod)),
                    Collections.emptySet(),
                    Collections.emptyMap());
        }
        if (inst != null && ownMod != null && ownMod.isNamed() && targetMod != null && targetMod.isNamed()
                && !ownMod.canRead(targetMod) && inst.isModifiableModule(ownMod)) {
            inst.redefineModule(
                    ownMod,
                    Collections.singleton(targetMod),
                    Collections.emptyMap(),
                    Collections.emptyMap(),
                    Collections.emptySet(),
                    Collections.emptyMap());
        }
        return MethodHandles.privateLookupIn(target, MethodHandles.lookup());
    }
}
