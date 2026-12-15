package com.mutesmod.voice;

import com.mutesmod.MutesMod;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Line;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

public class Recorder extends Thread {
    public static final int RATE = 16000;
    public static final int MAX_SECONDS = 60;
    private static final long TAIL_MS = 200; // people let go of the key a bit early
    private static final int LEVELS = 64;

    public interface Listener {
        void recorded(Recorder recorder, short[] samples);

        void failed(Recorder recorder, String message);
    }

    private final String microphone;
    private final Listener listener;
    private final float[] levels = new float[LEVELS];
    private int levelCount;
    private volatile long openedAt;
    private volatile long stopAt;
    private volatile boolean cancelled;

    public Recorder(String microphone, Listener listener) {
        super("MutesMod recorder");
        setDaemon(true);
        this.microphone = microphone;
        this.listener = listener;
    }

    public static List<String> microphones() {
        List<String> names = new ArrayList<>();
        for (Mixer.Info info : AudioSystem.getMixerInfo()) {
            // this is just the system default again
            if (info.getName().startsWith("Primary Sound")) continue;
            if (canRecord(info) && !names.contains(info.getName())) names.add(info.getName());
        }
        return names;
    }

    private static boolean canRecord(Mixer.Info info) {
        try {
            for (Line.Info line : AudioSystem.getMixer(info).getTargetLineInfo()) {
                if (TargetDataLine.class.isAssignableFrom(line.getLineClass())) return true;
            }
        } catch (Exception ignored) {
            // skip broken devices
        }
        return false;
    }

    public void finish() {
        if (stopAt == 0) stopAt = System.currentTimeMillis() + TAIL_MS;
    }

    public void cancel() {
        cancelled = true;
    }

    public boolean isOpen() {
        return openedAt != 0;
    }

    public long elapsedMs() {
        return openedAt == 0 ? 0 : System.currentTimeMillis() - openedAt;
    }

    // 0 = newest
    public float level(int age) {
        synchronized (levels) {
            int i = levelCount - 1 - age;
            return i < 0 || age >= LEVELS ? 0 : levels[i % LEVELS];
        }
    }

    @Override
    public void run() {
        TargetDataLine line = null;
        try {
            line = open();
            AudioFormat format = line.getFormat();
            byte[] pcm = capture(line, format);
            if (!cancelled) listener.recorded(this, toMono16k(pcm, format));
        } catch (MicException e) {
            if (!cancelled) listener.failed(this, e.getMessage());
        } catch (Exception e) {
            MutesMod.LOG.error("Recording failed", e);
            if (!cancelled) listener.failed(this, "Couldn't record from the microphone");
        } finally {
            if (line != null) line.close();
        }
    }

    private TargetDataLine open() throws MicException {
        Mixer mixer = null;
        if (!microphone.isEmpty()) {
            for (Mixer.Info info : AudioSystem.getMixerInfo()) {
                if (info.getName().equals(microphone) && canRecord(info)) {
                    mixer = AudioSystem.getMixer(info);
                    break;
                }
            }
            if (mixer == null) throw new MicException("Selected microphone isn't connected");
        }

        int[][] formats = {{RATE, 1}, {48000, 1}, {44100, 1}, {48000, 2}, {44100, 2}};
        boolean busy = false;
        for (int[] rateAndChannels : formats) {
            AudioFormat format = new AudioFormat(rateAndChannels[0], 16, rateAndChannels[1], true, false);
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);
            TargetDataLine line = null;
            try {
                line = (TargetDataLine) (mixer == null ? AudioSystem.getLine(info) : mixer.getLine(info));
                line.open(format, rateAndChannels[0] / 4 * format.getFrameSize());
                line.start();
                return line;
            } catch (LineUnavailableException e) {
                busy = true;
                if (line != null) line.close();
            } catch (IllegalArgumentException e) {
                if (line != null) line.close();
            }
        }
        throw new MicException(busy ? "Microphone is in use or blocked" : "No microphone found");
    }

    private byte[] capture(TargetDataLine line, AudioFormat format) throws MicException, InterruptedException {
        int frameSize = format.getFrameSize();
        byte[] chunk = new byte[(int) (format.getSampleRate() / 25) * frameSize]; // 40 ms
        ByteArrayOutputStream out = new ByteArrayOutputStream(chunk.length * 100);
        long now = System.currentTimeMillis();
        long lastData = now;
        openedAt = now;
        while (!cancelled) {
            now = System.currentTimeMillis();
            if (stopAt != 0 && now >= stopAt) break;
            if (now - openedAt >= MAX_SECONDS * 1000L) break;
            if (line.available() < chunk.length) {
                // mic got unplugged, read() would hang forever
                if (now - lastData > 2000) throw new MicException("Microphone stopped responding");
                Thread.sleep(5);
                continue;
            }
            int n = line.read(chunk, 0, chunk.length);
            if (n > 0) {
                lastData = now;
                out.write(chunk, 0, n);
                pushLevel(chunk, n);
            }
        }
        int leftover = Math.min(line.available(), chunk.length) / frameSize * frameSize;
        if (leftover > 0) out.write(chunk, 0, line.read(chunk, 0, leftover));
        line.stop();
        return out.toByteArray();
    }

    private void pushLevel(byte[] pcm, int length) {
        double sum = 0;
        for (int i = 0; i + 1 < length; i += 2) {
            double s = (short) (pcm[i] & 0xFF | pcm[i + 1] << 8) / 32768.0;
            sum += s * s;
        }
        double db = 10 * Math.log10(sum / (length / 2) + 1e-10);
        float level = (float) Math.max(0, Math.min(1, (db + 55) / 45));
        synchronized (levels) {
            levels[levelCount++ % LEVELS] = level;
        }
    }

    static short[] toMono16k(byte[] pcm, AudioFormat format) {
        int channels = format.getChannels();
        int frames = pcm.length / (2 * channels);
        float[] mono = new float[frames];
        for (int f = 0; f < frames; f++) {
            float sum = 0;
            for (int c = 0; c < channels; c++) {
                int i = (f * channels + c) * 2;
                sum += (short) (pcm[i] & 0xFF | pcm[i + 1] << 8);
            }
            mono[f] = sum / channels;
        }
        // average the samples down to 16k
        double step = format.getSampleRate() / RATE;
        short[] out = new short[(int) (frames / step)];
        for (int i = 0; i < out.length; i++) {
            int from = (int) (i * step);
            int to = Math.min(frames, Math.max(from + 1, (int) ((i + 1) * step)));
            float sum = 0;
            for (int f = from; f < to; f++) sum += mono[f];
            out[i] = (short) (sum / (to - from));
        }
        return out;
    }

    private static class MicException extends Exception {
        MicException(String message) {
            super(message);
        }
    }
}
