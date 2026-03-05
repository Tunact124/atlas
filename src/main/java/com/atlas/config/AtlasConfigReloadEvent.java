package com.atlas.config;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.StackTrace;

/**
 * Diagnostic event mapped to when Atlas configuration fields are hot-reloaded from disk.
 */
@Label("Atlas Config Reloaded")
@Description("Triggered when the FileWatcher applies HOT or WARM config changes")
@Category({"Atlas", "Configuration"})
@StackTrace(false)
public class AtlasConfigReloadEvent extends Event {
    // Fields tracking what precisely changed could be added here
}
