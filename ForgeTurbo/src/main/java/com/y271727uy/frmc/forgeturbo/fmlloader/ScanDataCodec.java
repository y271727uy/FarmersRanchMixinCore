package com.y271727uy.frmc.forgeturbo.fmlloader;

import com.y271727uy.frmc.forgeturbo.hook.ModuleAccess;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.lang.annotation.ElementType;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;

final class ScanDataCodec {
    private static final int MAGIC = 0x46545343;
    private static final short FORMAT_VERSION = 1;
    private static final ElementType[] ELEMENT_TYPES = ElementType.values();

    private static final byte TAG_NULL = 0;
    private static final byte TAG_STRING = 1;
    private static final byte TAG_BOOLEAN = 2;
    private static final byte TAG_BYTE = 3;
    private static final byte TAG_SHORT = 4;
    private static final byte TAG_CHAR = 5;
    private static final byte TAG_INT = 6;
    private static final byte TAG_LONG = 7;
    private static final byte TAG_FLOAT = 8;
    private static final byte TAG_DOUBLE = 9;
    private static final byte TAG_TYPE = 10;
    private static final byte TAG_ENUM_HOLDER = 11;
    private static final byte TAG_LIST = 12;
    private static final byte TAG_MAP = 13;
    private static final byte TAG_BYTE_ARRAY = 14;
    private static final byte TAG_BOOLEAN_ARRAY = 15;
    private static final byte TAG_SHORT_ARRAY = 16;
    private static final byte TAG_CHAR_ARRAY = 17;
    private static final byte TAG_INT_ARRAY = 18;
    private static final byte TAG_LONG_ARRAY = 19;
    private static final byte TAG_FLOAT_ARRAY = 20;
    private static final byte TAG_DOUBLE_ARRAY = 21;

    private ScanDataCodec() {
    }

    static final class Handles {
        final Class<?> asmTypeClass;
        final Class<?> enumHolderClass;

        final MethodHandle scanGetClasses;
        final MethodHandle scanGetAnnotations;

        final MethodHandle typeGetType;
        final MethodHandle typeGetDescriptor;

        final MethodHandle classDataCtor;
        final MethodHandle classDataClazz;
        final MethodHandle classDataParent;
        final MethodHandle classDataInterfaces;

        final MethodHandle annDataCtor;
        final MethodHandle annDataType;
        final MethodHandle annDataTargetType;
        final MethodHandle annDataClazz;
        final MethodHandle annDataMemberName;
        final MethodHandle annDataValues;

        final MethodHandle enumHolderCtor;
        final MethodHandle enumHolderDesc;
        final MethodHandle enumHolderValue;

        private Handles(
                Class<?> asmTypeClass, Class<?> enumHolderClass,
                MethodHandle scanGetClasses, MethodHandle scanGetAnnotations,
                MethodHandle typeGetType, MethodHandle typeGetDescriptor,
                MethodHandle classDataCtor, MethodHandle classDataClazz, MethodHandle classDataParent, MethodHandle classDataInterfaces,
                MethodHandle annDataCtor, MethodHandle annDataType, MethodHandle annDataTargetType,
                MethodHandle annDataClazz, MethodHandle annDataMemberName, MethodHandle annDataValues,
                MethodHandle enumHolderCtor, MethodHandle enumHolderDesc, MethodHandle enumHolderValue) {
            this.asmTypeClass = asmTypeClass;
            this.enumHolderClass = enumHolderClass;
            this.scanGetClasses = scanGetClasses;
            this.scanGetAnnotations = scanGetAnnotations;
            this.typeGetType = typeGetType;
            this.typeGetDescriptor = typeGetDescriptor;
            this.classDataCtor = classDataCtor;
            this.classDataClazz = classDataClazz;
            this.classDataParent = classDataParent;
            this.classDataInterfaces = classDataInterfaces;
            this.annDataCtor = annDataCtor;
            this.annDataType = annDataType;
            this.annDataTargetType = annDataTargetType;
            this.annDataClazz = annDataClazz;
            this.annDataMemberName = annDataMemberName;
            this.annDataValues = annDataValues;
            this.enumHolderCtor = enumHolderCtor;
            this.enumHolderDesc = enumHolderDesc;
            this.enumHolderValue = enumHolderValue;
        }

