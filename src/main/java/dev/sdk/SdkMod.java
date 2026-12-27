package dev.sdk;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ToolMaterial;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public class SdkMod implements ModInitializer {
    public static Item SWORD;
    public static final AttachmentType<Integer> MASTERY = AttachmentRegistry.create(
        Identifier.of("sdk", "mastery"), b -> b.persistent(Codec.INT).copyOnDeath());

    @Override
    public void onInitialize() {
        RegistryKey<Item> key = RegistryKey.of(RegistryKeys.ITEM, Identifier.of("sdk", "sdk"));
        SWORD = Registry.register(Registries.ITEM, key, new Item(new Item.Settings()
            .registryKey(key).sword(ToolMaterial.NETHERITE, 5.0f, -2.2f).fireproof()));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(e -> e.add(SWORD));

        Net.register();
        ServerPlayNetworking.registerGlobalReceiver(Net.Key.ID, (payload, ctx) -> Skills.onKey(ctx.player(), payload));
        ServerTickEvents.END_SERVER_TICK.register(Skills::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> Skills.reset());

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
            CommandManager.literal("sdk")
                .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
                .then(CommandManager.literal("mastery")
                    .then(CommandManager.argument("value", IntegerArgumentType.integer(0, 600)).executes(c -> {
                        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                        int v = IntegerArgumentType.getInteger(c, "value");
                        p.setAttached(MASTERY, v);
                        c.getSource().sendFeedback(() -> Text.literal("SDK Mastery = " + v), false);
                        return v;
                    })))));
    }
}
