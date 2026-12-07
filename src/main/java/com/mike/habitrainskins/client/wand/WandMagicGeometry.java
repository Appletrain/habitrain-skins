package com.mike.habitrainskins.client.wand;

import org.joml.Vector3f;

/** Crystal-local geometry shared by the model, motes and release shards. */
public final class WandMagicGeometry {
    public static final float CRYSTAL_Y = 12.65f / 16 - .5f;
    public static final int MOTES = 24;
    public static final int SHARDS = 24;
    private WandMagicGeometry() { }

    public static float crystalY(float time, float charge) {
        return CRYSTAL_Y + ((float)Math.sin(time * .11) * .15f + charge * .4f) / 16;
    }

    public static Vector3f gatheringMote(int index, float time, float charge) {
        double angle = time * .07 + index * 2.399963;
        float radius = .14f + index % 4 * .027f;
        // Initial surrounding stars all reach the actual moving crystal, not the tip.
        return new Vector3f((float)Math.cos(angle) * radius,
                -.48f + index % 11 * .068f, (float)Math.sin(angle) * radius).mul(1 - charge);
    }

    public static float streamProgress(int index, float time) {
        float phase = time / 5 + index / (float)MOTES;
        return phase - (float)Math.floor(phase);
    }

    public static Vector3f streamMote(int index, float progress) {
        double angle = index * 2.399963 + progress * 2.4;
        float radius = .34f * (1 - WandTimeline.smooth(progress));
        return new Vector3f((float)Math.cos(angle) * radius,
                (index % 3 - 1) * radius * .85f, (float)Math.sin(angle) * radius);
    }

    public static Vector3f shard(int index, float travel, float strength) {
        double y = 1 - 2 * (index + .5) / SHARDS;
        double radius = Math.sqrt(1 - y * y), angle = index * 2.399963;
        return new Vector3f((float)(Math.cos(angle) * radius), (float)y,
                (float)(Math.sin(angle) * radius)).mul(travel * (.32f + .22f * strength));
    }

    public static Vector3f crystalColor(boolean accent, float charge) {
        // Blue remains dominant. Four narrow bands turn rose-red inside the 3D crystal.
        return accent ? new Vector3f(.73f, .97f, 1).lerp(new Vector3f(1, .16f, .29f), charge)
                : new Vector3f(.37f, .82f, .98f).lerp(new Vector3f(.18f, .36f, 1), charge);
    }
}
