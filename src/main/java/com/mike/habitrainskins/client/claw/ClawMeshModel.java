package com.mike.habitrainskins.client.claw;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mike.habitrainskins.HabitrainSkinsMod;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Static pixel cuboids baked once per resource reload, for every item context. */
public final class ClawMeshModel implements BakedModel {
    private final BakedModel base;
    private final List<BakedQuad> quads;

    public static void register() {
        PreparableModelLoadingPlugin.register((resources, executor) -> CompletableFuture.supplyAsync(() -> {
            try (var reader = resources.openAsReader(ResourceLocation.fromNamespaceAndPath(
                    HabitrainSkinsMod.MOD_ID, "geometry/emerald_claw.json"))) {
                return JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("quads");
            } catch (Exception failure) {
                HabitrainSkinsMod.LOGGER.error("Cannot load emerald claw mesh; using cuboid fallback", failure);
                return null;
            }
        }, executor), (mesh, context) -> context.modifyModelAfterBake().register(
                ModelModifier.WRAP_PHASE, (model, bake) -> {
                    var id = bake.resourceId();
                    if (model == null || mesh == null || id == null
                            || !id.getNamespace().equals(HabitrainSkinsMod.MOD_ID)
                            || !(id.getPath().equals("item/skins/knife/emerald_claw")
                            || id.getPath().equals("item/skins/knife/emerald_claw_in_hand"))) return model;
                    return new ClawMeshModel(model, mesh);
                }));
    }

    private ClawMeshModel(BakedModel base, JsonArray mesh) {
        this.base = base;
        var sprite = base.getParticleIcon();
        List<BakedQuad> baked = new ArrayList<>(mesh.size());
        Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f();
        for (var face : mesh) {
            var vertices = face.getAsJsonObject().getAsJsonArray("vertices");
            point(vertices, 0, a);
            point(vertices, 1, b);
            point(vertices, 2, c);
            Vector3f normal = b.sub(a).cross(c.sub(a)).normalize();
            int packedNormal = (Math.round(normal.x * 127) & 255)
                    | ((Math.round(normal.y * 127) & 255) << 8)
                    | ((Math.round(normal.z * 127) & 255) << 16);
            int[] data = new int[32];
            for (int i = 0; i < 4; i++) {
                var v = vertices.get(i).getAsJsonArray();
                for (int axis = 0; axis < 3; axis++)
                    data[i * 8 + axis] = Float.floatToRawIntBits(v.get(axis).getAsFloat() / 16);
                data[i * 8 + 3] = -1;
                data[i * 8 + 4] = Float.floatToRawIntBits(sprite.getU(v.get(3).getAsFloat() / 16));
                data[i * 8 + 5] = Float.floatToRawIntBits(sprite.getV(v.get(4).getAsFloat() / 16));
                data[i * 8 + 7] = packedNormal;
            }
            baked.add(new BakedQuad(data, -1, Direction.getNearest(normal.x, normal.y, normal.z), sprite, true));
        }
        this.quads = List.copyOf(baked);
    }

    private static void point(JsonArray vertices, int i, Vector3f dest) {
        var v = vertices.get(i).getAsJsonArray();
        dest.set(v.get(0).getAsFloat(), v.get(1).getAsFloat(), v.get(2).getAsFloat());
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return side == null ? quads : List.of();
    }
    @Override public boolean useAmbientOcclusion() { return false; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean usesBlockLight() { return base.usesBlockLight(); }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return base.getParticleIcon(); }
    @Override public ItemTransforms getTransforms() { return base.getTransforms(); }
    @Override public ItemOverrides getOverrides() { return base.getOverrides(); }
}
