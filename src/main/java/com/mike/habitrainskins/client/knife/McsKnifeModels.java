package com.mike.habitrainskins.client.knife;

import com.habitrain.lottery.api.skin.client.asset.AssetBudgetHints;
import com.habitrain.lottery.api.skin.client.asset.LoadPriority;
import com.habitrain.lottery.api.skin.client.asset.ManagedSkinAsset;
import com.habitrain.lottery.api.skin.client.asset.PreparedAsset;
import com.habitrain.lottery.api.skin.client.asset.SkinAssetApi;
import com.habitrain.lottery.api.skin.client.asset.SkinAssetKey;
import com.habitrain.lottery.api.skin.client.asset.SkinBoundsProvider;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.McsKnifeSkins;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.Reader;
import java.util.Arrays;
import java.util.List;

/**
 * On-demand MCS2 knife skin proxy &amp; streaming loader ({@code t_knife} / {@code ct_knife}).
 *
 * <p>Eliminates startup rig JSON parsing and block-atlas texture residency; streams geometry and
 * standalone PNG textures on background IO threads when needed.</p>
 */
public final class McsKnifeModels implements BakedModel, SkinBoundsProvider {
    private static final int FLOATS_PER_QUAD = 23;
    private static final ThreadLocal<Vector3f> NORMAL_SCRATCH = ThreadLocal.withInitial(Vector3f::new);

    static final class KnifeAsset implements ManagedSkinAsset {
        final String skinId;
        final McsKnifeRig rig;
        final float[] quadData;
        final int quadCount;
        final AABB bounds;
        final ResourceLocation gpuTexId;
        final RenderType renderType;
        final long vramBytes;
        final long heapBytes;

        KnifeAsset(String skinId, McsKnifeRig rig, float[] quadData, int quadCount, AABB bounds,
                   ResourceLocation gpuTexId, long vramBytes) {
            this.skinId = skinId;
            this.rig = rig;
            this.quadData = quadData;
            this.quadCount = quadCount;
            this.bounds = bounds;
            this.gpuTexId = gpuTexId;
            this.renderType = RenderType.entityCutoutNoCull(gpuTexId);
            this.vramBytes = vramBytes;
            this.heapBytes = (long) quadData.length * 4L + 128L * 1024L;
        }

        @Override public long estimatedVramBytes() { return vramBytes; }
        @Override public long estimatedHeapBytes() { return heapBytes; }

        @Override
        public void unload(TextureManager textures) {
            if (textures != null) {
                try { textures.release(gpuTexId); } catch (Throwable ignored) { }
            }
        }
    }

    private static final class PreparedKnife implements PreparedAsset<KnifeAsset> {
        final String skinId;
        final McsKnifeRig rig;
        final float[] quadData;
        final int quadCount;
        final AABB bounds;
        NativeImage image;
        final long uploadBytes;

        PreparedKnife(String skinId, McsKnifeRig rig, float[] quadData, int quadCount,
                      AABB bounds, NativeImage image, long uploadBytes) {
            this.skinId = skinId;
            this.rig = rig;
            this.quadData = quadData;
            this.quadCount = quadCount;
            this.bounds = bounds;
            this.image = image;
            this.uploadBytes = uploadBytes;
        }

        @Override public long estimatedUploadBytes() { return uploadBytes; }

        @Override
        public KnifeAsset commitOnRenderThread(TextureManager textures) {
            NativeImage img = image;
            image = null;
            ResourceLocation gpuId = ResourceLocation.fromNamespaceAndPath(
                    HabitrainSkinsMod.MOD_ID, "ondemand/knife/" + skinId);
            DynamicTexture dyn = new DynamicTexture(img);
            dyn.setFilter(false, false);
            textures.register(gpuId, dyn);
            return new KnifeAsset(skinId, rig, quadData, quadCount, bounds, gpuId, uploadBytes);
        }

        @Override
        public void close() {
            if (image != null) { image.close(); image = null; }
        }
    }

    private final BakedModel base;
    private final String skinEntry;

    private McsKnifeModels(BakedModel base, String skinId) {
        this.base = base;
        this.skinEntry = "knife/" + skinId;
    }

    public static @Nullable McsKnifeRig rig(@Nullable String id) {
        if (id == null) return null;
        String entry = "knife/" + id;
        KnifeAsset asset = SkinAssetApi.getIfReady(entry, KnifeAsset.class);
        if (asset == null) {
            SkinAssetApi.requestLoad(entry, LoadPriority.DYNAMIC);
            return null;
        }
        return asset.rig;
    }

    static @Nullable RenderType activeRenderType(@Nullable String id) {
        if (id == null) return null;
        KnifeAsset asset = SkinAssetApi.getIfReady("knife/" + id, KnifeAsset.class);
        return asset == null ? null : asset.renderType;
    }

