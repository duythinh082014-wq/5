package com.laurashop.shop;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;

public class ShopCommand {
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("laurashop")
                .then(CommandManager.literal("confirm")
                        .executes(ctx -> {
                            ShopManager.confirmBuild(ctx.getSource().getPlayerOrThrow());
                            return 1;
                        }))
                .then(CommandManager.literal("cancel")
                        .executes(ctx -> {
                            ShopManager.cancelBuild(ctx.getSource().getPlayerOrThrow());
                            return 1;
                        }))
                .then(CommandManager.literal("branch")
                        .then(CommandManager.argument("id", IntegerArgumentType.integer(1))
                                .then(CommandManager.argument("action", StringArgumentType.word())
                                        .executes(ctx -> {
                                            ShopManager.handleBranchAction(
                                                    ctx.getSource().getPlayerOrThrow(),
                                                    IntegerArgumentType.getInteger(ctx, "id"),
                                                    StringArgumentType.getString(ctx, "action")
                                            );
                                            return 1;
                                        }))))
        );
    }
}
