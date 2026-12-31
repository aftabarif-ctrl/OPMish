package dev.oddsquad;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public final class Net {
	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadId(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("oddsquad", name));
	}

	/** Client to server: ability slot 0-5. */
	public record Use(int slot) implements CustomPacketPayload {
		public static final Type<Use> TYPE = payloadId("use");
		public static final StreamCodec<RegistryFriendlyByteBuf, Use> CODEC =
				StreamCodec.of((b, p) -> b.writeVarInt(p.slot), b -> new Use(b.readVarInt()));
		@Override public Type<Use> type() { return TYPE; }
	}

	/** Server to client: what a hero is doing right now. */
	public record State(int id, int hero, int energy, int anim, int animTicks, boolean airborne,
			boolean barrier, boolean overdrive, int[] cooldowns) implements CustomPacketPayload {
		public static final Type<State> TYPE = payloadId("state");
		public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of((b, s) -> {
			b.writeVarInt(s.id); b.writeVarInt(s.hero); b.writeVarInt(s.energy); b.writeVarInt(s.anim); b.writeVarInt(s.animTicks);
			b.writeBoolean(s.airborne); b.writeBoolean(s.barrier); b.writeBoolean(s.overdrive);
			for (int i = 0; i < 6; i++) b.writeVarInt(s.cooldowns[i]);
		}, b -> {
			int id = b.readVarInt(), hero = b.readVarInt(), energy = b.readVarInt(), anim = b.readVarInt(), ticks = b.readVarInt();
			boolean air = b.readBoolean(), bar = b.readBoolean(), over = b.readBoolean();
			int[] cd = new int[6];
			for (int i = 0; i < 6; i++) cd[i] = b.readVarInt();
			return new State(id, hero, energy, anim, ticks, air, bar, over, cd);
		});
		@Override public Type<State> type() { return TYPE; }
	}

	public record Shake(int strength) implements CustomPacketPayload {
		public static final Type<Shake> TYPE = payloadId("shake");
		public static final StreamCodec<RegistryFriendlyByteBuf, Shake> CODEC =
				StreamCodec.of((b, p) -> b.writeVarInt(p.strength), b -> new Shake(b.readVarInt()));
		@Override public Type<Shake> type() { return TYPE; }
	}
}
