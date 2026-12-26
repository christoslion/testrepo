package com.blankslate;

/** What is switched on for the client right now: the server's settings when connected to a Blank Slate world, otherwise the local config. */
public final class Features {
    private static volatile boolean shared;
    private static volatile boolean srvTex, srvSnd, srvCanSubmit, srvOverwrite;
    private static volatile int srvMaxSoundBytes = 160000;

    private Features() {}

    public static boolean isShared() { return shared; }
    public static boolean textures() { return shared ? srvTex : BlankSlateConfig.get().enableTextures; }
    public static boolean sounds() { return shared ? srvSnd : BlankSlateConfig.get().enableSounds; }
    public static boolean canSubmit() { return !shared || srvCanSubmit; }
    public static boolean allowsOverwrite() { return shared ? srvOverwrite : true; }
    public static int maxSoundBytes() { return shared ? srvMaxSoundBytes : BlankSlateConfig.get().maxSoundBytes(); }

    public static void enterShared(boolean tex, boolean snd, int maxBytes, boolean canSubmit, boolean overwrite) {
        boolean before = textures();
        shared = true;
        srvTex = tex;
        srvSnd = snd;
        srvMaxSoundBytes = maxBytes;
        srvCanSubmit = canSubmit;
        srvOverwrite = overwrite;
        TextureStore.clearShared();
        SoundStore.clearShared();
        Prompts.reset();
        if (before || tex) TextureStore.bump(30);
    }

    public static void leaveShared() {
        boolean before = textures();
        shared = false;
        BlankSlateConfig.load();
        Prompts.reset();
        if (before || textures()) TextureStore.bump(30);
    }
}
