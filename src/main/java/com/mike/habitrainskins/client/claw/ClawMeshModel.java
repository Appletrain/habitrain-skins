package com.mike.habitrainskins.client.claw;

import com.google.gson.stream.JsonReader;
import com.habitrain.lottery.api.skin.client.asset.AssetBudgetHints;
import com.habitrain.lottery.api.skin.client.asset.LoadPriority;
import com.habitrain.lottery.api.skin.client.asset.ManagedSkinAsset;
import com.habitrain.lottery.api.skin.client.asset.PreparedAsset;
import com.habitrain.lottery.api.skin.client.asset.SkinAssetApi;
import com.habitrain.lottery.api.skin.client.asset.SkinAssetKey;
import com.habitrain.lottery.api.skin.client.asset.SkinBoundsProvider;
import com.mike.habitrainskins.EmeraldClawSkin;
import com.mike.habitrainskins.HabitrainSkinsMod;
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
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.Reader;
import java.util.Arrays;
import java.util.List;

/**
 * On-demand emerald claw mesh proxy &amp; streaming loader.
 *
 * <p>Eliminates startup JSON parsing and block-atlas residency; streams
 * {@code geometry/emerald_claw.json} and {@code textures/item/skins/knife/emerald_claw.png}
 * on background IO threads when needed.</p>
 */
public final class ClawMeshModel implements BakedModel, SkinBoundsProvider {
    private static final int FLOATS_PER_QUAD = 23;
    private static final ResourceLocation MODEL_ID = ResourceLocation.fromNamespaceAndPath(
            HabitrainSkinsMod.MOD_ID, "item/skins/knife/" + EmeraldClawSkin.SKIN_ID);
    private static final ResourceLocation TEXTURE_LOC = ResourceLocation.fromNamespaceAndPath(
            HabitrainSkinsMod.MOD_ID, "textures/item/skins/knife/" + EmeraldClawSkin.SKIN_ID + ".png");
    private static final ResourceLocation GPU_TEXTURE_ID = ResourceLocation.fromNamespaceAndPath(
            HabitrainSkinsMod.MOD_ID, "ondemand/knife/" + EmeraldClawSkin.SKIN_ID);
    private static final ThreadLocal<Vector3f> NORMAL_SCRATCH = ThreadLocal.withInitial(Vector3f::new);

    static final class ClawAsset implements ManagedSkinAsset {
        final float[] quadData;
        final int quadCount;
        final AABB bounds;
        final RenderType renderType;
        final long vramBytes;

        ClawAsset(float[] quadData, int quadCount, AABB bounds, RenderType renderType, long vramBytes) {
            this.quadData = quadData;
            this.quadCount = quadCount;
            this.bounds = bounds;
            this.renderType = renderType;
            this.vramBytes = vramBytes;
        }

        @Override public long estimatedVramBytes() { return vramBytes; }
        @Override public long estimatedHeapBytes() { return (long) quadData.length * 4L + 256L; }

        @Override
        public void unload(TextureManager textures) {
            if (textures != null) {
                try {
                    textures.release(GPU_TEXTURE_ID);
                } catch (Throwable ignored) { }
            }
        }
    }

    private static final class PreparedClaw implements PreparedAsset<ClawAsset> {
        final float[] quadData;
        final int quadCount;
        final AABB bounds;
        NativeImage image;
        final long uploadBytes;

        PreparedClaw(float[] quadData, int quadCount, AABB bounds, NativeImage image, long uploadBytes) {
            this.quadData = quadData;
            this.quadCount = quadCount;
            this.bounds = bounds;
            this.image = image;
            this.uploadBytes = uploadBytes;
        }

        @Override public long estimatedUploadBytes() { return uploadBytes; }

        @Override
        public ClawAsset commitOnRenderThread(TextureManager textures) {
            NativeImage img = image;
            image = null;
            DynamicTexture dyn = new DynamicTexture(img);
            dyn.setFilter(false, false);
            textures.register(GPU_TEXTURE_ID, dyn);
            return new ClawAsset(quadData, quadCount, bounds,
                    RenderType.entityCutoutNoCull(GPU_TEXTURE_ID), uploadBytes);
        }

        @Override
        public void close() {
            if (image != null) {
                image.close();
                image = null;
            }
        }
    }

    private final BakedModel base;

    private ClawMeshModel(BakedModel base) {
        this.base = base;
    }