        static Handles resolve(Instrumentation inst, Class<?> scanDataClass, ClassLoader fmlLoader) throws ReflectiveOperationException {
            ClassLoader spiLoader = scanDataClass.getClassLoader();
            Class<?> classDataClass = Class.forName("net.minecraftforge.forgespi.language.ModFileScanData$ClassData", false, spiLoader);
            Class<?> annDataClass = Class.forName("net.minecraftforge.forgespi.language.ModFileScanData$AnnotationData", false, spiLoader);
            Class<?> asmTypeClass = classDataClass.getMethod("clazz").getReturnType();
            Class<?> enumHolderClass = Class.forName("net.minecraftforge.fml.loading.moddiscovery.ModAnnotation$EnumHolder", false, fmlLoader);

            MethodHandles.Lookup scanL = ModuleAccess.openAndLookup(inst, scanDataClass);
            MethodHandles.Lookup typeL = ModuleAccess.openAndLookup(inst, asmTypeClass);
            MethodHandles.Lookup cdL = ModuleAccess.openAndLookup(inst, classDataClass);
            MethodHandles.Lookup adL = ModuleAccess.openAndLookup(inst, annDataClass);
            MethodHandles.Lookup ehL = ModuleAccess.openAndLookup(inst, enumHolderClass);

            return new Handles(
                    asmTypeClass,
                    enumHolderClass,
                    scanL.findVirtual(scanDataClass, "getClasses", MethodType.methodType(Set.class))
                            .asType(MethodType.methodType(Set.class, Object.class)),
                    scanL.findVirtual(scanDataClass, "getAnnotations", MethodType.methodType(Set.class))
                            .asType(MethodType.methodType(Set.class, Object.class)),
                    typeL.findStatic(asmTypeClass, "getType", MethodType.methodType(asmTypeClass, String.class))
                            .asType(MethodType.methodType(Object.class, String.class)),
                    typeL.findVirtual(asmTypeClass, "getDescriptor", MethodType.methodType(String.class))
                            .asType(MethodType.methodType(String.class, Object.class)),
                    cdL.findConstructor(classDataClass, MethodType.methodType(void.class, asmTypeClass, asmTypeClass, Set.class))
                            .asType(MethodType.methodType(Object.class, Object.class, Object.class, Set.class)),
                    cdL.findVirtual(classDataClass, "clazz", MethodType.methodType(asmTypeClass))
                            .asType(MethodType.methodType(Object.class, Object.class)),
                    cdL.findVirtual(classDataClass, "parent", MethodType.methodType(asmTypeClass))
                            .asType(MethodType.methodType(Object.class, Object.class)),
                    cdL.findVirtual(classDataClass, "interfaces", MethodType.methodType(Set.class))
                            .asType(MethodType.methodType(Set.class, Object.class)),
                    adL.findConstructor(annDataClass, MethodType.methodType(void.class, asmTypeClass, ElementType.class, asmTypeClass, String.class, Map.class))
                            .asType(MethodType.methodType(Object.class, Object.class, ElementType.class, Object.class, String.class, Map.class)),
                    adL.findVirtual(annDataClass, "annotationType", MethodType.methodType(asmTypeClass))
                            .asType(MethodType.methodType(Object.class, Object.class)),
                    adL.findVirtual(annDataClass, "targetType", MethodType.methodType(ElementType.class))
                            .asType(MethodType.methodType(ElementType.class, Object.class)),
                    adL.findVirtual(annDataClass, "clazz", MethodType.methodType(asmTypeClass))
                            .asType(MethodType.methodType(Object.class, Object.class)),
                    adL.findVirtual(annDataClass, "memberName", MethodType.methodType(String.class))
                            .asType(MethodType.methodType(String.class, Object.class)),
                    adL.findVirtual(annDataClass, "annotationData", MethodType.methodType(Map.class))
                            .asType(MethodType.methodType(Map.class, Object.class)),
                    ehL.findConstructor(enumHolderClass, MethodType.methodType(void.class, String.class, String.class))
                            .asType(MethodType.methodType(Object.class, String.class, String.class)),
                    ehL.findVirtual(enumHolderClass, "getDesc", MethodType.methodType(String.class))
                            .asType(MethodType.methodType(String.class, Object.class)),
                    ehL.findVirtual(enumHolderClass, "getValue", MethodType.methodType(String.class))
                            .asType(MethodType.methodType(String.class, Object.class)));
        }
    }