    public static void register() {
        SkinAssetApi.registerLoader(
                HabitrainSkinsMod.MOD_ID,
                def -> "knife".equals(def.type()) && McsKnifeSkins.IDS.contains(def.id()),
                McsKnifeModels::prepareAsync);

        ModelLoadingPlugin.register(context -> {
            for (String id : McsKnifeSkins.IDS) {
                context.addModels(
                        ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "item/skins/knife/" + id),
                        ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "item/skins/knife/" + id + "_in_hand"));
            }
            context.modifyModelAfterBake().register(ModelModifier.WRAP_PHASE, (model, bake) -> {
                var location = bake.resourceId();
                if (model == null || location == null || !location.getNamespace().equals(HabitrainSkinsMod.MOD_ID)) return model;
                for (String id : McsKnifeSkins.IDS) {
                    String path = "item/skins/knife/" + id;
                    if (location.getPath().equals(path) || location.getPath().equals(path + "_in_hand")) {
                        return new McsKnifeModels(model, id);
                    }
                }
                return model;
            });
        });
    }

    private static PreparedKnife prepareAsync(
            SkinAssetKey key, ResourceManager resources, AssetBudgetHints hints) throws IOException {
        String id = key.definition().id();
        McsKnifeRig rig;
        try (Reader reader = resources.openAsReader(ResourceLocation.fromNamespaceAndPath(
                HabitrainSkinsMod.MOD_ID, "geometry/" + id + ".json"))) {
            rig = McsKnifeRig.readStreaming(reader);
        }
        var pose = rig.pose(McsKnifeTimeline.Frame.IDLE);
        Matrix4f itemBasis = rig.itemBasis();
        Matrix4f transform = new Matrix4f();
        Matrix3f normals = new Matrix3f();
        Vector3f normal = new Vector3f();
        Vector3f point = new Vector3f();
        float[] quadData = new float[256 * FLOATS_PER_QUAD];
        int quadCount = 0;
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;

        for (int i = 0; i < rig.source().bones().size(); i++) {
            var bone = rig.source().bones().get(i);
            if (bone.faces().isEmpty()) continue;
            transform.set(itemBasis).mul(pose[i]);
            transform.normal(normals);
            for (var face : bone.faces()) {
                if (quadCount * FLOATS_PER_QUAD >= quadData.length) {
                    quadData = Arrays.copyOf(quadData, quadData.length * 2);
                }
                normals.transform(normal.set(face.normal())).normalize();
                int offset = quadCount * FLOATS_PER_QUAD;
                quadData[offset] = normal.x;
                quadData[offset + 1] = normal.y;
                quadData[offset + 2] = normal.z;
                for (int v = 0; v < 4; v++) {
                    float[] source = face.vertices()[v];
                    transform.transformPosition(point.set(source[0], source[1], source[2])).mul(1.0f / 16.0f);
                    int vo = offset + 3 + v * 5;
                    quadData[vo] = point.x;
                    quadData[vo + 1] = point.y;
                    quadData[vo + 2] = point.z;
                    quadData[vo + 3] = source[3];
                    quadData[vo + 4] = source[4];
                    if (point.x < minX) minX = point.x; if (point.y < minY) minY = point.y; if (point.z < minZ) minZ = point.z;
                    if (point.x > maxX) maxX = point.x; if (point.y > maxY) maxY = point.y; if (point.z > maxZ) maxZ = point.z;
                }
                quadCount++;
            }
        }
        ResourceLocation texLoc = ResourceLocation.fromNamespaceAndPath(
                HabitrainSkinsMod.MOD_ID, "textures/item/skins/knife/" + id + ".png");
        NativeImage image = SkinAssetApi.readAndScaleTexture(resources, texLoc, hints);
        long bytes = (long) image.getWidth() * image.getHeight() * 4L;
        AABB bounds = minX == Float.POSITIVE_INFINITY
                ? new AABB(0, 0, 0, 1, 1, 1)
                : new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        return new PreparedKnife(id, rig, Arrays.copyOf(quadData, quadCount * FLOATS_PER_QUAD),
                quadCount, bounds, image, bytes);
    }

    public void renderStandalone(PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        KnifeAsset asset = SkinAssetApi.getIfReady(skinEntry, KnifeAsset.class);
        if (asset == null) {
            SkinAssetApi.requestLoad(skinEntry, LoadPriority.DYNAMIC);
            return;
        }
        if (asset.quadCount == 0) return;
        PoseStack.Pose pose = poses.last();
        Matrix4f matrix = pose.pose();
        Vector3f normal = NORMAL_SCRATCH.get();
        VertexConsumer consumer = buffers.getBuffer(asset.renderType);
        float[] data = asset.quadData;
        for (int q = 0; q < asset.quadCount; q++) {
            int offset = q * FLOATS_PER_QUAD;
            pose.transformNormal(data[offset], data[offset + 1], data[offset + 2], normal);
            float nx = normal.x, ny = normal.y, nz = normal.z;
            for (int v = 0; v < 4; v++) {
                int vo = offset + 3 + v * 5;
                consumer.addVertex(matrix, data[vo], data[vo + 1], data[vo + 2])
                        .setColor(-1)
                        .setUv(data[vo + 3], data[vo + 4])
                        .setOverlay(overlay)
                        .setLight(light)
                        .setNormal(nx, ny, nz);
            }
        }
    }

    @Override
    public @Nullable AABB localBounds() {
        KnifeAsset asset = SkinAssetApi.getIfReady(skinEntry, KnifeAsset.class);
        return asset == null ? null : asset.bounds;
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) { return List.of(); }
    @Override public boolean useAmbientOcclusion() { return false; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean usesBlockLight() { return base.usesBlockLight(); }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return base.getParticleIcon(); }
    @Override public ItemTransforms getTransforms() { return base.getTransforms(); }
    @Override public ItemOverrides getOverrides() { return base.getOverrides(); }
}
