package com.mike.habitrainskins.client.back;

import com.google.gson.stream.JsonReader;
import com.habitrain.lottery.api.skin.client.asset.AssetBudgetHints;
import com.habitrain.lottery.api.skin.client.asset.LoadPriority;
import com.habitrain.lottery.api.skin.client.asset.ManagedSkinAsset;
import com.habitrain.lottery.api.skin.client.asset.PreparedAsset;
import com.habitrain.lottery.api.skin.client.asset.SkinAssetApi;
import com.habitrain.lottery.api.skin.client.asset.SkinAssetKey;
import com.habitrain.lottery.api.skin.client.asset.SkinBoundsProvider;
import com.mike.habitrainskins.AwpBackSkins;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * On-demand AWP back skin proxy &amp; streaming loader.
 *
 * <p>Zero geometry or 2048x2048 textures are loaded at startup; background IO threads stream
 * {@code geometry/back/<id>.json} via {@link JsonReader}, scale standalone PNGs via
 * {@link SkinAssetApi#readAndScaleTexture} (auto-downsampling 2048-&gt;1024 on low-spec JVMs),
 * and release standalone GPU textures cleanly when evicted.</p>
 */
public final class AwpBackModels implements BakedModel, SkinBoundsProvider {
    static final int FLOATS_PER_QUAD = 23;
    private static final ThreadLocal<Vector3f> NORMAL_SCRATCH = ThreadLocal.withInitial(Vector3f::new);

    /** Compact primitive buffer replacing ~30 MB of retained Gson AST nodes across 3 AWP meshes. */
    public record MeshData(ResourceLocation[] textures, byte[] materials, float[] quadData, int quadCount, AABB bounds) { }

    static final class AwpAsset implements ManagedSkinAsset {
        final MeshData mesh;
        final ResourceLocation[] gpuTextures;
        final RenderType[] renderTypes;
        final long vramBytes;
        final long heapBytes;

        AwpAsset(MeshData mesh, ResourceLocation[] gpuTextures, RenderType[] renderTypes, long vramBytes) {
            this.mesh = mesh;
            this.gpuTextures = gpuTextures;
            this.renderTypes = renderTypes;
            this.vramBytes = vramBytes;
            this.heapBytes = (long) mesh.quadData.length * 4L + mesh.materials.length + 512L;
        }

        @Override public long estimatedVramBytes() { return vramBytes; }
        @Override public long estimatedHeapBytes() { return heapBytes; }

        @Override
        public void unload(TextureManager textures) {
            if (textures == null) return;
            for (ResourceLocation gpuId : gpuTextures) {
                if (gpuId != null) {
                    try {
                        textures.release(gpuId);
                    } catch (Throwable ignored) { }
                }
            }
        }
    }

    private static final class PreparedAwp implements PreparedAsset<AwpAsset> {
        final String skinId;
        final MeshData mesh;
        final NativeImage[] images;
        final long uploadBytes;
        private boolean consumed;

        PreparedAwp(String skinId, MeshData mesh, NativeImage[] images, long uploadBytes) {
            this.skinId = skinId;
            this.mesh = mesh;
            this.images = images;
            this.uploadBytes = uploadBytes;
        }

        @Override public long estimatedUploadBytes() { return uploadBytes; }

        @Override
        public AwpAsset commitOnRenderThread(TextureManager textures) {
            consumed = true;
            ResourceLocation[] gpuIds = new ResourceLocation[images.length];
            RenderType[] types = new RenderType[images.length];
            long vram = 0L;
            for (int i = 0; i < images.length; i++) {
                NativeImage img = images[i];
                images[i] = null;
                if (img == null) continue;
                vram += (long) img.getWidth() * img.getHeight() * 4L;
                ResourceLocation gpuId = ResourceLocation.fromNamespaceAndPath(
                        HabitrainSkinsMod.MOD_ID, "ondemand/back/" + skinId + "/" + i);
                DynamicTexture dyn = new DynamicTexture(img);
                dyn.setFilter(false, false);
                textures.register(gpuId, dyn);
                gpuIds[i] = gpuId;
                types[i] = RenderType.entityCutoutNoCull(gpuId);
            }
            return new AwpAsset(mesh, gpuIds, types, vram);
        }

        @Override
        public void close() {
            if (consumed) return;
            consumed = true;
            for (int i = 0; i < images.length; i++) {
                if (images[i] != null) {
                    images[i].close();
                    images[i] = null;
                }
            }
        }
    }

    private final BakedModel base;
    private final String skinId;
    private final String skinEntry;

    private AwpBackModels(BakedModel base, String skinId) {
        this.base = base;
        this.skinId = skinId;
        this.skinEntry = "back/" + skinId;
    }

    public static void register() {
        SkinAssetApi.registerLoader(
                HabitrainSkinsMod.MOD_ID,
                def -> "back".equals(def.type()) && AwpBackSkins.IDS.contains(def.id()),
                AwpBackModels::prepareAsync);

        // Zero startup geometry parsing: only wrap the tiny empty display stub JSONs.
        ModelLoadingPlugin.register(context -> {
            for (String id : AwpBackSkins.IDS) {
                context.addModels(AwpBackSkins.model(id));
            }
            context.modifyModelAfterBake().register(ModelModifier.WRAP_PHASE, (model, bake) -> {
                var location = bake.resourceId();
                if (model == null || location == null
                        || !location.getNamespace().equals(HabitrainSkinsMod.MOD_ID)) return model;
                for (String id : AwpBackSkins.IDS) {
                    String path = AwpBackSkins.model(id).getPath();
                    if (location.getPath().equals(path) || location.getPath().equals(path + "_in_hand")) {
                        return new AwpBackModels(model, id);
                    }
                }
                return model;
            });
        });
    }

    private static PreparedAwp prepareAsync(
            SkinAssetKey key, ResourceManager resources, AssetBudgetHints hints) throws IOException {
        String id = key.definition().id();
        MeshData mesh;
        try (Reader reader = resources.openAsReader(ResourceLocation.fromNamespaceAndPath(
                HabitrainSkinsMod.MOD_ID, "geometry/back/" + id + ".json"))) {
            mesh = readMesh(reader);
        }
        NativeImage[] images = new NativeImage[mesh.textures.length];
        long bytes = 0L;
        try {
            for (int i = 0; i < mesh.textures.length; i++) {
                ResourceLocation fullPath = mesh.textures[i].withPath("textures/" + mesh.textures[i].getPath() + ".png");
                NativeImage img = SkinAssetApi.readAndScaleTexture(resources, fullPath, hints);
                images[i] = img;
                bytes += (long) img.getWidth() * img.getHeight() * 4L;
            }
            return new PreparedAwp(id, mesh, images, bytes);
        } catch (Throwable failure) {
            for (NativeImage img : images) {
                if (img != null) img.close();
            }
            if (failure instanceof IOException io) throw io;
            throw new IOException("Failed preparing AWP back skin " + id, failure);
        }
    }

    public static MeshData readMesh(Reader source) throws IOException {
        List<ResourceLocation> textures = new ArrayList<>(2);
        byte[] materials = new byte[512];
        float[] quadData = new float[512 * FLOATS_PER_QUAD];
        int quadCount = 0;
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;

        try (JsonReader reader = new JsonReader(source)) {
            reader.beginObject();
            while (reader.hasNext()) {
                switch (reader.nextName()) {
                    case "textures" -> {
                        reader.beginArray();
                        while (reader.hasNext()) {
                            textures.add(ResourceLocation.parse(reader.nextString()));
                        }
                        reader.endArray();
                    }
                    case "quads" -> {
                        reader.beginArray();
                        while (reader.hasNext()) {
                            if (quadCount == materials.length) {
                                int grown = materials.length * 2;
                                materials = Arrays.copyOf(materials, grown);
                                quadData = Arrays.copyOf(quadData, grown * FLOATS_PER_QUAD);
                            }
                            int baseOffset = quadCount * FLOATS_PER_QUAD;
                            int material = 0;
                            reader.beginObject();
                            while (reader.hasNext()) {
                                switch (reader.nextName()) {
                                    case "material" -> material = reader.nextInt();
                                    case "normal" -> {
                                        reader.beginArray();
                                        quadData[baseOffset] = (float) reader.nextDouble();
                                        quadData[baseOffset + 1] = (float) reader.nextDouble();
                                        quadData[baseOffset + 2] = (float) reader.nextDouble();
                                        reader.endArray();
                                    }
                                    case "vertices" -> {
                                        reader.beginArray();
                                        for (int v = 0; v < 4; v++) {
                                            reader.beginArray();
                                            int vOffset = baseOffset + 3 + v * 5;
                                            for (int c = 0; c < 5; c++) {
                                                quadData[vOffset + c] = (float) reader.nextDouble();
                                            }
                                            float vx = quadData[vOffset] / 16.0f;
                                            float vy = quadData[vOffset + 1] / 16.0f;
                                            float vz = quadData[vOffset + 2] / 16.0f;
                                            if (vx < minX) minX = vx;
                                            if (vy < minY) minY = vy;
                                            if (vz < minZ) minZ = vz;
                                            if (vx > maxX) maxX = vx;
                                            if (vy > maxY) maxY = vy;
                                            if (vz > maxZ) maxZ = vz;
                                            reader.endArray();
                                        }
                                        reader.endArray();
                                    }
                                    default -> reader.skipValue();
                                }
                            }
                            reader.endObject();
                            materials[quadCount] = (byte) material;
                            quadCount++;
                        }
                        reader.endArray();
                    }
                    default -> reader.skipValue();
                }
            }
            reader.endObject();
        }
        AABB bounds = minX == Float.POSITIVE_INFINITY
                ? new AABB(0, 0, 0, 1, 1, 1)
                : new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        return new MeshData(
                textures.toArray(ResourceLocation[]::new),
                Arrays.copyOf(materials, quadCount),
                Arrays.copyOf(quadData, quadCount * FLOATS_PER_QUAD),
                quadCount,
                bounds);
    }

    public void renderStandalone(PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        AwpAsset asset = SkinAssetApi.getIfReady(skinEntry, AwpAsset.class);
        if (asset == null) {
            SkinAssetApi.requestLoad(skinEntry, LoadPriority.DYNAMIC);
            return;
        }
        MeshData mesh = asset.mesh;
        if (mesh == null || mesh.quadCount == 0 || asset.renderTypes.length == 0) return;
        RenderType[] types = asset.renderTypes;
        PoseStack.Pose pose = poses.last();
        Matrix4f matrix = pose.pose();
        Vector3f normal = NORMAL_SCRATCH.get();
        float[] data = mesh.quadData;
        byte[] materials = mesh.materials;
        int quadCount = mesh.quadCount;
        int maxMat = types.length - 1;

        for (int mat = 0; mat < types.length; mat++) {
            RenderType rt = types[mat];
            if (rt == null) continue;
            VertexConsumer consumer = null;
            for (int q = 0; q < quadCount; q++) {
                int matIndex = Math.max(0, Math.min(maxMat, materials[q] & 0xFF));
                if (matIndex != mat) continue;
                if (consumer == null) {
                    consumer = buffers.getBuffer(rt);
                }
                int offset = q * FLOATS_PER_QUAD;
                pose.transformNormal(data[offset], data[offset + 1], data[offset + 2], normal);
                float nx = normal.x, ny = normal.y, nz = normal.z;
                for (int v = 0; v < 4; v++) {
                    int vOffset = offset + 3 + v * 5;
                    consumer.addVertex(matrix, data[vOffset] / 16.0f, data[vOffset + 1] / 16.0f, data[vOffset + 2] / 16.0f)
                            .setColor(-1)
                            .setUv(data[vOffset + 3], data[vOffset + 4])
                            .setOverlay(overlay)
                            .setLight(light)
                            .setNormal(nx, ny, nz);
                }
            }
        }
    }

    @Override
    public @Nullable AABB localBounds() {
        AwpAsset asset = SkinAssetApi.getIfReady(skinEntry, AwpAsset.class);
        return asset == null ? null : asset.mesh.bounds;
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
