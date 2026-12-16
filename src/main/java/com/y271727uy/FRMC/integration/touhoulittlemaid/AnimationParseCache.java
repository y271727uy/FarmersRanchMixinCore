package com.y271727uy.FRMC.integration.touhoulittlemaid;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.file.AnimationFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** 同一次模型包重载中，多个皮肤可能读取完全相同的动画。只缓存合并前的源文件。 */
public final class AnimationParseCache<T> {
    public static final AnimationParseCache<AnimationFile> MAID = new AnimationParseCache<>();
    private static final int MAX_FILE = 1024 * 1024;
    private static final int MAX_BYTES = 16 * MAX_FILE;
    private final ThreadLocal<Scope<T>> current = new ThreadLocal<>();

    private static final class Scope<T> {
        final Map<ByteBuffer, T> sources = new HashMap<>();
        int bytes;
        int hits;
    }

    public int duringReload(Runnable reload) {
        Scope<T> previous = current.get();
        Scope<T> scope = new Scope<>();
        current.set(scope);
        try {
            reload.run();
            return scope.hits;
        } finally {
            if (previous == null) current.remove();
            else current.set(previous);
        }
    }

    public T parse(InputStream input, Function<InputStream, T> parser) throws IOException {
        Scope<T> scope = current.get();
        if (scope == null) return parser.apply(input);

        // 不按模型名缓存，避免同名资源包相互覆盖。限制每个文件及整个重载保留的数据量。
        byte[] data = input.readNBytes(MAX_FILE + 1);
        var copy = new ByteArrayInputStream(data);
        if (data.length > MAX_FILE) return parser.apply(new SequenceInputStream(copy, input));
        var key = ByteBuffer.wrap(data);
        T found = scope.sources.get(key);
        if (found != null) {
            scope.hits++;
            return found;
        }
        T result = parser.apply(copy);
        if (result != null && scope.bytes + data.length <= MAX_BYTES && scope.sources.size() < 256) {
            scope.sources.put(key, result);
            scope.bytes += data.length;
        }
        return result;
    }
}
