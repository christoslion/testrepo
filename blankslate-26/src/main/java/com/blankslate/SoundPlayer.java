package com.blankslate;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Plays recorded PCM through Java Sound (pitch = sample-rate shift, gain = master gain). */
public final class SoundPlayer {
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "BlankSlate-Audio");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicInteger ACTIVE = new AtomicInteger();

    private SoundPlayer() {}

    public static void play(byte[] pcm, float gain, float pitch) {
        if (gain < 0.001f || ACTIVE.get() >= 24) return;
        float p = Math.max(0.5f, Math.min(2f, pitch));
        EXEC.execute(() -> {
            try {
                AudioFormat f = new AudioFormat(SoundStore.FORMAT.getSampleRate() * p, 16, 1, true, false);
                Clip clip = AudioSystem.getClip();
                clip.open(f, pcm, 0, pcm.length);
                if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                    FloatControl c = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                    float db = (float) (20.0 * Math.log10(Math.min(gain, 1f)));
                    c.setValue(Math.max(c.getMinimum(), Math.min(c.getMaximum(), db)));
                }
                ACTIVE.incrementAndGet();
                clip.addLineListener(e -> {
                    if (e.getType() == LineEvent.Type.STOP) {
                        clip.close();
                        ACTIVE.decrementAndGet();
                    }
                });
                clip.start();
            } catch (Exception ignored) {}
        });
    }
}
