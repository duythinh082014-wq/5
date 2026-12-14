package com.laurashop.shop;

public enum ShopStyle {
    OAK("Quán Cà Phê Gỗ Mộc"),
    MODERN("Quán Cà Phê Hiện Đại"),
    BAMBOO("Quán Cà Phê Sân Vườn");

    private final String displayName;
    ShopStyle(String displayName) { this.displayName = displayName; }
    public String getDisplayName() { return displayName; }
}
