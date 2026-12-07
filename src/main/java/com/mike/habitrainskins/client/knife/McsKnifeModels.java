package com.mike.habitrainskins.client.knife;

import com.google.gson.JsonParser;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.McsKnifeSkins;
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
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Full source meshes in wardrobe, inventory, third-person and dropped-item contexts. */
public final class McsKnifeModels implements BakedModel {
    private static volatile Map<String, McsKnifeRig> rigs = Map.of();
    private final BakedModel base;
    private final List<BakedQuad> quads;

    public static McsKnifeRig rig(String id) { return id == null ? null : rigs.get(id); }

    public static void register() {
        PreparableModelLoadingPlugin.register((resources, executor) -> CompletableFuture.supplyAsync(() -> {
            Map<String, McsKnifeRig> loaded = new HashMap<>();
            for (String id : McsKnifeSkins.IDS) {
                try (var reader = resources.openAsReader(ResourceLocation.fromNamespaceAndPath(
                        HabitrainSkinsMod.MOD_ID, "geometry/" + id + ".json"))) {
                    loaded.put(id, new McsKnifeRig(JsonParser.parseReader(reader).getAsJsonObject()));
                } catch (Exception failure) {
                    HabitrainSkinsMod.LOGGER.error("Cannot load MCS2 knife rig {}", id, failure);
                }
            }
            return Map.copyOf(loaded);
        }, executor), (loaded, context) -> {
            rigs = loaded;
            context.modifyModelAfterBake().register(ModelModifier.WRAP_PHASE, (model, bake) -> {
                var location = bake.resourceId();
                if (model == null || location == null || !location.getNamespace().equals(HabitrainSkinsMod.MOD_ID)) return model;
                for (String id : McsKnifeSkins.IDS) {
                    String path = "item/skins/knife/" + id;
                    if ((location.getPath().equals(path) || location.getPath().equals(path + "_in_hand"))
                            && loaded.containsKey(id)) return new McsKnifeModels(model, loaded.get(id));
                }
                return model;
            });
        });
    }

    private McsKnifeModels(BakedModel base, McsKnifeRig rig) {
        this.base = base;
        var pose = rig.pose(McsKnifeTimeline.Frame.IDLE);
        var sprite = base.getParticleIcon();
        Matrix4f itemBasis = rig.itemBasis();
        Matrix4f transform = new Matrix4f();
        Matrix3f normals = new Matrix3f();
        Vector3f normal = new Vector3f();
        Vector3f point = new Vector3f();
        List<BakedQuad> baked = new ArrayList<>();
        for (int i = 0; i < rig.source().bones().size(); i++) {
            var bone = rig.source().bones().get(i);
            if (bone.faces().isEmpty()) continue;
            transform.set(itemBasis).mul(pose[i]);
            transform.normal(normals);
            for (var face : bone.faces()) {
                normals.transform(normal.set(face.normal())).normalize();
                int packed = (Math.round(normal.x * 127) & 255) | ((Math.round(normal.y * 127) & 255) << 8)
                        | ((Math.round(normal.z * 127) & 255) << 16);
                int[] vertices = new int[32];
                for (int v = 0; v < 4; v++) {
                    float[] source = face.vertices()[v];
                    transform.transformPosition(point.set(source[0], source[1], source[2])).mul(1.0f / 16.0f);
                    vertices[v * 8] = Float.floatToRawIntBits(point.x);
                    vertices[v * 8 + 1] = Float.floatToRawIntBits(point.y);
                    vertices[v * 8 + 2] = Float.floatToRawIntBits(point.z);
                    vertices[v * 8 + 3] = -1;
                    vertices[v * 8 + 4] = Float.floatToRawIntBits(sprite.getU(source[3]));
                    vertices[v * 8 + 5] = Float.floatToRawIntBits(sprite.getV(source[4]));
                    vertices[v * 8 + 7] = packed;
                }
                baked.add(new BakedQuad(vertices, -1, Direction.getNearest(normal.x, normal.y, normal.z), sprite, true));
            }
        }
        quads = List.copyOf(baked);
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
