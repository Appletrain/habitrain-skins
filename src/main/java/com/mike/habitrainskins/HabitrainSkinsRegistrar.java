package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinCardText;
import com.habitrain.lottery.api.skin.SkinEffects;
import com.habitrain.lottery.api.skin.SkinRegistrar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Declarative skin registration entrypoint invoked identically on client and server
 * via {@code habitrain_lottery_skins}.
 */
public final class HabitrainSkinsRegistrar implements SkinRegistrar {

    public static final String MOD_ID = "habitrain_skins";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID + "/skins");

    @Override
    public void registerSkins() {
        BlackHoleGrenadeSkin.register();
        SpringHatSkin.register();
        TrafficConeSkin.register();
        NewbieSignSkin.register();
        ChickGrowthSkin.register();
        DeaglePistolSkin.register();
        UspPistolSkin.register();
        McsKnifeSkins.register();
        AstralWandSkin.register();
        EmeraldClawSkin.register();
        BaguetteSkin.register();
        ElytraBackSkin.register();
        AwpBackSkins.register();
        ImportedSkins.register();

        StaticSkinSpecs.registerAuthorForBatch(McsKnifeSkins.TYPE, McsKnifeSkins.IDS, StaticSkinSpecs.MCS2_AUTHOR);
        SkinCardText.register(UspPistolSkin.TYPE, UspPistolSkin.SKIN_ID, StaticSkinSpecs.MCS2_AUTHOR);
        SkinCardText.register(DeaglePistolSkin.TYPE, DeaglePistolSkin.SKIN_ID, StaticSkinSpecs.MCS2_AUTHOR);
        StaticSkinSpecs.registerAuthorForBatch(AwpBackSkins.TYPE, AwpBackSkins.IDS, StaticSkinSpecs.MCS2_AUTHOR);

        LOGGER.info("[{}] 皮肤注册完成：皮肤 API v{} + 特效 API v{}，本模组 {} 个皮肤，全局已注册 {} 个",
                MOD_ID, HabiSkinApi.API_VERSION, SkinEffects.API_VERSION,
                HabitrainSkinsRegistry.ownCount(), HabiSkinApi.size());
    }
}
