package com.laurashop;

import com.laurashop.item.ModItems;
import com.laurashop.shop.BrewAnimationManager;
import com.laurashop.shop.ShopCommand;
import com.laurashop.shop.ShopManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LauraShopMod implements ModInitializer {
    public static final String MOD_ID = "laurashop";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ModItems.register();

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                ShopManager.onPlayerJoin(handler.player)
        );
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) ->
                ShopManager.onChatMessage(sender, message.getContent().getString())
        );
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ShopManager.tickServer(server);
            BrewAnimationManager.tickServer(server);
        });
        UseEntityCallback.EVENT.register(ShopManager::onUseEntity);
        UseBlockCallback.EVENT.register(ShopManager::onUseBlock);
        AttackEntityCallback.EVENT.register(ShopManager::onAttackEntity);
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                ShopCommand.register(dispatcher)
        );
    }
}
