package com.blankslate;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/** 16 kHz / 16-bit / mono PCM. LOCAL = own files, SHARED = the connected world's sounds (in memory). */
public final class SoundStore {
    public static final AudioFormat FORMAT = new AudioFormat(16000f, 16, 1, true, false);
    private static final Map<Identifier, byte[]> LOCAL = new ConcurrentHashMap<>();
    private static final Map<Identifier, byte[]> SHARED = new ConcurrentHashMap<>();
    private static final Map<Identifier, ByteArrayOutputStream> RX = new HashMap<>();
    private static boolean loaded;

    private SoundStore() {}

    private static Map<Identifier, byte[]> active() {
        return Features.isShared() ? SHARED : LOCAL;
    }

    public static boolean has(Identifier id) {
        ensureLoaded();
        return active().containsKey(id);
    }

    public static byte[] get(Identifier id) {
        ensureLoaded();
        return active().get(id);
    }

    // ---- shared mode ----
    public static void clearShared() {
        SHARED.clear();
        RX.clear();
    }

    public static void putShared(Identifier id, byte[] pcm) {
        SHARED.put(id, pcm);
        Prompts.onSoundAvailable(id);
    }

    public static void receiveChunk(Identifier id, int total, int off, byte[] chunk) {
        if (total <= 0 || total > 4_000_000 || (total & 1) != 0) { RX.remove(id); return; }
        ByteArrayOutputStream b;
        if (off == 0) {
            b = new ByteArrayOutputStream(total);
            RX.put(id, b);
        } else {
            b = RX.get(id);
            if (b == null || b.size() != off) { RX.remove(id); return; }
        }
        b.write(chunk, 0, chunk.length);
        if (b.size() >= total) {
            RX.remove(id);
            putShared(id, b.toByteArray());
        }
    }

    // ---- saving what the player recorded ----
    public static void submit(Identifier id, byte[] pcm) {
        if (Features.isShared()) {
            SHARED.put(id, pcm);
            ClientNet.sendSound(id, pcm);
        } else {
            saveLocal(id, pcm);
        }
    }

    private static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("blankslate").resolve("sounds");
    }

    private static void saveLocal(Identifier id, byte[] pcm) {
        LOCAL.put(id, pcm);
        try {
            File f = dir().resolve(id.getNamespace()).resolve(id.getPath().replace('/', '_') + ".wav").toFile();
            f.getParentFile().mkdirs();
            AudioInputStream in = new AudioInputStream(new ByteArrayInputStream(pcm), FORMAT, pcm.length / 2);
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, f);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        Path root = dir();
        if (!Files.isDirectory(root)) return;
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(p -> p.toString().endsWith(".wav")).forEach(p -> {
                try {
                    String rel = root.relativize(p).toString().replace('\\', '/');
                    int slash = rel.indexOf('/');
                    if (slash < 0) return;
                    Identifier id = Identifier.fromNamespaceAndPath(rel.substring(0, slash), rel.substring(slash + 1, rel.length() - 4));
                    try (AudioInputStream raw = AudioSystem.getAudioInputStream(p.toFile());
                         AudioInputStream conv = AudioSystem.getAudioInputStream(FORMAT, raw)) {
                        LOCAL.put(id, conv.readAllBytes());
                    }
                } catch (Exception ignored) {}
            });
        } catch (IOException ignored) {}
    }
}
