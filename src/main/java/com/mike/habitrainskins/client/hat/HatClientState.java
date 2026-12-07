package com.mike.habitrainskins.client.hat;

import com.habitrain.lottery.api.skin.SkinItems;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.network.HatVisibility;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 客户端缓存的「每个可见玩家当前戴着的帽子皮肤」（条目串 {@code hat/<id>}），
 * 以及独立渲染层使用的虚拟帽子堆叠。
 *
 * <p>它只保存网络层同步过来的权威选择；渲染分派、物理与可见性判定全在
 * {@link HatPlayerLayer} / {@code SpringHatPhysics} 里。</p>
 */
@Environment(EnvType.CLIENT)
public final class HatClientState {
    /** 玩家 UUID → 条目串（{@code hat/<id>}）。 */
    private static final Map<UUID, String> EQUIPPED = new HashMap<>();
    /** 条目串 → 渲染用堆叠缓存（同一个皮肤只建一次堆叠）。 */
    private static final Map<String, ItemStack> RENDER_STACKS = new HashMap<>();
    private static boolean registered;

    private HatClientState() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(HatVisibility.SyncPayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    if (payload.entry() == null || payload.entry().isBlank()) {
                        EQUIPPED.remove(payload.playerId());
                    } else {
                        EQUIPPED.put(payload.playerId(), payload.entry());
                    }
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            EQUIPPED.clear();
            RENDER_STACKS.clear();
        });
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public ResourceLocation getFabricId() {
                        return ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "hat_render_stacks");
                    }

                    @Override
                    public void onResourceManagerReload(ResourceManager manager) {
                        RENDER_STACKS.clear();
                    }
                });
    }

    /** 该玩家当前装备的帽子皮肤条目串，或 {@code null}。 */
    public static String entryOf(UUID playerId) {
        return playerId == null ? null : EQUIPPED.get(playerId);
    }

    public static boolean isEquipped(UUID playerId) {
        return entryOf(playerId) != null;
    }

    /**
     * 返回只用于渲染的、带 {@code hat/<id>} 组件的真实底物堆叠。
     *
     * <p>首次渲染时才创建，避免早于皮肤专用入口点的注册时序；条目无效（皮肤未注册、
     * 模型缺失等）时返回空堆叠且不写入缓存，以免过早调用永久锁死空堆叠。</p>
     */
    public static ItemStack renderStack(String entry) {
        if (entry == null || entry.isBlank()) {
            return ItemStack.EMPTY;
        }
        ItemStack cached = RENDER_STACKS.get(entry);
        if (cached != null && !cached.isEmpty()) {
            return cached;
        }
        int slash = entry.indexOf('/');
        if (slash <= 0 || slash == entry.length() - 1) {
            HabitrainSkinsMod.LOGGER.warn("帽子条目串格式不对（应为 type/id）：{}", entry);
            return ItemStack.EMPTY;
        }
        ItemStack created = SkinItems.styled(entry.substring(0, slash), entry.substring(slash + 1));
        if (!created.isEmpty()) {
            RENDER_STACKS.put(entry, created);
        }
        return created;
    }
}
