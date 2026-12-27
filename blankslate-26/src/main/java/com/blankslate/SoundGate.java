package com.blankslate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Every sound the game asks for lands here: play the recording, or ask the player to make one. */
public final class SoundGate {
    private static final Map<Identifier, Long> LAST_PLAYED = new ConcurrentHashMap<>();

    private SoundGate() {}

    /** Only these animals (and the player) get recorded. Add or remove names as you like. */
    private static final Set<String> ANIMALS = Set.of(
            "allay", "armadillo", "axolotl", "bat", "bee", "camel", "cat", "chicken", "cow", "dolphin",
            "donkey", "fox", "frog", "goat", "horse", "llama", "mooshroom", "mule", "ocelot", "panda",
            "parrot", "pig", "polar_bear", "rabbit", "sheep", "sniffer", "squid", "turtle", "wolf");
    private static final Set<String> PLAYER_SOUNDS = Set.of(
            "hurt", "death", "burp", "levelup", "breath", "big_fall", "small_fall", "teleport");

    /** True for ids like entity.cow.ambient, entity.baby_pig.hurt or entity.player.burp. */
    static boolean isFun(Identifier id) {
        String[] p = id.getPath().split("\\.");
        if (!id.getNamespace().equals("minecraft") || p.length < 3 || !p[0].equals("entity")) return false;
        String mob = p[1].startsWith("baby_") ? p[1].substring(5) : p[1];
        String action = p[p.length - 1];
        if (mob.equals("player")) return PLAYER_SOUNDS.contains(action);
        boolean animal = ANIMALS.stream().anyMatch(a -> mob.equals(a) || mob.startsWith(a + "_"));
        return animal && (action.endsWith("ambient") || action.equals("hurt") || action.equals("death"));
    }

    /** @return true if vanilla playback should be cancelled (false = sounds feature is off, let the game play it). */
    public static boolean handle(SoundInstance s) {
        if (!Features.sounds()) return false;

        Identifier id = s.getIdentifier();
        if (!isFun(id)) return false; // everything else plays normally
        byte[] pcm = SoundStore.get(id);
        if (pcm == null) {
            Prompts.requestSound(id);
            return true;
        }

        long now = System.currentTimeMillis();
        Long last = LAST_PLAYED.put(id, now);
        if (last != null && now - last < 40) return true; // avoid machine-gunning identical sounds

        Minecraft mc = Minecraft.getInstance();
        // A sound that vanilla never started has no volume or pitch yet, and asking for them throws.
        // Fall back to normal volume and pitch so it can't crash or kick you.
        float base = 1f, pitch = 1f;
        try {
            base = s.getVolume();
            pitch = s.getPitch();
        } catch (NullPointerException ignored) {
        }
        float vol = base
                * mc.options.getSoundSourceVolume(s.getSource())
                * mc.options.getSoundSourceVolume(SoundSource.MASTER);

        if (!s.isRelative() && s.getAttenuation() == SoundInstance.Attenuation.LINEAR && mc.player != null) {
            Vec3 ear = mc.player.getEyePosition();
            double dist = ear.distanceTo(new Vec3(s.getX(), s.getY(), s.getZ()));
            double range = 16.0 * Math.max(1f, base);
            vol *= (float) Math.max(0.0, 1.0 - dist / range);
        }
        SoundPlayer.play(pcm, vol, pitch);
        return true;
    }
}
