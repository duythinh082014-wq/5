package com.laurashop.shop;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

import java.util.ArrayList;
import java.util.List;

public class ShopState extends PersistentState {
    public boolean starterGiven = false;
    public boolean styleLocked = false;
    public String selectedStyle = "OAK";
    public int money = 0;
    public boolean hasMarketing = false;
    public long lastDay = -1;
    public final List<BranchData> branches = new ArrayList<>();

    public static ShopState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(
                ShopState::fromNbt,
                ShopState::new,
                "laurashop_state_v3"
        );
    }

    public static ShopState fromNbt(NbtCompound nbt) {
        ShopState s = new ShopState();
        s.starterGiven = nbt.getBoolean("StarterGiven");
        s.styleLocked = nbt.getBoolean("StyleLocked");
        s.selectedStyle = nbt.getString("SelectedStyle");
        if (s.selectedStyle.isEmpty()) s.selectedStyle = "OAK";
        s.money = nbt.getInt("Money");
        s.hasMarketing = nbt.getBoolean("HasMarketing");
        s.lastDay = nbt.getLong("LastDay");
        NbtList list = nbt.getList("Branches", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            s.branches.add(BranchData.fromNbt(list.getCompound(i)));
        }
        return s;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.putBoolean("StarterGiven", starterGiven);
        nbt.putBoolean("StyleLocked", styleLocked);
        nbt.putString("SelectedStyle", selectedStyle);
        nbt.putInt("Money", money);
        nbt.putBoolean("HasMarketing", hasMarketing);
        nbt.putLong("LastDay", lastDay);
        NbtList list = new NbtList();
        for (BranchData b : branches) list.add(b.toNbt());
        nbt.put("Branches", list);
        return nbt;
    }
}
