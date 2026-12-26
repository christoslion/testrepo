package com.blankslate;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

import java.util.Collections;

public class BlankSlateClient implements ClientModInitializer {
    public static final String MOD_ID = "blankslate";

    @Override
    public void onInitializeClient() {
        BlankSlateConfig.load();
        TextureStore.ensureLoaded();
        SoundStore.ensureLoaded();
        ClientNet.init();
        if (BlankSlateConfig.get().enableTextures) removeBlockTints();
        // The state passed in is the block that was just broken.
        ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> Prompts.onBlockMined(state));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            TextureStore.tickReload(mc);
            Prompts.tick(mc);
        });
    }

    /** Grass, leaves etc. are coloured by the game on top of the texture. Force that colour to white. */
    private static void removeBlockTints() {
        BlockTintSource white = BlockTintSources.constant(0xFFFFFFFF);
        BlockColorRegistry.register(Collections.nCopies(4, white),
                BuiltInRegistries.BLOCK.stream().toArray(Block[]::new));
    }
}
