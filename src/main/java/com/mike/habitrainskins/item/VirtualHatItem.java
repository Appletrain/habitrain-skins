package com.mike.habitrainskins.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 帽子皮肤底物物品的通用实现：一件「非盔甲」的可戴物品，只作外观载体。
 *
 * <h2>为什么必须是「非盔甲」的 {@link Equipable} 物品</h2>
 * <p>原版 {@code CustomHeadLayer} 对头顶槽位的处理分三类（1.21.1 字节码已核对）：</p>
 * <ul>
 *   <li>头颅类 {@code BlockItem} → 画成头颅模型；</li>
 *   <li><b>头盔类 {@code ArmorItem} 且槽位为 HEAD → 直接跳过</b>，交给 {@code HumanoidArmorLayer}
 *       用护甲贴图画（因此皮肤的物品模型永远不会出现在头上）；</li>
 *   <li>其它物品 → 走 {@code ItemInHandRenderer.renderItem(..., ItemDisplayContext.HEAD, ...)}，
 *       <b>这才会把皮肤的物品模型画到头顶</b>。</li>
 * </ul>
 * <p>所以本类<b>不能</b>继承 {@code ArmorItem}。用 {@link Equipable} 声明「可戴在头上」即可
 * 获得原版的右键穿戴、装备音效与 {@code HEAD} 槽位语义，同时把头顶渲染让给皮肤模型。</p>
 *
 * <p>底物本身没有任何数值（不加护甲、不加耐久），纯粹是外观载体；也刻意不提供合成配方，
 * 由管理员指令或邮件发放。每个帽子皮肤各有一件底物，用来决定衣柜的识别与预览底物。</p>
 */
public class VirtualHatItem extends Item implements Equipable {

    /** 物品提示的语言键（如 {@code item.habitrain_skins.traffic_cone.tooltip}）。 */
    private final String tooltipKey;

    public VirtualHatItem(Properties properties, String tooltipKey) {
        super(properties);
        this.tooltipKey = tooltipKey;
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public Holder<SoundEvent> getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_LEATHER;
    }

    /** 右键即穿戴（原版"交换装备槽"的语义，和 EMOJI_HELMET / 雕刻南瓜一致）。 */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return this.swapWithEquipmentSlot(this, level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(tooltipKey).withStyle(ChatFormatting.GRAY));
    }
}
