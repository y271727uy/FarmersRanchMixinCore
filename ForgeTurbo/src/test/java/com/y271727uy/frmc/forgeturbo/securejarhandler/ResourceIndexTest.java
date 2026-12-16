package com.y271727uy.frmc.forgeturbo.securejarhandler;

import cpw.mods.jarhandling.SecureJar;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import java.util.zip.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;
import static org.junit.jupiter.api.Assertions.*;

class ResourceIndexTest {
    @TempDir Path dir;
    private final ResourceIndex index = new ResourceIndex();
    @AfterEach void release() { index.run(); }

    @Test void filteredViewsAndCleanup() throws Exception {
        Path file = dir.resolve("sample.jar");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            for (String path : List.of("test/Test.class", "assets/a/test.json", "assets/b/hidden.png", "assets/a/skip.txt")) {
                zip.putNextEntry(new ZipEntry(path)); zip.write(1); zip.closeEntry();
            }
        }
        index.start();
        var fast = new FastJarPackages(null);
        Path a = SecureJar.from((name,base) -> !name.equals("assets/b/") && !name.endsWith("skip.txt"), file).getRootPath();
        Path b = SecureJar.from(file).getRootPath();
        for (Path root : List.of(a,b)) {
            assertNotNull(fast.apply(root.getFileSystem()));
            Path assets = root.resolve("assets");
            try (var original = Files.find(assets,Integer.MAX_VALUE,(path,attr)->attr.isRegularFile())) {
                assertEquals(original.collect(Collectors.toSet()),index.apply(assets).collect(Collectors.toSet()));
            }
            assertEquals(0,index.apply(root.resolve("data")).count());
            assertNull(index.apply(assets.resolve("a")));
        }
        IntStream.range(0,100).parallel().forEach(i -> assertEquals(i%2==0?1:3,index.apply((i%2==0?a:b).resolve("assets")).count()));
        var inFlight = index.apply(a.resolve("assets"));
        index.run();
        assertEquals(1,inFlight.count());
        assertNull(index.apply(b.resolve("assets")));
        assertNull(System.getProperties().get(ResourceIndex.KEY));
        a.getFileSystem().close(); b.getFileSystem().close();
    }

    @Test void conflictsAreNeverPublished() {
        var inv = new ResourceIndex.Inventory();
        inv.add("assets/a/b"); inv.add("assets/a");
        index.publish(dir.getFileSystem(),inv,dir,null,0);
        assertNull(index.apply(Path.of("assets")));
        assertNull(ResourceIndexPatch.patch(new ClassReaderBytes().bytes()));
    }
    static class ClassReaderBytes {
        byte[] bytes() {
            var writer = new ClassWriter(0);
            writer.visit(Opcodes.V17,Opcodes.ACC_PUBLIC,"Unknown",null,"java/lang/Object",null);
            writer.visitEnd();return writer.toByteArray();
        }
    }

    @Test void supportedModernFixWalkVerifies() throws Exception {
        var jars = new ArrayList<Path>();
        try(var files=Files.list(Path.of("../lib"))) {
            files.filter(p->p.getFileName().toString().startsWith("modernfix-forge-5.27.85")).forEach(jars::add);
        }
        String mods = System.getenv("FORGETURBO_TEST_MODS");
        if (mods != null) jars.add(Path.of(mods,"modernfix-forge-5.27.93-mc1.20.1.jar"));
        Assumptions.assumeFalse(jars.isEmpty());
        for (var jar : jars) try (var zip = new ZipFile(jar.toFile())) {
            byte[] bytes = zip.getInputStream(zip.getEntry(ResourceIndexPatch.TARGET+".class")).readAllBytes();
            var patched = ResourceIndexPatch.patch(bytes);
            assertNotNull(patched);
            assertNull(ResourceIndexPatch.patch(patched));
            var node=new ClassNode(); new ClassReader(patched).accept(node,0);
            for(var m:node.methods) if(m.name.equals("lambda$new$4")) new Analyzer<>(new BasicVerifier()).analyze(node.name,m);
            System.out.println("Verified " + jar.getFileName());
        }
    }

    @Test void realJarComparison() throws Exception {
        String mods=System.getenv("FORGETURBO_TEST_MODS");
        Assumptions.assumeTrue(mods!=null);
        var fast=new FastJarPackages(null);
        int jars=0, fallback=0, count=0;
        long plain=0, combined=0, walk=0, indexed=0;
        try(var files=Files.list(Path.of(mods))) {
            for (var file:files.filter(p->p.toString().endsWith(".jar")).sorted().toList()) {
                Path root=SecureJar.from((path,base)->true,file).getRootPath();
                var fs=root.getFileSystem();
                long start=System.nanoTime();
                var old=fast.apply(fs); plain+=System.nanoTime()-start;
                System.getProperties().put(ResourceIndex.KEY,index);
                start=System.nanoTime();var result=fast.apply(fs);combined+=System.nanoTime()-start;
                System.getProperties().remove(ResourceIndex.KEY,index);
                assertEquals(old,result);
                for(String type:List.of("assets","data")) {
                    Path path=root.resolve(type);
                    if(!Files.isDirectory(path)) continue;
                    start=System.nanoTime();var stream=index.apply(path);
                    if(stream==null){fallback++;continue;}
                    var actual=stream.map(Path::toString).sorted().toList();indexed+=System.nanoTime()-start;
                    start=System.nanoTime();
                    try(var tree=Files.find(path,Integer.MAX_VALUE,(p,a)->a.isRegularFile())) {
                        var expected=tree.map(Path::toString).sorted().toList();walk+=System.nanoTime()-start;
                        assertTrue(expected.equals(actual),file.toString());count+=actual.size();
                    }
                }
                jars++;fs.close();
            }
        }
        System.out.printf("jars=%d paths=%d fallback=%d plain=%d combined=%d walk=%d indexed=%d ms%n",jars,count,fallback,plain/1000000,combined/1000000,walk/1000000,indexed/1000000);
        assertTrue(count>0);
    }
}
