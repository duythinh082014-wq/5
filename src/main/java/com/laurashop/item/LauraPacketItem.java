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
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class LauraPacketItem extends Item {
    public LauraPacketItem(Settings settings) { super(settings); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack packetStack = user.getStackInHand(hand);
        if (world.isClient || !(user instanceof ServerPlayerEntity player)) {
            return TypedActionResult.success(packetStack);
        }
        if (BrewAnimationManager.isBrewing(player)) {
            player.sendMessage(Text.literal("⏳ Đang pha rồi, chờ xíu nha!").formatted(Formatting.YELLOW), true);
            return TypedActionResult.fail(packetStack);
        }
        PlayerInventory inv = player.getInventory();
        int cupSlot = findSlot(inv, ModItems.GLASS_CUP);
        int stickSlot = findSlot(inv, Items.STICK);
        int waterSlot = findSlot(inv, Items.WATER_BUCKET);
        if (cupSlot == -1 || stickSlot == -1 || waterSlot == -1) {
            String missing = "";
            if (cupSlot == -1) missing += "[Cốc thủy tinh] ";
            if (stickSlot == -1) missing += "[Que gỗ] ";
            if (waterSlot == -1) missing += "[Xô nước] ";
            player.sendMessage(Text.literal("✖ Thiếu nguyên liệu pha tay: " + missing).formatted(Formatting.RED), true);
            return TypedActionResult.fail(packetStack);
        }
        if (!player.getAbilities().creativeMode) {
            packetStack.decrement(1);
            inv.getStack(cupSlot).decrement(1);
            inv.setStack(waterSlot, new ItemStack(Items.BUCKET));
        }
        BrewAnimationManager.startHandBrewing(player);
        return TypedActionResult.success(packetStack);
    }

    private int findSlot(PlayerInventory inv, Item item) {
        for (int i = 0; i < inv.size(); i++) {
            if (inv.getStack(i).isOf(item)) return i;
        }
        return -1;
    }
}
