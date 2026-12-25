package com.mike.habitrainskins.client.hat;

import com.habitrain.lottery.api.skin.SkinItems;
import com.mike.habitrainskins.HabitrainSkinsItems;
import com.mike.habitrainskins.client.WardrobePreviewMotion;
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
                || stack.is(HabitrainSkinsItems.NEWBIE_SIGN)
                || stack.is(HabitrainSkinsItems.CHICK_GROWTH)
                || entry != null && entry.startsWith("hat/");
    }

    /** Only this vanilla head-item branch is wrapped by the shared head layer. */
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

    /** Isolate optional client linkage from vanilla-only and workbench loads. */
    private static final class UpstreamBridge {
        private static HatDisplayPolicy.View resolve(AbstractClientPlayer player, UUID viewer, boolean hidden) {
            UUID owner = hidden ? null : io.wifi.starrailexpress.contract.client.ClientCosmetics.current()
                    .visibleHatOwner(player, viewer);
            return HatDisplayPolicy.resolve(player.getUUID(), viewer, owner, false, false, false,
                    player.isInvisible(), hidden, owner == null);
        }
    }
}
