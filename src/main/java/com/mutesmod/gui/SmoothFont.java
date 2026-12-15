package com.mutesmod.gui;

import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.image.BufferedImage;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class SmoothFont {
    private static final int PAGE = 512;
    private static final int PADDING = 2;
    private static final FontRenderContext FONT_CONTEXT = new FontRenderContext(null, true, true);

    private static class Glyph {
        int texture;
        int x, y, w, h;
        int left, top;
        float advance;
    }

    private final Font font;
    private final Font fallback;
    private final Map<Character, Glyph> glyphs = new HashMap<>();
    private final List<Integer> pages = new ArrayList<>();
    private int penX, penY, rowHeight;
    final float capHeight;

    SmoothFont(boolean bold, int pixels) {
        Font base = new Font(bold ? "Segoe UI Semibold" : "Segoe UI", Font.PLAIN, pixels);
        if (!base.getFamily().startsWith("Segoe UI")) {
            base = new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, pixels);
        }
        font = base;
        fallback = new Font(Font.DIALOG, bold ? Font.BOLD : Font.PLAIN, pixels);
        capHeight = (float) font.createGlyphVector(FONT_CONTEXT, "H").getVisualBounds().getHeight();
    }

    float width(String s) {
        float w = 0;
        for (int i = 0; i < s.length(); i++) w += glyph(s.charAt(i)).advance;
        return w;
    }

    void draw(String s, float x, float baseline, float scale) {
        int bound = -1;
        for (int i = 0; i < s.length(); i++) {
            Glyph g = glyph(s.charAt(i));
            if (g.w > 0) {
                if (g.texture != bound) {
                    if (bound != -1) GL11.glEnd();
                    GlStateManager.bindTexture(g.texture);
                    bound = g.texture;
                    GL11.glBegin(GL11.GL_QUADS);
                }
                // round it or the text gets blurry
                float x0 = Math.round(x) + g.left, y0 = baseline + g.top;
                float x1 = x0 + g.w, y1 = y0 + g.h;
                float u0 = g.x / (float) PAGE, v0 = g.y / (float) PAGE;
                float u1 = (g.x + g.w) / (float) PAGE, v1 = (g.y + g.h) / (float) PAGE;
                GL11.glTexCoord2f(u0, v0);
                GL11.glVertex2f(x0 / scale, y0 / scale);
                GL11.glTexCoord2f(u0, v1);
                GL11.glVertex2f(x0 / scale, y1 / scale);
                GL11.glTexCoord2f(u1, v1);
                GL11.glVertex2f(x1 / scale, y1 / scale);
                GL11.glTexCoord2f(u1, v0);
                GL11.glVertex2f(x1 / scale, y0 / scale);
            }
            x += g.advance;
        }
        if (bound != -1) GL11.glEnd();
    }

    // load the glyphs first, can't upload textures inside glBegin
    void prepare(String s) {
        for (int i = 0; i < s.length(); i++) glyph(s.charAt(i));
    }

    void delete() {
        for (int page : pages) GlStateManager.deleteTexture(page);
    }

    private Glyph glyph(char c) {
        Glyph g = glyphs.get(c);
        if (g == null) {
            g = rasterise(c);
            glyphs.put(c, g);
        }
        return g;
    }

    private Glyph rasterise(char c) {
        Glyph g = new Glyph();
        GlyphVector v = (font.canDisplay(c) ? font : fallback).createGlyphVector(FONT_CONTEXT, new char[]{c});
        g.advance = v.getGlyphMetrics(0).getAdvanceX();
        java.awt.Rectangle box = v.getPixelBounds(FONT_CONTEXT, 0, 0);
        if (box.isEmpty()) return g;

        g.w = Math.min(PAGE, box.width + PADDING * 2);
        g.h = Math.min(PAGE, box.height + PADDING * 2);
        g.left = box.x - PADDING;
        g.top = box.y - PADDING;

        BufferedImage image = new BufferedImage(g.w, g.h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(Color.WHITE);
        graphics.fill(v.getOutline(-g.left, -g.top));
        graphics.dispose();

        if (pages.isEmpty() || penX + g.w > PAGE && penY + rowHeight + g.h > PAGE || penY + g.h > PAGE) newPage();
        if (penX + g.w > PAGE) {
            penX = 0;
            penY += rowHeight;
            rowHeight = 0;
        }
        g.texture = pages.get(pages.size() - 1);
        g.x = penX;
        g.y = penY;
        penX += g.w;
        rowHeight = Math.max(rowHeight, g.h);

        int[] argb = image.getRGB(0, 0, g.w, g.h, null, 0, g.w);
        IntBuffer buffer = BufferUtils.createIntBuffer(argb.length);
        for (int p : argb) buffer.put(p & 0xFF000000 | 0xFFFFFF);
        buffer.flip();
        GlStateManager.bindTexture(g.texture);
        resetUnpack();
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, g.x, g.y, g.w, g.h, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buffer);
        return g;
    }

    private void newPage() {
        int texture = GlStateManager.generateTexture();
        pages.add(texture);
        penX = penY = rowHeight = 0;
        GlStateManager.bindTexture(texture);
        resetUnpack();
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, PAGE, PAGE, 0, GL12.GL_BGRA,
                GL12.GL_UNSIGNED_INT_8_8_8_8_REV, BufferUtils.createIntBuffer(PAGE * PAGE));
    }

    private static void resetUnpack() {
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
    }
}
