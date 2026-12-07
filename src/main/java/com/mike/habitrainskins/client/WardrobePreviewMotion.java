package com.mike.habitrainskins.client;

/** Limits the no-bob rule to renders performed by the skin wardrobe screen. */
public final class WardrobePreviewMotion {
    private static final ThreadLocal<Boolean> RENDERING = ThreadLocal.withInitial(() -> false);

    private WardrobePreviewMotion() {
    }

    public static boolean rendering() {
        return RENDERING.get();
    }

    public static void render(Runnable action) {
        boolean previous = RENDERING.get();
        RENDERING.set(true);
        try {
            action.run();
        } finally {
            if (previous) {
                RENDERING.set(true);
            } else {
                RENDERING.remove();
            }
        }
    }
}
