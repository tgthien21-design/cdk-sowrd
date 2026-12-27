package dev.sdk;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.*;

/** Toàn bộ logic chạy ở server. */
public final class Skills {
    private static final int HOLD_TICKS = 8, MAX_CHARGE = 30, MASTERY_Z = 175, MASTERY_X = 375;

    private static final class State {
        int energy = 100, regen, cdZ, cdX, charging = -1, charge, flip, dash;
        double power;
        Vec3d dir = Vec3d.ZERO, last = Vec3d.ZERO;
        final Set<UUID> hit = new HashSet<>();
    }
    private static final class Tornado {
        ServerWorld world; ServerPlayerEntity owner; Vec3d pos; int age, life; boolean held;
    }
    private static final class Blast {
        ServerWorld world; ServerPlayerEntity owner; LivingEntity target; int delay = 10; Vec3d dir;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final List<Tornado> TORNADOES = new ArrayList<>();
    private static final List<Blast> BLASTS = new ArrayList<>();

    static void reset() { STATES.clear(); TORNADOES.clear(); BLASTS.clear(); }

    private static boolean armed(ServerPlayerEntity p) { return p.getMainHandStack().isOf(SdkMod.SWORD); }

    static void onKey(ServerPlayerEntity p, Net.Key key) {
        State s = STATES.computeIfAbsent(p.getUuid(), u -> new State());
        int skill = key.skill();
        if (skill != 0 && skill != 1) return;
        if (!key.pressed()) {
            if (s.charging == skill) release(p, s);
            return;
        }
        if (!armed(p) || !p.isAlive() || p.isSpectator() || s.charging >= 0 || s.dash > 0 || s.flip > 0) return;
        int need = skill == 0 ? MASTERY_Z : MASTERY_X;
        if (!p.isCreative() && p.getAttachedOrElse(SdkMod.MASTERY, 0) < need) {
            p.sendMessage(Text.literal("Cần " + need + " Mastery"), true);
            return;
        }
        if ((skill == 0 ? s.cdZ : s.cdX) > 0) return;
        if (s.energy < (skill == 0 ? 30 : 60)) {
            p.sendMessage(Text.literal("Không đủ năng lượng"), true);
            return;
        }
        s.charging = skill;
        s.charge = 0;
    }

    private static void release(ServerPlayerEntity p, State s) {
        int skill = s.charging;
        s.charging = -1;
        if (!armed(p)) return;
        ServerWorld w = p.getEntityWorld();
        boolean held = s.charge >= HOLD_TICKS;
        Vec3d look = p.getRotationVector();
        if (skill == 0) {
            s.energy -= 30;
            s.cdZ = 9 * 20;
            Vec3d flat = new Vec3d(look.x, 0, look.z).normalize();
            Tornado t = new Tornado();
            t.world = w; t.owner = p; t.held = held;
            t.life = held ? 80 : 24;
            t.pos = p.getEntityPos().add(flat.multiply(held ? 2.5 : 4.0));
            TORNADOES.add(t);
            fx(w, t.pos, new Net.Fx(Net.FX_TORNADO, t.pos, Vec3d.ZERO, t.life));
            if (!held) {
                push(p, flat.multiply(1.6).add(0, 0.2, 0));
                fx(w, t.pos, new Net.Fx(Net.FX_DASH, p.getEntityPos(), t.pos, 12));
            }
            sound(w, p, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 0.6f);
        } else {
            s.energy -= 60;
            s.cdX = 14 * 20;
            s.power = Math.min(1.0, s.charge / (double) MAX_CHARGE);
            s.flip = 7;
            s.hit.clear();
            push(p, look.multiply(-0.35).add(0, 0.65, 0));
            fx(w, p.getEntityPos(), new Net.Fx(Net.FX_FLIP, p.getEntityPos().add(0, 1, 0), look, 10));
        }
    }

    static void tick(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            State s = STATES.computeIfAbsent(p.getUuid(), u -> new State());
            if (s.cdZ > 0) s.cdZ--;
            if (s.cdX > 0) s.cdX--;
            // Passive "Master of Creation": cầm SDK hồi năng lượng nhanh hơn
            if (s.energy < 100 && ++s.regen >= (armed(p) ? 3 : 5)) { s.energy++; s.regen = 0; }
            if (!p.isAlive()) { s.charging = -1; s.flip = 0; s.dash = 0; continue; }
            if (s.charging >= 0 && ++s.charge >= MAX_CHARGE) release(p, s);
            if (s.flip > 0 && --s.flip == 0) {
                s.dir = p.getRotationVector();
                s.dash = 7 + (int) (s.power * 8);
                s.last = p.getEntityPos();
                sound(p.getEntityWorld(), p, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.4f);
            }
            if (s.dash > 0) dash(p, s);
            if (p.age % 2 == 0)
                ServerPlayNetworking.send(p, new Net.Hud(s.energy, p.getAttachedOrElse(SdkMod.MASTERY, 0), s.cdZ, s.cdX));
        }
        tickTornadoes();
        tickBlasts();
    }

