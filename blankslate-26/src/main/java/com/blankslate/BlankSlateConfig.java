package com.blankslate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/blankslate.json - read by the client (solo / unmodded servers) and by the server (dedicated or integrated). */
public final class BlankSlateConfig {
    /** Turn the draw-your-own-textures part on/off. Off = normal block textures. */
    public boolean enableTextures = true;
    /** Turn the record-your-own-sounds part on/off. Off = normal sounds. */
    public boolean enableSounds = true;

    // ---- server / world settings ----
    /** Longest recording a player may submit, in seconds (1-30). */
    public int maxSoundSeconds = 5;
    /** Permission level needed to draw/record (0 = everyone, 2 = ops/command-block level). */
    public int submitPermissionLevel = 0;
    /** false = first drawing/recording of something wins; true = the newest one replaces it. */
    public boolean allowOverwrite = false;
    public int maxTextures = 4096;
    public int maxSounds = 512;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile BlankSlateConfig current = new BlankSlateConfig();

    public static BlankSlateConfig get() { return current; }

    public int maxSoundBytes() {
        return Math.max(1, Math.min(30, maxSoundSeconds)) * 32000;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("blankslate.json");
    }

    public static synchronized void load() {
        Path f = file();
        if (Files.exists(f)) {
            try (Reader r = Files.newBufferedReader(f)) {
                BlankSlateConfig c = GSON.fromJson(r, BlankSlateConfig.class);
                if (c != null) { current = c; return; }
            } catch (Exception e) {
                System.err.println("[blankslate] Could not read blankslate.json, using defaults: " + e);
            }
            return;
        }
        current = new BlankSlateConfig();
        try (Writer w = Files.newBufferedWriter(f)) {
            Files.createDirectories(f.getParent());
            GSON.toJson(current, w);
        } catch (Exception ignored) {}
    }
}
