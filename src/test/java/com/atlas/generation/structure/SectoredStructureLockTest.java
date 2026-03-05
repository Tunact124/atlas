package com.atlas.generation.structure;

import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SectoredStructureLockTest {

    @Test
    void lockSingleSectorClosesProperly() {
        SectoredStructureLock lock = new SectoredStructureLock();
        
        // Bounding box entirely within chunk (0,0) -> Sector 0
        BoundingBox box = new BoundingBox(0, 0, 0, 15, 255, 15);
        
        try (var handle = lock.lockForStructure(box)) {
            assertNotNull(handle);
        } // Implicitly closes
    }

    @Test
    void lockCrossSectorClosesProperly() {
        SectoredStructureLock lock = new SectoredStructureLock();
        
        // Bounding box crossing chunk boundries spanning multiple sectors 
        // 16 chunks per sector. Chunk(0,0)=Sector 0. Chunk(16,16)=Sector 17.
        BoundingBox box = new BoundingBox(0, 0, 0, 256, 255, 256); 
        
        try (var handle = lock.lockForStructure(box)) {
            assertNotNull(handle);
        } // Implicitly closes
    }

    @Test
    void concurrentLocksOnDifferentSectorsDoNotContend() throws Exception {
        SectoredStructureLock lock = new SectoredStructureLock();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(2);

        // Bounding boxes perfectly aligned inside DIFFERENT far apart sectors
        BoundingBox boxA = new BoundingBox(0, 0, 0, 15, 255, 15); // Sector 0
        // Chunk (100, 100) -> 100*16 = 1600 blocks 
        BoundingBox boxB = new BoundingBox(1600, 0, 1600, 1615, 255, 1615); 

        pool.execute(() -> {
            try (var handle = lock.lockForStructure(boxA)) {
                Thread.sleep(100);
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            finally { latch.countDown(); }
        });

        pool.execute(() -> {
            try (var handle = lock.lockForStructure(boxB)) {
                Thread.sleep(100);
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            finally { latch.countDown(); }
        });

        // Time should be nearly exactly 100ms since they DO NOT contend for the same lock
        boolean finished = latch.await(150, TimeUnit.MILLISECONDS);
        assertTrue(finished, "Different sectors should run purely in parallel without lock contention");
        
        pool.shutdownNow();
    }
}
