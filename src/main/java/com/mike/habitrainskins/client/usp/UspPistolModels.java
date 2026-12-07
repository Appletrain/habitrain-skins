package com.mike.habitrainskins.client.usp;

import com.google.gson.JsonParser;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.client.pistol.ImportedPistol;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.renderer.LightTexture;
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
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Full arbitrary-rotation mesh in every item context; standalone GPU textures avoid block-atlas bloat. */
public final class UspPistolModels implements BakedModel {
    private static final int ACTION_CACHE_LIMIT = 32;
    private static final float ACTION_QUANTIZE_HZ = 60.0f;
    private static final int FLOATS_PER_QUAD = 23;
    private static final byte FLAG_ATTACHMENT = 1;
    private static final byte FLAG_ILLUMINATED = 2;
    private static final Map<ImportedPistol, RenderType> BODY_TYPES = new EnumMap<>(ImportedPistol.class);
    private static final Map<ImportedPistol, RenderType> ATTACHMENT_TYPES = new EnumMap<>(ImportedPistol.class);
    private static final ThreadLocal<Vector3f> NORMAL_SCRATCH = ThreadLocal.withInitial(Vector3f::new);

    private record ActionKey(String action, int quantizedTick) { }
    private record BakedPose(byte[] flags, float[] quadData, int quadCount) { }

