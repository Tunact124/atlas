package com.atlas;

import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import java.lang.reflect.Method;

public class MappingsTestMain {
    public static void main(String[] args) {
        System.out.println("--- NoiseSettings ---");
        for (Method m : NoiseSettings.class.getDeclaredMethods()) {
            System.out.println("NoiseSettings: " + m.getName() + " -> " + m.getReturnType().getSimpleName());
        }
        System.out.println("--- NoiseGeneratorSettings ---");
        for (Method m : NoiseGeneratorSettings.class.getDeclaredMethods()) {
            System.out.println("NoiseGeneratorSettings: " + m.getName() + " -> " + m.getReturnType().getSimpleName());
        }
    }
}
