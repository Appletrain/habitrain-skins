package com.mike.habitrainskins.client.baguette;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import org.joml.Quaternionf;

/** Vanilla block-shape collision includes slabs/stairs; settled flakes lie on the floor. */
public final class BreadCrumbParticle extends TextureSheetParticle {
    private final float spin;
    private final Quaternionf rotation = new Quaternionf();
    private boolean settled;

    BreadCrumbParticle(ClientLevel level, double x, double y, double z,
            double vx, double vy, double vz, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        xd = vx; yd = vy; zd = vz;
        gravity = .65f;
        friction = .94f;
        hasPhysics = true;
        setSize(.03f, .03f);
        quadSize = .022f + random.nextFloat() * .027f;
        lifetime = CrumbBudget.MAX_LIFETIME;
        roll = oRoll = random.nextFloat() * (float)Math.PI * 2;
        spin = (random.nextFloat() - .5f) * .35f;
    }

    @Override public void tick() {
        oRoll = roll;
        super.tick();
        if (onGround) {
            if (!settled) {
                settled = true;
                setPos(x, y + .006, z); // Keep a resting horizontal flake above the collision surface.
                lifetime = Math.min(lifetime, age + CrumbBudget.GROUND_LIFETIME);
            }
            xd = yd = zd = 0;
        } else roll += spin;
        alpha = Math.min(1, Math.max(0, (lifetime - age) / 15f));
    }

    @Override public void render(VertexConsumer vertices, Camera camera, float partial) {
        if (settled) {
            renderRotatedQuad(vertices, camera, rotation.rotationX(-(float) Math.PI / 2)
                    .rotateZ(roll), partial);
        } else super.render(vertices, camera, partial);
    }

    @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
}
