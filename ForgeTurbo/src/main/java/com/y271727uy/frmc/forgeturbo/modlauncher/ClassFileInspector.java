package com.y271727uy.frmc.forgeturbo.modlauncher;

import java.nio.charset.StandardCharsets;

final class ClassFileInspector {
    static final int ACC_ENUM = 0x4000;
    static final String FORGE_ONLY_IN = "Lnet/minecraftforge/api/distmarker/OnlyIn;";
    static final String FORGE_ONLY_INS = "Lnet/minecraftforge/api/distmarker/OnlyIns;";
    static final String FORGE_DIST = "Lnet/minecraftforge/api/distmarker/Dist;";
    static final String FORGE_OBJECT_HOLDER = "Lnet/minecraftforge/registries/ObjectHolder;";
    static final String FORGE_SUBSCRIBE_EVENT = "Lnet/minecraftforge/eventbus/api/SubscribeEvent;";
    static final String FORGE_CAPABILITY_TOKEN = "net.minecraftforge.common.capabilities.CapabilityToken";
    static final String FORGE_EVENT = "net.minecraftforge.eventbus.api.Event";

    private static final String[] EMPTY_STRINGS = new String[0];

    boolean valid;
    int minor;
    int major;
    int access;
    String binaryName;
    String superName;
    String[] interfaces = EMPTY_STRINGS;
    String nestHost;
    boolean allUtf8Ascii = true;

    boolean mentionsOnlyIn;
    boolean mentionsOppositeDist;
    boolean classHasOnlyIn;
    boolean memberOnlyInMalformed;

    boolean mentionsObjectHolder;
    boolean mentionsSubscribeEvent;

    private byte[] data;
    private int[] cpOffsets;
    private String distDescriptor;

    private ClassFileInspector() {
    }