    public static void register() {
        SkinAssetApi.registerLoader(
                HabitrainSkinsMod.MOD_ID,
                def -> EmeraldClawSkin.TYPE.equals(def.type()) && EmeraldClawSkin.SKIN_ID.equals(def.id()),
                ClawMeshModel::prepareAsync);

        ModelLoadingPlugin.register(context -> {
            context.addModels(MODEL_ID);
            context.modifyModelAfterBake().register(ModelModifier.WRAP_PHASE, (model, bake) -> {
                var id = bake.resourceId();
                if (model == null || id == null
                        || !id.getNamespace().equals(HabitrainSkinsMod.MOD_ID)
                        || !(id.getPath().equals("item/skins/knife/emerald_claw")
                        || id.getPath().equals("item/skins/knife/emerald_claw_in_hand"))) {
                    return model;
                }
                return new ClawMeshModel(model);
            });
        });
    }

    private static PreparedClaw prepareAsync(
            SkinAssetKey key, ResourceManager resources, AssetBudgetHints hints) throws IOException {
        float[] quadData = new float[256 * FLOATS_PER_QUAD];
        int quadCount = 0;
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f(), n = new Vector3f();

        try (Reader source = resources.openAsReader(ResourceLocation.fromNamespaceAndPath(
                HabitrainSkinsMod.MOD_ID, "geometry/emerald_claw.json"));
             JsonReader reader = new JsonReader(source)) {
            reader.beginObject();
            while (reader.hasNext()) {
                if ("quads".equals(reader.nextName())) {
                    reader.beginArray();
                    while (reader.hasNext()) {
                        if (quadCount * FLOATS_PER_QUAD >= quadData.length) {
                            quadData = Arrays.copyOf(quadData, quadData.length * 2);
                        }
                        int offset = quadCount * FLOATS_PER_QUAD;
                        boolean hasVerts = false;
                        reader.beginObject();
                        while (reader.hasNext()) {
                            if ("vertices".equals(reader.nextName())) {
                                hasVerts = true;
                                reader.beginArray();
                                for (int v = 0; v < 4; v++) {
                                    reader.beginArray();
                                    float x = (float) reader.nextDouble() / 16.0f;
                                    float y = (float) reader.nextDouble() / 16.0f;
                                    float z = (float) reader.nextDouble() / 16.0f;
                                    float u = (float) reader.nextDouble() / 16.0f;
                                    float vv = (float) reader.nextDouble() / 16.0f;
                                    while (reader.hasNext()) reader.skipValue();
                                    reader.endArray();
                                    int vo = offset + 3 + v * 5;
                                    quadData[vo] = x;
                                    quadData[vo + 1] = y;
                                    quadData[vo + 2] = z;
                                    quadData[vo + 3] = u;
                                    quadData[vo + 4] = vv;
                                    if (x < minX) minX = x; if (y < minY) minY = y; if (z < minZ) minZ = z;
                                    if (x > maxX) maxX = x; if (y > maxY) maxY = y; if (z > maxZ) maxZ = z;
                                }
                                reader.endArray();
                            } else {
                                reader.skipValue();
                            }
                        }
                        reader.endObject();
                        if (hasVerts) {
                            a.set(quadData[offset + 3], quadData[offset + 4], quadData[offset + 5]);
                            b.set(quadData[offset + 8], quadData[offset + 9], quadData[offset + 10]);
                            c.set(quadData[offset + 13], quadData[offset + 14], quadData[offset + 15]);
                            n.set(b).sub(a).cross(c.sub(a)).normalize();
                            quadData[offset] = n.x;
                            quadData[offset + 1] = n.y;
                            quadData[offset + 2] = n.z;
                            quadCount++;
                        }
                    }
                    reader.endArray();
                } else {
                    reader.skipValue();
                }
            }
            reader.endObject();
        }

        NativeImage img = SkinAssetApi.readAndScaleTexture(resources, TEXTURE_LOC, hints);
        long bytes = (long) img.getWidth() * img.getHeight() * 4L;
        AABB bounds = minX == Float.POSITIVE_INFINITY
                ? new AABB(0, 0, 0, 1, 1, 1)
                : new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        return new PreparedClaw(Arrays.copyOf(quadData, quadCount * FLOATS_PER_QUAD), quadCount, bounds, img, bytes);
    }

    public void renderStandalone(PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        ClawAsset asset = SkinAssetApi.getIfReady(EmeraldClawSkin.ENTRY, ClawAsset.class);
        if (asset == null) {
            SkinAssetApi.requestLoad(EmeraldClawSkin.ENTRY, LoadPriority.DYNAMIC);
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
        ClawAsset asset = SkinAssetApi.getIfReady(EmeraldClawSkin.ENTRY, ClawAsset.class);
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
