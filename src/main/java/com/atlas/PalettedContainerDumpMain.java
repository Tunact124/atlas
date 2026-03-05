package com.atlas;

import net.minecraft.world.level.chunk.PalettedContainer;

public class PalettedContainerDumpMain {
    public static void main(String[] args) {
        System.out.println("=== DUMPING PALETTED CONTAINER CLASSES ===");
        try {
            Class<?> strategyClass = PalettedContainer.Strategy.class;
            for (java.lang.reflect.Field f : strategyClass.getDeclaredFields()) {
                System.out.println("Field: " + f.getName());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