    static ClassFileInspector inspect(byte[] bytes, boolean parseAttributes, String oppositeDist) {
        ClassFileInspector out = new ClassFileInspector();
        if (bytes == null || bytes.length < 10) {
            return out;
        }
        out.data = bytes;
        out.distDescriptor = FORGE_DIST;
        try {
            if (u4(bytes, 0) != 0xCAFEBABE) {
                return out;
            }
            out.minor = u2(bytes, 4);
            out.major = u2(bytes, 6);
            int cpCount = u2(bytes, 8);
            if (cpCount < 1) {
                return out;
            }
            int[] offsets = new int[cpCount];
            out.cpOffsets = offsets;
            int pos = 10;
            for (int i = 1; i < cpCount; i++) {
                if (pos >= bytes.length) {
                    return out;
                }
                int tag = bytes[pos] & 0xFF;
                offsets[i] = pos;
                if (tag == 1) {
                    if (pos + 3 > bytes.length) {
                        return out;
                    }
                    int len = u2(bytes, pos + 1);
                    int end = pos + 3 + len;
                    if (end > bytes.length) {
                        return out;
                    }
                    if (out.allUtf8Ascii) {
                        for (int k = pos + 3; k < end; k++) {
                            if (bytes[k] < 0) {
                                out.allUtf8Ascii = false;
                                break;
                            }
                        }
                    }
                    if (oppositeDist != null && out.utfEqualsAscii(pos, oppositeDist)) {
                        out.mentionsOppositeDist = true;
                    } else if (out.utfEqualsAscii(pos, FORGE_ONLY_IN) || out.utfEqualsAscii(pos, FORGE_ONLY_INS)) {
                        out.mentionsOnlyIn = true;
                    } else if (out.utfEqualsAscii(pos, FORGE_OBJECT_HOLDER)) {
                        out.mentionsObjectHolder = true;
                    } else if (out.utfEqualsAscii(pos, FORGE_SUBSCRIBE_EVENT)) {
                        out.mentionsSubscribeEvent = true;
                    }
                    pos = end;
                } else if (tag == 7 || tag == 8 || tag == 16 || tag == 19 || tag == 20) {
                    pos += 3;
                } else if (tag == 15) {
                    pos += 4;
                } else if (tag == 3 || tag == 4 || tag == 9 || tag == 10 || tag == 11
                        || tag == 12 || tag == 17 || tag == 18) {
                    pos += 5;
                } else if (tag == 5 || tag == 6) {
                    pos += 9;
                    i++;
                } else {
                    return out;
                }
            }
            if (pos + 8 > bytes.length) {
                return out;
            }
            out.access = u2(bytes, pos);
            out.binaryName = out.readClassName(u2(bytes, pos + 2));
            int superIdx = u2(bytes, pos + 4);
            out.superName = superIdx == 0 ? null : out.readClassName(superIdx);
            int ifaceCount = u2(bytes, pos + 6);
            pos += 8;
            if (pos + ifaceCount * 2 > bytes.length) {
                return out;
            }
            if (ifaceCount > 0) {
                String[] ifaces = new String[ifaceCount];
                for (int i = 0; i < ifaceCount; i++) {
                    ifaces[i] = out.readClassName(u2(bytes, pos));
                    pos += 2;
                }
                out.interfaces = ifaces;
            }
            if (parseAttributes) {
                for (int pass = 0; pass < 2; pass++) {
                    int memberCount = u2(bytes, pos);
                    pos += 2;
                    for (int i = 0; i < memberCount; i++) {
                        int attrCount = u2(bytes, pos + 6);
                        pos += 8;
                        for (int a = 0; a < attrCount; a++) {
                            String attrName = out.readUtf(u2(bytes, pos));
                            int attrLen = u4(bytes, pos + 2);
                            if (attrLen < 0 || pos + 6 + attrLen > bytes.length) {
                                return out;
                            }
                            if ("RuntimeVisibleAnnotations".equals(attrName)
                                    || "RuntimeInvisibleAnnotations".equals(attrName)) {
                                out.checkMemberAnnotations(pos + 6);
                            }
                            pos += 6 + attrLen;
                        }
                    }
                }
                int classAttrCount = u2(bytes, pos);
                pos += 2;
                for (int a = 0; a < classAttrCount; a++) {
                    String attrName = out.readUtf(u2(bytes, pos));
                    int attrLen = u4(bytes, pos + 2);
                    if (attrLen < 0 || pos + 6 + attrLen > bytes.length) {
                        return out;
                    }
                    if ("NestHost".equals(attrName) && attrLen == 2) {
                        out.nestHost = out.readClassName(u2(bytes, pos + 6));
                    } else if ("RuntimeVisibleAnnotations".equals(attrName)
                            || "RuntimeInvisibleAnnotations".equals(attrName)) {
                        int annCount = u2(bytes, pos + 6);
                        int p = pos + 8;
                        for (int k = 0; k < annCount; k++) {
                            String desc = out.readUtf(u2(bytes, p));
                            if (FORGE_ONLY_IN.equals(desc) || FORGE_ONLY_INS.equals(desc)) {
                                out.classHasOnlyIn = true;
                            }
                            p = out.skipAnnotation(p);
                        }
                    }
                    pos += 6 + attrLen;
                }
            }
            out.valid = out.binaryName != null && !out.binaryName.isEmpty();
        } catch (RuntimeException ignored) {
            out.valid = false;
        } finally {
            out.data = null;
            out.cpOffsets = null;
        }
        return out;
    }

    static int currentJvmMaxMajor() {
        return 44 + Runtime.version().feature();
    }

    boolean passesLegacyAsciiCheck() {
        return major >= 49 || allUtf8Ascii;
    }

    boolean passesVersionCheck(int maxMajor, boolean previewEnabled) {
        if (major > maxMajor) {
            return false;
        }
        return minor != 0xFFFF || (previewEnabled && major == maxMajor);
    }

    boolean isEnum() {
        return (access & ACC_ENUM) != 0;
    }

    boolean isCapabilityTokenTarget() {
        return FORGE_CAPABILITY_TOKEN.equals(binaryName) || FORGE_CAPABILITY_TOKEN.equals(superName);
    }

    boolean hasForgePluginTriggers() {
        return isEnum()
                || isCapabilityTokenTarget()
                || mentionsObjectHolder
                || mentionsSubscribeEvent
                || FORGE_EVENT.equals(binaryName);
    }

    static boolean passesDistCleaner(ClassFileInspector fast, ClassFileInspector detailed) {
        if (fast.mentionsOppositeDist) {
            return false;
        }
        if (!fast.mentionsOnlyIn) {
            return true;
        }
        return detailed != null
                && detailed.valid
                && !detailed.mentionsOppositeDist
                && !detailed.classHasOnlyIn
                && !detailed.memberOnlyInMalformed;
    }

    String[] directSupertypes() {
        int extra = superName == null ? 0 : 1;
        if (extra == 0 && interfaces.length == 0) {
            return EMPTY_STRINGS;
        }
        String[] all = new String[extra + interfaces.length];
        if (extra == 1) {
            all[0] = superName;
        }
        System.arraycopy(interfaces, 0, all, extra, interfaces.length);
        return all;
    }