    private static void dash(ServerPlayerEntity p, State s) {
        ServerWorld w = p.getEntityWorld();
        s.dash--;
        push(p, s.dir.multiply(1.7));
        p.fallDistance = 0;
        Vec3d now = p.getEntityPos();
        // Quét cả đoạn vừa đi để không xuyên qua mục tiêu khi tốc độ cao
        Box sweep = p.getBoundingBox().union(p.getBoundingBox().offset(s.last.subtract(now))).expand(1.4);
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, sweep, x -> x != p && x.isAlive())) {
            if (!s.hit.add(e.getUuid())) continue;
            if (!strike(w, p, e, (float) (14 + 10 * s.power), true)) continue;
            Vec3d c = e.getBoundingBox().getCenter();
            fx(w, c, new Net.Fx(Net.FX_SLASH_X, c, s.dir, 16));
            ServerPlayNetworking.send(p, new Net.Fx(Net.FX_SCREEN_X, c, Vec3d.ZERO, 16));
            if (e instanceof ServerPlayerEntity victim)
                ServerPlayNetworking.send(victim, new Net.Fx(Net.FX_SCREEN_X, c, Vec3d.ZERO, 16));
            Blast b = new Blast();
            b.world = w; b.owner = p; b.target = e; b.dir = s.dir;
            BLASTS.add(b);
        }
        fx(w, now, new Net.Fx(Net.FX_DASH, s.last.add(0, 1, 0), now.add(0, 1, 0), 10));
        s.last = now;
        if (s.dash == 0) push(p, s.dir.multiply(0.3));
    }

    private static void tickTornadoes() {
        for (Iterator<Tornado> it = TORNADOES.iterator(); it.hasNext(); ) {
            Tornado t = it.next();
            if (++t.age > t.life || t.owner.isRemoved() || t.owner.getEntityWorld() != t.world) { it.remove(); continue; }
            Box box = new Box(t.pos, t.pos).expand(3.0, 1.0, 3.0).stretch(0, 4, 0);
            for (LivingEntity e : t.world.getEntitiesByClass(LivingEntity.class, box, x -> x != t.owner && x.isAlive())) {
                boolean hitTick = t.age % 10 == 2;
                if (hitTick && !strike(t.world, t.owner, e, t.held ? 4f : 6f, t.held)) continue;
                if (t.held) {
                    Vec3d pull = t.pos.add(0, 1.5, 0).subtract(e.getEntityPos()).multiply(0.12);
                    push(e, e.getVelocity().multiply(0.5).add(pull));
                } else if (hitTick) {
                    push(e, new Vec3d(0, 0.9, 0));
                }
            }
        }
    }

    private static void tickBlasts() {
        for (Iterator<Blast> it = BLASTS.iterator(); it.hasNext(); ) {
            Blast b = it.next();
            if (--b.delay > 0) continue;
            it.remove();
            if (!b.target.isAlive() || b.target.getEntityWorld() != b.world) continue;
            Vec3d c = b.target.getBoundingBox().getCenter();
            strike(b.world, b.owner, b.target, 8f, true);
            push(b.target, new Vec3d(b.dir.x * 1.4, 0.55, b.dir.z * 1.4));
            fx(b.world, c, new Net.Fx(Net.FX_BURST, c, Vec3d.ZERO, 22));
            sound(b.world, b.target, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 1.2f);
        }
    }

    /**
     * Haki Quan Sát giả lập: mục tiêu có tag "haki_instinct" né đòn không phá Haki.
     * Tag "fruit_dragon"/"fruit_buddha": bỏ qua phòng thủ tăng thêm (Resistance).
     */
    private static boolean strike(ServerWorld w, ServerPlayerEntity owner, LivingEntity e, float amount, boolean breaks) {
        if (e.getCommandTags().contains("haki_instinct") && !breaks) {
            owner.sendMessage(Text.literal("Mục tiêu né bằng Haki Quan Sát!"), true);
            return false;
        }
        if (e.getCommandTags().contains("fruit_dragon") || e.getCommandTags().contains("fruit_buddha"))
            e.removeStatusEffect(StatusEffects.RESISTANCE);
        return e.damage(w, w.getDamageSources().playerAttack(owner), amount);
    }

    private static void push(LivingEntity e, Vec3d v) {
        e.setVelocity(v);
        e.velocityDirty = true;
        e.knockedBack = true;
    }

    private static void fx(ServerWorld w, Vec3d at, Net.Fx packet) {
        for (ServerPlayerEntity p : PlayerLookup.around(w, at, 96)) ServerPlayNetworking.send(p, packet);
    }

    private static void sound(ServerWorld w, LivingEntity at, net.minecraft.sound.SoundEvent sound, float pitch) {
        w.playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundCategory.PLAYERS, 1.0f, pitch);
    }
}
