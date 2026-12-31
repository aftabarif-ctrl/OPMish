package dev.oddsquad;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.function.Function;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public class Oddsquad implements ModInitializer {
	public static boolean terrainDestruction = true;
	public static Item halo, kiln, ladle;

	@Override
	public void onInitialize() {
		loadConfig();
		halo = item("halo_compass", p -> new HeroItem(p, Powers.NYX));
		kiln = item("kiln_core", p -> new HeroItem(p, Powers.RHETT));
		ladle = item("sir_slurpsalot", LadleItem::new);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> {
			tab.accept(halo);
			tab.accept(kiln);
			tab.accept(ladle);
		});

		PayloadTypeRegistry.serverboundPlay().register(Net.Use.TYPE, Net.Use.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Net.State.TYPE, Net.State.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Net.Shake.TYPE, Net.Shake.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Net.Use.TYPE, (payload, context) -> Powers.use(context.player(), payload.slot()));
		ServerTickEvents.END_SERVER_TICK.register(Powers::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Powers.revert(handler.player));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(entity instanceof ServerPlayer p) || Powers.allowDamage(p, source));
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer p && p.getItemInHand(hand).is(ladle) && entity instanceof LivingEntity target && !p.isSpectator()) {
				LadleItem.scoop(p, target);
			}
			return InteractionResult.PASS;
		});
	}

	private static Item item(String name, Function<Item.Properties, Item> factory) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("oddsquad", name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(new Item.Properties().setId(key).stacksTo(1)));
	}

	private static void loadConfig() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("oddsquad.properties");
		Properties props = new Properties();
		try {
			if (Files.exists(file)) {
				try (Reader in = Files.newBufferedReader(file)) { props.load(in); }
			} else {
				props.setProperty("terrainDestruction", "true");
				try (Writer out = Files.newBufferedWriter(file)) { props.store(out, "Oddsquad settings"); }
			}
		} catch (IOException e) {
			System.err.println("[oddsquad] config error: " + e);
		}
		terrainDestruction = Boolean.parseBoolean(props.getProperty("terrainDestruction", "true"));
	}

	static class HeroItem extends Item {
		private final int hero;

		HeroItem(Properties properties, int hero) {
			super(properties);
			this.hero = hero;
		}

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (player instanceof ServerPlayer p) Powers.toggle(p, hero);
			return InteractionResult.SUCCESS;
		}
	}
}
