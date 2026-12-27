package dev.sdk.client;

import dev.sdk.Net;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import static dev.sdk.client.CreationNeonRenderer.*;

public final class Effects {
    private static final class Fx { Net.Fx data; int age; }
    private static final class Cube { Vec3d pos, prev, vel, axis; double size, spin; int age, color; }

    private static final List<Fx> ACTIVE = new ArrayList<>();
    private static final List<Cube> DEBRIS = new ArrayList<>();
    private static final Random RNG = new Random();
    private static final int[] COLORS = {PINK, CYAN, YELLOW, GREEN, RED, ORANGE, PURPLE, WHITE};
    private static final Vec3d UP = new Vec3d(0, 1, 0);
    private static float shake;
    static int screenX, screenXAge;

    static void clear() { ACTIVE.clear(); DEBRIS.clear(); shake = 0; screenX = 0; }

    static void add(Net.Fx data) {
        if (data.type() == Net.FX_SCREEN_X) { screenX = data.duration(); screenXAge = 0; return; }
        Fx f = new Fx();
        f.data = data;
        ACTIVE.add(f);
        if (data.type() == Net.FX_BURST) { debris(data.a(), 24, 0.45); addShake(data.a(), 2.2f); }
        if (data.type() == Net.FX_SLASH_X) { debris(data.a(), 8, 0.3); addShake(data.a(), 1.4f); }
    }

    private static void addShake(Vec3d at, float power) {
        var p = MinecraftClient.getInstance().player;
        if (p != null && p.getEntityPos().distanceTo(at) < 20) shake = Math.max(shake, power);
    }

    public static float shake(float tickDelta) { return Math.max(0, shake - 0.2f * tickDelta); }

    private static void debris(Vec3d at, int count, double speed) {
        for (int i = 0; i < count && DEBRIS.size() < 200; i++) {
            Cube c = new Cube();
            c.pos = c.prev = at;
            c.vel = random().multiply(speed).add(0, 0.2, 0);
            c.axis = random().normalize();
            c.size = 0.07 + RNG.nextDouble() * 0.12;
            c.spin = 0.2 + RNG.nextDouble() * 0.4;
            c.color = COLORS[RNG.nextInt(COLORS.length)];
            DEBRIS.add(c);
        }
    }

    private static Vec3d random() {
        return new Vec3d(RNG.nextDouble() * 2 - 1, RNG.nextDouble() * 2 - 1, RNG.nextDouble() * 2 - 1);
    }

    static void tick() {
        shake = Math.max(0, shake - 0.2f);
        if (screenX > 0) { screenX--; screenXAge++; }
        for (Iterator<Fx> it = ACTIVE.iterator(); it.hasNext(); ) {
            Fx f = it.next();
            if (++f.age >= f.data.duration()) it.remove();
            else if (f.data.type() == Net.FX_TORNADO && f.age % 5 == 0) debris(f.data.a(), 2, 0.25);
        }
        for (Iterator<Cube> it = DEBRIS.iterator(); it.hasNext(); ) {
            Cube c = it.next();
            if (++c.age > 24) { it.remove(); continue; }
            c.prev = c.pos;
            c.pos = c.pos.add(c.vel);
            c.vel = c.vel.multiply(0.94).add(0, -0.035, 0);
        }
    }

    static void render(CreationNeonRenderer r, float td, Vec3d camera) {
        for (Fx f : ACTIVE) {
            float t = f.age + td, life = f.data.duration();
            float fade = Math.max(0, Math.min(1, (life - t) / 5f));
            Vec3d a = f.data.a(), b = f.data.b();
            switch (f.data.type()) {
                case Net.FX_TORNADO -> tornado(r, a, t, fade);
                case Net.FX_DASH -> dash(r, a, b, fade);
                case Net.FX_SLASH_X -> slashX(r, a, camera, t, fade);
                case Net.FX_BURST -> burst(r, a, t / life, fade);
                case Net.FX_FLIP -> flip(r, a, b, t, fade);
                default -> {}
            }
        }
        for (Cube c : DEBRIS) {
            Vec3d p = c.prev.lerp(c.pos, td);
            double ang = (c.age + td) * c.spin;
            double s = c.size * Math.min(1.0, (25 - c.age - td) / 8.0);
            if (s <= 0) continue;
            Vec3d x = rotate(new Vec3d(s, 0, 0), c.axis, ang);
            Vec3d y = rotate(new Vec3d(0, s, 0), c.axis, ang);
            Vec3d z = rotate(new Vec3d(0, 0, s), c.axis, ang);
            r.box(p, x, y, z, c.color, 1f);
        }
    }

