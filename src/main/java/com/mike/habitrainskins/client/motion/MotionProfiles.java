package com.mike.habitrainskins.client.motion;

import com.google.gson.JsonParser;
import com.mike.habitrainskins.HabitrainSkinsMod;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** Runtime and workbench read the same optional motion resources. */
public final class MotionProfiles {
    private static volatile Map<String, MotionProfile> profiles = Map.of();
    private static final AtomicInteger REVISION = new AtomicInteger();

    private MotionProfiles() { }

    public static int revision() {
        return REVISION.get();
    }

    public static boolean hasTrack(String skin, String track) {
        MotionProfile profile = profiles.get(skin);
        return profile != null && profile.hasTrack(track);
    }

    public static float[] sample(String skin, String track, float tick, float[] fallback) {
        MotionProfile profile = profiles.get(skin);
        return profile == null ? fallback : profile.sample(track, tick, fallback);
    }
    public static void register() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public ResourceLocation getFabricId() {
                return ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "motion_profiles");
            }
            @Override public void onResourceManagerReload(ResourceManager manager) {
                Map<String, MotionProfile> next = new HashMap<>();
                for (String skin : new String[]{"emerald_claw", "astral_wand"}) {
                    var id = ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "motion/" + skin + ".json");
                    if (manager.getResource(id).isEmpty()) continue;
                    try (var reader = manager.openAsReader(id)) {
                        next.put(skin, MotionProfile.parse(JsonParser.parseReader(reader).getAsJsonObject(),
                                skin.equals("emerald_claw") ? 18 : 15));
                    } catch (Exception error) {
                        if (profiles.containsKey(skin)) next.put(skin, profiles.get(skin));
                        HabitrainSkinsMod.LOGGER.error("Invalid motion profile {}; keeping last usable pose", id, error);
                    }
                }
                profiles = Map.copyOf(next);
                REVISION.incrementAndGet();
            }
        });
    }
}
