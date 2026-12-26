package com.blankslate;

import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayOutputStream;

/** Records from the default microphone (max length comes from the config) on a background thread. */
public final class MicRecorder {
    public String error;
    private TargetDataLine line;
    private Thread thread;
    private volatile boolean running;
    private final ByteArrayOutputStream buf = new ByteArrayOutputStream();

    public boolean start() {
        try {
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, SoundStore.FORMAT);
            if (!AudioSystem.isLineSupported(info)) {
                error = "No microphone found (or access to it was denied).";
                return false;
            }
            line = (TargetDataLine) AudioSystem.getLine(info);
            line.open(SoundStore.FORMAT);
            line.start();
            running = true;
            thread = new Thread(() -> {
                byte[] chunk = new byte[1600];
                try {
                    while (running) {
                        int n = line.read(chunk, 0, chunk.length);
                        if (n > 0) {
                            synchronized (buf) {
                                buf.write(chunk, 0, n);
                                if (buf.size() >= Features.maxSoundBytes()) running = false;
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }, "BlankSlate-Mic");
            thread.setDaemon(true);
            thread.start();
            return true;
        } catch (Exception e) {
            error = "Could not open the microphone: " + e.getMessage();
            return false;
        }
    }

    public boolean isRunning() { return running; }

    public double seconds() {
        synchronized (buf) { return buf.size() / 32000.0; }
    }

    /** Stops recording and returns the audio with leading/trailing silence trimmed (empty if nothing was heard). */
    public byte[] stop() {
        running = false;
        try {
            if (line != null) { line.stop(); line.close(); }
            if (thread != null) thread.join(300);
        } catch (Exception ignored) {}
        byte[] all;
        synchronized (buf) { all = buf.toByteArray(); }
        return trim(all);
    }

    private static byte[] trim(byte[] pcm) {
        int samples = pcm.length / 2;
        int first = -1, last = -1;
        for (int i = 0; i < samples; i++) {
            int s = (short) ((pcm[2 * i] & 0xFF) | (pcm[2 * i + 1] << 8));
            if (Math.abs(s) > 500) {
                if (first < 0) first = i;
                last = i;
            }
        }
        if (first < 0) return new byte[0];
        int pad = 800; // 50 ms
        int from = Math.max(0, first - pad);
        int to = Math.min(samples, last + pad);
        byte[] out = new byte[(to - from) * 2];
        System.arraycopy(pcm, from * 2, out, 0, out.length);
        return out;
    }
}
