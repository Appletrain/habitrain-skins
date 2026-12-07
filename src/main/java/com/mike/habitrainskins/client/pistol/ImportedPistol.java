package com.mike.habitrainskins.client.pistol;

import com.mike.habitrainskins.DeaglePistolSkin;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.HabitrainSkinsSounds;
import com.mike.habitrainskins.UspPistolSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Per-gun inputs for the shared renderer and animation runtime originally imported for USP-S. */
public enum ImportedPistol {
    USP_S(UspPistolSkin.SKIN_ID, HabitrainSkinsSounds.USP_SHOT_ID, HabitrainSkinsSounds.USP_SHOT_3P_ID,
            "usp_s_silencer", "muzzle_pos", 7.5f, .6f, "bullet_in_mag", 5, 2, 1),
    DEAGLE(DeaglePistolSkin.SKIN_ID, HabitrainSkinsSounds.DEAGLE_SHOT_ID, HabitrainSkinsSounds.DEAGLE_SHOT_3P_ID,
            null, "muzzle_flash", 0, 2.4f, "bullet", 8, 5, -.5f);

    public final String id, flashBone, casingBone;
    public final ResourceLocation shot, distantShot, texture, attachment;
    public final float flashOffset, flashSize, casingSpeed, casingRise, casingForward;

    ImportedPistol(String id, ResourceLocation shot, ResourceLocation distantShot, String attachment,
                   String flashBone, float flashOffset, float flashSize, String casingBone,
                   float casingSpeed, float casingRise, float casingForward) {
        this.id = id; this.shot = shot; this.distantShot = distantShot;
        this.texture = texture(id); this.attachment = attachment == null ? null : texture(attachment);
        this.flashBone = flashBone; this.flashOffset = flashOffset; this.flashSize = flashSize;
        this.casingBone = casingBone; this.casingSpeed = casingSpeed;
        this.casingRise = casingRise; this.casingForward = casingForward;
    }

    public static ImportedPistol of(ItemStack stack) {
        if (UspPistolSkin.matches(stack)) return USP_S;
        if (DeaglePistolSkin.matches(stack)) return DEAGLE;
        return null;
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID,
                "textures/item/skins/revolver/" + name + ".png");
    }
}
