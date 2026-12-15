package com.mutesmod.voice;

import com.mutesmod.Config;
import com.mutesmod.MutesMod;
import com.mutesmod.gui.VoiceChatScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiTextField;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Voice implements Recorder.Listener {
    private static final int CHAT_LIMIT = 100;
    private static final int MIN_LENGTH_MS = 300;
    private static final int SEND_DELAY_MS = 1000;

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Config config;
    private final ExecutorService whisperThread = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "MutesMod whisper");
        thread.setDaemon(true);
        return thread;
    });

    private Recorder recorder;
    private boolean testing;
    // recordings waiting on whisper, value = was it a mic test
    private final Map<Recorder, Boolean> waiting = new HashMap<>();

    private String hudMessage;
    private long hudMessageEnd;
    private String testResult;

    private final Deque<String> toSend = new ArrayDeque<>();
    private long nextSend;
    private String pendingText = "";

    public Voice(Config config) {
        this.config = config;
    }

    public boolean isRecording() {
        return recorder != null;
    }

    public boolean isTest() {
        return testing;
    }

    public Recorder recorder() {
        return recorder;
    }

    public boolean isTranscribing() {
        return !waiting.isEmpty();
    }

    public String message() {
        return System.currentTimeMillis() < hudMessageEnd ? hudMessage : null;
    }

    public String testResult() {
        return testResult;
    }

    public void start(boolean test) {
        if (recorder != null) return;
        testing = test;
        testResult = null;
        hudMessageEnd = 0;
        recorder = new Recorder(config.microphone, this);
        recorder.start();
    }

    public void stop() {
        if (recorder == null) return;
        if (recorder.elapsedMs() < MIN_LENGTH_MS) {
            cancel();
            showMessage(testing, config.toggle || testing ? "Too short" : "Hold the key while you talk");
            return;
        }
        recorder.finish();
        waiting.put(recorder, testing);
        recorder = null;
    }

    public void cancel() {
        if (recorder == null) return;
        recorder.cancel();
        recorder = null;
    }

    @Override
    public void recorded(Recorder source, short[] samples) {
        mc.addScheduledTask(() -> {
            checkStoppedItself(source);
            // whisper makes stuff up if you send it silence
            if (isSilent(samples)) onResult(source, null, "Didn't hear anything");
            else transcribe(source, samples);
        });
    }

    @Override
    public void failed(Recorder source, String error) {
        mc.addScheduledTask(() -> {
            checkStoppedItself(source);
            onResult(source, null, error);
        });
    }

    // hit the time limit or errored before the key was released
    private void checkStoppedItself(Recorder source) {
        if (source != recorder) return;
        waiting.put(recorder, testing);
        recorder = null;
    }

    private static boolean isSilent(short[] samples) {
        int window = Recorder.RATE / 20;
        for (int start = 0; start + window <= samples.length; start += window) {
            double sum = 0;
            for (int i = start; i < start + window; i++) sum += (double) samples[i] * samples[i];
            if (Math.sqrt(sum / window) > 100) return false;
        }
        return true;
    }

    private void transcribe(Recorder source, short[] samples) {
        // anything under a second can get ignored by whisper so pad it
        short[] audio = Arrays.copyOf(samples, Math.max(samples.length, Recorder.RATE * 5 / 4));
        whisperThread.execute(() -> {
            String text = null;
            String error = null;
            try {
                text = cleanText(WhisperClient.transcribe(config.server, audio, config.language, config.vocabulary));
                if (text.isEmpty()) error = "Didn't catch that";
            } catch (WhisperClient.WhisperException e) {
                MutesMod.LOG.warn(e.getMessage() + " (" + e.getCause() + ")");
                error = e.getMessage();
            }
            String result = text;
            String problem = error;
            mc.addScheduledTask(() -> onResult(source, result, problem));
        });
    }

    private void onResult(Recorder source, String text, String error) {
        Boolean wasTest = waiting.remove(source);
        if (wasTest == null) return;

        if (error != null) {
            showMessage(wasTest, error);
        } else if (wasTest) {
            testResult = text;
        } else if (mc.thePlayer != null) {
            if (config.autoSend) toSend.addAll(splitMessage(getPrefix(), text));
            else pendingText = pendingText.isEmpty() ? text : pendingText + " " + text;
        }
    }

    private void showMessage(boolean test, String text) {
        if (test) {
            testResult = text;
        } else {
            hudMessage = text;
            hudMessageEnd = System.currentTimeMillis() + 3500;
        }
    }

    public void tick() {
        if (mc.thePlayer == null) {
            toSend.clear();
            pendingText = "";
            if (!testing) cancel();
            return;
        }

        // wait a bit between messages so servers don't mute you for spam
        long now = System.currentTimeMillis();
        if (!toSend.isEmpty() && now >= nextSend) {
            String msg = toSend.poll();
            mc.ingameGUI.getChatGUI().addToSentMessages(msg);
            mc.thePlayer.sendChatMessage(msg);
            nextSend = now + SEND_DELAY_MS;
        }

        // don't open chat while still holding the key or it types vvvvv
        if (pendingText.isEmpty() || isRecording()) return;
        if (mc.currentScreen == null) {
            mc.displayGuiScreen(new VoiceChatScreen(splitMessage(getPrefix(), pendingText)));
            pendingText = "";
        } else if (mc.currentScreen instanceof GuiChat) {
            addToOpenChat((GuiChat) mc.currentScreen);
        }
    }

    private void addToOpenChat(GuiChat chat) {
        GuiTextField input = ReflectionHelper.getPrivateValue(GuiChat.class, chat, "inputField", "field_146415_a");
        String typed = input.getText();
        String added = pendingText;
        if (typed.isEmpty()) added = getPrefix() + added;
        else if (!typed.endsWith(" ")) added = " " + added;

        // if it doesn't fit, leave it for after they close chat
        if (typed.length() + added.length() > CHAT_LIMIT) return;
        input.setText(typed + added);
        pendingText = "";
    }

    // "/pc" needs a space after it, "!" doesn't
    private String getPrefix() {
        return config.prefix.startsWith("/") ? config.prefix.trim() + " " : config.prefix;
    }

    static String cleanText(String text) {
        // whisper writes noises like [BLANK_AUDIO], (music) or *sighs*
        text = text.replaceAll("\\[[^\\]]*\\]|\\([^)]*\\)|\\*[^*]*\\*|[\\u2669-\\u266C]", " ");
        // you get kicked for sending these
        text = text.replaceAll("[\\u00A7\\p{Cntrl}]", " ");
        text = text.replaceAll("\\s+", " ").trim();
        // don't let speech run commands
        while (text.startsWith("/")) text = text.substring(1).trim();
        if (text.matches("[\\p{Punct}\\u2026\\s]*")) return "";
        return text;
    }

    static List<String> splitMessage(String prefix, String text) {
        List<String> messages = new ArrayList<>();
        int max = CHAT_LIMIT - prefix.length();
        text = text.trim();
        while (text.length() > max) {
            int cut = text.lastIndexOf(' ', max);
            if (cut <= 0) cut = max;
            messages.add(prefix + text.substring(0, cut).trim());
            text = text.substring(cut).trim();
        }
        if (!text.isEmpty()) messages.add(prefix + text);
        return messages;
    }
}
