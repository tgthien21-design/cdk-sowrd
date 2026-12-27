package dev.sdk;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

public final class Net {
    public static final int FX_TORNADO = 0, FX_DASH = 1, FX_SLASH_X = 2, FX_BURST = 3, FX_SCREEN_X = 4, FX_FLIP = 5;

    public record Key(int skill, boolean pressed) implements CustomPayload {
        public static final Id<Key> ID = new Id<>(Identifier.of("sdk", "key"));
        public static final PacketCodec<RegistryByteBuf, Key> CODEC = PacketCodec.of(
            (p, b) -> { b.writeVarInt(p.skill); b.writeBoolean(p.pressed); },
            b -> new Key(b.readVarInt(), b.readBoolean()));
        @Override public Id<Key> getId() { return ID; }
    }

    public record Fx(int type, Vec3d a, Vec3d b, int duration) implements CustomPayload {
        public static final Id<Fx> ID = new Id<>(Identifier.of("sdk", "fx"));
        public static final PacketCodec<RegistryByteBuf, Fx> CODEC = PacketCodec.of(
            (p, buf) -> {
                buf.writeVarInt(p.type);
                buf.writeDouble(p.a.x); buf.writeDouble(p.a.y); buf.writeDouble(p.a.z);
                buf.writeDouble(p.b.x); buf.writeDouble(p.b.y); buf.writeDouble(p.b.z);
                buf.writeVarInt(p.duration);
            },
            buf -> new Fx(buf.readVarInt(),
                new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                buf.readVarInt()));
        @Override public Id<Fx> getId() { return ID; }
    }

    public record Hud(int energy, int mastery, int cdZ, int cdX) implements CustomPayload {
        public static final Id<Hud> ID = new Id<>(Identifier.of("sdk", "hud"));
        public static final PacketCodec<RegistryByteBuf, Hud> CODEC = PacketCodec.of(
            (p, b) -> { b.writeVarInt(p.energy); b.writeVarInt(p.mastery); b.writeVarInt(p.cdZ); b.writeVarInt(p.cdX); },
            b -> new Hud(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Id<Hud> getId() { return ID; }
    }

    static void register() {
        PayloadTypeRegistry.playC2S().register(Key.ID, Key.CODEC);
        PayloadTypeRegistry.playS2C().register(Fx.ID, Fx.CODEC);
        PayloadTypeRegistry.playS2C().register(Hud.ID, Hud.CODEC);
    }
}
