package com.atlas;

import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import java.lang.reflect.Method;
import java.lang.reflect.Field;

public class MappingsTest5 {
    public static void main(String[] args) {
        System.out.println("--- StructureTemplate ---");
        for (Method m : StructureTemplate.class.getDeclaredMethods()) {
            System.out.println("StructureTemplate: " + m.getName() + " -> " + m.getReturnType().getSimpleName());
        }
        for (Class<?> c : StructureTemplate.class.getDeclaredClasses()) {
            System.out.println("StructureTemplate Inner: " + c.getSimpleName());
            for (Field f : c.getDeclaredFields()) {
                System.out.println("  Field: " + f.getName() + " -> " + f.getType().getSimpleName());
            }
        }
    }
}