    static byte[] encode(Handles h, Object scanData) throws Throwable {
        Set<?> classes = (Set<?>) h.scanGetClasses.invokeExact(scanData);
        Set<?> annotations = (Set<?>) h.scanGetAnnotations.invokeExact(scanData);

        StringPool pool = new StringPool();
        ByteBuf body = new ByteBuf(Math.max(256, classes.size() * 24 + annotations.size() * 32));

        body.writeVarInt(classes.size());
        for (Object cd : classes) {
            body.writeVarInt(pool.internType(h, h.classDataClazz.invokeExact(cd)));
            body.writeVarInt(pool.internNullableType(h, h.classDataParent.invokeExact(cd)));
            Set<?> ifaces = (Set<?>) h.classDataInterfaces.invokeExact(cd);
            body.writeVarInt(ifaces == null ? 0 : ifaces.size());
            if (ifaces != null) {
                for (Object iface : ifaces) {
                    body.writeVarInt(pool.internType(h, iface));
                }
            }
        }

        body.writeVarInt(annotations.size());
        for (Object ad : annotations) {
            body.writeVarInt(pool.internType(h, h.annDataType.invokeExact(ad)));
            ElementType et = (ElementType) h.annDataTargetType.invokeExact(ad);
            body.writeByte(et == null ? -1 : et.ordinal());
            body.writeVarInt(pool.internNullableType(h, h.annDataClazz.invokeExact(ad)));
            body.writeVarInt(pool.internNullable((String) h.annDataMemberName.invokeExact(ad)));
            Map<?, ?> values = (Map<?, ?>) h.annDataValues.invokeExact(ad);
            if (!writeMap(h, pool, body, values)) {
                return null;
            }
        }

        ByteBuf full = new ByteBuf(64 + pool.estimatedBytes + body.size() + 4);
        full.writeInt(MAGIC);
        full.writeShort(FORMAT_VERSION);
        full.writeVarInt(pool.strings.size());
        for (String s : pool.strings) {
            byte[] utf = s.getBytes(StandardCharsets.UTF_8);
            full.writeVarInt(utf.length);
            full.writeBytes(utf);
        }
        full.writeSlice(body.rawBuffer(), 0, body.size());

        CRC32 crc = new CRC32();
        crc.update(full.rawBuffer(), 0, full.size());
        full.writeInt((int) crc.getValue());
        return full.toByteArray();
    }

    @SuppressWarnings("unchecked")
    static boolean decodeInto(Handles h, byte[] bytes, Object scanData) throws Throwable {
        if (bytes == null || bytes.length < 10) {
            return false;
        }
        int payloadLen = bytes.length - 4;
        CRC32 crc = new CRC32();
        crc.update(bytes, 0, payloadLen);
        int expectedCrc = readIntBe(bytes, payloadLen);
        if ((int) crc.getValue() != expectedCrc) {
            return false;
        }

        ByteReader in = new ByteReader(bytes, payloadLen);
        if (in.readInt() != MAGIC || in.readShort() != FORMAT_VERSION) {
            return false;
        }

        int stringCount = in.readVarInt();
        if (stringCount < 0 || stringCount > 5_000_000) {
            return false;
        }
        String[] strings = new String[stringCount];
        for (int i = 0; i < stringCount; i++) {
            int len = in.readVarInt();
            strings[i] = in.readUtf(len);
        }
        Object[] typeCache = new Object[stringCount];

        int classCount = in.readVarInt();
        if (classCount < 0 || classCount > 2_000_000) {
            return false;
        }
        List<Object> decodedClasses = new ArrayList<>(classCount);
        for (int i = 0; i < classCount; i++) {
            Object clazz = resolveType(h, strings, typeCache, in.readVarInt());
            int parentIdx = in.readVarInt() - 1;
            Object parent = parentIdx < 0 ? null : resolveType(h, strings, typeCache, parentIdx);
            int ifaceCount = in.readVarInt();
            Set<Object> ifaces;
            if (ifaceCount == 0) {
                ifaces = Collections.emptySet();
            } else {
                ifaces = new HashSet<>(Math.max(4, ifaceCount * 2));
                for (int k = 0; k < ifaceCount; k++) {
                    ifaces.add(resolveType(h, strings, typeCache, in.readVarInt()));
                }
            }
            decodedClasses.add(h.classDataCtor.invokeExact(clazz, parent, (Set<?>) ifaces));
        }

        int annCount = in.readVarInt();
        if (annCount < 0 || annCount > 5_000_000) {
            return false;
        }
        List<Object> decodedAnns = new ArrayList<>(annCount);
        for (int i = 0; i < annCount; i++) {
            Object annType = resolveType(h, strings, typeCache, in.readVarInt());
            int etOrd = in.readByte();
            ElementType et;
            if (etOrd == -1) {
                et = null;
            } else if (etOrd >= 0 && etOrd < ELEMENT_TYPES.length) {
                et = ELEMENT_TYPES[etOrd];
            } else {
                return false;
            }
            int clazzIdx = in.readVarInt() - 1;
            Object clazz = clazzIdx < 0 ? null : resolveType(h, strings, typeCache, clazzIdx);
            int memberIdx = in.readVarInt() - 1;
            String member = memberIdx < 0 ? null : strings[memberIdx];
            Map<String, Object> values = readMap(h, strings, typeCache, in);
            decodedAnns.add(h.annDataCtor.invokeExact(annType, et, clazz, member, (Map<?, ?>) values));
        }

        if (in.remaining() != 0) {
            return false;
        }

        Set<Object> targetClasses = (Set<Object>) h.scanGetClasses.invokeExact(scanData);
        Set<Object> targetAnns = (Set<Object>) h.scanGetAnnotations.invokeExact(scanData);
        targetClasses.addAll(decodedClasses);
        targetAnns.addAll(decodedAnns);
        return true;
    }

