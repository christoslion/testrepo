package com.blankslate;

import net.fabricmc.api.ModInitializer;

/** Runs on the client (for the integrated server) and on dedicated servers. */
public class BlankSlate implements ModInitializer {
    @Override
    public void onInitialize() {
        BlankSlateConfig.load();
        Net.register();
        ServerNet.init();
    }
}
