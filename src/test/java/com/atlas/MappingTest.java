package com.atlas;

import org.junit.jupiter.api.Test;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

public class MappingTest {
    @Test
    public void test() throws Exception {
        System.out.println("--- LevelChunkSection ---");
        for (Field f : LevelChunkSection.class.getDeclaredFields()) {
            System.out.println("FIELD: " + f.getName() + " " + f.getType().getName());
        }
        for (Method m : LevelChunkSection.class.getDeclaredMethods()) {
            System.out.print("METHOD: " + m.getName() + " ");
            for (Class<?> p : m.getParameterTypes()) {
                System.out.print(p.getName() + ",");
            }
            System.out.println();
        }

        System.out.println("--- NoiseBasedChunkGenerator ---");
        for (Method m : NoiseBasedChunkGenerator.class.getDeclaredMethods()) {
            System.out.print("METHOD: " + m.getName() + " ");
            for (Class<?> p : m.getParameterTypes()) {
                System.out.print(p.getName() + ",");
            }
            System.out.println();
        }
    }
}
