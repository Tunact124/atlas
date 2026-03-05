package com.atlas.generator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

public final class VectorizabilityAnalyzer {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/VecAnalyzer");

    private static final Set<String> VECTORIZABLE_TYPES = Set.of(
            "noise", "constant", "add", "mul", "clamp", "range_choice",
            "spline", "abs", "square", "cube", "half_negative", "quarter_negative",
            "squeeze", "cache_flat", "cache_2d", "cache_once", "flat_cache",
            "interpolated", "blend_density", "blend_alpha", "blend_offset"
    );

    private static final Set<String> SCALAR_ONLY_TYPES = Set.of(
            "beardifier", "old_blended_noise", "end_islands"
    );

    private VectorizabilityAnalyzer() {
    }

    public static Vectorizability analyze(VecDensityFunction fn) {
        return fn.vectorizability();
    }

    public static Vectorizability classifyByTypeName(String typeName) {
        if (SCALAR_ONLY_TYPES.contains(typeName)) {
            return Vectorizability.SCALAR_ONLY;
        }
        if (VECTORIZABLE_TYPES.contains(typeName)) {
            return Vectorizability.FULL;
        }
        LOGGER.debug("Unknown DFC type '{}' — conservatively marking as SCALAR_ONLY", typeName);
        return Vectorizability.SCALAR_ONLY;
    }

    public static void logAnalysis(VecDensityFunction root) {
        Vectorizability result = analyze(root);
        LOGGER.info("DFC tree vectorizability: {}", result);
    }
}
