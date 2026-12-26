package com.blankslate;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * 16x16 textures as ARGB int arrays. LOCAL = this player's own files (solo / unmodded servers),
 * SHARED = what the connected Blank Slate world has (kept in memory, saved by the server).
 */
public final class TextureStore {
    private static final Map<Identifier, int[]> LOCAL = new ConcurrentHashMap<>();
    private static final Map<Identifier, int[]> SHARED = new ConcurrentHashMap<>();
    private static boolean loaded;

    private static volatile int version = 0;
    private static volatile int builtVersion = -1;
    private static int reloadDelay = -1;

    private TextureStore() {}

    private static Map<Identifier, int[]> active() {
        return Features.isShared() ? SHARED : LOCAL;
    }

    public static boolean isBlankable(Identifier id) {
        return id.getPath().startsWith("block/");
    }

    public static boolean has(Identifier id) {
        ensureLoaded();
        return active().containsKey(id);
    }

    // ---- reload handling (the block atlas has to be rebuilt to show new drawings) ----
    public static void markBuilt() { builtVersion = version; }

    public static void bump(int delayTicks) {
        version++;
        requestReload(delayTicks);
    }

    public static void requestReload(int delayTicks) { reloadDelay = delayTicks; }

    public static void tickReload(Minecraft mc) {
        if (reloadDelay < 0) return;
        if (reloadDelay > 0) { reloadDelay--; return; }
        if (mc.gui.overlay() != null) return;                    // still loading
        if (mc.gui.screen() instanceof DrawScreen || mc.gui.screen() instanceof RecordScreen) return; // a reload blocks clicks
        reloadDelay = -1;
        if (builtVersion != version) mc.reloadResourcePacks();
    }

    // ---- shared mode ----
    public static void clearShared() { SHARED.clear(); }

    public static void putShared(Identifier id, int[] argb) {
        int[] old = SHARED.put(id, argb);
        Prompts.onTextureAvailable(id);
        if (Features.isShared() && Features.textures() && !Arrays.equals(old, argb)) bump(30);
    }

    // ---- saving what the player drew ----
    public static void submit(Identifier id, int[] argb) {
        if (Features.isShared()) {
            SHARED.put(id, argb);
            version++;
            ClientNet.sendTexture(id, argb);
        } else {
            saveLocal(id, argb);
        }
    }

    private static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("blankslate").resolve("textures");
    }

    private static void saveLocal(Identifier id, int[] argb) {
        LOCAL.put(id, argb);
        version++;
        try (NativeImage img = new NativeImage(16, 16, false)) {
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++)
                    img.setPixel(x, y, argb[y * 16 + x]); // ARGB
            Path f = dir().resolve(id.getNamespace()).resolve(id.getPath() + ".png");
            Files.createDirectories(f.getParent());
            img.writeToFile(f);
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
            walk.filter(p -> p.toString().endsWith(".png")).forEach(p -> {
                try (InputStream in = Files.newInputStream(p); NativeImage img = NativeImage.read(in)) {
                    if (img.getWidth() != 16 || img.getHeight() != 16) return;
                    String rel = root.relativize(p).toString().replace('\\', '/');
                    int slash = rel.indexOf('/');
                    if (slash < 0) return;
                    Identifier id = Identifier.fromNamespaceAndPath(rel.substring(0, slash), rel.substring(slash + 1, rel.length() - 4));
                    int[] argb = new int[256];
                    for (int y = 0; y < 16; y++)
                        for (int x = 0; x < 16; x++)
                            argb[y * 16 + x] = img.getPixel(x, y);
                    LOCAL.put(id, argb);
                } catch (Exception ignored) {}
            });
        } catch (IOException ignored) {}
    }

    /**
     * Called from SpriteContentsMixin for every sprite, right after it is constructed (before the atlas upload).
     * Overwrites the pixels in place: white, or the drawing tiled/scaled to the sprite's size.
     */
    public static void applyTo(Identifier id, NativeImage img) {
        markBuilt();
        if (!Features.textures() || !isBlankable(id)) return;
        ensureLoaded();
        int w = img.getWidth(), h = img.getHeight();
        int[] src = active().get(id);
        if (src == null) {
            img.fillRect(0, 0, w, h, 0xFFFFFFFF);
            return;
        }
        boolean strip = h > w && h % w == 0; // animated sprites: square frames stacked vertically
        for (int y = 0; y < h; y++) {
            int sy = strip ? ((y % w) * 16) / w : (y * 16) / h;
            for (int x = 0; x < w; x++) {
                int sx = (x * 16) / w;
                img.setPixel(x, y, src[sy * 16 + sx]);
            }
        }
    }
}
