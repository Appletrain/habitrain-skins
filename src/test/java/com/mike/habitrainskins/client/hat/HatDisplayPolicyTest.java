package com.mike.habitrainskins.client.hat;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class HatDisplayPolicyTest {
    private static final UUID A = new UUID(0, 1), B = new UUID(0, 2), VIEWER = new UUID(0, 3);

    @Test void ordinaryPlayerKeepsOwnHat() {
        var view = HatDisplayPolicy.resolve(A, VIEWER, null, false, false, false, false, false, false);
        assertEquals(A, view.owner());
        assertEquals(1, view.opacity());
    }
    @Test void shuffledAppearanceUsesDisplayedOwner() {
        var view = HatDisplayPolicy.resolve(A, VIEWER, B, false, false, false, false, false, false);
        assertEquals(B, view.owner());
    }
    @Test void observerOnlyInvisibilityHidesEvenWithoutGlobalFlag() {
        assertFalse(HatDisplayPolicy.resolve(A, VIEWER, B, false, false, false, false, true, false).visible());
    }
    @Test void allowedObserverSeesInvisibleHatWithBodyAlpha() {
        var view = HatDisplayPolicy.resolve(A, VIEWER, B, false, false, false, true, false, false);
        assertEquals(B, view.owner());
        assertEquals(.15F, view.opacity());
    }
    @Test void invisibleHatStaysHiddenFromForbiddenObserver() {
        assertFalse(HatDisplayPolicy.resolve(A, VIEWER, B, false, false, false, true, true, false).visible());
    }
    @Test void hideAllSuppressesOwnAndOtherHats() {
        assertFalse(HatDisplayPolicy.resolve(A, A, B, false, true, false, false, false, false).visible());
        assertFalse(HatDisplayPolicy.resolve(A, VIEWER, B, false, true, false, false, false, false).visible());
    }
    @Test void ownOnlyUsesActualSubjectRatherThanShuffledIdentity() {
        assertFalse(HatDisplayPolicy.resolve(A, B, B, false, false, true, false, false, false).visible());
        assertTrue(HatDisplayPolicy.resolve(A, A, B, false, false, true, false, false, false).visible());
    }
    @Test void fixedDisguiseNeverLeaksRealOrSubstitutedHat() {
        assertFalse(HatDisplayPolicy.resolve(A, VIEWER, null, false, false, false, false, false, true).visible());
        assertFalse(HatDisplayPolicy.resolve(A, VIEWER, B, false, false, false, false, false, true).visible());
    }
    @Test void selectedPreviewBypassesWorldConcealmentAndDisplaySettings() {
        var view = HatDisplayPolicy.resolve(A, null, B, true, true, true, true, true, true);
        assertEquals(A, view.owner());
        assertEquals(1, view.opacity());
    }
    @Test void noObserverNeverShowsWorldHat() {
        assertFalse(HatDisplayPolicy.resolve(A, null, B, false, false, false, false, false, false).visible());
    }
}
