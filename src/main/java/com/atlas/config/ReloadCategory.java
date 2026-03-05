package com.atlas.config;

import java.lang.annotation.*;

/**
 * Classifies fields in AtlasConfig to determine if they can be hot-reloaded 
 * at runtime without a server restart.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
@Documented
public @interface ReloadCategory {
    
    Type value();

    enum Type {
        /**
         * Can be changed at runtime with absolutely immediate effect.
         * Example: PID Throttle gains, debug logging toggles.
         */
        HOT,

        /**
         * Can be changed at runtime but takes effect on the next structured cycle.
         * Example: View distance bubble sizes, max local queue depths.
         */
        WARM,

        /**
         * Requires a full server restart to apply.
         * Example: NUMA pinning, Thread pool sizing, Region formats.
         */
        COLD
    }
}
