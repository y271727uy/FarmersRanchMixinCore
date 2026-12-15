package com.y271727uy.frmc.forgeturbo.eventbus;

import com.y271727uy.frmc.forgeturbo.hook.Hooks;
import net.minecraftforge.eventbus.ClassLoaderFactory;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventListener;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.util.CheckClassAdapter;

import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventWrapperPatchTest {
    public static final class Listeners {
        static final AtomicInteger STATIC_CALLS = new AtomicInteger();
        final AtomicInteger calls = new AtomicInteger();

        public static void onStatic(Event event) {
            STATIC_CALLS.incrementAndGet();
        }

        public void onInstance(Event event) {
            calls.incrementAndGet();
        }

        void onPackagePrivate(Event event) {
            calls.addAndGet(10);
        }
    }

    private static byte[] read(String internalName) throws Exception {
        try (InputStream in = EventWrapperPatchTest.class.getClassLoader().getResourceAsStream(internalName + ".class")) {
            assertNotNull(in, internalName);
            return in.readAllBytes();
        }
    }

    @Test
    void patchedFactoryVerifies() throws Exception {
        byte[] patched = EventWrapperPatch.patch(read(EventWrapperPatch.TARGET));
        assertNotNull(patched);
        StringWriter out = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(patched), getClass().getClassLoader(), false, new PrintWriter(out));
        assertEquals("", out.toString());
        assertNull(EventWrapperPatch.patch(read("net/minecraftforge/eventbus/EventBus")));
    }

    /** 快速路径生成的类与 eventbus 自己生成的同名、在同一包与加载器里，调用到同一个方法。 */
    @Test
    void definesSameWrapperAsEventBus() throws Exception {
        FastEventWrappers hook = new FastEventWrappers(true);
        ClassLoaderFactory factory = new ClassLoaderFactory();
        Listeners target = new Listeners();

        Method onStatic = Listeners.class.getMethod("onStatic", Event.class);
        Class<?> staticWrapper = (Class<?>) hook.apply(factory, onStatic);
        assertNotNull(staticWrapper);
        assertEquals(factory.getUniqueName(onStatic), staticWrapper.getName());
        assertSame(Listeners.class.getClassLoader(), staticWrapper.getClassLoader());
        assertEquals(Listeners.class.getPackageName(), staticWrapper.getPackageName());
        assertSame(staticWrapper, hook.apply(factory, Listeners.class.getMethod("onStatic", Event.class)));
        int before = Listeners.STATIC_CALLS.get();
        ((IEventListener) staticWrapper.getDeclaredConstructor().newInstance()).invoke(new Event());
        factory.create(onStatic, null).invoke(new Event());
        assertEquals(before + 2, Listeners.STATIC_CALLS.get());

        Method onInstance = Listeners.class.getMethod("onInstance", Event.class);
        Class<?> instanceWrapper = (Class<?>) hook.apply(factory, onInstance);
        ((IEventListener) instanceWrapper.getConstructor(Object.class).newInstance(target)).invoke(new Event());
        factory.create(onInstance, target).invoke(new Event());
        assertEquals(2, target.calls.get());

        Method packagePrivate = Listeners.class.getDeclaredMethod("onPackagePrivate", Event.class);
        Class<?> ppWrapper = (Class<?>) hook.apply(factory, packagePrivate);
        ((IEventListener) ppWrapper.getConstructor(Object.class).newInstance(target)).invoke(new Event());
        assertEquals(12, target.calls.get());

        assertTrue(hook.report().startsWith("event listener wrappers: 4 defined directly, 0 via"), hook.report());
    }

    @Test
    void rejectsNonGameLoaderAndCloses() throws Exception {
        FastEventWrappers hook = new FastEventWrappers();
        Hooks.register(FastEventWrappers.HOOK_KEY, hook);
        assertNull(hook.apply(new ClassLoaderFactory(), Listeners.class.getMethod("onStatic", Event.class)));
        Object report = hook.apply(null, null);
        assertTrue(report instanceof String s && s.contains("0 defined directly, 1 via"), String.valueOf(report));
        assertNull(System.getProperties().get(FastEventWrappers.HOOK_KEY));
        assertNull(hook.apply(new ClassLoaderFactory(), Listeners.class.getMethod("onStatic", Event.class)));
    }
}
