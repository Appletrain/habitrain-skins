package com.mike.habitrainskins.client.back;

import com.google.gson.stream.JsonReader;
import com.mike.habitrainskins.AwpBackSkins;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Atlas-backed static gun and scope mesh; the provider's FIXED transform mounts it on the torso. */
public final class AwpBackModels implements BakedModel {
    static final int FLOATS_PER_QUAD = 23;
    private static final ThreadLocal<Vector3f> NORMAL_SCRATCH = ThreadLocal.withInitial(Vector3f::new);

    /** Compact primitive buffer replacing ~30 MB of retained Gson AST nodes across 3 AWP meshes. */
    public record MeshData(ResourceLocation[] textures, byte[] materials, float[] quadData, int quadCount) { }

    private static final class QuadBank {
        private final MeshData mesh;
        private volatile RenderType[] renderTypes;
        private volatile List<BakedQuad> boundsQuads;

        QuadBank(MeshData mesh) {
            this.mesh = mesh;
        }

        RenderType[] renderTypes() {
            RenderType[] local = renderTypes;
            if (local != null) return local;
            synchronized (this) {
                if (renderTypes == null) {
                    ResourceLocation[] tex = mesh == null ? new ResourceLocation[0] : mesh.textures;
                    RenderType[] built = new RenderType[tex.length];
                    for (int i = 0; i < tex.length; i++) {
                        ResourceLocation fullPath = tex[i].withPath("textures/" + tex[i].getPath() + ".png");
                        built[i] = RenderType.entityCutoutNoCull(fullPath);
                    }
                    renderTypes = built;
                }
                return renderTypes;
            }
        }

        List<BakedQuad> quads(TextureAtlasSprite fallbackSprite) {
            List<BakedQuad> local = boundsQuads;
            if (local != null) return local;
            synchronized (this) {
                if (boundsQuads == null) {
                    boundsQuads = bakeBounds(mesh, fallbackSprite);
                }
                return boundsQuads;
            }
        }
    }

    private final BakedModel base;
    private final QuadBank bank;

    private AwpBackModels(BakedModel base, QuadBank bank) {
        this.base = base;
        this.bank = bank;
    }

    public static void register() {
        PreparableModelLoadingPlugin.register((resources, executor) -> CompletableFuture.supplyAsync(() -> {
            Map<String, MeshData> loaded = new HashMap<>();
            for (String id : AwpBackSkins.IDS) {
                try (var reader = resources.openAsReader(ResourceLocation.fromNamespaceAndPath(
                        HabitrainSkinsMod.MOD_ID, "geometry/back/" + id + ".json"))) {
                    loaded.put(id, readMesh(reader));
                } catch (Exception failure) {
                    HabitrainSkinsMod.LOGGER.error("Cannot load AWP back appearance {}", id, failure);
                }
            }
            return Map.copyOf(loaded);
        }, executor), (loaded, context) -> {
            Map<String, QuadBank> banks = new HashMap<>();
            for (var entry : loaded.entrySet()) {
                banks.put(entry.getKey(), new QuadBank(entry.getValue()));
            }
            context.modifyModelAfterBake().register(ModelModifier.WRAP_PHASE,
                    (model, bake) -> {
                        var location = bake.resourceId();
                        if (model == null || location == null
                                || !location.getNamespace().equals(HabitrainSkinsMod.MOD_ID)) return model;
                        for (String id : AwpBackSkins.IDS) {
                            String path = AwpBackSkins.model(id).getPath();
                            QuadBank bank = banks.get(id);
                            if (bank != null && (location.getPath().equals(path) || location.getPath().equals(path + "_in_hand")))
                                return new AwpBackModels(model, bank);
                        }
                        return model;
                    });
        });
    }

    public static MeshData readMesh(Reader source) throws IOException {
        List<ResourceLocation> textures = new ArrayList<>(2);
        byte[] materials = new byte[512];
        float[] quadData = new float[512 * FLOATS_PER_QUAD];
        int quadCount = 0;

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
        return new MeshData(
                textures.toArray(ResourceLocation[]::new),
                Arrays.copyOf(materials, quadCount),
                Arrays.copyOf(quadData, quadCount * FLOATS_PER_QUAD),
                quadCount);
    }

    public void renderStandalone(PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        MeshData mesh = bank.mesh;
        if (mesh == null || mesh.quadCount == 0 || mesh.textures.length == 0) return;
        RenderType[] types = bank.renderTypes();
        if (types.length == 0) return;
        PoseStack.Pose pose = poses.last();
        Matrix4f matrix = pose.pose();
        Vector3f normal = NORMAL_SCRATCH.get();
        float[] data = mesh.quadData;
        byte[] materials = mesh.materials;
        int quadCount = mesh.quadCount;
        int maxMat = types.length - 1;

        for (int mat = 0; mat < types.length; mat++) {
            VertexConsumer consumer = null;
            for (int q = 0; q < quadCount; q++) {
                int matIndex = Math.max(0, Math.min(maxMat, materials[q] & 0xFF));
                if (matIndex != mat) continue;
                if (consumer == null) {
                    consumer = buffers.getBuffer(types[mat]);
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

    private static List<BakedQuad> bakeBounds(MeshData mesh, TextureAtlasSprite sprite) {
        if (mesh == null || mesh.quadCount == 0) return List.of();
        List<BakedQuad> baked = new ArrayList<>(mesh.quadCount);
        float[] data = mesh.quadData;
        for (int q = 0; q < mesh.quadCount; q++) {
            int offset = q * FLOATS_PER_QUAD;
            float nx = data[offset], ny = data[offset + 1], nz = data[offset + 2];
            int packed = (Math.round(nx * 127) & 255) | ((Math.round(ny * 127) & 255) << 8)
                    | ((Math.round(nz * 127) & 255) << 16);
            int[] vertices = new int[32];
            for (int v = 0; v < 4; v++) {
                int vOffset = offset + 3 + v * 5;
                vertices[v * 8] = Float.floatToRawIntBits(data[vOffset] / 16.0f);
                vertices[v * 8 + 1] = Float.floatToRawIntBits(data[vOffset + 1] / 16.0f);
                vertices[v * 8 + 2] = Float.floatToRawIntBits(data[vOffset + 2] / 16.0f);
                vertices[v * 8 + 3] = -1;
                vertices[v * 8 + 4] = Float.floatToRawIntBits(data[vOffset + 3]);
                vertices[v * 8 + 5] = Float.floatToRawIntBits(data[vOffset + 4]);
                vertices[v * 8 + 7] = packed;
            }
            baked.add(new BakedQuad(vertices, -1, Direction.getNearest(nx, ny, nz), sprite, true));
        }
        return List.copyOf(baked);
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return side == null ? bank.quads(base.getParticleIcon()) : List.of();
    }
    @Override public boolean useAmbientOcclusion() { return false; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean usesBlockLight() { return base.usesBlockLight(); }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return base.getParticleIcon(); }
    @Override public ItemTransforms getTransforms() { return base.getTransforms(); }
    @Override public ItemOverrides getOverrides() { return base.getOverrides(); }
}
