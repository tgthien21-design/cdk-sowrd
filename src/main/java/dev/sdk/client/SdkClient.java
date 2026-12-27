package dev.sdk.client;

import dev.sdk.Net;
import dev.sdk.SdkMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public class SdkClient implements ClientModInitializer {
    private final KeyBinding[] keys = new KeyBinding[2];
    private final boolean[] down = new boolean[2];
    private Net.Hud hud = new Net.Hud(100, 0, 0, 0);

    @Override
    public void onInitializeClient() {
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("sdk", "skills"));
        keys[0] = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.sdk.z", GLFW.GLFW_KEY_Z, category));
        keys[1] = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.sdk.x", GLFW.GLFW_KEY_X, category));

        ClientPlayNetworking.registerGlobalReceiver(Net.Fx.ID, (p, ctx) -> Effects.add(p));
        ClientPlayNetworking.registerGlobalReceiver(Net.Hud.ID, (p, ctx) -> hud = p);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> Effects.clear());

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || !ClientPlayNetworking.canSend(Net.Key.ID)) return;
            if (!client.isPaused()) Effects.tick();
            for (int i = 0; i < 2; i++) {
                boolean now = keys[i].isPressed();
                if (now != down[i]) ClientPlayNetworking.send(new Net.Key(i, now));
                down[i] = now;
            }
        });

        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            float td = MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(false);
            Vec3d camera = context.worldState().cameraRenderState.pos;
            CreationNeonRenderer renderer = new CreationNeonRenderer();
            Effects.render(renderer, td, camera);
            renderer.flush(context.matrices(), context.consumers(), camera);
        });

        HudElementRegistry.addLast(Identifier.of("sdk", "hud"), (ctx, counter) -> drawHud(ctx));
    }

    private void drawHud(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        if (Effects.screenX > 0) {
            int alpha = Math.min(255, Effects.screenX * 32) << 24;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(w / 2f, h / 2f);
            ctx.getMatrices().rotate(Effects.screenXAge * 0.18f);
            for (int i = 0; i < 2; i++) {
                ctx.getMatrices().rotate((float) Math.PI / (i == 0 ? 4 : 2));
                int len = h / 3;
                ctx.fill(-len, -7, len, 7, (alpha >>> 2 & 0xFF000000) | 0xFF2442);
                ctx.fill(-len, -4, len, 4, alpha | 0xFF2442);
                ctx.fill(-len + 3, -2, len - 3, 2, alpha | 0x06060C);
            }
            ctx.getMatrices().popMatrix();
        }
        if (!mc.player.getMainHandStack().isOf(SdkMod.SWORD)) return;
        int x = 10, y = h - 62;
        ctx.fill(x - 4, y - 16, x + 126, y + 46, 0xE006060C);
        ctx.fill(x - 4, y - 16, x + 126, y - 15, 0xFF00F0FF);
        ctx.fill(x - 4, y + 45, x + 126, y + 46, 0xFFFF1E9C);
        ctx.drawTextWithShadow(mc.textRenderer, "SDK  M." + hud.mastery(), x, y - 11, 0xFFFFE600);
        ctx.fill(x, y, x + 120, y + 6, 0xFF202030);
        ctx.fill(x, y, x + hud.energy() * 120 / 100, y + 6, 0xFF00F0FF);
        skill(ctx, mc, "[Z] Ravager", hud.cdZ(), x, y + 12, 0xFFA020F0);
        skill(ctx, mc, "[X] Goliath", hud.cdX(), x, y + 26, 0xFFFF2442);
    }

    private void skill(DrawContext ctx, MinecraftClient mc, String name, int cd, int x, int y, int color) {
        String state = cd > 0 ? String.format("%.1fs", cd / 20f) : "OK";
        ctx.drawTextWithShadow(mc.textRenderer, name, x, y, color);
        ctx.drawTextWithShadow(mc.textRenderer, state, x + 92, y, cd > 0 ? 0xFF888888 : 0xFF2BFF4C);
    }
}
