package com.blankslate;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;

public class BlankSlateClient implements ClientModInitializer {
    public static final String MOD_ID = "blankslate";

    @Override
    public void onInitializeClient() {
        BlankSlateConfig.load();
        TextureStore.ensureLoaded();
        SoundStore.ensureLoaded();
        ClientNet.init();
        // The state passed in is the block that was just broken.
        ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> Prompts.onBlockMined(state));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            TextureStore.tickReload(mc);
            Prompts.tick(mc);
        });
    }
}
