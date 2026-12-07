package com.mike.habitrainskins.client.baguette;

/** Per-client hard caps, shared by ambient shedding and all players' impact bursts. */
public final class CrumbBudget {
    public static final int MAX_ALIVE = 160;
    public static final int MAX_PER_TICK = 16;
    public static final int MAX_LIFETIME = 120;
    public static final int GROUND_LIFETIME = 50;
    public static final int EMISSION_INTERVAL = 12;
    private long tick = Long.MIN_VALUE;
    private int admitted;

    public boolean admit(long now, int alive, int setting) {
        if (tick != now) { tick = now; admitted = 0; }
        int cap = setting == 2 ? 32 : setting == 1 ? 80 : MAX_ALIVE;
        int rate = setting == 2 ? 3 : setting == 1 ? 8 : MAX_PER_TICK;
        if (alive >= cap || admitted >= rate) return false;
        admitted++;
        return true;
    }

    public void clear() { tick = Long.MIN_VALUE; admitted = 0; }
}
