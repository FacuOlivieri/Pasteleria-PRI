package com.pasteleriaPri.Pasteleria.helpers;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class HourlyCapTest {

    private static final Instant TEN = Instant.parse("2026-12-16T10:00:00Z");
    private static final Instant END_OF_TEN = Instant.parse("2026-12-16T10:59:59Z");
    private static final Instant ELEVEN = Instant.parse("2026-12-16T11:00:00Z");

    @Test
    void tryAcquire_stopsAtTheLimit() {
        HourlyCap cap = new HourlyCap(2);

        assertTrue(cap.tryAcquire(TEN));
        assertTrue(cap.tryAcquire(TEN));
        assertFalse(cap.tryAcquire(END_OF_TEN));
    }

    @Test
    void release_givesTheSlotBack() {
        HourlyCap cap = new HourlyCap(1);
        cap.tryAcquire(TEN);

        cap.release();

        assertTrue(cap.tryAcquire(TEN));
        assertFalse(cap.tryAcquire(TEN));
    }

    @Test
    void release_withNothingTaken_doesNotAddSlots() {
        HourlyCap cap = new HourlyCap(1);

        cap.release();

        assertTrue(cap.tryAcquire(TEN));
        assertFalse(cap.tryAcquire(TEN));
    }

    @Test
    void tryAcquire_renewsWhenTheNextClockHourStarts() {
        HourlyCap cap = new HourlyCap(1);
        cap.tryAcquire(END_OF_TEN);

        assertTrue(cap.tryAcquire(ELEVEN));
        assertFalse(cap.tryAcquire(ELEVEN));
    }

    @Test
    void tryAcquire_lateCallFromThePreviousHour_doesNotReopenTheCap() {
        HourlyCap cap = new HourlyCap(1);
        cap.tryAcquire(ELEVEN);

        assertFalse(cap.tryAcquire(END_OF_TEN));
        assertFalse(cap.tryAcquire(ELEVEN));
    }

    @Test
    void tryAcquire_fromManyThreads_neverExceedsTheLimit() {
        HourlyCap cap = new HourlyCap(10);

        long acquired = IntStream.range(0, 1000).parallel().filter(i -> cap.tryAcquire(TEN)).count();

        assertEquals(10, acquired);
    }
}
