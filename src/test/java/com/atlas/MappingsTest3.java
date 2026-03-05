package com.atlas;

import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

public class MappingsTest3 {
    @Test
    public void test() {
        for (Method m : NoiseSettings.class.getDeclaredMethods()) {
            System.out.println("NoiseSettings: " + m.getName() + " -> " + m.getReturnType().getSimpleName());
        }
        for (Method m : NoiseGeneratorSettings.class.getDeclaredMethods()) {
            System.out.println("NoiseGeneratorSettings: " + m.getName() + " -> " + m.getReturnType().getSimpleName());
        }
    }
}
