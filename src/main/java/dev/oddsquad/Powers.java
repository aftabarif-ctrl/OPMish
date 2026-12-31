package dev.oddsquad;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** All ability logic. Runs on the server only, so multiplayer stays in step. */
public final class Powers {
	public static final int NONE = 0, NYX = 1, RHETT = 2;
	public static final int ANIM_NONE = 0, ANIM_TRANSFORM = 1, ANIM_ATTACK = 2, ANIM_CHARGE = 3, ANIM_LAND = 4;
	// slots: 0..4 abilities, 5 ultimate
	private static final int[][] COST = {{5, 25, 30, 30, 20, 80}, {15, 20, 15, 25, 40, 80}};
	private static final int[][] COOLDOWN = {{20, 100, 240, 160, 200, 900}, {30, 60, 40, 120, 600, 900}};

	private static final DustParticleOptions VIOLET = new DustParticleOptions(0xA66BFF, 1.4f);
	private static final DustParticleOptions GOLD = new DustParticleOptions(0xFFC64D, 1.2f);
	private static final DustParticleOptions TEAL = new DustParticleOptions(0x35F2D0, 1.6f);
	private static final DustParticleOptions WHITE = new DustParticleOptions(0xE8FFFF, 0.9f);

	private static final class Data {
		int hero, anim, animTicks, barrier, overdrive, updraft, dash, punch, ult;
		float energy = 100;
		boolean wasAir, slamming;
		final int[] cooldowns = new int[6];
		Entity held;
		Vec3 punchPos, punchDir, ultPos;
	}

	private static final Map<UUID, Data> HEROES = new HashMap<>();

	public static void toggle(ServerPlayer p, int hero) {
		Data old = HEROES.get(p.getUUID());
		boolean same = old != null && old.hero == hero;
		if (old != null) revert(p);
		if (same) return;
		Data d = new Data();
		d.hero = hero;
		HEROES.put(p.getUUID(), d);
		animate(d, ANIM_TRANSFORM, 30);
		if (!p.getAbilities().mayfly) {
			p.getAbilities().mayfly = true;
			p.onUpdateAbilities();
		}
		sound(p, SoundEvents.BEACON_ACTIVATE, 1.4f);
		burst(p.level(), p.position().add(0, 1, 0), hero == NYX ? VIOLET : TEAL, 120, 0.8);
		shake(p, 4);
	}