    private void checkMemberAnnotations(int p) {
        int count = u2(data, p);
        int q = p + 2;
        for (int i = 0; i < count; i++) {
            String desc = readUtf(u2(data, q));
            if (FORGE_ONLY_IN.equals(desc)) {
                if (!isWellFormedOnlyIn(q)) {
                    memberOnlyInMalformed = true;
                }
            } else if (FORGE_ONLY_INS.equals(desc)) {
                int pairs = u2(data, q + 2);
                int e = q + 4;
                if (pairs != 1 || !"value".equals(readUtf(u2(data, e))) || (data[e + 2] & 0xFF) != '[') {
                    memberOnlyInMalformed = true;
                } else {
                    int arrCount = u2(data, e + 3);
                    int r = e + 5;
                    for (int j = 0; j < arrCount; j++) {
                        if ((data[r] & 0xFF) != '@'
                                || !FORGE_ONLY_IN.equals(readUtf(u2(data, r + 1)))
                                || !isWellFormedOnlyIn(r + 1)) {
                            memberOnlyInMalformed = true;
                        }
                        r = skipElementValue(r);
                    }
                }
            }
            q = skipAnnotation(q);
        }
    }

    private boolean isWellFormedOnlyIn(int q) {
        int pairs = u2(data, q + 2);
        if (pairs != 1) {
            return false;
        }
        int e = q + 4;
        return "value".equals(readUtf(u2(data, e)))
                && (data[e + 2] & 0xFF) == 'e'
                && distDescriptor.equals(readUtf(u2(data, e + 3)));
    }

    private int skipAnnotation(int p) {
        int pairs = u2(data, p + 2);
        p += 4;
        for (int i = 0; i < pairs; i++) {
            p = skipElementValue(p + 2);
        }
        return p;
    }

    private int skipElementValue(int p) {
        int tag = data[p++] & 0xFF;
        if (tag == 'e') {
            return p + 4;
        }
        if (tag == '@') {
            return skipAnnotation(p);
        }
        if (tag == '[') {
            int n = u2(data, p);
            p += 2;
            for (int i = 0; i < n; i++) {
                p = skipElementValue(p);
            }
            return p;
        }
        return p + 2;
    }

    private boolean utfEqualsAscii(int offset, String expected) {
        int len = u2(data, offset + 1);
        if (len != expected.length()) {
            return false;
        }
        for (int i = 0; i < len; i++) {
            if (data[offset + 3 + i] != (byte) expected.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private String readClassName(int cpIndex) {
        int pos = cpOffsets[cpIndex];
        if (pos == 0 || (data[pos] & 0xFF) != 7) {
            throw new IllegalArgumentException("not a CONSTANT_Class");
        }
        return readUtf(u2(data, pos + 1)).replace('/', '.');
    }

    private String readUtf(int cpIndex) {
        int pos = cpOffsets[cpIndex];
        if (pos == 0 || (data[pos] & 0xFF) != 1) {
            throw new IllegalArgumentException("not a CONSTANT_Utf8");
        }
        int len = u2(data, pos + 1);
        int start = pos + 3;
        int end = start + len;
        boolean ascii = true;
        for (int i = start; i < end; i++) {
            if (data[i] < 0) {
                ascii = false;
                break;
            }
        }
        if (ascii) {
            return new String(data, start, len, StandardCharsets.ISO_8859_1);
        }
        char[] out = new char[len];
        int n = 0;
        int i = start;
        while (i < end) {
            int x = data[i++] & 0xFF;
            if (x < 0x80) {
                out[n++] = (char) x;
            } else if ((x & 0xE0) == 0xC0) {
                int y = data[i++] & 0x3F;
                out[n++] = (char) (((x & 0x1F) << 6) | y);
            } else {
                int y = data[i++] & 0x3F;
                int z = data[i++] & 0x3F;
                out[n++] = (char) (((x & 0x0F) << 12) | (y << 6) | z);
            }
        }
        return new String(out, 0, n);
    }

    private static int u2(byte[] b, int p) {
        return ((b[p] & 0xFF) << 8) | (b[p + 1] & 0xFF);
    }

    private static int u4(byte[] b, int p) {
        return ((b[p] & 0xFF) << 24)
                | ((b[p + 1] & 0xFF) << 16)
                | ((b[p + 2] & 0xFF) << 8)
                | (b[p + 3] & 0xFF);
    }
}
