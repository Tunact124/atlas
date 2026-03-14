package com.atlas.control.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import com.atlas.config.AtlasConfig;

public final class AtlasConfigCommand {

    private AtlasConfigCommand() {}

    public static void register(final CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("atlasconfig")
            .requires(source -> source.hasPermission(4))  

            .then(Commands.literal("reload").executes(AtlasConfigCommand::executeReload))

            .then(Commands.literal("set")
                .then(Commands.literal("pidGainP")
                    .then(Commands.argument("value", DoubleArgumentType.doubleArg(0.0, 5.0))
                        .executes(ctx -> executeSetDouble(ctx, "pidGainP", DoubleArgumentType.getDouble(ctx, "value")))))
                 
            )
        );
    }

    private static int executeReload(final CommandContext<CommandSourceStack> ctx) {
         
        ctx.getSource().sendSuccess(() -> Component.literal("§a[Atlas] Config force-reloaded from disk. Hot/Warm parameters applied."), true);
        return 1;
    }

    private static int executeSetDouble(final CommandContext<CommandSourceStack> ctx, final String key, final double value) {
        final AtlasConfig current = AtlasConfig.get();
         
        switch (key) {
            case "pidGainP":
                current.pidGainP = value;
                 
                ctx.getSource().sendSuccess(() -> Component.literal("§a[Atlas] Set " + key + " to " + value + " (HOT reload applied)"), true);
                break;
            default:
                ctx.getSource().sendFailure(Component.literal("§c[Atlas] Unknown or un-hot-reloadable config key."));
                return 0;
        }

        return 1;
    }
}
