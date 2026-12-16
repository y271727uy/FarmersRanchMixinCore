package com.y271727uy.frmc.forgeturbo.mixin;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MixinIndexTest {
    public record Config(String getMixinPackage, Set<String> getTargets) {}

    @Test void verifyRealLoops() throws Exception {
        for (String name : List.of(MixinIndexPatch.PROCESSOR, MixinIndexPatch.CONFIG)) {
            try (var stream = getClass().getResourceAsStream("/" + name + ".class")) {
                assertNotNull(stream);
                byte[] patched = MixinIndexPatch.patch(stream.readAllBytes());
                assertNotNull(patched, name);
                assertNull(MixinIndexPatch.patch(patched));
                ClassNode node = new ClassNode();
                new ClassReader(patched).accept(node, 0);
                assertTrue(node.version >= Opcodes.V1_8, "static interface methods require class version 52+");
                for (MethodNode m : node.methods) new Analyzer<>(new BasicVerifier()).analyze(name, m);
            }
        }
    }

    @Test void preservesOrderAndOverlappingNames() throws Exception {
        Config a = new Config("one.",Set.of("x.T"));
        Config b = new Config("one.two.",Set.of("x.T", "x.U"));
        Config c = new Config("",Set.of("x.T"));
        var configs = List.of(b,c,a);
        var index = new MixinTargetIndex.Snapshot(configs, Config.class);
        assertEquals(configs,index.lookup("x.T",false));
        assertEquals(List.of(b),index.lookup("x.U",false));
        assertTrue(index.lookup("x.V",false).isEmpty());
        assertSame(configs,index.lookup("one.two.C",true));
        assertTrue(index.lookup("ones.C",true).isEmpty());
    }

    @Test void invalidationAndReentry() throws Exception {
        var loader = getClass().getClassLoader();
        Class<?> api = Class.forName("org.spongepowered.asm.mixin.extensibility.IMixinConfig",false,loader);
        var targets = new HashSet<>(Set.of("a.First"));
        Object config = java.lang.reflect.Proxy.newProxyInstance(loader,new Class<?>[]{api},(proxy,method,args) ->
                switch (method.getName()) {
                    case "getTargets" -> targets;
                    case "getMixinPackage" -> "abc.";
                    default -> throw new AssertionError(method.getName());
                });
        var list = List.of(config);
        var hook = new MixinTargetIndex();
        hook.support(loader);
        assertTrue(((List<?>)hook.apply(new Object[]{list,this,"a.Second",false,false})[0]).isEmpty());
        assertSame(list,hook.apply(new Object[]{list,this,"a.Second",false,true})[0]);
        targets.clear(); targets.add("a.Second");
        hook.apply(new Object[0]);
        assertSame(config,((List<?>)hook.apply(new Object[]{list,this,"a.Second",false,false})[0]).get(0));
        assertTrue(((List<?>)hook.apply(new Object[]{list,this,"a.First",false,false})[0]).isEmpty());
        hook.run(); hook.run();
        assertSame(list,hook.apply(new Object[]{list,this,"a.First",false,false})[0]);
    }

    @Test void compareCandidateSets() throws Exception {
        List<Config> configs = new ArrayList<>();
        for (int i=0;i<312;i++) configs.add(new Config("pkg"+i+".",Set.of("target."+(i%70),"target."+(i+100))));
        var index = new MixinTargetIndex.Snapshot(configs, Config.class);
        long before = 0, after = 0;
        for(int i=0;i<12000;i++) {
            String name = i%10 == 0 ? "pkg"+(i%312)+".M" : "target."+(i%1600);
            var actual = index.lookup(name,false);
            assertEquals(configs.stream().filter(c -> c.getTargets().contains(name)).toList(),actual);
            var packages = index.lookup(name,true);
            assertEquals(configs.stream().anyMatch(c -> name.startsWith(c.getMixinPackage())), !packages.isEmpty());
            before += 2L * configs.size(); after += packages.size() + actual.size();
        }
        System.out.println("synthetic candidates: " + before + " -> " + after);
        assertTrue(after < before/10);
    }
}
