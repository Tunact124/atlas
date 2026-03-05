package com.atlas;

import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import java.lang.reflect.Method;

public class MappingsTest7 {
    public static void main(String[] args) {
        System.out.println("--- NoiseBasedChunkGenerator ---");
        for (Method m : NoiseBasedChunkGenerator.class.getDeclaredMethods()) {
            System.out.println(m.getName());
        }
    }
}
