package com.laurashop.item;

import com.laurashop.LauraShopMod;
import com.laurashop.shop.ShopStyle;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.FoodComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public class ModItems {
    public static final Item SHOP_OAK_EGG = register("shop_oak_egg",
            new ShopEggItem(ShopStyle.OAK, false, new Item.Settings().maxCount(1)));
    public static final Item SHOP_MODERN_EGG = register("shop_modern_egg",
            new ShopEggItem(ShopStyle.MODERN, false, new Item.Settings().maxCount(1)));
    public static final Item SHOP_BAMBOO_EGG = register("shop_bamboo_egg",
            new ShopEggItem(ShopStyle.BAMBOO, false, new Item.Settings().maxCount(1)));
    public static final Item BRANCH_EGG = register("branch_egg",
            new ShopEggItem(null, true, new Item.Settings().maxCount(16)));

    public static final Item LAURA_COFFEE_BOX = register("laura_coffee_box",
            new LauraBoxItem(new Item.Settings().maxCount(16)));
    public static final Item LAURA_COFFEE_PACKET = register("laura_coffee_packet",
            new LauraPacketItem(new Item.Settings().maxCount(64)));
    public static final Item GLASS_CUP = register("glass_cup",
            new Item(new Item.Settings().maxCount(16)));
    public static final Item LAURA_COFFEE_CUP = register("laura_coffee_cup",
            new LauraCoffeeCupItem(new Item.Settings().maxCount(16).food(
                    new FoodComponent.Builder()
                            .hunger(4).saturationModifier(0.6f).alwaysEdible()
                            .statusEffect(new StatusEffectInstance(StatusEffects.SPEED, 600, 1), 1.0f)
                            .statusEffect(new StatusEffectInstance(StatusEffects.HASTE, 600, 1), 1.0f)
                            .statusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 200, 0), 1.0f)
                            .build()
            )));

    public static final Item CASH_BILL = register("cash_bill",
            new CashBillItem(new Item.Settings().maxCount(64)));
    public static final Item COFFEE_BREWER_ITEM = register("coffee_brewer_item",
            new BrewerMachineItem(new Item.Settings().maxCount(16)));
    public static final Item COFFEE_FACTORY_ITEM = register("coffee_factory_item",
            new Item(new Item.Settings().maxCount(16)));

    public static final Item SIGN_OPEN = register("sign_open", new Item(new Item.Settings().maxCount(1)));
    public static final Item SIGN_CLOSED = register("sign_closed", new Item(new Item.Settings().maxCount(1)));
    public static final Item SERVICE_BELL = register("service_bell", new Item(new Item.Settings().maxCount(1)));
    public static final Item DEBT_STICK = register("debt_stick", new Item(new Item.Settings().maxCount(1)));
    public static final Item MACARON = register("macaron", new PastryItem(new Item.Settings().food(new FoodComponent.Builder().hunger(4).saturationModifier(0.5f).build())));
    public static final Item MOCHI = register("mochi", new PastryItem(new Item.Settings().food(new FoodComponent.Builder().hunger(4).saturationModifier(0.5f).build())));
    public static final Item TIRAMISU = register("tiramisu", new PastryItem(new Item.Settings().food(new FoodComponent.Builder().hunger(5).saturationModifier(0.6f).build())));

    public static final ItemGroup SHOP_GROUP = Registry.register(
            Registries.ITEM_GROUP,
            new Identifier(LauraShopMod.MOD_ID, "main"),
            FabricItemGroup.builder()
                    .icon(() -> new ItemStack(LAURA_COFFEE_BOX))
                    .displayName(Text.translatable("itemGroup.laurashop.main"))
                    .entries((ctx, entries) -> {
                        entries.add(SHOP_OAK_EGG);
                        entries.add(SHOP_MODERN_EGG);
                        entries.add(SHOP_BAMBOO_EGG);
                        entries.add(SERVICE_BELL);
                        entries.add(DEBT_STICK);
                        entries.add(MACARON);
                        entries.add(MOCHI);
                        entries.add(TIRAMISU);
                        entries.add(BRANCH_EGG);
                        entries.add(LAURA_COFFEE_BOX);
                        entries.add(LAURA_COFFEE_PACKET);
                        entries.add(GLASS_CUP);
                        entries.add(LAURA_COFFEE_CUP);
                        entries.add(CASH_BILL);
                        entries.add(COFFEE_BREWER_ITEM);
                        entries.add(COFFEE_FACTORY_ITEM);
                    })
                    .build()
    );

    private static Item register(String name, Item item) {
        return Registry.register(Registries.ITEM, new Identifier(LauraShopMod.MOD_ID, name), item);
    }

    public static void register() {}
}
