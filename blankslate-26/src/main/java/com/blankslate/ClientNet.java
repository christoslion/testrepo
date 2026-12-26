package com.blankslate;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.resources.Identifier;

public final class ClientNet {
    private ClientNet() {}

    public static void init() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (ClientPlayNetworking.canSend(Net.ReadyPayload.TYPE)) // server (or integrated server) has the mod
                ClientPlayNetworking.send(new Net.ReadyPayload());
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> Features.leaveShared());

        // Fabric runs these on the client thread.
        ClientPlayNetworking.registerGlobalReceiver(Net.HelloPayload.TYPE, (p, context) ->
                Features.enterShared(p.textures(), p.sounds(), p.maxSoundBytes(), p.canSubmit(), p.allowOverwrite()));

        ClientPlayNetworking.registerGlobalReceiver(Net.TexPayload.TYPE, (p, context) -> {
            Identifier id = Identifier.tryParse(p.id());
            if (id != null && p.px().length == 256) TextureStore.putShared(id, p.px());
        });

        ClientPlayNetworking.registerGlobalReceiver(Net.SndPayload.TYPE, (p, context) -> {
            Identifier id = Identifier.tryParse(p.id());
            if (id != null) SoundStore.receiveChunk(id, p.total(), p.offset(), p.chunk());
        });

        ClientPlayNetworking.registerGlobalReceiver(Net.DonePayload.TYPE,
                (p, context) -> TextureStore.requestReload(5));
    }

    public static void sendTexture(Identifier id, int[] argb) {
        ClientPlayNetworking.send(new Net.TexPayload(id.toString(), argb));
    }

    public static void sendSound(Identifier id, byte[] pcm) {
        for (Net.SndPayload s : Net.soundPayloads(id, pcm)) ClientPlayNetworking.send(s);
    }
}
