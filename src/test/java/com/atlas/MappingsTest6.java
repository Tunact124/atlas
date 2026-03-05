package com.atlas;

import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import java.lang.reflect.Method;
import java.lang.reflect.Field;

public class MappingsTest6 {
    public static void main(String[] args) {
        System.out.println("--- JigsawPlacement ---");
        for (Method m : JigsawPlacement.class.getDeclaredMethods()) {
            System.out.println("JigsawPlacement: " + m.getName() + " -> " + m.getReturnType().getSimpleName());
        }
    }
}
