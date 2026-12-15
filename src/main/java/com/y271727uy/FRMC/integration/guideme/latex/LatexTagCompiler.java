package com.y271727uy.FRMC.integration.guideme.latex;

import com.y271727uy.FRMC.capability.guidemeextras.latex.LatexRasterizer;
import com.y271727uy.FRMC.capability.guidemeextras.latex.LatexRenderer;
import guideme.color.ColorValue;
import guideme.color.SymbolicColor;
import guideme.compiler.PageCompiler;
import guideme.compiler.TagCompiler;
import guideme.compiler.tags.MdxAttrs;
import guideme.document.LytErrorSink;
import guideme.document.block.LytBlockContainer;
import guideme.document.flow.LytFlowInlineBlock;
import guideme.document.flow.LytFlowParent;
import guideme.document.interaction.TextTooltip;
import guideme.libs.mdast.mdx.model.MdxJsxElementFields;
import guideme.libs.mdast.mdx.model.MdxJsxFlowElement;
import guideme.libs.mdast.mdx.model.MdxJsxTextElement;
import net.minecraft.client.resources.language.I18n;
import javax.annotation.Nullable;

import java.util.Set;

/**
 * {@code <Latex formula="\frac{a}{b}" color="..." scale="1.2" tooltip="..."/>}
 * <p>
 * 写在段落里时行内渲染，单独成段时居中显示。公式在页面编译时就解析一次，
 * 写错的公式直接显示 GuideME 自带的错误提示，而不是在渲染时静默消失。
 */
public final class LatexTagCompiler implements TagCompiler {
    @Override
    public Set<String> getTagNames() {
        return Set.of("Latex");
    }

    @Override
    public void compileFlowContext(PageCompiler compiler, LytFlowParent parent, MdxJsxTextElement el) {
        LytLatexBlock block = build(compiler, parent, el, false);
        if (block != null) {
            parent.append(LytFlowInlineBlock.of(block));
        }
    }

    @Override
    public void compileBlockContext(PageCompiler compiler, LytBlockContainer parent, MdxJsxFlowElement el) {
        LytLatexBlock block = build(compiler, parent, el, true);
        if (block != null) {
            parent.append(block);
        }
    }

    @Nullable
    private static LytLatexBlock build(PageCompiler compiler, LytErrorSink errors, MdxJsxElementFields el, boolean display) {
        String formula = MdxAttrs.getString(compiler, errors, el, "formula", null);
        if (formula == null || formula.isBlank()) {
            errors.appendError(compiler, I18n.get("frmc.guideme.latex.missing_formula"), el);
            return null;
        }
        try {
            LatexRenderer.metrics(formula);
        } catch (LatexRasterizer.LatexException e) {
            errors.appendError(compiler, I18n.get("frmc.guideme.latex.parse_error", e.getMessage()), el);
            return null;
        }
        ColorValue color = MdxAttrs.getColor(compiler, errors, el, "color", SymbolicColor.BODY_TEXT);
        float scale = Math.max(0.1f, Math.min(8f, MdxAttrs.getFloat(compiler, errors, el, "scale", 1f)));
        String tooltip = MdxAttrs.getString(compiler, errors, el, "tooltip", null);
        return new LytLatexBlock(formula, color, scale, display,
                tooltip == null || tooltip.isBlank() ? null : new TextTooltip(tooltip));
    }
}
