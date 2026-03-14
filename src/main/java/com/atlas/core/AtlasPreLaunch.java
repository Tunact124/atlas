package com.atlas.core;

import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.module.ModuleFinder;
import java.util.Set;

public final class AtlasPreLaunch implements PreLaunchEntrypoint {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/PreLaunch");

    @Override
    public void onPreLaunch() {
        try {
            injectVectorModule();
            LOGGER.info("SIMD Bootstrapper: jdk.incubator.vector injected successfully.");
        } catch (Throwable t) {
            LOGGER.warn("SIMD Bootstrapper failed. Atlas will fall back to scalar math. Error: {}", t.getMessage());
        }
    }

    private void injectVectorModule() throws Throwable {
         
        if (ModuleLayer.boot().findModule("jdk.incubator.vector").isPresent()) {
            return;
        }

        try {
             
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(Module.class, MethodHandles.lookup());
            MethodHandle implAddModule = lookup.findVirtual(Module.class, "implAddModule", 
                MethodType.methodType(void.class, Module.class));

            Module bootModule = ModuleLayer.boot().findModule("java.base").orElseThrow();
            Module vectorModule = ModuleLayer.boot().configuration()
                .resolve(ModuleFinder.ofSystem(), ModuleFinder.of(), Set.of("jdk.incubator.vector"))
                .modules().stream()
                .filter(m -> m.name().equals("jdk.incubator.vector"))
                .findFirst()
                .map(m -> ModuleLayer.boot().findModule("jdk.incubator.vector").orElse(null))
                .orElse(null);

            if (vectorModule != null) {
                implAddModule.invoke(bootModule, vectorModule);
            }
        } catch (Exception e) {
             
            throw new RuntimeException("Runtime module injection failed", e);
        }
    }
}
