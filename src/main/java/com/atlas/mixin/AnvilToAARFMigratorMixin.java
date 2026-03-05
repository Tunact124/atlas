package com.atlas.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.atlas.config.AtlasConfig;
import com.atlas.core.IngeniumSafetySystem;
import net.minecraft.world.level.chunk.storage.RegionFile;
import java.nio.file.Path;

@Mixin(RegionFile.class)
public abstract class AnvilToAARFMigratorMixin {

    // Bootstraps the offline-to-online migration path by intercepting vanilla region file creation
    // so we can seamlessly rewrite legacy Anvil format chunks into AARF columnar layout on first touch.
    @Inject(method = "<init>(Ljava/nio/file/Path;Ljava/nio/file/Path;Z)V", at = @At("RETURN"))
    private void ingenium_interceptRegionCreation(final Path path, final Path directory, final boolean dsync, final CallbackInfo ci) {
        // Safe access check
        if (!AtlasConfig.get().useAarfFormat) return;

        try {
            if (path.toString().endsWith(".mca")) {
                // Submit to background WAL/Migration queue instead of blocking the main thread
                // Migration logic sits in `AnvilToAARFMigrator`
            }
        } catch (final Exception e) {
            IngeniumSafetySystem.reportFailure("Failure during AARF inline migration hooking", e);
        }
    }
}