    private static boolean writeMap(Handles h, StringPool pool, ByteBuf out, Map<?, ?> map) throws Throwable {
        if (map == null || map.isEmpty()) {
            out.writeVarInt(0);
            return true;
        }
        out.writeVarInt(map.size());
        for (Map.Entry<?, ?> e : map.entrySet()) {
            if (!(e.getKey() instanceof String key)) {
                return false;
            }
            out.writeVarInt(pool.intern(key));
            if (!writeValue(h, pool, out, e.getValue())) {
                return false;
            }
        }
        return true;
    }

    private static boolean writeValue(Handles h, StringPool pool, ByteBuf out, Object v) throws Throwable {
        if (v == null) {
            out.writeByte(TAG_NULL);
            return true;
        }
        if (v instanceof String s) {
            out.writeByte(TAG_STRING);
            out.writeVarInt(pool.intern(s));
            return true;
        }
        if (v instanceof Boolean b) {
            out.writeByte(TAG_BOOLEAN);
            out.writeByte(b ? 1 : 0);
            return true;
        }
        if (v instanceof Byte b) {
            out.writeByte(TAG_BYTE);
            out.writeByte(b);
            return true;
        }
        if (v instanceof Short s) {
            out.writeByte(TAG_SHORT);
            out.writeShort(s);
            return true;
        }
        if (v instanceof Character c) {
            out.writeByte(TAG_CHAR);
            out.writeShort(c);
            return true;
        }
        if (v instanceof Integer i) {
            out.writeByte(TAG_INT);
            out.writeInt(i);
            return true;
        }
        if (v instanceof Long l) {
            out.writeByte(TAG_LONG);
            out.writeLong(l);
            return true;
        }
        if (v instanceof Float f) {
            out.writeByte(TAG_FLOAT);
            out.writeInt(Float.floatToRawIntBits(f));
            return true;
        }
        if (v instanceof Double d) {
            out.writeByte(TAG_DOUBLE);
            out.writeLong(Double.doubleToRawLongBits(d));
            return true;
        }
        if (h.asmTypeClass.isInstance(v)) {
            out.writeByte(TAG_TYPE);
            out.writeVarInt(pool.internType(h, v));
            return true;
        }
        if (h.enumHolderClass.isInstance(v)) {
            out.writeByte(TAG_ENUM_HOLDER);
            out.writeVarInt(pool.internNullable((String) h.enumHolderDesc.invokeExact(v)));
            out.writeVarInt(pool.internNullable((String) h.enumHolderValue.invokeExact(v)));
            return true;
        }
        if (v instanceof List<?> list) {
            out.writeByte(TAG_LIST);
            out.writeVarInt(list.size());
            for (Object item : list) {
                if (!writeValue(h, pool, out, item)) {
                    return false;
                }
            }
            return true;
        }
        if (v instanceof Map<?, ?> sub) {
            out.writeByte(TAG_MAP);
            return writeMap(h, pool, out, sub);
        }
        if (v instanceof byte[] a) {
            out.writeByte(TAG_BYTE_ARRAY);
            out.writeVarInt(a.length);
            out.writeBytes(a);
            return true;
        }
        if (v instanceof boolean[] a) {
            out.writeByte(TAG_BOOLEAN_ARRAY);
            out.writeVarInt(a.length);
            for (boolean x : a) out.writeByte(x ? 1 : 0);
            return true;
        }
        if (v instanceof short[] a) {
            out.writeByte(TAG_SHORT_ARRAY);
            out.writeVarInt(a.length);
            for (short x : a) out.writeShort(x);
            return true;
        }
        if (v instanceof char[] a) {
            out.writeByte(TAG_CHAR_ARRAY);
            out.writeVarInt(a.length);
            for (char x : a) out.writeShort(x);
            return true;
        }
        if (v instanceof int[] a) {
            out.writeByte(TAG_INT_ARRAY);
            out.writeVarInt(a.length);
            for (int x : a) out.writeInt(x);
            return true;
        }
        if (v instanceof long[] a) {
            out.writeByte(TAG_LONG_ARRAY);
            out.writeVarInt(a.length);
            for (long x : a) out.writeLong(x);
            return true;
        }
        if (v instanceof float[] a) {
            out.writeByte(TAG_FLOAT_ARRAY);
            out.writeVarInt(a.length);
            for (float x : a) out.writeInt(Float.floatToRawIntBits(x));
            return true;
        }
        if (v instanceof double[] a) {
            out.writeByte(TAG_DOUBLE_ARRAY);
            out.writeVarInt(a.length);
            for (double x : a) out.writeLong(Double.doubleToRawLongBits(x));
            return true;
        }
        return false;
    }

