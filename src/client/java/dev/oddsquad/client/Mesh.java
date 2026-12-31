package dev.oddsquad.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Smooth shapes built in code. Sizes are in Minecraft pixels, +y points down. */
final class Mesh {
	private static final int SIDES = 16;

	static void ellipsoid(PoseStack.Pose pose, VertexConsumer out, int light, int color,
			float cx, float cy, float cz, float rx, float ry, float rz) {
		int stacks = 10;
		for (int i = 0; i < stacks; i++) {
			for (int j = 0; j < SIDES; j++) {
				int[][] corners = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
				for (int[] c : corners) {
					double v = Math.PI * c[0] / stacks, u = Math.PI * 2 * c[1] / SIDES;
					float nx = (float) (Math.sin(v) * Math.cos(u)), ny = (float) -Math.cos(v), nz = (float) (Math.sin(v) * Math.sin(u));
					vertex(pose, out, light, color, cx + nx * rx, cy + ny * ry, cz + nz * rz, nx, ny, nz);
				}
			}
		}
	}

	/** A capped, tapered limb from y0 (radius r0) to y1 (radius r1). */
	static void tube(PoseStack.Pose pose, VertexConsumer out, int light, int color,
			float cx, float cz, float y0, float y1, float r0, float r1) {
		for (int j = 0; j < SIDES; j++) {
			double a = Math.PI * 2 * j / SIDES, b = Math.PI * 2 * (j + 1) / SIDES;
			float ax = (float) Math.cos(a), az = (float) Math.sin(a), bx = (float) Math.cos(b), bz = (float) Math.sin(b);
			vertex(pose, out, light, color, cx + ax * r0, y0, cz + az * r0, ax, 0, az);
			vertex(pose, out, light, color, cx + ax * r1, y1, cz + az * r1, ax, 0, az);
			vertex(pose, out, light, color, cx + bx * r1, y1, cz + bz * r1, bx, 0, bz);
			vertex(pose, out, light, color, cx + bx * r0, y0, cz + bz * r0, bx, 0, bz);
		}
		ellipsoid(pose, out, light, color, cx, y0, cz, r0, r0 * 0.6f, r0);
		ellipsoid(pose, out, light, color, cx, y1, cz, r1, r1 * 0.6f, r1);
	}

	/** A flat-lying ring (torus) around the y axis. */
	static void ring(PoseStack.Pose pose, VertexConsumer out, int light, int color, float cy, float radius, float thick) {
		int segments = 32, sides = 6;
		for (int i = 0; i < segments; i++) {
			for (int j = 0; j < sides; j++) {
				int[][] corners = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
				for (int[] c : corners) {
					double u = Math.PI * 2 * c[0] / segments, v = Math.PI * 2 * c[1] / sides;
					float nx = (float) (Math.cos(v) * Math.cos(u)), ny = (float) Math.sin(v), nz = (float) (Math.cos(v) * Math.sin(u));
					vertex(pose, out, light, color, (float) Math.cos(u) * radius + nx * thick, cy + ny * thick,
							(float) Math.sin(u) * radius + nz * thick, nx, ny, nz);
				}
			}
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer out, int light, int color,
			float x, float y, float z, float nx, float ny, float nz) {
		out.addVertex(pose, x / 16f, y / 16f, z / 16f).setColor(color).setUv(0.5f, 0.5f)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
	}
}
