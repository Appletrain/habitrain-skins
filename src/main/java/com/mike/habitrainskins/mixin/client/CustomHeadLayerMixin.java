package com.mike.habitrainskins.mixin.client;

import com.mike.habitrainskins.client.spring.SpringHatRenderer;
import com.mike.habitrainskins.client.hat.HatAppearanceResolver;
import com.mike.habitrainskins.client.hat.HatRenderBuffers;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 把「戴着弹簧帽的实体」的头顶渲染换成带物理的实时弹簧。
 *
 * <h2>为什么挂在 {@code CustomHeadLayer} 上</h2>
 * <p>原版 1.21.1 的 {@code CustomHeadLayer#render} 对头顶槽位分三类处理（字节码已逐条核对）：</p>
 * <ol>
 *   <li>头颅类 {@code BlockItem} → 画头颅模型，提前 {@code goto} 到收尾；</li>
 *   <li><b>{@code ArmorItem} 且槽位为 HEAD → {@code if_acmpeq} 直接跳到收尾</b>（交给护甲层）；</li>
 *   <li>其余物品 → {@code ItemInHandRenderer.renderItem(entity, stack, ItemDisplayContext.HEAD, false, poseStack, buffer, packedLight)}。</li>
 * </ol>
 * <p>弹簧帽底物 {@code habitrain_skins:spring_hat} 是「非盔甲的 Equipable 物品」，所以走的是第 3 条 ——
 * 这是“真实佩戴底物物品”时的原版路径；仅在衣柜装备皮肤而未佩戴底物时，
 * {@code HatPlayerLayer} 会从服务器同步状态走独立玩家层。</p>
 *
 * <h2>为什么用 {@code @WrapOperation} 而不是 {@code @Inject(cancellable)}</h2>
 * <p>这段代码在 {@code pushPose()} 与 {@code popPose()} 之间：如果在 {@code render} 头部
 * {@code ci.cancel()}，会连同 {@code popPose()} 一起跳过，把 PoseStack 弄脏（后续所有渲染都会错位）。
 * {@code @WrapOperation} 只替换<b>那一次方法调用</b>，姿态栈的成对操作原样保留；
 * 不归我们管的堆叠则原样调用 {@code original.call(...)}，行为与未装本模组完全一致。</p>
 *
 * <h2>兜底</h2>
 * <p>先统一解析真实帽子的显示拥有者与观察者可见性。应隐藏时吞掉本次物品调用，
 * 保留外层姿态栈配对；婴儿或非弹簧帽可继续走静态模型。
 * 万一本 mixin 因为 Minecraft 版本差异注不进去（{@code habitrain_skins.client.mixins.json} 里
 * {@code required=false}），服装仍会由原版按物品模型的 {@code display.head} 画成
 * "一圈不动的弹簧" —— 属于可接受的降级，日志里会有对应警告。</p>
 */
@Mixin(CustomHeadLayer.class)
public abstract class CustomHeadLayerMixin {

    @WrapOperation(
            method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem("
                            + "Lnet/minecraft/world/entity/LivingEntity;"
                            + "Lnet/minecraft/world/item/ItemStack;"
                            + "Lnet/minecraft/world/item/ItemDisplayContext;Z"
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void habitrain_skins$renderSpringHat(ItemInHandRenderer renderer, LivingEntity entity, ItemStack stack,
            ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light,
            Operation<Void> original) {
        if (!HatAppearanceResolver.managedHat(stack)) {
            original.call(renderer, entity, stack, context, leftHand, pose, buffers, light);
            return;
        }
        var view = HatAppearanceResolver.view(entity);
        ItemStack displayed = HatAppearanceResolver.physicalStack(entity, stack, view);
        if (displayed.isEmpty()) return;
        // head.translateAndRotate / translateToHead already applied the player's scale.
        if (SpringHatRenderer.tryRender(entity, displayed, pose, buffers, light, view)) {
            return;
        }
        MultiBufferSource displayedBuffers = HatAppearanceResolver.managedHat(displayed)
                ? HatRenderBuffers.item(buffers, view.opacity()) : buffers;
        original.call(renderer, entity, displayed, context, leftHand, pose, displayedBuffers, light);
    }
}
