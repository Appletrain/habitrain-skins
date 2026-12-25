package com.mike.habitrainskins.client.hat;

import com.habitrain.lottery.api.skin.client.CustomSkinRenderPipeline;
import com.mike.habitrainskins.ChickGrowthSkin;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.UUID;
import java.util.stream.IntStream;

/**
 * 「成长小鸡」（{@code hat/chick_growth}）客户端四阶段模型加载与渲染分派器。
 *
 * <p>模型选择优先级：</p>
 * <ol>
 *   <li>物品堆叠上的显式外观覆写（{@link ChickGrowthSkin#STAGE_OVERRIDE_KEY}，用于调试/展示）；</li>
 *   <li>由 {@link HatPlayerLayer} 或 {@code CustomSkinRenderPipeline.HEAD} 推入的权威显示拥有者
 *       （伪装/易容时严格对应目标拥有者 UUID，绝不泄露佩戴者真实对局数）；</li>
 *   <li>由 {@code CustomSkinRenderPipeline.HOLDER} 推入的实体持有者；</li>
 *   <li>GUI 图标 / 衣柜卡片等无实体上下文，展示本地玩家当前阶段（离线/无玩家时回退阶段 1）。</li>
 * </ol>
 */
@Environment(EnvType.CLIENT)
public final class ChickGrowthModels {

    public static final ResourceLocation[] STAGES = IntStream.range(0, ChickGrowthSkin.STAGE_COUNT)
            .mapToObj(ChickGrowthSkin::stageModel)
            .toArray(ResourceLocation[]::new);

    /** 不带任何皮肤组件的普通绘制载体，防止递归触发皮肤替换。 */
    private static final ItemStack DRAW_STACK = new ItemStack(Items.STICK);

    private static final ThreadLocal<LivingEntity> CURRENT_HOLDER = new ThreadLocal<>();
    private static final ThreadLocal<UUID> DISPLAYED_OWNER = new ThreadLocal<>();

    private ChickGrowthModels() {
    }

    public static void register() {
        ModelLoadingPlugin.register(context -> context.addModels(STAGES));
    }

    public static LivingEntity pushHolder(LivingEntity entity) {
        LivingEntity previous = CURRENT_HOLDER.get();
        if (entity == null) {
            CURRENT_HOLDER.remove();
        } else {
            CURRENT_HOLDER.set(entity);
        }
        return previous;
    }

    public static void popHolder(LivingEntity previous) {
        if (previous == null) {
            CURRENT_HOLDER.remove();
        } else {
            CURRENT_HOLDER.set(previous);
        }
    }

    public static UUID pushDisplayedOwner(UUID owner) {
        UUID previous = DISPLAYED_OWNER.get();
        if (owner == null) {
            DISPLAYED_OWNER.remove();
        } else {
            DISPLAYED_OWNER.set(owner);
        }
        return previous;
    }

    public static void popDisplayedOwner(UUID previous) {
        if (previous == null) {
            DISPLAYED_OWNER.remove();
        } else {
            DISPLAYED_OWNER.set(previous);
        }
    }

    public static LivingEntity currentHolder() {
        return CURRENT_HOLDER.get();
    }

    public static UUID currentDisplayedOwner() {
        return DISPLAYED_OWNER.get();
    }

    public static int resolveStage(ItemStack stack) {
        int override = ChickGrowthSkin.stageOverride(stack);
        if (override >= 0) {
            return override;
        }
        UUID owner = DISPLAYED_OWNER.get();
        if (owner != null) {
            return HatClientState.chickStageOf(owner);
        }
        LivingEntity holder = CURRENT_HOLDER.get();
        if (holder != null) {
            HatDisplayPolicy.View view = HatAppearanceResolver.view(holder);
            return view.visible() ? HatClientState.chickStageOf(view.owner()) : 0;
        }
        var local = Minecraft.getInstance().player;
        return local == null ? 0 : HatClientState.chickStageOf(local.getUUID());
    }

    public static boolean render(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context, boolean left,
            PoseStack poses, MultiBufferSource buffers, int light, int overlay, BakedModel originalModel) {
        if (!ChickGrowthSkin.matches(stack)) {
            return false;
        }
        int stage = ChickGrowthSkin.clampStage(resolveStage(stack));
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(STAGES[stage]);
        if (model == null || CustomSkinRenderPipeline.client().isMissing(model)) {
            return false;
        }
        renderer.render(DRAW_STACK, context, left, poses, buffers, light, overlay, model);
        return true;
    }
}
