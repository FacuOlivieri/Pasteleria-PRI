package com.pasteleriaPri.Pasteleria.helpers;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * In-memory counter limited per clock hour (10:00 to 10:59, then it starts again).
 * Synchronized because background threads share it.
 */
// shortcut: resets on restart, counts per server, and allows up to twice the limit around
// a change of hour; move to a shared store or a sliding window if any of that matters.
public class HourlyCap {

    private final int limit;
    private Instant currentHour = Instant.MIN;
    private int used;

    public HourlyCap(int limit) {
        this.limit = limit;
    }

    public synchronized boolean tryAcquire(Instant now) {
        Instant hour = now.truncatedTo(ChronoUnit.HOURS);
        // Only move forward: a thread arriving late with an older time must not reset the count.
        if (hour.isAfter(currentHour)) {
            currentHour = hour;
            used = 0;
        }
        if (used >= limit) {
            return false;
        }
        used++;
        return true;
    }

    // If the hour changed since the matching tryAcquire, this frees a slot of the new hour.
    public synchronized void release() {
        if (used > 0) {
            used--;
        }
    }
}
