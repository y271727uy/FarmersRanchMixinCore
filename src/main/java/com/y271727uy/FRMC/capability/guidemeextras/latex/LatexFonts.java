package com.y271727uy.FRMC.capability.guidemeextras.latex;

import com.mojang.logging.LogUtils;
import org.scilab.forge.jlatexmath.TeXFormula;
import org.slf4j.Logger;

import java.awt.Font;
import java.util.List;
import java.util.Locale;

/**
 * 让 JLaTeXMath 能渲染中日韩字符（{@code \text{实际份额}}、中文变量名）。
 * JLaTeXMath 只自带拉丁/希腊数学字体，其余 Unicode 区块要显式指定一个 AWT 字体。
 * 依次尝试常见 CJK 字体，都不可用时退回 AWT 逻辑字体 Dialog（JDK 会给它挂 CJK 复合字体）。
 */
public final class LatexFonts {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final List<String> SANS_CANDIDATES = List.of(
            "Microsoft YaHei", "SimHei", "Noto Sans CJK SC", "Noto Sans SC", "Source Han Sans SC",
            "PingFang SC", "WenQuanYi Micro Hei", "Hiragino Sans GB");
    private static final List<String> SERIF_CANDIDATES = List.of(
            "SimSun", "NSimSun", "Noto Serif CJK SC", "Noto Serif SC", "Source Han Serif SC", "Songti SC");
    private static final String FALLBACK = Font.DIALOG;
    private static final char PROBE = '中';

    private static final Character.UnicodeBlock[] CJK_BLOCKS = {
            Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS,
            Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A,
            Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS,
            Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION,
            Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS,
            Character.UnicodeBlock.HIRAGANA,
            Character.UnicodeBlock.KATAKANA,
            Character.UnicodeBlock.HANGUL_SYLLABLES,
    };

    private static volatile boolean registered;

    private LatexFonts() {
    }

    /** 首次解析公式前调用；之后为空操作。 */
    public static void ensureRegistered() {
        if (registered) {
            return;
        }
        synchronized (LatexFonts.class) {
            if (registered) {
                return;
            }
            String sans = pick(SANS_CANDIDATES, FALLBACK);
            String serif = pick(SERIF_CANDIDATES, sans);
            for (Character.UnicodeBlock block : CJK_BLOCKS) {
                try {
                    TeXFormula.registerExternalFont(block, sans, serif);
                } catch (Throwable t) {
                    LOGGER.debug("[FRMC/GuideME] Could not register LaTeX font for {}", block, t);
                }
            }
            LOGGER.info("[FRMC/GuideME] LaTeX CJK fonts: sans={}, serif={}", sans, serif);
            registered = true;
        }
    }

    private static String pick(List<String> candidates, String fallback) {
        for (String name : candidates) {
            try {
                Font font = new Font(name, Font.PLAIN, 12);
                // 字体不存在时 AWT 会静默换成 Dialog，用族名区分
                if (!FALLBACK.equalsIgnoreCase(font.getFamily(Locale.ROOT)) && font.canDisplay(PROBE)) {
                    return name;
                }
            } catch (Throwable ignored) {
                // 个别平台字体配置损坏时继续尝试下一个
            }
        }
        return fallback;
    }
}
