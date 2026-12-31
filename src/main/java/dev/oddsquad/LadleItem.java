package dev.oddsquad;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Sir Slurpsalot: hit a creature to scoop up its talent, right-click to use it. */
public class LadleItem extends Item {
	private record Scoop(EntityType<?> type, long expires) { }
	private static final Map<UUID, Scoop> SCOOPS = new HashMap<>();

	public LadleItem(Properties properties) {
		super(properties);
	}

	public static void scoop(ServerPlayer p, LivingEntity victim) {
		SCOOPS.put(p.getUUID(), new Scoop(victim.getType(), p.level().getGameTime() + 600));
		victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100));
		Powers.fling(victim, new Vec3(0, 0.6, 0));
		Powers.burst(p.level(), victim.getEyePosition(), ParticleTypes.CLOUD, 20, 0.4);
		Powers.sound(p, SoundEvents.PLAYER_BURP, 1.6f);
		say(p, "Sir Slurpsalot tasted: " + victim.getType().getDescription().getString());
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
		Scoop scoop = SCOOPS.remove(p.getUUID());
		if (scoop == null || scoop.expires < p.level().getGameTime()) {
			say(p, "The ladle is empty. It looks disappointed in you.");
			return InteractionResult.SUCCESS;
		}
		if (scoop.type == EntityTypes.CHICKEN) {
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600));
			p.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 600, 3));
			say(p, "Bawk. You are now mostly feathers.");
		} else if (scoop.type == EntityTypes.CREEPER) {
			for (LivingEntity e : Powers.around(p, p.position(), 6)) {
				e.hurtServer(p.level(), p.damageSources().playerAttack(p), 14);
				Powers.fling(e, e.position().subtract(p.position()).normalize().scale(1.5).add(0, 0.5, 0));
			}
			Powers.burst(p.level(), p.position().add(0, 1, 0), ParticleTypes.EXPLOSION, 12, 2);
			Powers.sound(p, SoundEvents.ANVIL_LAND, 0.4f);
			Powers.shake(p, 10);
			say(p, "Kaboom, but make it polite.");
		} else if (scoop.type == EntityTypes.ENDERMAN) {
			Vec3 to = p.pick(16, 0, false).getLocation().subtract(p.getLookAngle());
			p.teleportTo(to.x, to.y, to.z);
			Powers.sound(p, SoundEvents.ENDERMAN_TELEPORT, 1);
			say(p, "Don't look at me.");
		} else if (scoop.type == EntityTypes.SPIDER) {
			for (LivingEntity e : Powers.around(p, p.position(), 8)) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 4));
			say(p, "Everyone nearby is suddenly very sticky.");
		} else {
			p.heal(8);
			p.getFoodData().eat(6, 0.6f);
			say(p, "Soup of the day. Don't ask what's in it.");
		}
		return InteractionResult.SUCCESS;
	}

	private static void say(ServerPlayer p, String text) {
		p.sendSystemMessage(Component.literal(text));
	}
}
