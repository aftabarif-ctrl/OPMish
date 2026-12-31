package dev.oddsquad.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oddsquad.Net;
import dev.oddsquad.Powers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** Draws Nyx or Rhett on top of the (hidden) player, following the vanilla limb motion. */
public class HeroLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final Identifier WHITE = Identifier.fromNamespaceAndPath("oddsquad", "textures/entity/white.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final int SKIN = 0xFFE8B896, DARK = 0xFF23262E;
	// Nyx: mustard flight jacket, silver-lilac ponytail, navy trousers
	private static final int JACKET = 0xFFD89A24, TRIM = 0xFFF3DFA6, HAIR = 0xFFC9B8E8, NAVY = 0xFF26345C, LEATHER = 0xFF6B4128, BRASS = 0xFFC99A45;
	// Rhett: charcoal overalls, copper plating, teal core
	private static final int OVERALL = 0xFF3A3F47, COPPER = 0xFFB8663A, COPPER_DARK = 0xFF7A3F24, TEALGLOW = 0xFF35F2D0, BROWN = 0xFF2E1D14;

	private enum Part { HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG }

	public HeroLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float limbAngle, float limbDistance) {
		Net.State hero = OddsquadClient.HEROES.get(state.id);
		if (hero == null || hero.hero() == Powers.NONE) return;
		PlayerModel model = getParentModel();
		float time = state.ageInTicks;
		boolean nyx = hero.hero() == Powers.NYX;
		float progress = 1;
		if (hero.anim() == Powers.ANIM_TRANSFORM) progress = Math.max(0.05f, 1 - hero.animTicks() / 30f);

		pose.pushPose();
		// scale around the feet (model y = 24 pixels)
		float scale = (nyx ? 0.86f : 0.98f) * (0.4f + 0.6f * progress);
		pose.translate(0, 1.5f, 0);
		if (hero.anim() == Powers.ANIM_LAND) pose.scale(1.08f, 1 - 0.18f * hero.animTicks() / 10f, 1.08f);
		pose.scale(scale, scale, scale);
		if (progress < 1) pose.mulPose(Axis.YP.rotationDegrees((1 - progress) * 720));
		if (nyx && hero.airborne()) pose.translate(0, (float) Math.sin(time * 0.12f) * 0.06f, 0);
		pose.translate(0, -1.5f, 0);

		limb(pose, collector, light, model.head, Part.HEAD, hero, time);
		limb(pose, collector, light, model.body, Part.BODY, hero, time);
		limb(pose, collector, light, model.rightArm, Part.RIGHT_ARM, hero, time);
		limb(pose, collector, light, model.leftArm, Part.LEFT_ARM, hero, time);
		limb(pose, collector, light, model.rightLeg, Part.RIGHT_LEG, hero, time);
		limb(pose, collector, light, model.leftLeg, Part.LEFT_LEG, hero, time);

		// glowing rings: orbit Nyx, spin during a transformation or shield
		if (nyx || progress < 1 || hero.overdrive()) {
			int color = nyx ? BRASS : TEALGLOW;
			for (int i = 0; i < (hero.barrier() || progress < 1 ? 3 : 1); i++) {
				pose.pushPose();
				pose.translate(0, 0.7f, 0);
				pose.mulPose(Axis.YP.rotationDegrees(time * 8 + i * 60));
				pose.mulPose(Axis.XP.rotationDegrees(18 + i * 55));
				float radius = hero.barrier() ? 18 : 11;
				collector.submitCustomGeometry(pose, RenderTypes.armorCutoutNoCull(WHITE),
						(p, out) -> Mesh.ring(p, out, FULL_BRIGHT, color, 0, radius, 0.35f));
				pose.popPose();
			}
		}
		pose.popPose();
	}

	private void limb(PoseStack pose, SubmitNodeCollector collector, int light, ModelPart bone, Part part, Net.State hero, float time) {
		pose.pushPose();
		bone.translateAndRotate(pose);
		animate(pose, part, hero, time);
		collector.submitCustomGeometry(pose, RenderTypes.armorCutoutNoCull(WHITE), (p, out) -> {
			Pen pen = new Pen(p, out, light);
			if (hero.hero() == Powers.NYX) nyx(pen, part, hero, time);
			else rhett(pen, part, hero);
		});
		pose.popPose();
	}

	/** Extra poses layered over vanilla idle, walking and swinging. */
	private static void animate(PoseStack pose, Part part, Net.State hero, float time) {
		boolean right = part == Part.RIGHT_ARM || part == Part.RIGHT_LEG;
		float side = right ? 1 : -1;
		boolean arm = part == Part.RIGHT_ARM || part == Part.LEFT_ARM;
		boolean leg = part == Part.RIGHT_LEG || part == Part.LEFT_LEG;
		boolean nyx = hero.hero() == Powers.NYX;
		if (hero.anim() == Powers.ANIM_CHARGE && arm) {
			pose.mulPose(Axis.XP.rotationDegrees(nyx ? -150 : -80));
			pose.mulPose(Axis.ZP.rotationDegrees(side * (nyx ? -25 : 20) + (float) Math.sin(time * 1.6f) * 3));
		} else if (hero.anim() == Powers.ANIM_ATTACK && arm && right) {
			pose.mulPose(Axis.XP.rotationDegrees(-90 - 10 * (float) Math.sin(hero.animTicks() * 0.5f)));
		} else if (hero.airborne()) {
			if (arm) pose.mulPose(Axis.ZP.rotationDegrees(side * (nyx ? 28 + (float) Math.sin(time * 0.12f) * 5 : 14)));
			if (leg) pose.mulPose(Axis.XP.rotationDegrees(nyx ? (right ? 8 : 22) : 25));
		} else if (arm) {
			pose.mulPose(Axis.ZP.rotationDegrees(side * (2 + (float) Math.sin(time * 0.08f) * 2)));
		}
	}

	private record Pen(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer out, int light) {
		void ball(int c, float x, float y, float z, float rx, float ry, float rz) {
			Mesh.ellipsoid(pose, out, light, c, x, y, z, rx, ry, rz);
		}

		void glow(int c, float x, float y, float z, float rx, float ry, float rz) {
			Mesh.ellipsoid(pose, out, FULL_BRIGHT, c, x, y, z, rx, ry, rz);
		}

		void tube(int c, float x, float z, float y0, float y1, float r0, float r1) {
			Mesh.tube(pose, out, light, c, x, z, y0, y1, r0, r1);
		}
	}

	private static void nyx(Pen pen, Part part, Net.State hero, float time) {
		switch (part) {
			case HEAD -> {
				pen.ball(SKIN, 0, -4, 0, 3.9f, 4.1f, 3.8f);
				pen.ball(HAIR, 0, -5.6f, 0.7f, 4.4f, 3.4f, 4.3f);
				// high ponytail, swaying
				float sway = (float) Math.sin(time * 0.15f) * 0.8f;
				pen.ball(HAIR, sway * 0.3f, -8, 3.6f, 1.8f, 1.8f, 1.8f);
				pen.ball(HAIR, sway * 0.6f, -6, 5.6f, 2, 2.8f, 2);
				pen.ball(HAIR, sway, -2.5f, 6.4f, 1.4f, 2.6f, 1.4f);
				// goggles pushed up on the forehead
				for (float x : new float[] {-1.6f, 1.6f}) {
					pen.ball(BRASS, x, -6.3f, -3.5f, 1.4f, 1.2f, 0.8f);
					pen.ball(DARK, x, -3.6f, -3.7f, 0.55f, 0.75f, 0.25f);
				}
				pen.glow(0xFFA66BFF, -1.6f, -6.3f, -4.2f, 0.8f, 0.7f, 0.3f);
				pen.glow(0xFFA66BFF, 1.6f, -6.3f, -4.2f, 0.8f, 0.7f, 0.3f);
			}
			case BODY -> {
				pen.tube(JACKET, 0, 0, 1, 10, 3.6f, 2.9f);
				pen.tube(TRIM, 0, 0, 0.4f, 1.6f, 3, 3.2f);
				pen.tube(LEATHER, 0, 0, 9.4f, 10.8f, 3.1f, 3.1f);
				pen.tube(JACKET, 0, 0.6f, 10.5f, 15, 3.1f, 4.1f);
				pen.ball(BRASS, 0, 10.1f, -3, 1, 0.9f, 0.6f);
			}
			case RIGHT_ARM, LEFT_ARM -> {
				float x = part == Part.RIGHT_ARM ? -1 : 1;
				pen.tube(JACKET, x, 0, -0.8f, 7.4f, 1.7f, 1.9f);
				pen.tube(TRIM, x, 0, 7.2f, 8.2f, 2, 2);
				pen.ball(LEATHER, x, 9.4f, 0, 1.3f, 1.5f, 1.3f);
				if (hero.anim() == Powers.ANIM_CHARGE || hero.anim() == Powers.ANIM_ATTACK) pen.glow(0xFFA66BFF, x, 11.4f, 0, 1.1f, 1.1f, 1.1f);
			}
			case RIGHT_LEG, LEFT_LEG -> {
				pen.tube(NAVY, 0, 0, 0, 7, 1.9f, 1.5f);
				pen.tube(LEATHER, 0, 0, 6.5f, 11, 1.9f, 1.7f);
				pen.ball(LEATHER, 0, 11.2f, -0.7f, 1.8f, 1, 2.5f);
			}
		}
	}

	private static void rhett(Pen pen, Part part, Net.State hero) {
		int core = hero.overdrive() ? 0xFFFFFFFF : TEALGLOW;
		switch (part) {
			case HEAD -> {
				pen.ball(SKIN, 0, -3.9f, 0, 3.9f, 4, 3.8f);
				pen.ball(BROWN, 0, -6.2f, 0.5f, 4.2f, 2.6f, 4.2f);
				pen.ball(BROWN, -1.4f, -8, -1.6f, 2, 1.4f, 2);
				pen.ball(COPPER_DARK, 0, -5.4f, -3, 4, 1, 1.6f); // welder visor, flipped up
				for (float x : new float[] {-1.5f, 1.5f}) pen.ball(DARK, x, -3.6f, -3.7f, 0.65f, 0.5f, 0.25f);
			}
			case BODY -> {
				pen.tube(OVERALL, 0, 0, 1, 11, 4.3f, 3.3f);
				pen.ball(COPPER, 0, 3.6f, -2.2f, 3.8f, 2.8f, 2);
				pen.glow(core, 0, 3.8f, -4.1f, 1.3f, 1.3f, 0.6f);
				pen.tube(BROWN, 0, 0, 10, 11.4f, 3.5f, 3.5f);
				for (float x : new float[] {-2, 2}) { // boiler jetpack
					pen.tube(COPPER_DARK, x, 4.4f, 2, 9, 1.7f, 1.7f);
					pen.glow(core, x, 9.9f, 4.4f, 1, 0.6f, 1);
				}
			}
			case RIGHT_ARM, LEFT_ARM -> {
				float x = part == Part.RIGHT_ARM ? -1 : 1;
				pen.ball(COPPER, x * 1.3f, 0, 0, 2.7f, 2.3f, 2.7f);
				pen.tube(OVERALL, x, 0, 0, 4.5f, 1.8f, 1.6f);
				pen.tube(COPPER, x, 0, 4.5f, 10, 2, 2.6f);
				pen.glow(core, x, 5.4f, -2.1f, 0.6f, 0.9f, 0.4f);
				pen.ball(COPPER_DARK, x, 11, 0, 2, 1.6f, 2);
				if (hero.anim() == Powers.ANIM_CHARGE || hero.anim() == Powers.ANIM_ATTACK) pen.glow(core, x, 12.8f, 0, 1.5f, 1.5f, 1.5f);
			}
			case RIGHT_LEG, LEFT_LEG -> {
				pen.tube(OVERALL, 0, 0, 0, 7, 2.1f, 1.8f);
				pen.tube(COPPER_DARK, 0, 0, 7, 11, 2.2f, 2.5f);
				pen.ball(COPPER, 0, 6.5f, -1.5f, 1.4f, 1.4f, 1);
				pen.ball(DARK, 0, 11.2f, -0.6f, 2.4f, 1, 2.9f);
			}
		}
	}
}
