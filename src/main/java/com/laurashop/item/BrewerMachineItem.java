package com.laurashop.item;

import com.laurashop.shop.BrewAnimationManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class BrewerMachineItem extends Item {
    public BrewerMachineItem(Settings settings) { super(settings); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient || !(user instanceof ServerPlayerEntity player)) {
            return TypedActionResult.success(stack);
        }
        if (BrewAnimationManager.isBrewing(player)) {
            return TypedActionResult.fail(stack);
        }

        // Máy pha siêu tốc: Pha tối đa 5 ly cùng lúc, KHÔNG tốn que gỗ, KHÔNG tốn xô nước!
        PlayerInventory inv = player.getInventory();
        int totalPackets = countItem(inv, ModItems.LAURA_COFFEE_PACKET);
        int totalCups = countItem(inv, ModItems.GLASS_CUP);
        int batch = Math.min(5, Math.min(totalPackets, totalCups));

        if (batch <= 0) {
            player.sendMessage(Text.literal("⚙ Máy Pha Siêu Tốc cần ít nhất 1 Gói Laura Coffee + 1 Cốc Thủy Tinh!").formatted(Formatting.RED), true);
            return TypedActionResult.fail(stack);
        }

        if (!player.getAbilities().creativeMode) {
            consumeItem(inv, ModItems.LAURA_COFFEE_PACKET, batch);
            consumeItem(inv, ModItems.GLASS_CUP, batch);
        }

        BrewAnimationManager.startBatchBrewing(player, batch);
        return TypedActionResult.success(stack);
    }

    private int countItem(PlayerInventory inv, Item item) {
        int c = 0;
        for (int i = 0; i < inv.size(); i++) {
            if (inv.getStack(i).isOf(item)) c += inv.getStack(i).getCount();
        }
        return c;
    }

    private void consumeItem(PlayerInventory inv, Item item, int amount) {
        int left = amount;
        for (int i = 0; i < inv.size() && left > 0; i++) {
            ItemStack st = inv.getStack(i);
            if (st.isOf(item)) {
                int take = Math.min(left, st.getCount());
                st.decrement(take);
                left -= take;
            }
        }
    }
}
