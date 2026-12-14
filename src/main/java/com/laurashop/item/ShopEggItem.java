package com.laurashop.item;

import com.laurashop.shop.ShopManager;
import com.laurashop.shop.ShopState;
import com.laurashop.shop.ShopStyle;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;

public class ShopEggItem extends Item {
    private final ShopStyle style;
    private final boolean isBranchEgg;

    public ShopEggItem(ShopStyle style, boolean isBranchEgg, Settings settings) {
        super(settings);
        this.style = style;
        this.isBranchEgg = isBranchEgg;
    }

    public ShopStyle getStyle() { return style; }
    public boolean isBranchEgg() { return isBranchEgg; }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        if (context.getWorld().isClient || !(context.getPlayer() instanceof ServerPlayerEntity player)) {
            return ActionResult.SUCCESS;
        }
        ShopStyle chosen = this.style;
        if (chosen == null && player.getServer() != null) {
            chosen = ShopStyle.valueOf(ShopState.get(player.getServer()).selectedStyle);
        }
        BlockPos pos = context.getBlockPos().up();
        ShopManager.requestPreview(player, pos, chosen, isBranchEgg);
        return ActionResult.CONSUME;
    }
}
