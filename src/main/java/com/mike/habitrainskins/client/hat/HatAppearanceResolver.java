package com.mike.habitrainskins.client.hat;

import com.habitrain.lottery.api.skin.SkinItems;
import com.mike.habitrainskins.HabitrainSkinsItems;
import com.mike.habitrainskins.client.WardrobePreviewMotion;
import com.mike.habitrainskins.mixin.client.HatEquipmentApiInvoker;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractSkullBlock;

import java.util.UUID;

/** Upstream supplies appearance/visibility rules; the independent cache supplies equipment. */
@Environment(EnvType.CLIENT)
public final class HatAppearanceResolver {
    private static final boolean SRE_LOADED = FabricLoader.getInstance().isModLoaded("starrailexpress");

    private HatAppearanceResolver() { }

    public static HatDisplayPolicy.View view(LivingEntity entity) {
        Minecraft client = Minecraft.getInstance();
        if (WardrobePreviewMotion.rendering()) {
            return HatDisplayPolicy.resolve(entity.getUUID(), null, null, true,
                    false, false, false, false, false);
        }
        var viewer = client.player;
        UUID viewerId = viewer == null ? null : viewer.getUUID();
        boolean hiddenFromViewer = viewer == null || entity.isInvisibleTo(viewer) || entity.isSpectator();
        if (!(entity instanceof AbstractClientPlayer player)) {
            return HatDisplayPolicy.resolve(entity.getUUID(), viewerId,
                    null, false, false, false, entity.isInvisible(), hiddenFromViewer, false);
        }
        if (SRE_LOADED) {
            try {
                return UpstreamBridge.resolve(player, viewerId, hiddenFromViewer);
            } catch (RuntimeException | LinkageError ignored) {
                // Fall back to standard vanilla visibility if optional upstream runtime is absent or mismatched.
            }
        }
        return HatDisplayPolicy.resolve(player.getUUID(), viewerId, hiddenFromViewer ? null : player.getUUID(),
                false, false, false, player.isInvisible(), hiddenFromViewer, false);
    }

    public static String virtualEntry(AbstractClientPlayer player) {
        // PlayerPreview supplies its own head slot; never overlay the equipped virtual hat.
        if (WardrobePreviewMotion.rendering() || player.isBaby()) return null;
        return virtualEntry(player, view(player));
    }

    public static String virtualEntry(AbstractClientPlayer player, HatDisplayPolicy.View view) {
        if (WardrobePreviewMotion.rendering() || player.isBaby()) return null;
        return view.visible() ? HatClientState.entryOf(view.owner()) : null;
    }

    public static boolean managedHat(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String entry = SkinItems.entryOf(stack);
        return stack.is(HabitrainSkinsItems.SPRING_HAT) || stack.is(HabitrainSkinsItems.TRAFFIC_CONE)
                || entry != null && entry.startsWith("hat/");
    }

    /** Only this vanilla head-item branch is wrapped by our CustomHeadLayer mixin. */
    public static boolean usesPhysicalHeadModel(ItemStack stack) {
        return managedHat(stack) && !(stack.getItem() instanceof ArmorItem)
                && !(stack.getItem() instanceof BlockItem block && block.getBlock() instanceof AbstractSkullBlock);
    }

    public static ItemStack physicalStack(LivingEntity entity, ItemStack original) {
        if (!managedHat(original)) return original;
        return physicalStack(entity, original, view(entity));
    }

    public static ItemStack physicalStack(LivingEntity entity, ItemStack original, HatDisplayPolicy.View view) {
        if (!managedHat(original)) return original;
        if (!view.visible()) return ItemStack.EMPTY;
        if (view.owner().equals(entity.getUUID())) return original;
        // A different displayed owner with no hat means no hat, not the wearer's real one.
        return HatClientState.renderStack(HatClientState.entryOf(view.owner()));
    }

