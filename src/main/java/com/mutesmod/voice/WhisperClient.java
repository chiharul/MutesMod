package com.mutesmod.voice;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mutesmod.MutesMod;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

public final class WhisperClient {
    private static final String BOUNDARY = "----MutesMod7f3a91c2";

    public static class WhisperException extends Exception {
        WhisperException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private WhisperClient() {
    }

    static String baseUrl(String server) {
        String url = server.trim();
        if (!url.contains("://")) url = "http://" + url;
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        if (url.endsWith("/inference")) url = url.substring(0, url.length() - "/inference".length());
        return url;
    }

    public static boolean isOnline(String server) {
        HttpURLConnection conn = null;
        try {
            conn = connect(baseUrl(server) + "/");
            conn.setReadTimeout(3000);
            return conn.getResponseCode() > 0;
        } catch (IOException e) {
            return false;
        } catch (RuntimeException e) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static String transcribe(String server, short[] samples, String language, String prompt) throws WhisperException {
        HttpURLConnection conn = null;
        try {
            ByteArrayOutputStream body = new ByteArrayOutputStream(samples.length * 2 + 1024);
            utf8(body, "--" + BOUNDARY + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"voice.wav\"\r\n"
                    + "Content-Type: audio/wav\r\n\r\n");
            body.write(wav(samples));
            utf8(body, "\r\n");
            // json because errors can still come back as a 200
            field(body, "response_format", "json");
            field(body, "temperature", "0");
            field(body, "language", language);
            if (!prompt.trim().isEmpty()) field(body, "prompt", prompt.trim());
            utf8(body, "--" + BOUNDARY + "--\r\n");

            conn = connect(baseUrl(server) + "/inference");
            conn.setReadTimeout(60000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + BOUNDARY);
            conn.setFixedLengthStreamingMode(body.size());
            OutputStream out = conn.getOutputStream();
            body.writeTo(out);
            out.close();

            int status = conn.getResponseCode();
            String response = read(status < 400 ? conn.getInputStream() : conn.getErrorStream());
            if (status != 200) throw new WhisperException("Whisper server returned error " + status, null);
            return parse(response);
        } catch (ConnectException e) {
            throw new WhisperException("Whisper server isn't running", e);
        } catch (SocketTimeoutException e) {
            throw new WhisperException("Whisper server took too long", e);
        } catch (UnknownHostException e) {
            throw new WhisperException("Can't find the Whisper server", e);
        } catch (IOException e) {
            throw new WhisperException("Lost connection to the Whisper server", e);
        } catch (RuntimeException e) {
            throw new WhisperException("Server address isn't valid", e);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static HttpURLConnection connect(String url) throws IOException {
        if (!url.startsWith("http://") && !url.startsWith("https://")) throw new IllegalArgumentException(url);
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection(Proxy.NO_PROXY);
        conn.setConnectTimeout(3000);
        conn.setUseCaches(false);
        return conn;
    }

    private static String parse(String response) throws WhisperException {
        JsonObject json = null;
        try {
            JsonElement element = new JsonParser().parse(response);
            if (element.isJsonObject()) json = element.getAsJsonObject();
        } catch (RuntimeException ignored) {
            // wasn't json
        }
        if (json != null && json.has("text")) return json.get("text").getAsString();
        MutesMod.LOG.warn("Unexpected reply from the Whisper server: " + response);
        throw new WhisperException(json != null && json.has("error")
                ? "Whisper couldn't process the audio" : "That address isn't a Whisper server", null);
    }

    private static byte[] wav(short[] samples) {
        int data = samples.length * 2;
        ByteBuffer buf = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + data);
        buf.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
        buf.putShort((short) 1).putShort((short) 1); // pcm, mono
        buf.putInt(Recorder.RATE).putInt(Recorder.RATE * 2).putShort((short) 2).putShort((short) 16);
        buf.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(data);
        for (short s : samples) buf.putShort(s);
        return buf.array();
    }

    private static void field(ByteArrayOutputStream out, String name, String value) throws IOException {
        utf8(out, "--" + BOUNDARY + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n");
    }

    private static void utf8(ByteArrayOutputStream out, String s) throws IOException {
        out.write(s.getBytes(StandardCharsets.UTF_8));
    }

    private static String read(InputStream in) throws IOException {
        if (in == null) return "";
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }
}
