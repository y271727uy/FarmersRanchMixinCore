package com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** OP-only {@code /frmc maid profile start|stop|report}; registered only when Touhou Little Maid is loaded. */
public final class MaidProfilerCommands {
    private MaidProfilerCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("frmc").requires(source -> source.hasPermission(2))
                .then(Commands.literal("maid")
                        .then(Commands.literal("profile")
                                .then(Commands.literal("start")
                                        .executes(context -> start(context, MaidProfiler.DEFAULT_SECONDS))
                                        .then(Commands.argument("seconds",
                                                        IntegerArgumentType.integer(1, MaidProfiler.MAX_SECONDS))
                                                .executes(context -> start(context,
                                                        IntegerArgumentType.getInteger(context, "seconds")))))
                                .then(Commands.literal("stop").executes(MaidProfilerCommands::stop))
                                .then(Commands.literal("report").executes(MaidProfilerCommands::report)))));
    }

    static void send(CommandSourceStack source, List<MaidProfileLines.Line> report) {
        for (MaidProfileLines.Line line : report) {
            source.sendSuccess(() -> Component.translatableWithFallback(line.key(), line.english(), line.args()), false);
        }
    }

    private static int start(CommandContext<CommandSourceStack> context, int seconds) {
        switch (MaidProfiler.start(seconds, context.getSource())) {
            case ALREADY_ACTIVE -> {
                context.getSource().sendFailure(Component.translatable("frmc.maid.profile.already_active"));
                return 0;
            }
            case NO_MAID_TYPE -> {
                context.getSource().sendFailure(Component.translatable("frmc.maid.profile.unavailable"));
                return 0;
            }
            default -> {
                context.getSource().sendSuccess(() -> Component.translatable("frmc.maid.profile.started", seconds), true);
                return 1;
            }
        }
    }

    private static int stop(CommandContext<CommandSourceStack> context) {
        if (!MaidProfiler.stop()) {
            context.getSource().sendFailure(Component.translatable("frmc.maid.profile.not_active"));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("frmc.maid.profile.stopped"), true);
        return 1;
    }

    private static int report(CommandContext<CommandSourceStack> context) {
        List<MaidProfileLines.Line> report = MaidProfiler.lastReport();
        if (report == null) {
            context.getSource().sendFailure(Component.translatable("frmc.maid.profile.report.missing"));
            return 0;
        }
        send(context.getSource(), report);
        return 1;
    }
}
