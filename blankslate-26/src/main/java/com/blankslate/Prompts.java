package com.blankslate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Decides when to open the draw / record screens. */
public final class Prompts {
    public static final Set<Identifier> SKIPPED_TEXTURES = ConcurrentHashMap.newKeySet();
    public static final Set<Identifier> SKIPPED_SOUNDS = ConcurrentHashMap.newKeySet();
    public static int soundCooldown = 0;

    private static final Set<Identifier> TEXTURE_QUEUE = new LinkedHashSet<>();
    private static final ConcurrentLinkedQueue<Identifier> SOUND_QUEUE = new ConcurrentLinkedQueue<>();
    private static final Set<Identifier> SEEN_SOUNDS = ConcurrentHashMap.newKeySet();

    private Prompts() {}

    /** Forget everything pending (called when switching between solo / a server / the title screen). */
    public static void reset() {
        synchronized (TEXTURE_QUEUE) { TEXTURE_QUEUE.clear(); }
        SOUND_QUEUE.clear();
        SEEN_SOUNDS.clear();
        SKIPPED_TEXTURES.clear();
        SKIPPED_SOUNDS.clear();
        soundCooldown = 0;
    }

    /** Called when the player breaks a block: queue every untextured sprite that block's model uses. */
    public static void onBlockMined(BlockState state) {
        if (!Features.textures() || !Features.canSubmit()) return;
        Minecraft mc = Minecraft.getInstance();
        BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(state);

        Set<Identifier> ids = new LinkedHashSet<>();
        ids.add(model.particleMaterial().sprite().contents().name());
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(RandomSource.create(42L), parts);
        List<Direction> faces = new ArrayList<>(List.of(Direction.values()));
        faces.add(null);
        for (BlockStateModelPart part : parts)
            for (Direction face : faces)
                for (BakedQuad quad : part.getQuads(face))
                    ids.add(quad.materialInfo().sprite().contents().name());

        synchronized (TEXTURE_QUEUE) {
            for (Identifier id : ids)
                if (TextureStore.isBlankable(id) && !TextureStore.has(id) && !SKIPPED_TEXTURES.contains(id))
                    TEXTURE_QUEUE.add(id);
        }
    }

    public static void requestSound(Identifier id) {
        if (!Features.sounds() || !Features.canSubmit()) return;
        if (SoundStore.has(id) || SKIPPED_SOUNDS.contains(id)) return;
        if (SEEN_SOUNDS.add(id)) SOUND_QUEUE.add(id);
    }

    /** Someone else (or the server sync) just provided this one: no need to ask this player any more. */
    public static void onTextureAvailable(Identifier id) {
        synchronized (TEXTURE_QUEUE) { TEXTURE_QUEUE.remove(id); }
    }

    public static void onSoundAvailable(Identifier id) {
        SOUND_QUEUE.remove(id);
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.gui.screen() != null || mc.gui.overlay() != null) return;

        List<Identifier> toDraw = null;
        synchronized (TEXTURE_QUEUE) {
            if (!TEXTURE_QUEUE.isEmpty()) {
                toDraw = new ArrayList<>(TEXTURE_QUEUE);
                TEXTURE_QUEUE.clear();
            }
        }
        if (toDraw != null) {
            mc.gui.setScreen(new DrawScreen(toDraw));
            return;
        }

        if (soundCooldown > 0) { soundCooldown--; return; }
        Identifier snd = SOUND_QUEUE.poll();
        if (snd != null && !SoundStore.has(snd)) mc.gui.setScreen(new RecordScreen(snd));
    }

    static String prettyName(Identifier id) {
        String p = id.getPath();
        int slash = p.lastIndexOf('/');
        return slash >= 0 ? p.substring(slash + 1) : p;
    }
}
