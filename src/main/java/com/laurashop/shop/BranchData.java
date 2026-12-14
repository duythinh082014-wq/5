package com.laurashop.shop;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;

public class BranchData {
    public int id;
    public BlockPos origin;
    public String style = "OAK";
    public int level = 1;
    public boolean isOpen = false;
    public boolean hasStaff = false;
    public boolean hasGuard = false;
    public boolean hasFactory = false;
    public int customersToday = 0;

    public NbtCompound toNbt() {
        NbtCompound n = new NbtCompound();
        n.putInt("Id", id);
        n.putInt("X", origin.getX());
        n.putInt("Y", origin.getY());
        n.putInt("Z", origin.getZ());
        n.putString("Style", style);
        n.putInt("Level", level);
        n.putBoolean("IsOpen", isOpen);
        n.putBoolean("HasStaff", hasStaff);
        n.putBoolean("HasGuard", hasGuard);
        n.putBoolean("HasFactory", hasFactory);
        n.putInt("CustomersToday", customersToday);
        return n;
    }

    public static BranchData fromNbt(NbtCompound n) {
        BranchData b = new BranchData();
        b.id = n.getInt("Id");
        b.origin = new BlockPos(n.getInt("X"), n.getInt("Y"), n.getInt("Z"));
        b.style = n.getString("Style");
        if (b.style.isEmpty()) b.style = "OAK";
        b.level = Math.max(1, n.getInt("Level"));
        b.isOpen = n.contains("IsOpen") && n.getBoolean("IsOpen");
        b.hasStaff = n.getBoolean("HasStaff");
        b.hasGuard = n.getBoolean("HasGuard");
        b.hasFactory = n.getBoolean("HasFactory");
        b.customersToday = n.getInt("CustomersToday");
        return b;
    }
}