    /** Isolated class so JVM verification never resolves optional SRE/NoellesRoles imports when absent. */
    private static final class UpstreamBridge {
        private static final java.lang.invoke.MethodHandle GET_MODIFIER_COMPONENT;
        private static final java.lang.invoke.MethodHandle IS_MODIFIER;
        private static final Object JEB_MODIFIER;

        static {
            java.lang.invoke.MethodHandle getComp = null;
            java.lang.invoke.MethodHandle isMod = null;
            Object jeb = null;
            try {
                var lookup = java.lang.invoke.MethodHandles.publicLookup();
                Class<?> compClass = Class.forName("org.agmas.harpymodloader.component.WorldModifierComponent");
                Class<?> modClass = Class.forName("org.agmas.harpymodloader.modifiers.SREModifier");
                Class<?> seMods = Class.forName("pro.fazeclan.river.stupid_express.constants.SEModifiers");
                getComp = lookup.findStatic(compClass, "getInstance",
                        java.lang.invoke.MethodType.methodType(compClass, net.minecraft.world.level.Level.class));
                isMod = lookup.findVirtual(compClass, "isModifier",
                        java.lang.invoke.MethodType.methodType(boolean.class, net.minecraft.world.entity.player.Player.class, modClass));
                jeb = seMods.getField("JEB_").get(null);
            } catch (ReflectiveOperationException | LinkageError ignored) {
            }
            GET_MODIFIER_COMPONENT = getComp;
            IS_MODIFIER = isMod;
            JEB_MODIFIER = jeb;
        }

        private static HatDisplayPolicy.View resolve(AbstractClientPlayer player, UUID viewerId, boolean hiddenFromViewer) {
            var config = io.wifi.starrailexpress.SREClientConfig.instance();
            // Resolve identity only after visibility: concealed players must never fall back
            // to their real hats, even if the substituted owner has no cached equipment.
            boolean concealed = isDisguised(player)
                    || HatEquipmentApiInvoker.habitrain_skins$isConcealedByFixedSkin(player)
                    || isUnresolvedJebShuffle(player);
            UUID owner = hiddenFromViewer || concealed
                    ? null
                    : io.wifi.starrailexpress.hat.HatEquipmentApi.resolveDisplayedOwnerUuid(player);
            return HatDisplayPolicy.resolve(player.getUUID(), viewerId, owner,
                    false, config.hideAllHats, config.showOwnHatOnly, player.isInvisible(), hiddenFromViewer, concealed);
        }

        private static boolean isDisguised(AbstractClientPlayer player) {
            try {
                return player.hasEffect(org.agmas.noellesroles.init.ModEffects.DISGUISE);
            } catch (RuntimeException | LinkageError ignored) {
                return false;
            }
        }

        /**
         * Guard the initial 0-5s jeb_ shuffle window before JEB_SHUFFLED_PLAYER_ENTRIES_CACHE
         * receives a target UUID; without this, resolveDisplayedOwnerUuid falls back to player.getUUID().
         */
        private static boolean isUnresolvedJebShuffle(AbstractClientPlayer player) {
            if (GET_MODIFIER_COMPONENT == null || IS_MODIFIER == null || JEB_MODIFIER == null) return false;
            try {
                if (io.wifi.starrailexpress.SRE.isLobby || io.wifi.starrailexpress.client.SREClient.isInLobby) {
                    return false;
                }
                if (org.agmas.noellesroles.client.NoellesrolesClient.JEB_SHUFFLED_PLAYER_ENTRIES_CACHE
                        .get(player.getUUID()) != null) {
                    return false;
                }
                var level = player.level();
                if (level == null) return false;
                Object modifiers = GET_MODIFIER_COMPONENT.invoke(level);
                return modifiers != null && (boolean) IS_MODIFIER.invoke(modifiers, player, JEB_MODIFIER);
            } catch (Throwable ignored) {
                return false;
            }
        }
    }
}