    private static volatile Map<ImportedPistol, UspRig> loadedRigs = Map.of();
    private final ImportedPistol pistol;
    private final UspRig rig;
    private final BakedModel base;
    private final boolean inHand;
    private final Map<ActionKey, BakedPose> actionCache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ActionKey, BakedPose> eldest) {
            return size() > ACTION_CACHE_LIMIT;
        }
    };
    private volatile BakedPose idlePose;
    private volatile List<BakedQuad> idleBoundsQuads;

    private UspPistolModels(BakedModel base, UspRig rig, ImportedPistol pistol, boolean inHand) {
        this.base = base; this.rig = rig; this.pistol = pistol; this.inHand = inHand;
    }

    public static UspRig rig() { return rig(ImportedPistol.USP_S); }
    public static UspRig rig(ImportedPistol pistol) { return pistol == null ? null : loadedRigs.get(pistol); }

    public static void register() {
        PreparableModelLoadingPlugin.register((resources, executor) -> CompletableFuture.supplyAsync(() -> {
            Map<ImportedPistol, UspRig> rigs = new EnumMap<>(ImportedPistol.class);
            for (ImportedPistol pistol : ImportedPistol.values()) {
                try (var reader = resources.openAsReader(ResourceLocation.fromNamespaceAndPath(
                        HabitrainSkinsMod.MOD_ID, "geometry/" + pistol.id + ".json"))) {
                    rigs.put(pistol, new UspRig(JsonParser.parseReader(reader).getAsJsonObject()));
                } catch (Exception failure) {
                    HabitrainSkinsMod.LOGGER.error("Cannot load {} visual rig", pistol.id, failure);
                }
            }
            return Map.copyOf(rigs);
        }, executor), (rigs, context) -> {
            loadedRigs = rigs;
            context.modifyModelAfterBake().register(ModelModifier.WRAP_PHASE, (model, bake) -> {
                var id = bake.resourceId();
                if (model == null || id == null || !id.getNamespace().equals(HabitrainSkinsMod.MOD_ID))
                    return model;
                for (var pistol : ImportedPistol.values()) {
                    String path = "item/skins/revolver/" + pistol.id;
                    UspRig rig = rigs.get(pistol);
                    if (rig != null && (id.getPath().equals(path) || id.getPath().equals(path + "_in_hand")))
                        return new UspPistolModels(model, rig, pistol, id.getPath().endsWith("_in_hand"));
                }
                return model;
            });
        });
    }

    public void renderStandalone(PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        BakedPose baked = resolvePose();
        if (baked.quadCount == 0) return;
        PoseStack.Pose pose = poses.last();
        Matrix4f matrix = pose.pose();
        Vector3f normal = NORMAL_SCRATCH.get();
        float[] data = baked.quadData;
        byte[] flags = baked.flags;
        int quadCount = baked.quadCount;
        boolean hasAttachment = pistol.attachment != null;

        emitMaterialPass(buffers, bodyType(pistol), false, hasAttachment, pose, matrix, normal,
                data, flags, quadCount, light, overlay);
        if (hasAttachment) {
            emitMaterialPass(buffers, attachmentType(pistol), true, true, pose, matrix, normal,
                    data, flags, quadCount, light, overlay);
        }
    }

    private static void emitMaterialPass(
            MultiBufferSource buffers, RenderType renderType, boolean wantAttachment, boolean hasAttachment,
            PoseStack.Pose pose, Matrix4f matrix, Vector3f normal,
            float[] data, byte[] flags, int quadCount, int light, int overlay) {
        VertexConsumer consumer = null;
        for (int q = 0; q < quadCount; q++) {
            byte f = flags[q];
            boolean isAttachment = hasAttachment && (f & FLAG_ATTACHMENT) != 0;
            if (isAttachment != wantAttachment) continue;
            if (consumer == null) {
                consumer = buffers.getBuffer(renderType);
            }
            int offset = q * FLOATS_PER_QUAD;
            pose.transformNormal(data[offset], data[offset + 1], data[offset + 2], normal);
            float nx = normal.x, ny = normal.y, nz = normal.z;
            int quadLight = (f & FLAG_ILLUMINATED) != 0 ? LightTexture.FULL_BRIGHT : light;
            for (int v = 0; v < 4; v++) {
                int vOffset = offset + 3 + v * 5;
                consumer.addVertex(matrix, data[vOffset], data[vOffset + 1], data[vOffset + 2])
                        .setColor(-1)
                        .setUv(data[vOffset + 3], data[vOffset + 4])
                        .setOverlay(overlay)
                        .setLight(quadLight)
                        .setNormal(nx, ny, nz);
            }
        }
    }

    private static synchronized RenderType bodyType(ImportedPistol pistol) {
        return BODY_TYPES.computeIfAbsent(pistol, p -> RenderType.entityCutoutNoCull(p.texture));
    }

    private static synchronized RenderType attachmentType(ImportedPistol pistol) {
        return ATTACHMENT_TYPES.computeIfAbsent(pistol, p -> RenderType.entityCutoutNoCull(p.attachment));
    }

    private BakedPose resolvePose() {
        var owner = UspAnimation.owner();
        var rendered = UspAnimation.renderedStack();
        boolean activeMainHand = inHand && owner != null && (rendered.isEmpty()
                ? ImportedPistol.of(owner.getMainHandItem()) == pistol
                : owner.getMainHandItem() == rendered && ImportedPistol.of(rendered) == pistol);
        if (!activeMainHand) {
            return idlePose();
        }
        var frame = UspAnimation.frame(owner);
        // Third-person / world item quads ignore locomotion and casing flight; avoid per-frame rebaking on walk/run.
        if ("static_idle".equals(frame.action())) {
            return idlePose();
        }
        int quantized = Math.max(0, Math.round(frame.seconds() * ACTION_QUANTIZE_HZ));
        ActionKey key = new ActionKey(frame.action(), quantized);
        synchronized (actionCache) {
            BakedPose cached = actionCache.get(key);
            if (cached != null) return cached;
        }
        BakedPose baked = bakePose(frame.action(), quantized / ACTION_QUANTIZE_HZ);
        synchronized (actionCache) {
            actionCache.put(key, baked);
        }
        return baked;
    }

    private BakedPose idlePose() {
        BakedPose local = idlePose;
        if (local != null) return local;
        synchronized (this) {
            if (idlePose == null) idlePose = bakePose("static_idle", 0.0f);
            return idlePose;
        }
    }

    private BakedPose bakePose(String action, float seconds) {
        var pose = rig.pose(action, seconds, "", 0);
        Matrix4f displayBasis = rig.displayBasis();
        Matrix4f transform = new Matrix4f();
        Matrix3f normals = new Matrix3f();
        Vector3f normal = new Vector3f();
        Vector3f point = new Vector3f();
        byte[] flags = new byte[512];
        float[] quadData = new float[512 * FLOATS_PER_QUAD];
        int quadCount = 0;

        for (int i = 0; i < rig.bones().size(); i++) {
            var bone = rig.bones().get(i);
            if (!rig.visible(bone) || bone.faces().isEmpty()) continue;
            transform.set(displayBasis).mul(pose[i]);
            transform.normal(normals);
            byte boneFlags = 0;
            if (bone.material() == 1 && pistol.attachment != null) boneFlags |= FLAG_ATTACHMENT;
            if (bone.name().endsWith("_illuminated")) boneFlags |= FLAG_ILLUMINATED;
            for (var face : bone.faces()) {
                if (quadCount == flags.length) {
                    int grown = flags.length * 2;
                    flags = Arrays.copyOf(flags, grown);
                    quadData = Arrays.copyOf(quadData, grown * FLOATS_PER_QUAD);
                }
                normals.transform(normal.set(face.normal())).normalize();
                int offset = quadCount * FLOATS_PER_QUAD;
                quadData[offset] = normal.x;
                quadData[offset + 1] = normal.y;
                quadData[offset + 2] = normal.z;
                for (int v = 0; v < 4; v++) {
                    float[] source = face.vertices()[v];
                    transform.transformPosition(point.set(source[0], source[1], source[2])).mul(1.0f / 16.0f);
                    int vOffset = offset + 3 + v * 5;
                    quadData[vOffset] = point.x;
                    quadData[vOffset + 1] = point.y;
                    quadData[vOffset + 2] = point.z;
                    quadData[vOffset + 3] = source[3];
                    quadData[vOffset + 4] = source[4];
                }
                flags[quadCount] = boneFlags;
                quadCount++;
            }
        }
        return new BakedPose(
                Arrays.copyOf(flags, quadCount),
                Arrays.copyOf(quadData, quadCount * FLOATS_PER_QUAD),
                quadCount);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        if (side != null) return List.of();
        List<BakedQuad> local = idleBoundsQuads;
        if (local != null) return local;
        synchronized (this) {
            if (idleBoundsQuads == null) {
                BakedPose idle = idlePose();
                TextureAtlasSprite sprite = base.getParticleIcon();
                List<BakedQuad> built = new ArrayList<>(idle.quadCount);
                float[] data = idle.quadData;
                byte[] flags = idle.flags;
                for (int q = 0; q < idle.quadCount; q++) {
                    int offset = q * FLOATS_PER_QUAD;
                    float nx = data[offset], ny = data[offset + 1], nz = data[offset + 2];
                    int packed = (Math.round(nx * 127) & 255) | ((Math.round(ny * 127) & 255) << 8)
                            | ((Math.round(nz * 127) & 255) << 16);
                    int[] vertices = new int[32];
                    for (int v = 0; v < 4; v++) {
                        int vOffset = offset + 3 + v * 5;
                        vertices[v * 8] = Float.floatToRawIntBits(data[vOffset]);
                        vertices[v * 8 + 1] = Float.floatToRawIntBits(data[vOffset + 1]);
                        vertices[v * 8 + 2] = Float.floatToRawIntBits(data[vOffset + 2]);
                        vertices[v * 8 + 3] = -1;
                        vertices[v * 8 + 4] = Float.floatToRawIntBits(data[vOffset + 3]);
                        vertices[v * 8 + 5] = Float.floatToRawIntBits(data[vOffset + 4]);
                        vertices[v * 8 + 7] = packed;
                    }
                    boolean shade = (flags[q] & FLAG_ILLUMINATED) == 0;
                    built.add(new BakedQuad(vertices, -1, Direction.getNearest(nx, ny, nz), sprite, shade));
                }
                idleBoundsQuads = List.copyOf(built);
            }
            return idleBoundsQuads;
        }
    }

    @Override public boolean useAmbientOcclusion() { return false; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean usesBlockLight() { return base.usesBlockLight(); }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return base.getParticleIcon(); }
    @Override public ItemTransforms getTransforms() { return base.getTransforms(); }
    @Override public ItemOverrides getOverrides() { return base.getOverrides(); }
}
