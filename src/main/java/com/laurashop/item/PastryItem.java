package com.laurashop.item;

import com.laurashop.shop.ShopManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.world.World;

public class PastryItem extends Item {
    public PastryItem(Settings settings) { super(settings); }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        PlayerEntity player = context.getPlayer();
        World world = context.getWorld();
        if (player != null && player.isSneaking()) {
            if (!world.isClient && world instanceof ServerWorld sw && player instanceof ServerPlayerEntity sp) {
                ShopManager.placePastry(sw, sp, context.getBlockPos(), context.getStack());
            }
            return ActionResult.SUCCESS;
        }
        return super.useOnBlock(context);
    }
}
