package com.mike.habitrainskins.effect;

import com.mike.habitrainskins.BaguetteSkin;
import com.mike.habitrainskins.HabitrainSkinsMod;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Only server-confirmed contact advances wear. No C2S cosmetic hit claims. */
public final class BaguetteEffects {
    public static final SimpleParticleType CRUMB = FabricParticleTypes.simple();
    private static final Map<UUID, Long> LAST_HIT = new HashMap<>();
    private BaguetteEffects() { }

    public static void register() {
        Registry.register(BuiltInRegistries.PARTICLE_TYPE,
                ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "bread_crumb"), CRUMB);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((target, source, base, damage, blocked) -> {
            if (damage > 0 || blocked) vanillaHit(target, source);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(BaguetteEffects::vanillaHit);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LAST_HIT.clear());
    }

    private static void vanillaHit(LivingEntity target, DamageSource source) {
        if (target instanceof Player victim && source.is(DamageTypes.PLAYER_ATTACK)
                && source.getDirectEntity() == source.getEntity() && source.getEntity() instanceof Player attacker) {
            hit(attacker, victim);
        }
    }

    public static boolean isBatReason(ResourceLocation reason) {
        return reason != null && "bat_hit".equals(reason.getPath())
                && ("starrailexpress".equals(reason.getNamespace()) || "trainmurdermystery".equals(reason.getNamespace())
                || "wathe".equals(reason.getNamespace()));
    }

    public static void hit(Player attacker, Player victim) {
        if (!(attacker instanceof ServerPlayer player) || victim == null || attacker == victim
                || attacker.isSpectator() || victim.isSpectator() || victim.isCreative()
                || player.level() != victim.level()) return;
        ItemStack stack = player.getMainHandItem();
        if (!BaguetteSkin.matches(stack)) return;
        long tick = player.serverLevel().getGameTime();
        UUID attackerId = player.getUUID();
        // A single contact may enter both the SRE and vanilla paths; never count it twice.
        if (LAST_HIT.getOrDefault(attackerId, Long.MIN_VALUE) == tick) return;
        LAST_HIT.values().removeIf(recorded -> recorded != tick);
        LAST_HIT.put(attackerId, tick);
        BaguetteSkin.chip(stack);
        player.getInventory().setChanged();
        player.serverLevel().sendParticles(CRUMB, victim.getX(), victim.getY() + victim.getBbHeight() * .65,
                victim.getZ(), 10, .16, .2, .16, .12);
    }
}
