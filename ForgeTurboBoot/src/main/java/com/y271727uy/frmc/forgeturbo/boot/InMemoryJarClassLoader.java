package com.y271727uy.frmc.forgeturbo.boot;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.security.cert.Certificate;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.Manifest;

/**
 * 从内存中的 jar 条目加载类，用于加载嵌套在 FRMC 里的 ForgeTurbo 核心，不往磁盘写任何文件。
 * 父加载器优先（标准委派），核心自己的类只在这里找得到。
 */
final class InMemoryJarClassLoader extends ClassLoader {
    static {
        ClassLoader.registerAsParallelCapable();
    }

    private static final String PROTOCOL = "forgeturbo-core";

    private final Map<String, byte[]> entries;
    private final Manifest manifest;
    private final ProtectionDomain domain;
    private final URLStreamHandler handler = new URLStreamHandler() {
        @Override
        protected URLConnection openConnection(URL u) throws IOException {
            byte[] data = entries.get(stripSlash(u.getPath()));
            if (data == null) {
                throw new IOException("No such entry: " + u);
            }
            return new URLConnection(u) {
                @Override
                public void connect() {
                }

                @Override
                public InputStream getInputStream() {
                    return new ByteArrayInputStream(data);
                }
            };
        }
    };

    InMemoryJarClassLoader(Map<String, byte[]> entries, Manifest manifest, Path source, ClassLoader parent) {
        super("ForgeTurbo-Core", parent);
        this.entries = entries;
        this.manifest = manifest;
        URL location;
        try {
            location = source.toUri().toURL();
        } catch (MalformedURLException e) {
            location = null;
        }
        this.domain = new ProtectionDomain(new CodeSource(location, (Certificate[]) null), null, this, null);
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        byte[] bytes = entries.get(name.replace('.', '/') + ".class");
        if (bytes == null) {
            throw new ClassNotFoundException(name);
        }
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            definePackageIfAbsent(name.substring(0, dot));
        }
        return defineClass(name, bytes, 0, bytes.length, domain);
    }

    private void definePackageIfAbsent(String pkg) {
        if (getDefinedPackage(pkg) != null) {
            return;
        }
        Attributes main = manifest != null ? manifest.getMainAttributes() : new Attributes();
        try {
            definePackage(pkg,
                    main.getValue(Attributes.Name.SPECIFICATION_TITLE),
                    main.getValue(Attributes.Name.SPECIFICATION_VERSION),
                    main.getValue(Attributes.Name.SPECIFICATION_VENDOR),
                    main.getValue(Attributes.Name.IMPLEMENTATION_TITLE),
                    main.getValue(Attributes.Name.IMPLEMENTATION_VERSION),
                    main.getValue(Attributes.Name.IMPLEMENTATION_VENDOR),
                    null);
        } catch (IllegalArgumentException alreadyDefinedConcurrently) {
            // 并行加载时另一个线程先定义了
        }
    }

    @Override
    protected URL findResource(String name) {
        if (!entries.containsKey(name)) {
            return null;
        }
        try {
            return new URL(PROTOCOL, null, -1, "/" + name, handler);
        } catch (MalformedURLException e) {
            return null;
        }
    }

    @Override
    protected Enumeration<URL> findResources(String name) {
        URL url = findResource(name);
        return url == null ? Collections.emptyEnumeration() : Collections.enumeration(Collections.singletonList(url));
    }

    private static String stripSlash(String path) {
        return path.startsWith("/") ? path.substring(1) : path;
    }
}
