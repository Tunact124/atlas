package com.atlas.generator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

/**
 * Pre-compiles block state ID arrays into off-heap buffers for template matching.
 *
 * Uses ByteBuffer (stable Java 21 API) — no --enable-preview required.
 */
public final class TemplatePrecompiler {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/TemplatePrecompiler");

    private TemplatePrecompiler() {
    }

    public static ByteBuffer precompileBlockStates(int[] blockStateIds) {
        ByteBuffer buffer = ByteBuffer.allocateDirect(blockStateIds.length * Integer.BYTES)
                .order(ByteOrder.nativeOrder());
        IntBuffer intView = buffer.asIntBuffer();
        intView.put(blockStateIds);
        return buffer;
    }

    public static boolean matchTemplate(ByteBuffer template, ByteBuffer candidate, int length) {
        IntBuffer templateInts = template.asIntBuffer();
        IntBuffer candidateInts = candidate.asIntBuffer();
        for (int i = 0; i < length; i++) {
            if (templateInts.get(i) != candidateInts.get(i)) {
                return false;
            }
        }
        return true;
    }
}