	public static void revert(ServerPlayer p) {
		Data d = HEROES.remove(p.getUUID());
		if (d == null) return;
		release(d);
		p.setInvisible(false);
		if (!p.isCreative() && !p.isSpectator()) {
			p.getAbilities().mayfly = false;
			p.getAbilities().flying = false;
			p.onUpdateAbilities();
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100));
		}
		sound(p, SoundEvents.BEACON_DEACTIVATE, 1.2f);
		send(p, new Net.State(p.getId(), NONE, 0, 0, 0, false, false, false, new int[6]));
	}

	public static boolean allowDamage(ServerPlayer p, DamageSource source) {
		Data d = HEROES.get(p.getUUID());
		if (d == null) return true;
		if (source.is(DamageTypeTags.IS_FALL)) return false;
		return d.barrier <= 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
	}

	public static void use(ServerPlayer p, int slot) {
		Data d = HEROES.get(p.getUUID());
		if (d == null || slot < 0 || slot > 5 || p.isSpectator() || !p.isAlive()) return;
		// Throwing what you already hold is free
		if (d.hero == NYX && slot == 0 && d.held != null) {
			throwHeld(p, d);
			return;
		}
		int h = d.hero - 1;
		if (d.cooldowns[slot] > 0 || d.energy < COST[h][slot]) return;
		if (d.hero == NYX ? !nyx(p, d, slot) : !rhett(p, d, slot)) return;
		d.energy -= COST[h][slot];
		d.cooldowns[slot] = d.overdrive > 0 && slot != 4 ? COOLDOWN[h][slot] / 2 : COOLDOWN[h][slot];
	}

	private static boolean nyx(ServerPlayer p, Data d, int slot) {
		ServerLevel level = p.level();
		switch (slot) {
			case 0 -> { // Grab
				LivingEntity target = aimed(p, 28);
				if (target != null) {
					d.held = target;
				} else {
					HitResult hit = p.pick(24, 0, false);
					if (!(hit instanceof BlockHitResult block) || !breakable(p, block.getBlockPos())) return false;
					BlockPos pos = block.getBlockPos();
					FallingBlockEntity rock = FallingBlockEntity.fall(level, pos, level.getBlockState(pos));
					rock.setNoGravity(true);
					d.held = rock;
				}
				animate(d, ANIM_CHARGE, 12);
				sound(p, SoundEvents.ILLUSIONER_CAST_SPELL, 1.2f);
			}
			case 1 -> { // Shockwave
				for (LivingEntity e : around(p, p.position(), 9)) {
					hit(p, d, e, 10);
					fling(e, e.position().subtract(p.position()).normalize().scale(1.8).add(0, 0.5, 0));
				}
				ring(level, p.position().add(0, 1, 0), VIOLET, 5, 80);
				ring(level, p.position().add(0, 1, 0), GOLD, 9, 120);
				animate(d, ANIM_ATTACK, 12);
				sound(p, SoundEvents.WARDEN_SONIC_BOOM, 1.4f);
				shake(p, 6);
			}
			case 2 -> { // Barrier
				d.barrier = 120;
				animate(d, ANIM_CHARGE, 10);
				sound(p, SoundEvents.BEACON_ACTIVATE, 1.8f);
			}
			case 3 -> { // Updraft then slam
				d.updraft = 40;
				animate(d, ANIM_CHARGE, 40);
				sound(p, SoundEvents.EVOKER_CAST_SPELL, 0.8f);
			}
			case 4 -> { // Puppet strings: mobs turn on each other
				List<LivingEntity> near = around(p, p.position(), 14);
				List<Mob> mobs = near.stream().filter(e -> e instanceof Mob).map(e -> (Mob) e).toList();
				if (mobs.size() < 2) return false;
				for (int i = 0; i < mobs.size(); i++) {
					Mob mob = mobs.get(i);
					mob.setTarget(mobs.get((i + 1) % mobs.size()));
					line(level, p.getEyePosition(), mob.getEyePosition(), GOLD);
				}
				animate(d, ANIM_ATTACK, 14);
				sound(p, SoundEvents.ILLUSIONER_CAST_SPELL, 0.7f);
			}
			default -> { // Ultimate: Pocket Galaxy
				d.ultPos = p.pick(32, 0, false).getLocation().add(0, 4, 0);
				d.ult = 100;
				animate(d, ANIM_CHARGE, 100);
				sound(p, SoundEvents.BEACON_ACTIVATE, 0.5f);
			}
		}
		return true;
	}

	private static boolean rhett(ServerPlayer p, Data d, int slot) {
		Vec3 look = p.getLookAngle();
		switch (slot) {
			case 0 -> { // Plasma Lance
				beam(p, d, 28, 1.0, 12);
				animate(d, ANIM_ATTACK, 14);
				sound(p, SoundEvents.BLAZE_SHOOT, 0.7f);
				shake(p, 3);
			}
			case 1 -> { // Piston Fist
				d.punch = 30;
				d.punchPos = p.getEyePosition().add(look);
				d.punchDir = look;
				animate(d, ANIM_ATTACK, 16);
				sound(p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.6f);
			}
			case 2 -> { // Jet Dash
				d.dash = 10;
				fling(p, look.scale(2.4));
				animate(d, ANIM_ATTACK, 10);
				sound(p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.3f);
			}
			case 3 -> { // Anvil Drop
				if (p.onGround()) fling(p, new Vec3(look.x, 1.3, look.z));
				else fling(p, new Vec3(look.x, -2.2, look.z));
				p.getAbilities().flying = false;
				p.onUpdateAbilities();
				d.slamming = true;
				d.dash = 0;
				animate(d, ANIM_ATTACK, 20);
			}
			case 4 -> { // Overdrive
				d.overdrive = 200;
				p.addEffect(new MobEffectInstance(MobEffects.SPEED, 200, 1));
				p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 200, 1));
				burst(p.level(), p.position().add(0, 1, 0), TEAL, 100, 0.7);
				sound(p, SoundEvents.BEACON_ACTIVATE, 2.0f);
				shake(p, 5);
			}
			default -> { // Ultimate: Furnace Heart, 2 seconds of charging
				d.ult = 70;
				animate(d, ANIM_CHARGE, 40);
				sound(p, SoundEvents.BEACON_ACTIVATE, 0.6f);
			}
		}
		return true;
	}

	public static void tick(MinecraftServer server) {
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			Data d = HEROES.get(p.getUUID());
			if (d == null) continue;
			if (!p.isAlive() || p.isSpectator()) {
				revert(p);
				continue;
			}
			p.setInvisible(true); // hides the vanilla skin, the hero layer still draws
			boolean air = !p.onGround();
			d.energy = Math.min(100, d.energy + 0.4f);
			for (int i = 0; i < 6; i++) if (d.cooldowns[i] > 0) d.cooldowns[i]--;
			if (d.animTicks > 0 && --d.animTicks == 0) d.anim = ANIM_NONE;
			if (d.wasAir && !air) {
				animate(d, ANIM_LAND, 10);
				if (d.slamming) slam(p, d);
			}
			d.wasAir = air;
			if (d.hero == NYX) tickNyx(p, d);
			else tickRhett(p, d, air);
			if (p.tickCount % 2 == 0) {
				send(p, new Net.State(p.getId(), d.hero, (int) d.energy, d.anim, d.animTicks,
						air, d.barrier > 0, d.overdrive > 0, d.cooldowns.clone()));
			}
		}
	}

	private static void tickNyx(ServerPlayer p, Data d) {
		ServerLevel level = p.level();
		if (d.held != null) {
			if (!d.held.isAlive() || d.held.level() != level) {
				d.held = null;
			} else {
				Vec3 spot = p.getEyePosition().add(p.getLookAngle().scale(5));
				d.held.teleportTo(spot.x, spot.y - d.held.getBbHeight() / 2, spot.z);
				d.held.setDeltaMovement(Vec3.ZERO);
				d.held.fallDistance = 0;
				burst(level, spot, VIOLET, 4, 0.5);
			}
		}
		if (d.barrier > 0) {
			d.barrier--;
			ring(level, p.position().add(0, 0.2 + (d.barrier % 20) * 0.1, 0), VIOLET, 1.8, 24);
			for (LivingEntity e : around(p, p.position(), 3)) fling(e, e.position().subtract(p.position()).normalize().scale(0.7));
		}
		if (d.updraft > 0) {
			d.updraft--;
			for (LivingEntity e : around(p, p.position(), 11)) {
				if (d.updraft > 10) {
					fling(e, new Vec3(0, 0.35, 0));
					burst(level, e.position(), VIOLET, 3, 0.4);
				} else if (d.updraft == 10) {
					fling(e, new Vec3(0, -2.5, 0));
				} else if (d.updraft == 0) {
					hit(p, d, e, 14);
					burst(level, e.position(), GOLD, 20, 0.6);
				}
			}
			if (d.updraft == 0) {
				sound(p, SoundEvents.ANVIL_LAND, 0.6f);
				shake(p, 8);
			}
		}
		if (d.ult > 0) {
			d.ult--;
			Vec3 c = d.ultPos;
			for (int i = 0; i < 24; i++) {
				double a = d.ult * 0.3 + i * 0.7, r = 0.5 + i * 0.22;
				dot(level, c.add(Math.cos(a) * r, Math.sin(a * 0.5) * 0.4, Math.sin(a) * r), i % 3 == 0 ? GOLD : VIOLET);
			}
			for (LivingEntity e : around(p, c, 14)) {
				fling(e, c.subtract(e.position()).normalize().scale(0.45));
				if (d.ult % 10 == 0) hit(p, d, e, 4);
			}
			if (d.ult == 0) {
				for (LivingEntity e : around(p, c, 14)) {
					hit(p, d, e, 30);
					fling(e, e.position().subtract(c).normalize().scale(2.5));
				}
				burst(level, c, ParticleTypes.EXPLOSION, 30, 3);
				burst(level, c, GOLD, 300, 4);
				crater(p, BlockPos.containing(c.add(0, -4, 0)), 5);
				sound(p, SoundEvents.WARDEN_SONIC_BOOM, 0.6f);
				shake(p, 16);
			}
		}
	}

	private static void tickRhett(ServerPlayer p, Data d, boolean air) {
		ServerLevel level = p.level();
		if (air && (p.getAbilities().flying || d.dash > 0)) burst(level, p.position().add(0, 0.2, 0), ParticleTypes.SOUL_FIRE_FLAME, 4, 0.15);
		if (d.overdrive > 0) {
			d.overdrive--;
			burst(level, p.position().add(0, 1, 0), ParticleTypes.ELECTRIC_SPARK, 4, 0.5);
		}
		if (d.dash > 0) {
			d.dash--;
			for (LivingEntity e : around(p, p.position(), 2.5)) hit(p, d, e, 8);
			burst(level, p.position().add(0, 1, 0), TEAL, 8, 0.3);
		}
		if (d.punch > 0) {
			d.punch--;
			Vec3 next = d.punchPos.add(d.punchDir.scale(1.2));
			boolean blocked = !level.getBlockState(BlockPos.containing(next)).getCollisionShape(level, BlockPos.containing(next)).isEmpty();
			d.punchPos = next;
			burst(level, next, TEAL, 10, 0.2);
			burst(level, next, ParticleTypes.CLOUD, 2, 0.1);
			if (blocked || d.punch == 0 || !around(p, next, 1.5).isEmpty()) {
				d.punch = 0;
				for (LivingEntity e : around(p, next, 4)) {
					hit(p, d, e, 14);
					fling(e, e.position().subtract(next).normalize().scale(1.2).add(0, 0.4, 0));
				}
				burst(level, next, ParticleTypes.EXPLOSION, 6, 1);
				crater(p, BlockPos.containing(next), 2);
				sound(p, SoundEvents.ANVIL_LAND, 1.3f);
				shake(p, 6);
			}
		}
		if (d.ult > 0) {
			d.ult--;
			Vec3 chest = p.position().add(0, 1.2, 0);
			if (d.ult > 30) {
				// charge: sparks collapse into the chest
				ring(level, chest, TEAL, (d.ult - 30) * 0.08, 16);
				p.setDeltaMovement(p.getDeltaMovement().scale(0.3));
				p.syncVelocity = true;
			} else if (d.ult % 5 == 0) {
				beam(p, d, 40, 2.5, 10);
				shake(p, 10);
				sound(p, SoundEvents.WARDEN_SONIC_BOOM, 1.0f);
				crater(p, BlockPos.containing(p.pick(40, 0, false).getLocation()), 3);
				animate(d, ANIM_ATTACK, 8);
			}
		}
	}

	private static void slam(ServerPlayer p, Data d) {
		d.slamming = false;
		for (LivingEntity e : around(p, p.position(), 7)) {
			hit(p, d, e, 16);
			fling(e, new Vec3(0, 0.9, 0));
		}
		ring(p.level(), p.position().add(0, 0.3, 0), TEAL, 4, 90);
		ring(p.level(), p.position().add(0, 0.3, 0), WHITE, 7, 120);
		burst(p.level(), p.position(), ParticleTypes.EXPLOSION, 8, 2);
		crater(p, p.blockPosition().below(), 3);
		sound(p, SoundEvents.ANVIL_LAND, 0.5f);
		shake(p, 12);
	}

	private static void beam(ServerPlayer p, Data d, double range, double width, float damage) {
		Vec3 from = p.getEyePosition().add(0, -0.4, 0), look = p.getLookAngle();
		double length = p.pick(range, 0, false).getLocation().distanceTo(p.getEyePosition());
		for (double t = 1; t < length; t += 0.5) {
			Vec3 at = from.add(look.scale(t));
			dot(p.level(), at, WHITE);
			burst(p.level(), at, TEAL, width > 1 ? 10 : 3, width * 0.3);
		}
		for (LivingEntity e : around(p, from.add(look.scale(length / 2)), length / 2 + 2)) {
			Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(from);
			double along = to.dot(look);
			if (along > 0 && along < length + 1 && to.subtract(look.scale(along)).length() < width + e.getBbWidth() / 2) hit(p, d, e, damage);
		}
	}

	private static void throwHeld(ServerPlayer p, Data d) {
		Entity e = d.held;
		release(d);
		fling(e, p.getLookAngle().scale(2.8));
		if (e instanceof LivingEntity living) hit(p, d, living, 8);
		if (e instanceof FallingBlockEntity rock) rock.setHurtsEntities(2.0f, 40);
		animate(d, ANIM_ATTACK, 12);
		sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f);
		shake(p, 3);
	}

	private static void release(Data d) {
		if (d.held != null && d.held instanceof FallingBlockEntity) d.held.setNoGravity(false);
		d.held = null;
	}

	// ---------- shared helpers ----------
	static List<LivingEntity> around(ServerPlayer p, Vec3 c, double r) {
		return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().move(c.subtract(p.position())).inflate(r),
				e -> e != p && e.isAlive() && !e.isSpectator() && e.position().distanceTo(c) <= r + 1);
	}

	private static LivingEntity aimed(ServerPlayer p, double range) {
		LivingEntity best = null;
		for (LivingEntity e : around(p, p.position(), range)) {
			Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(p.getEyePosition()).normalize();
			if (to.dot(p.getLookAngle()) > 0.96 && p.hasLineOfSight(e) && (best == null || e.distanceTo(p) < best.distanceTo(p))) best = e;
		}
		return best;
	}

	private static void hit(ServerPlayer p, Data d, LivingEntity e, float damage) {
		e.hurtServer(p.level(), p.damageSources().playerAttack(p), d.overdrive > 0 ? damage * 1.5f : damage);
	}

	static void fling(Entity e, Vec3 velocity) {
		e.setDeltaMovement(velocity);
		e.syncVelocity = true;
	}

	private static boolean breakable(ServerPlayer p, BlockPos pos) {
		BlockState state = p.level().getBlockState(pos);
		float hardness = state.getDestroySpeed(p.level(), pos);
		return Oddsquad.terrainDestruction && p.mayBuild() && !state.isAir() && !state.hasBlockEntity()
				&& hardness >= 0 && hardness < 30 && p.level().mayInteract(p, pos);
	}

	private static void crater(ServerPlayer p, BlockPos centre, int r) {
		for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-r, -r, -r), centre.offset(r, r, r))) {
			if (pos.distSqr(centre) <= r * r && breakable(p, pos)) p.level().destroyBlock(pos.immutable(), false, p);
		}
	}

	private static void animate(Data d, int anim, int ticks) {
		d.anim = anim;
		d.animTicks = ticks;
	}

	static void sound(ServerPlayer p, SoundEvent s, float pitch) {
		p.level().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, 1.0f, pitch);
	}

	static void burst(ServerLevel level, Vec3 at, ParticleOptions particle, int count, double spread) {
		level.sendParticles(particle, at.x, at.y, at.z, count, spread, spread, spread, 0.02);
	}

	private static void dot(ServerLevel level, Vec3 at, ParticleOptions particle) {
		level.sendParticles(particle, at.x, at.y, at.z, 1, 0, 0, 0, 0);
	}

	private static void ring(ServerLevel level, Vec3 c, ParticleOptions particle, double r, int points) {
		for (int i = 0; i < points; i++) {
			double a = Math.PI * 2 * i / points;
			dot(level, c.add(Math.cos(a) * r, 0, Math.sin(a) * r), particle);
		}
	}

	private static void line(ServerLevel level, Vec3 a, Vec3 b, ParticleOptions particle) {
		for (int i = 0; i <= 16; i++) dot(level, a.lerp(b, i / 16.0), particle);
	}

	private static void send(ServerPlayer about, Net.State state) {
		for (ServerPlayer viewer : about.level().getServer().getPlayerList().getPlayers()) ServerPlayNetworking.send(viewer, state);
	}

	static void shake(ServerPlayer source, int strength) {
		for (ServerPlayer viewer : source.level().players()) {
			if (viewer.distanceTo(source) < 32) ServerPlayNetworking.send(viewer, new Net.Shake(strength));
		}
	}
}
