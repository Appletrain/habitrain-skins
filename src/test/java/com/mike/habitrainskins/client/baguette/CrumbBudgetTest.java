package com.mike.habitrainskins.client.baguette;

import org.junit.jupiter.api.Test;
import java.util.ArrayDeque;
import static org.junit.jupiter.api.Assertions.*;

class CrumbBudgetTest {
    @Test void crowdedContinuousImpactsStayBoundedAndRecoverAfterExpiry() {
        for (int setting = 0; setting < 3; setting++) {
            var budget = new CrumbBudget();
            var expiry = new ArrayDeque<Integer>();
            int cap = new int[]{160, 80, 32}[setting];
            for (int tick = 0; tick < 1200; tick++) {
                while (!expiry.isEmpty() && expiry.peekFirst() <= tick) expiry.removeFirst();
                int admitted = 0;
                for (int player = 0; player < 200; player++) {
                    if (budget.admit(tick, expiry.size(), setting)) { expiry.addLast(tick+120); admitted++; }
                }
                assertTrue(expiry.size() <= cap);
                assertTrue(admitted <= new int[]{16, 8, 3}[setting]);
                if (tick == 120) assertTrue(admitted > 0, "Expired flakes release capacity");
            }
            budget.clear();
            assertTrue(budget.admit(0, 0, setting), "Changing worlds resets the limiter");
        }
    }
}
