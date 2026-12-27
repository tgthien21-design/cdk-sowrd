package dev.sdk.client;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Mesh thủ tục: lõi đen + viền neon nổi + quầng sáng. Gom quad rồi vẽ theo từng lớp. */
public final class CreationNeonRenderer {
    public static final int PINK = 0xFF1E9C, CYAN = 0x00F0FF, YELLOW = 0xFFE600, GREEN = 0x2BFF4C,
        RED = 0xFF2442, ORANGE = 0xFF7A00, PURPLE = 0xA020F0, WHITE = 0xFFFFFF;
    private static final int CORE = 0xFF06060C, FULLBRIGHT = 0xF000F0;
    private static final Identifier TEX = Identifier.of("sdk", "textures/misc/white.png");

    private record Quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int argb) {}
    private final List<Quad> solid = new ArrayList<>(), glow = new ArrayList<>();

    /** Hộp định hướng: x, y, z là ba nửa-trục (vuông góc nhau). */
    public void box(Vec3d o, Vec3d x, Vec3d y, Vec3d z, int rgb, float alpha) {
        double edge = Math.max(0.025, Math.min(0.06, Math.min(x.length(), Math.min(y.length(), z.length())) * 0.6));
        faces(solid, o, x, y, z, CORE);
        int neon = argb(rgb, alpha), halo = argb(rgb, alpha * 0.3f);
        Vec3d[][] axes = {{x, y, z}, {y, z, x}, {z, x, y}};
        for (Vec3d[] a : axes) {
            for (int i = -1; i <= 1; i += 2) for (int j = -1; j <= 1; j += 2) {
                Vec3d mid = o.add(grow(a[1], 0.012).multiply(i)).add(grow(a[2], 0.012).multiply(j));
                beam(glow, mid, a[0], a[1], a[2], edge, neon);
                beam(glow, mid, a[0], a[1], a[2], edge * 2.2, halo);
            }
        }
    }

    private void beam(List<Quad> to, Vec3d mid, Vec3d along, Vec3d p, Vec3d q, double width, int argb) {
        faces(to, mid, along, p.normalize().multiply(width / 2), q.normalize().multiply(width / 2), argb);
    }

    private static Vec3d grow(Vec3d v, double by) { return v.add(v.normalize().multiply(by)); }

    private static int argb(int rgb, float alpha) {
        return ((int) (Math.max(0, Math.min(1, alpha)) * 255) << 24) | rgb;
    }

    private static void faces(List<Quad> to, Vec3d o, Vec3d x, Vec3d y, Vec3d z, int argb) {
        face(to, o.add(x), y, z, argb); face(to, o.subtract(x), z, y, argb);
        face(to, o.add(y), z, x, argb); face(to, o.subtract(y), x, z, argb);
        face(to, o.add(z), x, y, argb); face(to, o.subtract(z), y, x, argb);
    }

    private static void face(List<Quad> to, Vec3d c, Vec3d u, Vec3d v, int argb) {
        to.add(new Quad(c.subtract(u).subtract(v), c.add(u).subtract(v), c.add(u).add(v), c.subtract(u).add(v), argb));
    }

    public void flush(MatrixStack matrices, VertexConsumerProvider consumers, Vec3d camera) {
        if (solid.isEmpty() && glow.isEmpty()) return;
        MatrixStack.Entry entry = matrices.peek();
        emit(consumers.getBuffer(RenderLayers.entitySolid(TEX)), entry, solid, camera);
        emit(consumers.getBuffer(RenderLayers.entityTranslucentEmissive(TEX)), entry, glow, camera);
    }

    private static void emit(VertexConsumer vc, MatrixStack.Entry entry, List<Quad> quads, Vec3d cam) {
        for (Quad q : quads) {
            for (Vec3d v : new Vec3d[]{q.a, q.b, q.c, q.d}) {
                vc.vertex(entry, (float) (v.x - cam.x), (float) (v.y - cam.y), (float) (v.z - cam.z))
                    .color(q.argb).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV)
                    .light(FULLBRIGHT).normal(entry, 0f, 1f, 0f);
            }
        }
    }
}
