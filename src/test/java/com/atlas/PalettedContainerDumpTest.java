package com.atlas;

import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.Test;

public class PalettedContainerDumpTest {
    @Test
    public void dumpInfo() {
        System.out.println("=== DUMPING PALETTED CONTAINER CLASSES ===");
        for (Class<?> c : PalettedContainer.class.getDeclaredClasses()) {
            System.out.println("Inner class: " + c.getName());
        }
        System.out.println("=== DUMPING PALETTED CONTAINER METHODS ===");
        for (java.lang.reflect.Method m : PalettedContainer.class.getDeclaredMethods()) {
            System.out.println("Method: " + m.getName() + " returns " + m.getReturnType().getName());
        }
        System.out.println("=== DONE ===");
        throw new RuntimeException("Force fail to see output");
    }
}
