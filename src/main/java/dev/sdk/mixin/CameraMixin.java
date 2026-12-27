package dev.sdk.mixin;

import dev.sdk.client.Effects;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow public abstract float getYaw();
    @Shadow public abstract float getPitch();

    @Inject(method = "update", at = @At("TAIL"))
    private void sdk$shake(World area, Entity focused, boolean thirdPerson, boolean inverse, float tickDelta, CallbackInfo ci) {
        float s = Effects.shake(tickDelta);
        if (s > 0) {
            double t = System.nanoTime() / 1.0e7;
            setRotation(getYaw() + (float) Math.sin(t * 1.7) * s, getPitch() + (float) Math.cos(t * 2.3) * s);
        }
    }
}
