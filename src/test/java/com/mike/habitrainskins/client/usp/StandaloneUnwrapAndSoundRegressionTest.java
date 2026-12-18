package com.mike.habitrainskins.client.usp;

import com.google.gson.JsonParser;
import com.mike.habitrainskins.client.StandaloneMeshRenderDispatcher;
import com.mike.habitrainskins.client.pistol.ImportedPistol;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.WrapperBakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StandaloneUnwrapAndSoundRegressionTest {

    private static final class DummyBakedModel implements BakedModel {
        @Override public List<BakedQuad> getQuads(BlockState s, Direction d, RandomSource r) { return List.of(); }
        @Override public boolean useAmbientOcclusion() { return false; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return null; }
        @Override public ItemTransforms getTransforms() { return ItemTransforms.NO_TRANSFORMS; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }

    private static final class EmissiveLikeWrapper extends ForwardingBakedModel {
        EmissiveLikeWrapper(BakedModel inner) {
            this.wrapped = inner;
        }
    }

    /** Lottery and Continuity both expose their delegates through the Fabric API. */
    private static final class AnimatedBakedModel implements BakedModel, WrapperBakedModel {
        @Override public BakedModel getWrappedModel() { return delegate; }
        @SuppressWarnings("unused")
        private final BakedModel delegate;

        AnimatedBakedModel(BakedModel delegate) {
            this.delegate = delegate;
        }

        @Override public List<BakedQuad> getQuads(BlockState s, Direction d, RandomSource r) { return delegate.getQuads(s, d, r); }
        @Override public boolean useAmbientOcclusion() { return delegate.useAmbientOcclusion(); }
        @Override public boolean isGui3d() { return delegate.isGui3d(); }
        @Override public boolean usesBlockLight() { return delegate.usesBlockLight(); }
        @Override public boolean isCustomRenderer() { return delegate.isCustomRenderer(); }
        @Override public TextureAtlasSprite getParticleIcon() { return delegate.getParticleIcon(); }
        @Override public ItemTransforms getTransforms() { return delegate.getTransforms(); }
        @Override public ItemOverrides getOverrides() { return delegate.getOverrides(); }
    }

    private static final class SelfCycleWrapper implements BakedModel, WrapperBakedModel {
        private BakedModel target = this;

        @Override public BakedModel getWrappedModel() { return target; }
        @Override public List<BakedQuad> getQuads(BlockState s, Direction d, RandomSource r) { return List.of(); }
        @Override public boolean useAmbientOcclusion() { return false; }
        @Override public boolean isGui3d() { return false; }
        @Override public boolean usesBlockLight() { return false; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return null; }
        @Override public ItemTransforms getTransforms() { return ItemTransforms.NO_TRANSFORMS; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }

    @Test
    void unwrapsContinuityForwardingAndAnimatedWrappersInAnyOrder() throws Exception {
        UspRig rig;
        try (var stream = getClass().getResourceAsStream("/assets/habitrain_skins/geometry/usp_s.json")) {
            assertNotNull(stream);
            rig = new UspRig(JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject());
        }
        Constructor<UspPistolModels> ctor = UspPistolModels.class.getDeclaredConstructor(
                BakedModel.class, UspRig.class, ImportedPistol.class, boolean.class);
        ctor.setAccessible(true);
        UspPistolModels pistolModel = ctor.newInstance(new DummyBakedModel(), rig, ImportedPistol.USP_S, false);

        // Continuity wraps baked models at WRAP_LAST_PHASE (EmissiveBakedModel extends ForwardingBakedModel)
        BakedModel continuityWrapped = new EmissiveLikeWrapper(pistolModel);
        assertSame(pistolModel, StandaloneMeshRenderDispatcher.unwrap(continuityWrapped));

        // Both nesting orders between SkinAnimationModels$AnimatedBakedModel and Continuity wrappers
        BakedModel animThenContinuity = new AnimatedBakedModel(new EmissiveLikeWrapper(pistolModel));
        assertSame(pistolModel, StandaloneMeshRenderDispatcher.unwrap(animThenContinuity));

        BakedModel continuityThenAnim = new EmissiveLikeWrapper(new AnimatedBakedModel(new EmissiveLikeWrapper(pistolModel)));
        assertSame(pistolModel, StandaloneMeshRenderDispatcher.unwrap(continuityThenAnim));

        // Cycle termination safety
        SelfCycleWrapper cycleA = new SelfCycleWrapper();
        SelfCycleWrapper cycleB = new SelfCycleWrapper();
        cycleA.target = cycleB;
        cycleB.target = cycleA;
        assertNotNull(StandaloneMeshRenderDispatcher.unwrap(cycleA));
    }

    @Test
    void safeVolumeAndPitchPreservePacketValuesWhenUpstreamSoundIsEmpty() throws Exception {
        ResourceLocation upstreamId = ResourceLocation.fromNamespaceAndPath("starrailexpress", "item.revolver.shoot");
        SimpleSoundInstance packetSound = new SimpleSoundInstance(
                upstreamId, SoundSource.PLAYERS, 5.0f, 0.97f,
                SoundInstance.createUnseededRandom(), false, 0,
                SoundInstance.Attenuation.LINEAR, 10.0, 64.0, -5.0, false);

        // Before resolve(): getSound() is null -> fallback 1.0f without NPE
        assertNull(packetSound.getSound());
        assertEquals(1.0f, UspGunshotSound.safeVolume(packetSound), 1.0e-6f);
        assertEquals(1.0f, UspGunshotSound.safePitch(packetSound), 1.0e-6f);

        // Simulate empty upstream sound event (AbstractSoundInstance#resolve assigns SoundManager.EMPTY_SOUND)
        Field soundField = packetSound.getClass().getSuperclass().getDeclaredField("sound");
        soundField.setAccessible(true);
        soundField.set(packetSound, SoundManager.EMPTY_SOUND);

        assertEquals(5.0f, UspGunshotSound.safeVolume(packetSound), 1.0e-6f);
        assertEquals(0.97f, UspGunshotSound.safePitch(packetSound), 1.0e-6f);
    }
}
