package com.y271727uy.frmc.forgeturbo.modlauncher;

import java.nio.file.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class StagedPreloadTest {
    @TempDir Path temp;
    private final ClassLoader loader = getClass().getClassLoader();
    private ClassPreload create(List<String> plan) {
        var p = new ClassPreload(temp.resolve("classes.txt"), "test", plan, "test", 1,
                loader.getClass().getName(), Thread.currentThread().getName()).staged(true);
        p.readyCheck = ignored -> true;
        return p;
    }
    private void signal(ClassPreload p) throws Exception {
        var worker = new Thread(() -> p.transform(loader,"mod/Construct",null,null,new byte[0]),"modloading-worker-0");
        worker.start();
        worker.join(3000);
        assertFalse(worker.isAlive());
    }
    @Test void recordsOnlyMainAfterConstructionBegins() throws Exception {
        var p = create(null);
        p.transform(loader,"game/Early",null,null,new byte[0]);
        signal(p);
        p.transform(loader,"game/Later",null,null,new byte[0]);
        p.finish("title");
        assertEquals(List.of("game.Later"),Files.readAllLines(temp.resolve("classes.txt")).subList(2,3));
    }
    @Test void requiresBothSignalsAndHonoursStop() throws Exception {
        var p = create(List.of("java.lang.String"));
        p.transform(loader,"game/Early",null,null,new byte[0]);
        assertFalse(p.awaitPreload(30));
        signal(p);
        assertTrue(p.awaitPreload(3000));
        assertEquals(1,p.preloadedCount());
        p.finish("title");
        var late = create(List.of("java.lang.String"));
        late.readyCheck = ignored -> false;
        late.transform(loader,"game/Early",null,null,new byte[0]);
        signal(late);
        assertFalse(late.awaitPreload(30));
        late.finish("title");
        late.readyCheck = ignored -> true;
        late.transform(loader,"game/Later",null,null,new byte[0]);
        assertEquals(0,late.preloadedCount());
    }
    @Test void portableListAcceptsForeignFingerprintAndPlainNames() throws Exception {
        Path file = temp.resolve("classes.txt");
        assertNull(ClassPreload.readPlan(file));
        Files.write(file, List.of(ClassPreload.HEADER, "fingerprint=construct-v2:other-machine", "a.First", "a.__Generated", "a.Second"));
        assertEquals(List.of("a.First", "a.Second"), ClassPreload.readPlan(file));
        Files.write(file, List.of("a.First", "a.Second"));
        assertEquals(List.of("a.First", "a.Second"), ClassPreload.readPlan(file));
        Files.write(file, List.of("# empty", "fingerprint=portable"));
        assertNull(ClassPreload.readPlan(file));
    }
}
