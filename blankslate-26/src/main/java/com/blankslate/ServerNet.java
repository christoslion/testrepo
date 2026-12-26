package com.blankslate;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Server side: stores what players draw/record and shares it with everyone who has the mod. */
public final class ServerNet {
    private static final Map<String, ByteArrayOutputStream> RX = new HashMap<>();

    private ServerNet() {}

    public static void init() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            BlankSlateConfig.load();
            ServerStore.load(server);
            RX.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ServerStore.unload());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            String prefix = handler.getPlayer().getStringUUID() + "|";
            RX.keySet().removeIf(k -> k.startsWith(prefix));
        });

        // Fabric runs these on the server thread.
        ServerPlayNetworking.registerGlobalReceiver(Net.ReadyPayload.TYPE,
                (payload, context) -> sendInitial(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(Net.TexPayload.TYPE,
                (payload, context) -> onTexture(context.server(), context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(Net.SndPayload.TYPE,
                (payload, context) -> onSoundChunk(context.server(), context.player(), payload));
    }

    private static boolean mayContribute(ServerPlayer player, BlankSlateConfig c) {
        return c.submitPermissionLevel <= 0 || player.permissions().hasPermission(new net.minecraft.server.permissions.Permission.HasCommandLevel(net.minecraft.server.permissions.PermissionLevel.byId(c.submitPermissionLevel)));
    }

    // ---- join sync ----
    private static void sendInitial(ServerPlayer player) {
        BlankSlateConfig c = BlankSlateConfig.get();
        ServerPlayNetworking.send(player, new Net.HelloPayload(c.enableTextures, c.enableSounds,
                c.maxSoundBytes(), mayContribute(player, c), c.allowOverwrite));

        if (c.enableTextures)
            for (Map.Entry<Identifier, int[]> e : ServerStore.textures().entrySet())
                ServerPlayNetworking.send(player, new Net.TexPayload(e.getKey().toString(), e.getValue()));
        if (c.enableSounds)
            for (Map.Entry<Identifier, byte[]> e : ServerStore.sounds().entrySet())
                sendSound(player, e.getKey(), e.getValue());
        ServerPlayNetworking.send(player, new Net.DonePayload());
    }

    private static void sendSound(ServerPlayer p, Identifier id, byte[] pcm) {
        for (Net.SndPayload s : Net.soundPayloads(id, pcm)) ServerPlayNetworking.send(p, s);
    }

    private static <T extends CustomPacketPayload> void broadcast(MinecraftServer server,
                                                                  CustomPacketPayload.Type<T> type, Supplier<T> payload) {
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            if (ServerPlayNetworking.canSend(p, type)) ServerPlayNetworking.send(p, payload.get());
    }

    // ---- incoming ----
    private static void onTexture(MinecraftServer server, ServerPlayer player, Net.TexPayload payload) {
        BlankSlateConfig c = BlankSlateConfig.get();
        Identifier id = Identifier.tryParse(payload.id());
        int[] px = payload.px();
        if (id == null || !c.enableTextures || px.length != 256 || !ServerStore.validTextureId(id)) return;
        if (!mayContribute(player, c)) return;

        int[] existing = ServerStore.texture(id);
        if (existing != null && !c.allowOverwrite) { // somebody got there first: send the winner back
            ServerPlayNetworking.send(player, new Net.TexPayload(id.toString(), existing));
            return;
        }
        if (existing == null && ServerStore.textureCount() >= c.maxTextures) return;

        ServerStore.putTexture(id, px);
        broadcast(server, Net.TexPayload.TYPE, () -> new Net.TexPayload(id.toString(), px));
    }

    private static void onSoundChunk(MinecraftServer server, ServerPlayer player, Net.SndPayload payload) {
        BlankSlateConfig c = BlankSlateConfig.get();
        Identifier id = Identifier.tryParse(payload.id());
        if (id == null || !c.enableSounds || !ServerStore.validSoundId(id)) return;
        if (!mayContribute(player, c)) return;

        int total = payload.total(), offset = payload.offset();
        byte[] chunk = payload.chunk();
        String key = player.getStringUUID() + "|" + id;
        ByteArrayOutputStream rx;
        if (offset == 0) {
            if (total <= 0 || total > c.maxSoundBytes() || (total & 1) != 0) { RX.remove(key); return; }
            rx = new ByteArrayOutputStream(total);
            RX.put(key, rx);
        } else {
            rx = RX.get(key);
            if (rx == null || rx.size() != offset) { RX.remove(key); return; }
        }
        rx.write(chunk, 0, chunk.length);
        if (rx.size() > c.maxSoundBytes()) { RX.remove(key); return; }
        if (rx.size() < total) return;

        RX.remove(key);
        byte[] pcm = rx.toByteArray();
        byte[] existing = ServerStore.sound(id);
        if (existing != null && !c.allowOverwrite) {
            sendSound(player, id, existing);
            return;
        }
        if (existing == null && ServerStore.soundCount() >= c.maxSounds) return;

        ServerStore.putSound(id, pcm);
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            if (ServerPlayNetworking.canSend(p, Net.SndPayload.TYPE)) sendSound(p, id, pcm);
    }
}
