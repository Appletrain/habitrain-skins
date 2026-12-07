package com.mike.habitrainskins.client.hat;

import java.util.UUID;

/** Shared observer decision for virtual hats and real head-slot cosmetics. */
public final class HatDisplayPolicy {
    private HatDisplayPolicy() { }

    public record View(UUID owner, float opacity) {
        public boolean visible() { return owner != null; }
    }

    private static final View HIDDEN = new View(null, 0);

    public static View resolve(UUID subject, UUID viewer, UUID displayedOwner, boolean preview,
            boolean hideAll, boolean ownOnly, boolean invisible, boolean invisibleToViewer,
            boolean concealed) {
        // A wardrobe head stack is the selected preview, not the player's equipped hat.
        if (preview) return new View(subject, 1);
        if (viewer == null || hideAll || (ownOnly && !subject.equals(viewer))
                || invisibleToViewer || concealed) return HIDDEN;
        return new View(displayedOwner == null ? subject : displayedOwner, invisible ? .15F : 1);
    }
}
