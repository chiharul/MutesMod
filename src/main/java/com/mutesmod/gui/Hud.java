package com.mutesmod.gui;

import com.mutesmod.voice.Recorder;
import com.mutesmod.voice.Voice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

public class Hud {
    private static final float HEIGHT = 24;
    private static final float TEXT_SIZE = 10;
    private static final int BARS = 14;

    private final Voice voice;

    public Hud(Voice voice) {
        this.voice = voice;
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        if (Minecraft.getMinecraft().currentScreen instanceof SettingsScreen) return;

        Recorder recorder = voice.isTest() ? null : voice.recorder();
        String message = voice.message();
        if (recorder == null && !voice.isTranscribing() && message == null) return;

        // keep it above the hotbar and hearts
        float bottom = 72F * event.resolution.getScaleFactor();
        Ui.begin(300, 200);
        float y = Ui.snap(Ui.height - bottom / Ui.scale - HEIGHT);
        if (recorder != null) {
            long seconds = recorder.elapsedMs() / 1000;
            String time = seconds / 60 + (seconds % 60 < 10 ? ":0" : ":") + seconds % 60;
            float x = pill(26 + BARS * 4 + 8 + Ui.textWidth("0:00", TEXT_SIZE, false) + 12, y);
            Ui.dot(x + 14, y + HEIGHT / 2, 3.5F, recorder.isOpen() ? Ui.RED : Ui.MUTED);
            Ui.wave(recorder, x + 26, y + HEIGHT / 2, BARS, 14, Ui.TEXT);
            Ui.text(time, x + 26 + BARS * 4 + 8, y + HEIGHT / 2, TEXT_SIZE, false, Ui.MUTED);
        } else if (voice.isTranscribing()) {
            float x = pill(34 + Ui.textWidth("Transcribing", TEXT_SIZE, false) + 12, y);
            Ui.busy(x + 12, y + HEIGHT / 2, Ui.TEXT);
            Ui.text("Transcribing", x + 36, y + HEIGHT / 2, TEXT_SIZE, false, Ui.TEXT);
        } else {
            float x = pill(26 + Ui.textWidth(message, TEXT_SIZE, false) + 12, y);
            Ui.dot(x + 14, y + HEIGHT / 2, 2.5F, Ui.RED);
            Ui.text(message, x + 24, y + HEIGHT / 2, TEXT_SIZE, false, Ui.TEXT);
        }
        Ui.end();
        Minecraft.getMinecraft().getTextureManager().bindTexture(Gui.icons);
    }

    private static float pill(float w, float y) {
        float x = Ui.snap((Ui.width - w) / 2);
        Ui.shadow(x, y + 2, w, HEIGHT, HEIGHT / 2, 8, 0x50000000);
        Ui.rect(x, y, w, HEIGHT, HEIGHT / 2, 0xF0000000 | Ui.PANEL & 0xFFFFFF);
        return x;
    }
}
