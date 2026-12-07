package com.mike.habitrainskins.effect;

import com.habitrain.lottery.api.skin.SkinImpactContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * 「黑洞手雷」的命中特效（服务端）。
 *
 * <p>皮肤特效 API 的契约是：**注册了撞击处理器的皮肤，其手雷爆炸时原版爆炸粒子
 * （大爆炸 + 烟雾 + 碎片）会被抑制**，视觉完全交给这里。伤害、击杀判定、击杀收益、
 * 冷却和原版爆炸音效都不受影响，因此这段代码只做两件事：</p>
 *
 * <ol>
 *   <li>播两层“引力塌缩”音效（都用原版音效，符合原版听感）；</li>
 *   <li>在爆点发一个 {@link BlackHoleParticles#BLACK_HOLE_CORE} ——
 *       它只发 <b>一个</b> 粒子，剩下的吸积盘、冲击环、火花全部由这个“导演”
 *       在各自客户端本地生成。这样动画不受网络抖动影响，也几乎不占带宽。</li>
 * </ol>
 *
 * <p>第三层音效（释放/塌缩）通过 {@link SkinImpactContext#schedule(int, Runnable)}
 * 排在 30 tick 之后，与粒子的时间轴对齐，而不需要自己维护 ticker。</p>
 */
public final class BlackHoleImpact {

    private BlackHoleImpact() {
    }

    public static void onImpact(SkinImpactContext context) {
        ServerLevel level = context.level();
        Vec3 pos = context.position();

        // ① 塌缩：低沉的传送门启动 + 重生锚排空（都是原版音效，音高下调做出“深渊感”）
        level.playSound(null, pos.x, pos.y, pos.z,
                SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 1.1F, 0.55F);
        level.playSound(null, pos.x, pos.y, pos.z,
                SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 0.9F, 0.6F);

        // ② 视觉：唯一一个“导演”粒子。y 稍微抬高，避免一半埋进地面。
        level.sendParticles(BlackHoleParticles.BLACK_HOLE_CORE,
                pos.x, pos.y + 0.35D, pos.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);

        // ③ 释放：与客户端粒子的时间轴共用同一个常量，避免两边漂移
        context.schedule(BlackHoleParticles.RELEASE_DELAY_TICKS, () -> level.playSound(null, pos.x, pos.y, pos.z,
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.55F, 1.25F));
    }
}
