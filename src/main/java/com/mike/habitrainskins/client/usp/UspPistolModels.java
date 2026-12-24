package com.mike.habitrainskins.client.usp;

import com.habitrain.lottery.api.skin.client.asset.AssetBudgetHints;
import com.habitrain.lottery.api.skin.client.asset.LoadPriority;
import com.habitrain.lottery.api.skin.client.asset.ManagedSkinAsset;
import com.habitrain.lottery.api.skin.client.asset.PreparedAsset;
import com.habitrain.lottery.api.skin.client.asset.SkinAssetApi;
import com.habitrain.lottery.api.skin.client.asset.SkinAssetKey;
import com.habitrain.lottery.api.skin.client.asset.SkinBoundsProvider;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.client.pistol.ImportedPistol;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.client.renderer.LightTexture;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * On-demand arbitrary-rotation pistol skin proxy &amp; streaming loader ({@code usp_s} / {@code deagle}).
 *
 * <p>Zero startup rig JSON parsing or 2048x2048 texture uploads; background IO threads stream
 * {@code geometry/<id>.json} via {@link UspRig#readStreaming}, scale standalone PNGs via
 * {@link SkinAssetApi#readAndScaleTexture}, and release standalone GPU textures &amp; pose caches on unload.</p>
 */
public final class UspPistolModels implements BakedModel, SkinBoundsProvider {
    private static final int ACTION_CACHE_LIMIT = 32;
    private static final float ACTION_QUANTIZE_HZ = 60.0f;
    private static final int FLOATS_PER_QUAD = 23;
    private static final byte FLAG_ATTACHMENT = 1;
    private static final byte FLAG_ILLUMINATED = 2;
    private static final ThreadLocal<Vector3f> NORMAL_SCRATCH = ThreadLocal.withInitial(Vector3f::new);

    private record ActionKey(String action, int quantizedTick) { }
    private record BakedPose(byte[] flags, float[] quadData, int quadCount, AABB bounds) { }

    static final class UspAsset implements ManagedSkinAsset {
        final ImportedPistol pistol;
        final UspRig rig;
        final BakedPose idlePose;
        final ResourceLocation bodyGpuId;
        final @Nullable ResourceLocation attachmentGpuId;
        final RenderType bodyRenderType;
        final @Nullable RenderType attachmentRenderType;
        final long vramBytes;
        final long heapBytes;

        UspAsset(ImportedPistol pistol, UspRig rig, BakedPose idlePose,
                 ResourceLocation bodyGpuId, @Nullable ResourceLocation attachmentGpuId,
                 long vramBytes) {
            this.pistol = pistol;
            this.rig = rig;
            this.idlePose = idlePose;
            this.bodyGpuId = bodyGpuId;
            this.attachmentGpuId = attachmentGpuId;
            this.bodyRenderType = RenderType.entityCutoutNoCull(bodyGpuId);
            this.attachmentRenderType = attachmentGpuId == null ? null : RenderType.entityCutoutNoCull(attachmentGpuId);
            this.vramBytes = vramBytes;
            this.heapBytes = (long) idlePose.quadData.length * 4L + idlePose.flags.length + 256L * 1024L;
        }

        @Override public long estimatedVramBytes() { return vramBytes; }
        @Override public long estimatedHeapBytes() { return heapBytes; }

        @Override
        public void unload(TextureManager textures) {
            if (textures != null) {
                try { textures.release(bodyGpuId); } catch (Throwable ignored) { }
                if (attachmentGpuId != null) {
                    try { textures.release(attachmentGpuId); } catch (Throwable ignored) { }
                }
            }
            clearActionCachesFor(pistol);
        }
    }

    private static final class PreparedUsp implements PreparedAsset<UspAsset> {
        final ImportedPistol pistol;
        final UspRig rig;
        final BakedPose idlePose;
        NativeImage bodyImage;
        @Nullable NativeImage attachmentImage;
        final long uploadBytes;

        PreparedUsp(ImportedPistol pistol, UspRig rig, BakedPose idlePose,
                    NativeImage bodyImage, @Nullable NativeImage attachmentImage, long uploadBytes) {
            this.pistol = pistol;
            this.rig = rig;
            this.idlePose = idlePose;
            this.bodyImage = bodyImage;
            this.attachmentImage = attachmentImage;
            this.uploadBytes = uploadBytes;
        }

        @Override public long estimatedUploadBytes() { return uploadBytes; }

        @Override
        public UspAsset commitOnRenderThread(TextureManager textures) {
            NativeImage body = bodyImage;
            NativeImage att = attachmentImage;
            bodyImage = null;
            attachmentImage = null;
            ResourceLocation bodyGpuId = ResourceLocation.fromNamespaceAndPath(
                    HabitrainSkinsMod.MOD_ID, "ondemand/revolver/" + pistol.id + "/body");
            DynamicTexture bodyDyn = new DynamicTexture(body);
            bodyDyn.setFilter(false, false);
            textures.register(bodyGpuId, bodyDyn);

            ResourceLocation attGpuId = null;
            if (att != null) {
                attGpuId = ResourceLocation.fromNamespaceAndPath(
                        HabitrainSkinsMod.MOD_ID, "ondemand/revolver/" + pistol.id + "/attachment");
                DynamicTexture attDyn = new DynamicTexture(att);
                attDyn.setFilter(false, false);
                textures.register(attGpuId, attDyn);
            }
            return new UspAsset(pistol, rig, idlePose, bodyGpuId, attGpuId, uploadBytes);
        }

        @Override
        public void close() {
            if (bodyImage != null) { bodyImage.close(); bodyImage = null; }
            if (attachmentImage != null) { attachmentImage.close(); attachmentImage = null; }
        }
    }

    private static final java.util.Set<UspPistolModels> LIVE_INSTANCES =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private final ImportedPistol pistol;
    private final String skinEntry;
    private final @Nullable UspRig testRigOverride;
    private final BakedModel base;
    private final boolean inHand;
    private final Map<ActionKey, BakedPose> actionCache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ActionKey, BakedPose> eldest) {
            return size() > ACTION_CACHE_LIMIT;
        }
    };

    private UspPistolModels(BakedModel base, ImportedPistol pistol, boolean inHand) {
        this(base, null, pistol, inHand);
    }

    /** Preserved for reflection-based unit tests ({@code StandaloneUnwrapAndSoundRegressionTest}). */
    private UspPistolModels(BakedModel base, @Nullable UspRig rig, ImportedPistol pistol, boolean inHand) {
        this.base = base;
        this.testRigOverride = rig;
        this.pistol = pistol;
        this.skinEntry = "revolver/" + pistol.id;
        this.inHand = inHand;
        synchronized (LIVE_INSTANCES) {
            LIVE_INSTANCES.add(this);
        }
    }

    public static void clearSessionCaches() {
        clearActionCachesFor(null);
    }

    private static void clearActionCachesFor(@Nullable ImportedPistol onlyPistol) {
        List<UspPistolModels> snapshot;
        synchronized (LIVE_INSTANCES) {
            snapshot = new ArrayList<>(LIVE_INSTANCES);
        }
        for (UspPistolModels model : snapshot) {
            if (model == null) continue;
            if (onlyPistol != null && model.pistol != onlyPistol) continue;
            synchronized (model.actionCache) {
                model.actionCache.clear();
            }
        }
    }

    public static @Nullable UspRig rig() { return rig(ImportedPistol.USP_S); }

    public static @Nullable UspRig rig(@Nullable ImportedPistol pistol) {
        if (pistol == null) return null;
        String entry = "revolver/" + pistol.id;
        UspAsset asset = SkinAssetApi.getIfReady(entry, UspAsset.class);
        if (asset == null) {
            SkinAssetApi.requestLoad(entry, LoadPriority.DYNAMIC);
            return null;
        }
        return asset.rig;
    }

    static @Nullable RenderType activeRenderType(@Nullable ImportedPistol pistol, int material) {
        if (pistol == null) return null;
        UspAsset asset = SkinAssetApi.getIfReady("revolver/" + pistol.id, UspAsset.class);
        if (asset == null) return null;
        if (material == 1 && asset.attachmentRenderType != null) {
            return asset.attachmentRenderType;
        }
        return asset.bodyRenderType;
    }

    public static void register() {
        SkinAssetApi.registerLoader(
                HabitrainSkinsMod.MOD_ID,
                def -> "revolver".equals(def.type()) && pistolById(def.id()) != null,
                UspPistolModels::prepareAsync);

        // Zero startup rig parsing: only wrap the tiny empty display stub models.
        ModelLoadingPlugin.register(context -> {
            for (ImportedPistol pistol : ImportedPistol.values()) {
                context.addModels(
                        ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "item/skins/revolver/" + pistol.id),
                        ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "item/skins/revolver/" + pistol.id + "_in_hand"));
            }
            context.modifyModelAfterBake().register(ModelModifier.WRAP_PHASE, (model, bake) -> {
                var id = bake.resourceId();
                if (model == null || id == null || !id.getNamespace().equals(HabitrainSkinsMod.MOD_ID))
                    return model;
                for (var pistol : ImportedPistol.values()) {
                    String path = "item/skins/revolver/" + pistol.id;
                    if (id.getPath().equals(path) || id.getPath().equals(path + "_in_hand"))
                        return new UspPistolModels(model, pistol, id.getPath().endsWith("_in_hand"));
                }
                return model;
            });
        });
    }

    private static @Nullable ImportedPistol pistolById(String id) {
        for (ImportedPistol p : ImportedPistol.values()) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    private static PreparedUsp prepareAsync(
            SkinAssetKey key, ResourceManager resources, AssetBudgetHints hints) throws IOException {
        ImportedPistol pistol = pistolById(key.definition().id());
        if (pistol == null) {
            throw new IOException("Unknown pistol skin: " + key.skinEntry());
        }
        UspRig rig;
        try (Reader reader = resources.openAsReader(ResourceLocation.fromNamespaceAndPath(
                HabitrainSkinsMod.MOD_ID, "geometry/" + pistol.id + ".json"))) {
            rig = UspRig.readStreaming(reader);
        }
        BakedPose idlePose = bakePose(rig, pistol, "static_idle", 0.0f);
        NativeImage bodyImg = null;
        NativeImage attImg = null;
        try {
            bodyImg = SkinAssetApi.readAndScaleTexture(resources, pistol.texture, hints);
            long bytes = (long) bodyImg.getWidth() * bodyImg.getHeight() * 4L;
            if (pistol.attachment != null) {
                attImg = SkinAssetApi.readAndScaleTexture(resources, pistol.attachment, hints);
                bytes += (long) attImg.getWidth() * attImg.getHeight() * 4L;
            }
            return new PreparedUsp(pistol, rig, idlePose, bodyImg, attImg, bytes);
        } catch (Throwable failure) {
            if (bodyImg != null) bodyImg.close();
            if (attImg != null) attImg.close();
            if (failure instanceof IOException io) throw io;
            throw new IOException("Failed preparing pistol skin " + pistol.id, failure);
        }
    }

    public void renderStandalone(PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        UspAsset asset = SkinAssetApi.getIfReady(skinEntry, UspAsset.class);
        if (asset == null) {
            SkinAssetApi.requestLoad(skinEntry, LoadPriority.DYNAMIC);
            return;
        }
        BakedPose baked = resolvePose(asset);
        if (baked.quadCount == 0) return;
        PoseStack.Pose pose = poses.last();
        Matrix4f matrix = pose.pose();
        Vector3f normal = NORMAL_SCRATCH.get();
        float[] data = baked.quadData;
        byte[] flags = baked.flags;
        int quadCount = baked.quadCount;
        boolean hasAttachment = asset.attachmentRenderType != null;

        emitMaterialPass(buffers, asset.bodyRenderType, false, hasAttachment, pose, matrix, normal,
                data, flags, quadCount, light, overlay);
        if (hasAttachment) {
            emitMaterialPass(buffers, asset.attachmentRenderType, true, true, pose, matrix, normal,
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

    private BakedPose resolvePose(UspAsset asset) {
        var owner = UspAnimation.owner();
        var rendered = UspAnimation.renderedStack();
        boolean activeMainHand = inHand && owner != null && (rendered.isEmpty()
                ? ImportedPistol.of(owner.getMainHandItem()) == pistol
                : owner.getMainHandItem() == rendered && ImportedPistol.of(rendered) == pistol);
        if (!activeMainHand) {
            return asset.idlePose;
        }
        var frame = UspAnimation.frame(owner);
        if ("static_idle".equals(frame.action())) {
            return asset.idlePose;
        }
        int quantized = Math.max(0, Math.round(frame.seconds() * ACTION_QUANTIZE_HZ));
        ActionKey key = new ActionKey(frame.action(), quantized);
        synchronized (actionCache) {
            BakedPose cached = actionCache.get(key);
            if (cached != null) return cached;
        }
        BakedPose baked = bakePose(asset.rig, pistol, frame.action(), quantized / ACTION_QUANTIZE_HZ);
        synchronized (actionCache) {
            actionCache.put(key, baked);
        }
        return baked;
    }

    private static BakedPose bakePose(UspRig rig, ImportedPistol pistol, String action, float seconds) {
        var pose = rig.pose(action, seconds, "", 0);
        Matrix4f displayBasis = rig.displayBasis();
        Matrix4f transform = new Matrix4f();
        Matrix3f normals = new Matrix3f();
        Vector3f normal = new Vector3f();
        Vector3f point = new Vector3f();
        byte[] flags = new byte[512];
        float[] quadData = new float[512 * FLOATS_PER_QUAD];
        int quadCount = 0;
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;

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
                    if (point.x < minX) minX = point.x; if (point.y < minY) minY = point.y; if (point.z < minZ) minZ = point.z;
                    if (point.x > maxX) maxX = point.x; if (point.y > maxY) maxY = point.y; if (point.z > maxZ) maxZ = point.z;
                }
                flags[quadCount] = boneFlags;
                quadCount++;
            }
        }
        AABB bounds = minX == Float.POSITIVE_INFINITY
                ? new AABB(0, 0, 0, 1, 1, 1)
                : new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        return new BakedPose(
                Arrays.copyOf(flags, quadCount),
                Arrays.copyOf(quadData, quadCount * FLOATS_PER_QUAD),
                quadCount,
                bounds);
    }

    @Override
    public @Nullable AABB localBounds() {
        UspAsset asset = SkinAssetApi.getIfReady(skinEntry, UspAsset.class);
        if (asset != null) return asset.idlePose.bounds;
        if (testRigOverride != null) return bakePose(testRigOverride, pistol, "static_idle", 0.0f).bounds;
        return null;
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
