package com.mutesmod.gui;

import net.minecraft.client.gui.GuiChat;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.List;

public class VoiceChatScreen extends GuiChat {
    private final List<String> messages;

    public VoiceChatScreen(List<String> messages) {
        super(messages.get(0));
        this.messages = messages;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        super.keyTyped(typedChar, keyCode);
        // open chat again with the next part if it was too long for one message
        boolean sent = keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER;
        if (sent && messages.size() > 1 && mc.currentScreen == null) {
            mc.displayGuiScreen(new VoiceChatScreen(messages.subList(1, messages.size())));
        }
    }
}