    private static void tornado(CreationNeonRenderer r, Vec3d base, float t, float fade) {
        double grow = Math.min(1, t / 5.0);
        for (int layer = 0; layer < 7; layer++) {
            double radius = (0.5 + layer * 0.28) * grow;
            for (int i = 0; i < 4; i++) {
                double ang = t * (0.55 - layer * 0.03) + i * Math.PI / 2 + layer * 0.7;
                Vec3d out = new Vec3d(Math.cos(ang), 0, Math.sin(ang));
                Vec3d tan = new Vec3d(-out.z, 0, out.x);
                Vec3d pos = base.add(out.multiply(radius)).add(0, 0.2 + layer * 0.48, 0);
                r.box(pos, tan.multiply(radius * 0.55), UP.multiply(0.05), out.multiply(0.07),
                    layer % 2 == 0 ? PURPLE : (i % 2 == 0 ? CYAN : PINK), fade);
            }
        }
    }

    private static void dash(CreationNeonRenderer r, Vec3d a, Vec3d b, float fade) {
        Vec3d d = b.subtract(a);
        if (d.lengthSquared() < 0.01) return;
        Vec3d n = d.normalize();
        Vec3d side = n.crossProduct(UP);
        side = side.lengthSquared() < 1e-4 ? new Vec3d(1, 0, 0) : side.normalize();
        Vec3d up = side.crossProduct(n).normalize();
        Vec3d mid = a.add(d.multiply(0.5)), half = d.multiply(0.5);
        r.box(mid.add(side.multiply(0.55)), half, up.multiply(0.12 * fade + 0.01), side.multiply(0.02), PURPLE, fade * 0.8f);
        r.box(mid.subtract(side.multiply(0.55)), half, up.multiply(0.12 * fade + 0.01), side.multiply(0.02), YELLOW, fade * 0.8f);
    }

    private static void slashX(CreationNeonRenderer r, Vec3d at, Vec3d camera, float t, float fade) {
        Vec3d n = camera.subtract(at).normalize();
        Vec3d side = n.crossProduct(UP);
        side = side.lengthSquared() < 1e-4 ? new Vec3d(1, 0, 0) : side.normalize();
        Vec3d up = side.crossProduct(n).normalize();
        double len = Math.min(2.6, 0.6 + t * 0.7);
        for (int i = 0; i < 2; i++) {
            double ang = (i == 0 ? Math.PI / 4 : -Math.PI / 4) + t * 0.12;
            Vec3d dir = rotate(side, n, ang);
            Vec3d thick = n.crossProduct(dir).normalize();
            r.box(at, dir.multiply(len), thick.multiply(0.12 * fade + 0.01), n.multiply(0.04), i == 0 ? PURPLE : YELLOW, fade);
        }
    }

    private static void burst(CreationNeonRenderer r, Vec3d at, float k, float fade) {
        double radius = 0.4 + 3.6 * (1 - (1 - k) * (1 - k));
        for (int i = 0; i < 16; i++) {
            double ang = i * Math.PI / 8;
            Vec3d out = new Vec3d(Math.cos(ang), 0, Math.sin(ang));
            Vec3d tan = new Vec3d(-out.z, 0, out.x);
            r.box(at.add(out.multiply(radius)), tan.multiply(radius * 0.17), UP.multiply(0.08), out.multiply(0.08),
                i % 2 == 0 ? RED : ORANGE, fade);
        }
        double s = 0.9 * (1 - k) + 0.05;
        Vec3d axis = new Vec3d(1, 1, 0).normalize();
        r.box(at, rotate(new Vec3d(s, 0, 0), axis, k * 6), rotate(new Vec3d(0, s, 0), axis, k * 6),
            rotate(new Vec3d(0, 0, s), axis, k * 6), PINK, fade);
    }

    /** Hai lưỡi kiếm bắt chéo quay ngược quanh người (thể hiện cú nhào lộn). */
    private static void flip(CreationNeonRenderer r, Vec3d at, Vec3d look, float t, float fade) {
        Vec3d side = look.crossProduct(UP);
        side = side.lengthSquared() < 1e-4 ? new Vec3d(1, 0, 0) : side.normalize();
        Vec3d front = UP.crossProduct(side).normalize();
        double ang = -t * 0.9;
        for (int i = -1; i <= 1; i += 2) {
            Vec3d blade = rotate(front, side, ang + i * 0.5);
            Vec3d wide = side.crossProduct(blade).normalize();
            r.box(at.add(blade.multiply(1.3)).add(side.multiply(i * 0.35)), blade.multiply(0.8), wide.multiply(0.1),
                side.multiply(0.03), i < 0 ? PURPLE : YELLOW, fade);
        }
    }

    /** Công thức Rodrigues. */
    private static Vec3d rotate(Vec3d v, Vec3d k, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return v.multiply(c).add(k.crossProduct(v).multiply(s)).add(k.multiply(k.dotProduct(v) * (1 - c)));
    }
}
