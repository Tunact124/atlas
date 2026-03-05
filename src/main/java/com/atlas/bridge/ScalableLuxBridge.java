package com.atlas.bridge;

import com.atlas.generation.light.SWMRNibbleArray;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ScalableLuxBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/ScalableLux");

    private volatile boolean scalableLuxPresent = false;

    public void setScalableLuxPresent(boolean present) {
        this.scalableLuxPresent = present;
        if (present) {
            LOGGER.info("ScalableLux detected — ATLAS will coordinate light scheduling via DAG");
        }
    }

    public boolean isScalableLuxPresent() {
        return scalableLuxPresent;
    }

    public boolean shouldAtlasHandleLighting() {
        return !scalableLuxPresent;
    }
}
