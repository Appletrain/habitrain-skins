package com.mike.habitrainskins.client.hat;

import com.mike.habitrainskins.SpringHatSkin;
import com.mike.habitrainskins.client.WardrobePreviewMotion;
import com.mike.habitrainskins.client.spring.SpringHatRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 根据服务器同步的装备选择绘制虚拟帽子，<b>不要求头部槽里真的存在底物物品</b>。
 *
 * <p>这是「衣柜里装备了帽子皮肤」在世界中的唯一渲染入口。各种帽子按条目串分派：</p>
 * <ul>
 *   <li>{@code hat/spring_hat} —— 交给带逐实体物理的 {@link SpringHatRenderer}
 *       （会弯、会伸缩的实时线圈）；</li>
 *   <li>其余帽子（当前是 {@code hat/traffic_cone}）—— 复用原版
 *       {@link ItemInHandRenderer#renderItem} 与皮肤物品模型自带的
 *       {@code display.head} 变换，因此模型的头顶落点推导（见生成脚本）只有一处，</li>
 * </ul>
 *
 * <p>真正佩戴了底物物品（{@code habitrain_skins:spring_hat} / {@code habitrain_skins:traffic_cone}）
 * 时仍由原版 {@code CustomHeadLayer} 负责，这里跳过以免画两次。</p>
 */
@Environment(EnvType.CLIENT)
public final class HatPlayerLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    public HatPlayerLayer(PlayerRenderer renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
            float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
            float netHeadYaw, float headPitch) {
        if (WardrobePreviewMotion.rendering() || player.isBaby()
                || com.habitrain.lottery.api.skin.client.CustomSkinRenderPipeline.HIDE_VIRTUAL_HAT.invoker().hide(player)) {
            return;
        }
        ItemStack physicalHead = player.getItemBySlot(EquipmentSlot.HEAD);
        if (HatAppearanceResolver.usesPhysicalHeadModel(physicalHead)) {
            return;
        }
        HatDisplayPolicy.View view = HatAppearanceResolver.view(player);
        String entry = HatAppearanceResolver.virtualEntry(player, view);
        if (entry == null) {
            return;
        }

        ItemStack virtualHat = HatClientState.renderStack(entry);
        if (virtualHat.isEmpty()) {
            return;
        }

        pose.pushPose();
        try {
            // 复现 CustomHeadLayer 在 renderItem 前的两步姿态，静态模型与实时几何共用同一落点。
            getParentModel().head.translateAndRotate(pose);
            CustomHeadLayer.translateToHead(pose, false);
            if (SpringHatSkin.ENTRY.equals(entry)) {
                SpringHatRenderer.tryRender(player, virtualHat, pose, buffers, light, view);
            } else {
                var previousOwner = ChickGrowthModels.pushDisplayedOwner(view.owner());
                try {
                    renderItemModel(player, virtualHat, pose, buffers, light, view.opacity());
                } finally {
                    ChickGrowthModels.popDisplayedOwner(previousOwner);
                }
            }
        } finally {
            pose.popPose();
        }
    }

    /** 非物理帽子：交给原版物品渲染路径，用皮肤模型自带的 display.head 摆放。 */
    private static void renderItemModel(AbstractClientPlayer player, ItemStack stack, PoseStack pose,
            MultiBufferSource buffers, int light, float opacity) {
        ItemInHandRenderer itemRenderer = Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer();
        // 与 CustomHeadLayer 使用相同的入口，保留皮肤 API 的模型替换。
        itemRenderer.renderItem(player, stack, ItemDisplayContext.HEAD, false, pose,
                HatRenderBuffers.item(buffers, opacity), light);
    }
}