    private static Map<String, Object> readMap(Handles h, String[] strings, Object[] typeCache, ByteReader in) throws Throwable {
        int size = in.readVarInt();
        Map<String, Object> map = new HashMap<>(size == 0 ? 2 : Math.max(4, size * 2));
        for (int i = 0; i < size; i++) {
            String key = strings[in.readVarInt()];
            Object val = readValue(h, strings, typeCache, in);
            map.put(key, val);
        }
        return map;
    }

    private static Object readValue(Handles h, String[] strings, Object[] typeCache, ByteReader in) throws Throwable {
        byte tag = in.readByte();
        return switch (tag) {
            case TAG_NULL -> null;
            case TAG_STRING -> strings[in.readVarInt()];
            case TAG_BOOLEAN -> in.readByte() != 0;
            case TAG_BYTE -> in.readByte();
            case TAG_SHORT -> in.readShort();
            case TAG_CHAR -> (char) in.readShort();
            case TAG_INT -> in.readInt();
            case TAG_LONG -> in.readLong();
            case TAG_FLOAT -> Float.intBitsToFloat(in.readInt());
            case TAG_DOUBLE -> Double.longBitsToDouble(in.readLong());
            case TAG_TYPE -> resolveType(h, strings, typeCache, in.readVarInt());
            case TAG_ENUM_HOLDER -> {
                int dIdx = in.readVarInt() - 1;
                int vIdx = in.readVarInt() - 1;
                String desc = dIdx < 0 ? null : strings[dIdx];
                String val = vIdx < 0 ? null : strings[vIdx];
                yield h.enumHolderCtor.invokeExact(desc, val);
            }
            case TAG_LIST -> {
                int n = in.readVarInt();
                List<Object> list = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    list.add(readValue(h, strings, typeCache, in));
                }
                yield list;
            }
            case TAG_MAP -> readMap(h, strings, typeCache, in);
            case TAG_BYTE_ARRAY -> {
                int n = in.readVarInt();
                byte[] a = new byte[n];
                in.readFully(a);
                yield a;
            }
            case TAG_BOOLEAN_ARRAY -> {
                int n = in.readVarInt();
                boolean[] a = new boolean[n];
                for (int i = 0; i < n; i++) a[i] = in.readByte() != 0;
                yield a;
            }
            case TAG_SHORT_ARRAY -> {
                int n = in.readVarInt();
                short[] a = new short[n];
                for (int i = 0; i < n; i++) a[i] = in.readShort();
                yield a;
            }
            case TAG_CHAR_ARRAY -> {
                int n = in.readVarInt();
                char[] a = new char[n];
                for (int i = 0; i < n; i++) a[i] = (char) in.readShort();
                yield a;
            }
            case TAG_INT_ARRAY -> {
                int n = in.readVarInt();
                int[] a = new int[n];
                for (int i = 0; i < n; i++) a[i] = in.readInt();
                yield a;
            }
            case TAG_LONG_ARRAY -> {
                int n = in.readVarInt();
                long[] a = new long[n];
                for (int i = 0; i < n; i++) a[i] = in.readLong();
                yield a;
            }
            case TAG_FLOAT_ARRAY -> {
                int n = in.readVarInt();
                float[] a = new float[n];
                for (int i = 0; i < n; i++) a[i] = Float.intBitsToFloat(in.readInt());
                yield a;
            }
            case TAG_DOUBLE_ARRAY -> {
                int n = in.readVarInt();
                double[] a = new double[n];
                for (int i = 0; i < n; i++) a[i] = Double.longBitsToDouble(in.readLong());
                yield a;
            }
            default -> throw new IOException("unknown scan cache tag: " + tag);
        };
    }

    private static Object resolveType(Handles h, String[] strings, Object[] cache, int idx) throws Throwable {
        Object t = cache[idx];
        if (t == null) {
            t = h.typeGetType.invokeExact(strings[idx]);
            cache[idx] = t;
        }
        return t;
    }

    private static int readIntBe(byte[] b, int p) {
        return ((b[p] & 0xFF) << 24)
                | ((b[p + 1] & 0xFF) << 16)
                | ((b[p + 2] & 0xFF) << 8)
                | (b[p + 3] & 0xFF);
    }

    private static final class StringPool {
        final Map<String, Integer> index = new LinkedHashMap<>();
        final List<String> strings = new ArrayList<>();
        int estimatedBytes;

        int intern(String s) {
            Integer id = index.get(s);
            if (id != null) {
                return id;
            }
            int next = strings.size();
            index.put(s, next);
            strings.add(s);
            estimatedBytes += s.length() + 4;
            return next;
        }

        int internNullable(String s) {
            return s == null ? 0 : intern(s) + 1;
        }

        int internType(Handles h, Object asmType) throws Throwable {
            return intern((String) h.typeGetDescriptor.invokeExact(asmType));
        }

        int internNullableType(Handles h, Object asmType) throws Throwable {
            return asmType == null ? 0 : internType(h, asmType) + 1;
        }
    }

    private static final class ByteBuf extends ByteArrayOutputStream {
        ByteBuf(int initialCapacity) {
            super(initialCapacity);
        }

        byte[] rawBuffer() {
            return buf;
        }

        void writeByte(int v) {
            write(v);
        }

        void writeShort(int v) {
            write((v >>> 8) & 0xFF);
            write(v & 0xFF);
        }

        void writeInt(int v) {
            write((v >>> 24) & 0xFF);
            write((v >>> 16) & 0xFF);
            write((v >>> 8) & 0xFF);
            write(v & 0xFF);
        }

        void writeLong(long v) {
            writeInt((int) (v >>> 32));
            writeInt((int) v);
        }

        void writeVarInt(int value) {
            int v = value;
            while ((v & ~0x7F) != 0) {
                write((v & 0x7F) | 0x80);
                v >>>= 7;
            }
            write(v);
        }

        void writeSlice(byte[] src, int off, int len) {
            write(src, off, len);
        }
    }

    private static final class ByteReader {
        private final byte[] data;
        private final int limit;
        private int pos;

        ByteReader(byte[] data, int limit) {
            this.data = data;
            this.limit = limit;
        }

        int remaining() {
            return limit - pos;
        }

        byte readByte() throws IOException {
            if (pos >= limit) {
                throw new EOFException();
            }
            return data[pos++];
        }

        short readShort() throws IOException {
            if (pos + 2 > limit) {
                throw new EOFException();
            }
            int v = ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
            pos += 2;
            return (short) v;
        }

        int readInt() throws IOException {
            if (pos + 4 > limit) {
                throw new EOFException();
            }
            int v = readIntBe(data, pos);
            pos += 4;
            return v;
        }

        long readLong() throws IOException {
            long hi = readInt() & 0xFFFFFFFFL;
            long lo = readInt() & 0xFFFFFFFFL;
            return (hi << 32) | lo;
        }

        int readVarInt() throws IOException {
            int shift = 0;
            int result = 0;
            while (shift < 35) {
                int b = readByte() & 0xFF;
                result |= (b & 0x7F) << shift;
                if ((b & 0x80) == 0) {
                    return result;
                }
                shift += 7;
            }
            throw new IOException("malformed varint");
        }

        String readUtf(int len) throws IOException {
            if (len < 0 || pos + len > limit) {
                throw new EOFException();
            }
            String s = new String(data, pos, len, StandardCharsets.UTF_8);
            pos += len;
            return s;
        }

        void readFully(byte[] dst) throws IOException {
            if (pos + dst.length > limit) {
                throw new EOFException();
            }
            System.arraycopy(data, pos, dst, 0, dst.length);
            pos += dst.length;
        }
    }
}
