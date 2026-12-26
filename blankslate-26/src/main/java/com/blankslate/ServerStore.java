package com.blankslate;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import javax.imageio.ImageIO;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

/** The world's shared textures and sounds, saved in <world>/blankslate/. Server thread only. */
public final class ServerStore {
    private static final AudioFormat FORMAT = new AudioFormat(16000f, 16, 1, true, false);
    private static final Map<Identifier, int[]> TEX = new LinkedHashMap<>();
    private static final Map<Identifier, byte[]> SND = new LinkedHashMap<>();
    private static Path root;

    private ServerStore() {}

    public static void load(MinecraftServer server) {
        TEX.clear();
        SND.clear();
        root = server.getWorldPath(LevelResource.ROOT).resolve("blankslate").normalize();
        loadTextures(root.resolve("textures"));
        loadSounds(root.resolve("sounds"));
    }

    public static void unload() {
        TEX.clear();
        SND.clear();
        root = null;
    }

    // ---- validation (ids come from clients, so never trust them with file paths) ----
    private static boolean safePath(String p) {
        return p.length() <= 128 && !p.contains("..") && !p.startsWith("/") && !p.contains("//") && !p.endsWith("/");
    }

    public static boolean validTextureId(Identifier id) {
        return id.getPath().startsWith("block/") && safePath(id.getPath()) && id.getNamespace().length() <= 64;
    }

    public static boolean validSoundId(Identifier id) {
        return !id.getPath().contains("/") && safePath(id.getPath()) && id.getNamespace().length() <= 64;
    }

    // ---- access ----
    public static Map<Identifier, int[]> textures() { return new LinkedHashMap<>(TEX); }
    public static Map<Identifier, byte[]> sounds() { return new LinkedHashMap<>(SND); }
    public static int[] texture(Identifier id) { return TEX.get(id); }
    public static byte[] sound(Identifier id) { return SND.get(id); }
    public static int textureCount() { return TEX.size(); }
    public static int soundCount() { return SND.size(); }

    public static void putTexture(Identifier id, int[] argb) {
        TEX.put(id, argb);
        if (root == null) return;
        try {
            BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++)
                    img.setRGB(x, y, argb[y * 16 + x]);
            File f = root.resolve("textures").resolve(id.getNamespace()).resolve(id.getPath() + ".png").toFile();
            f.getParentFile().mkdirs();
            ImageIO.write(img, "png", f);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void putSound(Identifier id, byte[] pcm) {
        SND.put(id, pcm);
        if (root == null) return;
        try {
            File f = root.resolve("sounds").resolve(id.getNamespace()).resolve(id.getPath() + ".wav").toFile();
            f.getParentFile().mkdirs();
            AudioInputStream in = new AudioInputStream(new ByteArrayInputStream(pcm), FORMAT, pcm.length / 2);
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, f);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ---- loading ----
    private static void loadTextures(Path dir) {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.filter(p -> p.toString().endsWith(".png")).forEach(p -> {
                try {
                    BufferedImage img = ImageIO.read(p.toFile());
                    if (img == null || img.getWidth() != 16 || img.getHeight() != 16) return;
                    String rel = dir.relativize(p).toString().replace('\\', '/');
                    int slash = rel.indexOf('/');
                    if (slash < 0) return;
                    Identifier id = Identifier.fromNamespaceAndPath(rel.substring(0, slash), rel.substring(slash + 1, rel.length() - 4));
                    int[] argb = new int[256];
                    for (int y = 0; y < 16; y++)
                        for (int x = 0; x < 16; x++)
                            argb[y * 16 + x] = img.getRGB(x, y);
                    TEX.put(id, argb);
                } catch (Exception ignored) {}
            });
        } catch (IOException ignored) {}
    }

    private static void loadSounds(Path dir) {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.filter(p -> p.toString().endsWith(".wav")).forEach(p -> {
                try {
                    String rel = dir.relativize(p).toString().replace('\\', '/');
                    int slash = rel.indexOf('/');
                    if (slash < 0) return;
                    Identifier id = Identifier.fromNamespaceAndPath(rel.substring(0, slash), rel.substring(slash + 1, rel.length() - 4));
                    try (AudioInputStream raw = AudioSystem.getAudioInputStream(p.toFile());
                         AudioInputStream conv = AudioSystem.getAudioInputStream(FORMAT, raw)) {
                        SND.put(id, conv.readAllBytes());
                    }
                } catch (Exception ignored) {}
            });
        } catch (IOException ignored) {}
    }
}
