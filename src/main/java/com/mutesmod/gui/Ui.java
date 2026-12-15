package com.mutesmod.gui;

import com.mutesmod.MutesMod;
import com.mutesmod.voice.Recorder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.HashMap;
import java.util.Map;

final class Ui {
    static final int PANEL = 0xFF17181B;
    static final int FIELD = 0xFF232529;
    static final int FIELD_HOVER = 0xFF2B2D32;
    static final int LINE = 0xFF34363C;
    static final int TEXT = 0xFFECECEE;
    static final int MUTED = 0xFF9A9CA5;
    static final int LIGHT = 0xFFECECEE;
    static final int ON_LIGHT = 0xFF17181B;
    static final int RED = 0xFFFF5A52;
    static final int GREEN = 0xFF4CC38A;

    private static final String VERTEX = "#version 120\n"
            + "varying vec2 p; varying vec4 tint;\n"
            + "void main() { gl_Position = ftransform(); p = gl_MultiTexCoord0.xy; tint = gl_Color; }";
    // rounded box distance function, this is what makes the corners smooth
    private static final String FRAGMENT = "#version 120\n"
            + "varying vec2 p; varying vec4 tint;\n"
            + "uniform vec2 extent; uniform float radius; uniform float blur; uniform float stroke;\n"
            + "void main() {\n"
            + "  vec2 q = abs(p) - extent + radius;\n"
            + "  float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;\n"
            + "  float a = blur > 2.0 ? 1.0 - smoothstep(-blur, blur, d) : clamp(0.5 - d / blur, 0.0, 1.0);\n"
            + "  if (stroke > 0.0) a *= clamp(0.5 + (d + stroke) / blur, 0.0, 1.0);\n"
            + "  gl_FragColor = vec4(tint.rgb, tint.a * a);\n"
            + "}";

    private static final Map<Integer, SmoothFont> FONTS = new HashMap<>();
    private static int program = -1;
    private static int uExtent, uRadius, uBlur, uStroke;

    static float scale = 1; // real pixels per unit, ignores minecraft's gui scale
    static float width, height;
    static float alpha = 1;

    private Ui() {
    }

    static void begin(float needW, float needH) {
        Minecraft mc = Minecraft.getMinecraft();
        float fit = Math.min(mc.displayWidth / needW, mc.displayHeight / needH);
        scale = Math.min(fit, Math.max(1.5F, mc.displayHeight / 540F));
        width = mc.displayWidth / scale;
        height = mc.displayHeight / scale;
        alpha = 1;

        GlStateManager.pushMatrix();
        float s = scale / new ScaledResolution(mc).getScaleFactor();
        GlStateManager.scale(s, s, 1);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.disableAlpha(); // cuts off the smooth edges otherwise
        GlStateManager.disableDepth();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
    }

    static void end() {
        GlStateManager.enableCull();
        GlStateManager.enableDepth();
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }

    static float snap(float v) {
        return Math.round(v * scale) / scale;
    }

    static void rect(float x, float y, float w, float h, float r, int color) {
        shape(x, y, w, h, r, 1 / scale, 0, color);
    }

    static void outline(float x, float y, float w, float h, float r, int color) {
        shape(x, y, w, h, r, 1 / scale, Math.max(1, Math.round(scale * 0.5F)) / scale, color);
    }

    static void shadow(float x, float y, float w, float h, float r, float size, int color) {
        shape(x, y, w, h, r, size, 0, color);
    }

    static void dot(float cx, float cy, float r, int color) {
        rect(cx - r, cy - r, r * 2, r * 2, r, color);
    }

    private static void shape(float x, float y, float w, float h, float r, float blur, float stroke, int color) {
        if (w <= 0 || h <= 0) return;
        if (program == -1) createProgram();
        color(color);
        GlStateManager.disableTexture2D();
        int previous = 0;
        if (program != 0) {
            previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            GL20.glUseProgram(program);
            GL20.glUniform2f(uExtent, w / 2, h / 2);
            GL20.glUniform1f(uRadius, Math.min(r, Math.min(w, h) / 2));
            GL20.glUniform1f(uBlur, blur);
            GL20.glUniform1f(uStroke, stroke);
        }
        float cx = x + w / 2, cy = y + h / 2;
        float halfW = w / 2 + blur, halfH = h / 2 + blur;
        GL11.glBegin(GL11.GL_QUADS);
        corner(cx, cy, -halfW, -halfH);
        corner(cx, cy, -halfW, halfH);
        corner(cx, cy, halfW, halfH);
        corner(cx, cy, halfW, -halfH);
        GL11.glEnd();
        if (program != 0) GL20.glUseProgram(previous);
        GlStateManager.enableTexture2D();
    }

