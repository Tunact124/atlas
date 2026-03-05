package com.atlas.diagnostics;

import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.StackTrace;

/**
 * JFR Event emitted when a potential Vanilla memory leak is detected by the LeakDetector.
 */
@Label("Atlas Memory Growth Detected")
@Description("Diagnostic event indicating sustained abnormal memory growth typical of known vanilla leaks.")
@Category({"Atlas", "Diagnostics", "Memory"})
@StackTrace(false)
public class AtlasMemoryGrowthEvent extends Event {

    @Label("Leak Type")
    @Description("The categorized leak source (e.g. POI_MANAGER, THREAD_LOCAL, NATIVE_ARENA)")
    public final String leakType;

    @Label("Current Value")
    @Description("The measured metric (e.g. Map size, bytes, entry count)")
    public final long currentValue;

    @Label("Baseline Value")
    @Description("The expected baseline for this metric")
    public final long baselineValue;

    @Label("Active Chunks")
    @Description("Number of chunks currently loaded during this measurement")
    public final int activeChunks;

    public AtlasMemoryGrowthEvent(final String leakType, final long currentValue, final long baselineValue, final int activeChunks) {
        this.leakType = leakType;
        this.currentValue = currentValue;
        this.baselineValue = baselineValue;
        this.activeChunks = activeChunks;
    }
}
