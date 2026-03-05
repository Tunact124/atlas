package com.atlas.control;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

public final class AtlasCommand {

    private static final Logger LOGGER = LoggerFactory.getLogger("Atlas/Command");

    private final MetricsCollector metrics;
    private final PolicyEngine policyEngine;

    public AtlasCommand(MetricsCollector metrics, PolicyEngine policyEngine) {
        this.metrics = metrics;
        this.policyEngine = policyEngine;
    }

    public void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("atlas")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("metrics")
                                .executes(this::showMetrics))
                        .then(Commands.literal("status")
                                .executes(this::showStatus))
                        .then(Commands.literal("budget")
                                .executes(this::showBudget))
        );
    }

    private int showMetrics(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();

        source.sendSuccess(() -> Component.literal(String.format(
                "[ATLAS] TPS: %.1f | MSPT: %.1fms | Heap: %.1f%%",
                metrics.getCurrentTPS(), metrics.getCurrentMSPT(), metrics.getHeapUsagePercent()
        )), false);

        source.sendSuccess(() -> Component.literal(String.format(
                "[ATLAS] Off-heap: %d MB | Gen queue: %d | IO queue: %d",
                metrics.getOffHeapAllocatedBytes() / (1024 * 1024),
                metrics.getGenerationQueueDepth(),
                metrics.getIOQueueDepth()
        )), false);

        source.sendSuccess(() -> Component.literal(String.format(
                "[ATLAS] Throughput: %.1f chunks/s | Total generated: %d",
                metrics.getGenerationThroughput(), metrics.getTotalChunksGenerated()
        )), false);

        return 1;
    }

    private int showStatus(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();

        Map<String, Double> durations = metrics.getAverageStatusDurations();
        source.sendSuccess(() -> Component.literal("[ATLAS] Average status durations:"), false);

        for (Map.Entry<String, Double> entry : durations.entrySet()) {
            String statusName = entry.getKey();
            double ms = entry.getValue();
            source.sendSuccess(() -> Component.literal(String.format(
                    "  %s: %.2fms", statusName, ms
            )), false);
        }

        return 1;
    }

    private int showBudget(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        double budget = policyEngine.getCurrentBudget();
        String compression = policyEngine.getPreferredCompression().name();

        source.sendSuccess(() -> Component.literal(String.format(
                "[ATLAS] Budget multiplier: %.2f | Compression: %s", budget, compression
        )), false);

        return 1;
    }
}
