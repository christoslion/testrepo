package com.blankslate;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Packets. Client->server payloads are capped at ~32 KB, so sounds travel in chunks.
 * Ids travel as strings and are parsed (and validated) by the receiver.
 */
public final class Net {
    public static final int CHUNK = 24000;

    private Net() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("blankslate", path);
    }

    /** C2S: "I'm in, send me the world's assets". */
    public record ReadyPayload() implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ReadyPayload> TYPE = new CustomPacketPayload.Type<>(Net.id("ready"));
        public static final StreamCodec<FriendlyByteBuf, ReadyPayload> CODEC = StreamCodec.unit(new ReadyPayload());

        @Override
        public CustomPacketPayload.Type<ReadyPayload> type() { return TYPE; }
    }

    /** S2C: the server's settings. */
    public record HelloPayload(boolean textures, boolean sounds, int maxSoundBytes, boolean canSubmit,
                               boolean allowOverwrite) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<HelloPayload> TYPE = new CustomPacketPayload.Type<>(Net.id("hello"));
        public static final StreamCodec<FriendlyByteBuf, HelloPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBoolean(p.textures());
                    buf.writeBoolean(p.sounds());
                    buf.writeInt(p.maxSoundBytes());
                    buf.writeBoolean(p.canSubmit());
                    buf.writeBoolean(p.allowOverwrite());
                },
                buf -> new HelloPayload(buf.readBoolean(), buf.readBoolean(), buf.readInt(), buf.readBoolean(), buf.readBoolean()));

        @Override
        public CustomPacketPayload.Type<HelloPayload> type() { return TYPE; }
    }

    /** Both directions: one 16x16 texture (256 ARGB ints). */
    public record TexPayload(String id, int[] px) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<TexPayload> TYPE = new CustomPacketPayload.Type<>(Net.id("tex"));
        public static final StreamCodec<FriendlyByteBuf, TexPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUtf(p.id());
                    buf.writeVarInt(p.px().length);
                    for (int c : p.px()) buf.writeInt(c);
                },
                buf -> {
                    String id = buf.readUtf(256);
                    int n = buf.readVarInt();
                    if (n != 256) throw new IllegalArgumentException("bad texture size " + n);
                    int[] px = new int[256];
                    for (int i = 0; i < 256; i++) px[i] = buf.readInt();
                    return new TexPayload(id, px);
                });

        @Override
        public CustomPacketPayload.Type<TexPayload> type() { return TYPE; }
    }

    /** Both directions: one chunk of a recorded sound. */
    public record SndPayload(String id, int total, int offset, byte[] chunk) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<SndPayload> TYPE = new CustomPacketPayload.Type<>(Net.id("snd"));
        public static final StreamCodec<FriendlyByteBuf, SndPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUtf(p.id());
                    buf.writeVarInt(p.total());
                    buf.writeVarInt(p.offset());
                    buf.writeByteArray(p.chunk());
                },
                buf -> new SndPayload(buf.readUtf(256), buf.readVarInt(), buf.readVarInt(), buf.readByteArray(CHUNK)));

        @Override
        public CustomPacketPayload.Type<SndPayload> type() { return TYPE; }
    }

    /** S2C: initial sync finished. */
    public record DonePayload() implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<DonePayload> TYPE = new CustomPacketPayload.Type<>(Net.id("done"));
        public static final StreamCodec<FriendlyByteBuf, DonePayload> CODEC = StreamCodec.unit(new DonePayload());

        @Override
        public CustomPacketPayload.Type<DonePayload> type() { return TYPE; }
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(ReadyPayload.TYPE, ReadyPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(TexPayload.TYPE, TexPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SndPayload.TYPE, SndPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(HelloPayload.TYPE, HelloPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(TexPayload.TYPE, TexPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SndPayload.TYPE, SndPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DonePayload.TYPE, DonePayload.CODEC);
    }

    public static List<SndPayload> soundPayloads(Identifier id, byte[] pcm) {
        List<SndPayload> out = new ArrayList<>();
        for (int off = 0; off < pcm.length; off += CHUNK) {
            int end = Math.min(pcm.length, off + CHUNK);
            out.add(new SndPayload(id.toString(), pcm.length, off, Arrays.copyOfRange(pcm, off, end)));
        }
        return out;
    }
}
