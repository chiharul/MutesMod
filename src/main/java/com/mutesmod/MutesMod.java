package com.mutesmod;

import com.mutesmod.gui.Hud;
import com.mutesmod.gui.SettingsScreen;
import com.mutesmod.voice.Voice;
import com.mutesmod.voice.WhisperServer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.File;
import java.util.Collections;
import java.util.List;

@Mod(modid = MutesMod.ID, name = "MutesMod", clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public class MutesMod {
    public static final String ID = "mutesmod";
    public static final Logger LOG = LogManager.getLogger("MutesMod");

    public static Config config;
    public static Voice voice;
    public static final KeyBinding TALK = new KeyBinding("Talk", Keyboard.KEY_V, "MutesMod");
    public static final KeyBinding SETTINGS = new KeyBinding("Open settings", Keyboard.KEY_NONE, "MutesMod");

    private boolean talkWasDown;
    private boolean settingsWasDown;
    private boolean openSettings;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        config = Config.load(new File(event.getModConfigurationDirectory(), ID + ".json"));
        voice = new Voice(config);
        WhisperServer.start(config, new File(Minecraft.getMinecraft().mcDataDir, "logs/whisper-server.log"));
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ClientRegistry.registerKeyBinding(TALK);
        ClientRegistry.registerKeyBinding(SETTINGS);
        ClientCommandHandler.instance.registerCommand(new SettingsCommand());
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new Hud(voice));
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) pollKeys();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (openSettings) {
            openSettings = false;
            Minecraft.getMinecraft().displayGuiScreen(new SettingsScreen());
        }
        voice.tick();
    }

    // not using isPressed() because it breaks when two binds share a key,
    // and it misses the release if a gui opens
    private void pollKeys() {
        Minecraft mc = Minecraft.getMinecraft();
        boolean inGame = mc.currentScreen == null && mc.thePlayer != null;

        boolean talk = isDown(TALK.getKeyCode());
        if (talk && !talkWasDown && inGame) {
            if (voice.isRecording()) voice.stop();
            else voice.start(false);
        } else if (!talk && !config.toggle && voice.isRecording() && !voice.isTest()) {
            voice.stop();
        }
        talkWasDown = talk;

        boolean settings = isDown(SETTINGS.getKeyCode());
        if (settings && !settingsWasDown && inGame) openSettings = true;
        settingsWasDown = settings;
    }

    private static boolean isDown(int code) {
        if (code == Keyboard.KEY_NONE) return false;
        if (code < 0) return Mouse.isButtonDown(code + 100);
        return code < Keyboard.KEYBOARD_SIZE && Keyboard.isKeyDown(code);
    }

    private class SettingsCommand extends CommandBase {
        @Override
        public String getCommandName() {
            return ID;
        }

        @Override
        public List<String> getCommandAliases() {
            return Collections.singletonList("mutes");
        }

        @Override
        public String getCommandUsage(ICommandSender sender) {
            return "/" + ID;
        }

        @Override
        public int getRequiredPermissionLevel() {
            return 0;
        }

        @Override
        public void processCommand(ICommandSender sender, String[] args) {
            openSettings = true; // has to wait a tick, chat closes itself after this
        }
    }
}
