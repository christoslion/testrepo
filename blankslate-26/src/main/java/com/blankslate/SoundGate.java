package com.blankslate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Every sound the game asks for lands here: play the recording, or ask the player to make one. */
public final class SoundGate {
    private static final Map<Identifier, Long> LAST_PLAYED = new ConcurrentHashMap<>();

    private SoundGate() {}

    /** @return true if vanilla playback should be cancelled (false = sounds feature is off, let the game play it). */
    public static boolean handle(SoundInstance s) {
        if (!Features.sounds()) return false;

        Identifier id = s.getIdentifier();
        byte[] pcm = SoundStore.get(id);
        if (pcm == null) {
            if (!id.getPath().startsWith("music.")) Prompts.requestSound(id); // music stays silent
            return true;
        }

        long now = System.currentTimeMillis();
        Long last = LAST_PLAYED.put(id, now);
        if (last != null && now - last < 40) return true; // avoid machine-gunning identical sounds

        Minecraft mc = Minecraft.getInstance();
        float vol = s.getVolume()
                * mc.options.getSoundSourceVolume(s.getSource())
                * mc.options.getSoundSourceVolume(SoundSource.MASTER);

        if (!s.isRelative() && s.getAttenuation() == SoundInstance.Attenuation.LINEAR && mc.player != null) {
            Vec3 ear = mc.player.getEyePosition();
            double dist = ear.distanceTo(new Vec3(s.getX(), s.getY(), s.getZ()));
            double range = 16.0 * Math.max(1f, s.getVolume());
            vol *= (float) Math.max(0.0, 1.0 - dist / range);
        }
        SoundPlayer.play(pcm, vol, s.getPitch());
        return true;
    }
}
