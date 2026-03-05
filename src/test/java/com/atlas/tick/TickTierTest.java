package com.atlas.tick;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TickTierTest {

    @Test
    void fullTicksEveryTick() {
        assertTrue(TickTier.FULL.shouldTick(0));
        assertTrue(TickTier.FULL.shouldTick(1));
        assertTrue(TickTier.FULL.shouldTick(999));
    }

    @Test
    void reducedTicksEvery8th() {
        assertTrue(TickTier.REDUCED.shouldTick(0));
        assertFalse(TickTier.REDUCED.shouldTick(1));
        assertTrue(TickTier.REDUCED.shouldTick(8));
        assertTrue(TickTier.REDUCED.shouldTick(16));
        assertFalse(TickTier.REDUCED.shouldTick(7));
    }

    @Test
    void minimalTicksEvery20th() {
        assertTrue(TickTier.MINIMAL.shouldTick(0));
        assertFalse(TickTier.MINIMAL.shouldTick(1));
        assertTrue(TickTier.MINIMAL.shouldTick(20));
        assertTrue(TickTier.MINIMAL.shouldTick(40));
    }

    @Test
    void noneNeverTicks() {
        assertFalse(TickTier.NONE.shouldTick(0));
        assertFalse(TickTier.NONE.shouldTick(100));
    }

    @Test
    void tierHierarchy() {
        assertTrue(TickTier.FULL.isHigherThan(TickTier.REDUCED));
        assertTrue(TickTier.REDUCED.isHigherThan(TickTier.MINIMAL));
        assertTrue(TickTier.MINIMAL.isHigherThan(TickTier.NONE));
        assertFalse(TickTier.NONE.isHigherThan(TickTier.FULL));
        assertFalse(TickTier.REDUCED.isHigherThan(TickTier.FULL));
    }

    @Test
    void classifierDistanceTiers() {
        TickTierClassifier classifier = new TickTierClassifier(8);
        classifier.setReducedTickRadius(12);
        classifier.setNoTickRadius(16);

        assertEquals(TickTier.FULL, classifier.classifyByDistance(0));
        assertEquals(TickTier.FULL, classifier.classifyByDistance(8));
        assertEquals(TickTier.REDUCED, classifier.classifyByDistance(9));
        assertEquals(TickTier.REDUCED, classifier.classifyByDistance(12));
        assertEquals(TickTier.MINIMAL, classifier.classifyByDistance(13));
        assertEquals(TickTier.MINIMAL, classifier.classifyByDistance(16));
        assertEquals(TickTier.NONE, classifier.classifyByDistance(17));
        assertEquals(TickTier.NONE, classifier.classifyByDistance(100));
    }
}
