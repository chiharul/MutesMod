package com.mutesmod.voice;

import com.mutesmod.Config;
import com.mutesmod.MutesMod;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.net.URL;
import java.util.Map;

public final class WhisperServer {
    // a shutdown hook wouldn't run if the game hard crashes, so a hidden powershell waits for
    // minecraft to be gone and closes the server
    // shortcut: with two games open the server closes with the one that started it, count games if that matters
    private static final String SCRIPT = "$server = Start-Process $env:WHISPER_EXE $env:WHISPER_ARGS -NoNewWindow -PassThru; "
            + "Wait-Process -Id $env:MINECRAFT_PID -ErrorAction SilentlyContinue; "
            + "$server.Kill()";

    private WhisperServer() {
    }

    public static void start(Config config, File log) {
        String exe = config.whisperExe;
        String model = config.whisperModel;
        if (exe == null || exe.isEmpty() || model == null || model.isEmpty()) return;

        Thread thread = new Thread(() -> {
            if (WhisperClient.isOnline(config.server)) return; // already running, leave it alone
            try {
                if (!new File(exe).isFile() || !new File(model).isFile()) {
                    MutesMod.LOG.error("Can't start whisper, check whisperExe and whisperModel in mutesmod.json");
                    return;
                }
                URL url = new URL(WhisperClient.baseUrl(config.server));
                int port = url.getPort() == -1 ? url.getDefaultPort() : url.getPort();

                ProcessBuilder builder = new ProcessBuilder("powershell", "-NoProfile", "-Command", SCRIPT);
                Map<String, String> env = builder.environment();
                env.put("WHISPER_EXE", exe);
                env.put("WHISPER_ARGS", "-m \"" + model + "\" --port " + port);
                env.put("MINECRAFT_PID", ManagementFactory.getRuntimeMXBean().getName().split("@")[0]);
                builder.redirectErrorStream(true).redirectOutput(log);
                builder.start();
            } catch (Exception e) {
                MutesMod.LOG.error("Couldn't start the whisper server", e);
            }
        }, "MutesMod server start");
        thread.setDaemon(true);
        thread.start();
    }
}
