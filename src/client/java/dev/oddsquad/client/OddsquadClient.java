package dev.oddsquad.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;
import dev.oddsquad.Net;
import dev.oddsquad.Powers;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import org.lwjgl.sdl.SDLScancode;

public class OddsquadClient implements ClientModInitializer {
	static final Map<Integer, Net.State> HEROES = new HashMap<>();
	private static final int[] SCANCODES = {SDLScancode.SDL_SCANCODE_Z, SDLScancode.SDL_SCANCODE_X, SDLScancode.SDL_SCANCODE_C,
			SDLScancode.SDL_SCANCODE_V, SDLScancode.SDL_SCANCODE_B, SDLScancode.SDL_SCANCODE_G};
	private static final String[] KEY_LABELS = {"Z", "X", "C", "V", "B", "G"};
	private static final String[][] NAMES = {
			{"Grab", "Shockwave", "Barrier", "Updraft", "Puppet", "GALAXY"},
			{"Lance", "Fist", "Dash", "Anvil", "Overdrive", "FURNACE"}};
	private static int shake;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("oddsquad", "powers"));
		KeyMapping[] keys = new KeyMapping[6];
		for (int i = 0; i < 6; i++) {
			keys[i] = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.oddsquad.ability" + (i + 1),
					InputConstants.Type.KEYBOARD, SCANCODES[i], category));
		}

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.player == null) return;
			for (int i = 0; i < 6; i++) {
				while (keys[i].consumeClick()) ClientPlayNetworking.send(new Net.Use(i));
			}
			if (shake > 0) {
				float amount = shake * 0.12f;
				client.player.setXRot(client.player.getXRot() + (client.player.getRandom().nextFloat() - 0.5f) * amount);
				client.player.setYRot(client.player.getYRot() + (client.player.getRandom().nextFloat() - 0.5f) * amount);
				shake--;
			}
		});

		ClientPlayNetworking.registerGlobalReceiver(Net.State.TYPE, (state, context) -> {
			if (state.hero() == Powers.NONE) HEROES.remove(state.id());
			else HEROES.put(state.id(), state);
		});
		ClientPlayNetworking.registerGlobalReceiver(Net.Shake.TYPE, (packet, context) -> shake = Math.max(shake, packet.strength()));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> HEROES.clear());

		LivingEntityRenderLayerRegistrationCallback.EVENT.register((entityType, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) helper.register(new HeroLayer(avatar));
		});

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("oddsquad", "hotbar"), (graphics, delta) -> hud(graphics));
	}

	private static void hud(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) return;
		Net.State state = HEROES.get(client.player.getId());
		if (state == null) return;
		int h = state.hero() - 1;
		int accent = h == 0 ? 0xFFA66BFF : 0xFF35F2D0;
		int slot = 44, left = graphics.guiWidth() / 2 - slot * 3, top = graphics.guiHeight() - 82;

		graphics.fill(left, top - 8, left + slot * 6, top - 3, 0xC0101018);
		graphics.fill(left + 1, top - 7, left + 1 + (slot * 6 - 2) * state.energy() / 100, top - 4, accent);
		for (int i = 0; i < 6; i++) {
			int x = left + i * slot;
			boolean ready = state.cooldowns()[i] == 0;
			graphics.fill(x + 1, top, x + slot - 1, top + 26, 0xC0101018);
			graphics.fill(x + 1, top, x + slot - 1, top + 2, ready ? accent : 0xFF555566);
			graphics.centeredText(client.font, ready ? KEY_LABELS[i] : (state.cooldowns()[i] / 20 + 1) + "s",
					x + slot / 2, top + 5, ready ? 0xFFFFFFFF : 0xFFFF9966);
			graphics.centeredText(client.font, NAMES[h][i], x + slot / 2, top + 16, 0xFFB8B8C8);
		}
	}
}
