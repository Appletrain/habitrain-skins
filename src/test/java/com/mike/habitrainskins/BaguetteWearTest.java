package com.mike.habitrainskins;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BaguetteWearTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void repeatedHitsSaturateWithoutConsumingOrDamagingWeapon() {
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        stack.setDamageValue(7);
        CompoundTag extra = new CompoundTag(); extra.putString("another_mod", "preserve me");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(extra));
        var attributes = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        for (int hit = 1; hit <= 100; hit++) {
            assertEquals(Math.min(5, hit), BaguetteSkin.chip(stack));
            assertEquals(1, stack.getCount());
            assertEquals(7, stack.getDamageValue());
            assertEquals(attributes, stack.get(DataComponents.ATTRIBUTE_MODIFIERS));
            assertEquals("preserve me", stack.get(DataComponents.CUSTOM_DATA).copyTag().getString("another_mod"));
        }
        assertFalse(stack.isEmpty());
        assertEquals(5, BaguetteSkin.stage(stack.copy()));
        assertEquals(0, BaguetteSkin.stage(new ItemStack(Items.IRON_SWORD)));
    }

    @Test void invalidSavedStagesCannotIndexOutsideModels() {
        ItemStack stack = new ItemStack(Items.STICK);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(BaguetteSkin.WEAR_KEY, Integer.MAX_VALUE));
        assertEquals(5, BaguetteSkin.stage(stack));
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(BaguetteSkin.WEAR_KEY, -99));
        assertEquals(0, BaguetteSkin.stage(stack));
    }
}
