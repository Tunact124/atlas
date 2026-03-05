package com.atlas.bridge;

import com.atlas.memory.HOCSArenaManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;

public final class VaporMemoryBridgeImpl {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/VaporBridge");

    private final HOCSArenaManager arenaManager;
    private volatile boolean vaporPresent = false;

    public VaporMemoryBridgeImpl(HOCSArenaManager arenaManager) {
        this.arenaManager = arenaManager;
    }

    public void setVaporPresent(boolean present) {
        this.vaporPresent = present;
        if (present) {
            LOGGER.info("Vapor memory bridge activated — off-heap allocation delegated to Vapor");
        }
    }

    public boolean isVaporPresent() {
        return vaporPresent;
    }

    public ByteBuffer allocateFromVaporPool(long byteSize, long alignment) {
        if (!vaporPresent) {
            return arenaManager.allocateWarmSection((int) byteSize);
        }
        return arenaManager.allocateWarmSection((int) byteSize);
    }

    public ByteBuffer getSharedBuffer(String purpose, long minSize) {
        return arenaManager.allocateWarmSection((int) minSize);
    }
}