    private static void corner(float cx, float cy, float dx, float dy) {
        GL11.glTexCoord2f(dx, dy);
        GL11.glVertex2f(cx + dx, cy + dy);
    }

    private static void color(int argb) {
        GlStateManager.color((argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F,
                (argb >>> 24) / 255F * alpha);
    }

    private static void createProgram() {
        try {
            int p = GL20.glCreateProgram();
            GL20.glAttachShader(p, compile(GL20.GL_VERTEX_SHADER, VERTEX));
            GL20.glAttachShader(p, compile(GL20.GL_FRAGMENT_SHADER, FRAGMENT));
            GL20.glLinkProgram(p);
            if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) {
                throw new IllegalStateException(GL20.glGetProgramInfoLog(p, 2048));
            }
            uExtent = GL20.glGetUniformLocation(p, "extent");
            uRadius = GL20.glGetUniformLocation(p, "radius");
            uBlur = GL20.glGetUniformLocation(p, "blur");
            uStroke = GL20.glGetUniformLocation(p, "stroke");
            program = p;
        } catch (RuntimeException e) {
            MutesMod.LOG.error("Rounded corner shader failed, using square corners", e);
            program = 0;
        }
    }

    private static int compile(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) {
            throw new IllegalStateException(GL20.glGetShaderInfoLog(shader, 2048));
        }
        return shader;
    }

    private static SmoothFont font(float size, boolean bold) {
        int pixels = Math.max(6, Math.round(size * scale));
        int key = pixels * 2 + (bold ? 1 : 0);
        SmoothFont font = FONTS.get(key);
        if (font == null) {
            if (FONTS.size() >= 12) { // old sizes from resizing the window
                for (SmoothFont old : FONTS.values()) old.delete();
                FONTS.clear();
            }
            font = new SmoothFont(bold, pixels);
            FONTS.put(key, font);
        }
        return font;
    }

    static float textWidth(String s, float size, boolean bold) {
        return font(size, bold).width(s) / scale;
    }

    static void text(String s, float x, float cy, float size, boolean bold, int color) {
        SmoothFont font = font(size, bold);
        font.prepare(s);
        GlStateManager.enableTexture2D();
        color(color);
        font.draw(s, Math.round(x * scale), Math.round(cy * scale + font.capHeight / 2), scale);
    }

    static void textCentered(String s, float cx, float cy, float size, boolean bold, int color) {
        text(s, cx - textWidth(s, size, bold) / 2, cy, size, bold, color);
    }

    static String fit(String s, float maxWidth, float size, boolean bold) {
        if (textWidth(s, size, bold) <= maxWidth) return s;
        int end = s.length();
        while (end > 0 && textWidth(s.substring(0, end) + "…", size, bold) > maxWidth) end--;
        return s.substring(0, end).trim() + "…";
    }

    static void clip(float x, float y, float w, float h) {
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(Math.round(x * scale), Math.round((height - y - h) * scale),
                Math.max(0, Math.round(w * scale)), Math.max(0, Math.round(h * scale)));
    }

    static void unclip() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    static void wave(Recorder recorder, float x, float cy, int bars, float maxHeight, int color) {
        for (int i = 0; i < bars; i++) {
            float level = recorder == null ? 0 : recorder.level(bars - 1 - i);
            float h = Math.max(2, level * maxHeight);
            rect(snap(x + i * 4), cy - h / 2, 2, h, 1, color);
        }
    }

    static void busy(float x, float cy, int color) {
        float before = alpha;
        for (int i = 0; i < 3; i++) {
            double phase = System.currentTimeMillis() % 1000 / 1000.0 * Math.PI * 2 - i * 0.9;
            alpha = before * (0.35F + 0.65F * (float) (0.5 + 0.5 * Math.sin(phase)));
            dot(x + 2 + i * 7, cy, 2, color);
        }
        alpha = before;
    }
}
