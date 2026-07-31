package com.gmail.bobason01.petmanager.gui;

import com.gmail.bobason01.petmanager.model.PetData;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class GuiHolder implements InventoryHolder {

    public enum Type {
        MAIN, MENU, STAT, EQUIPMENT, STORAGE, EXPEDITION
    }

    private final Type type;
    private final PetData petData;
    private Inventory inventory;

    public GuiHolder(Type type) {
        this(type, null);
    }

    public GuiHolder(Type type, PetData petData) {
        this.type = type;
        this.petData = petData;
    }

    public Type getType() {
        return type;
    }

    public PetData getPetData() {
        return petData;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public static boolean isType(InventoryHolder holder, Type type) {
        return holder instanceof GuiHolder h && h.type == type;
    }

    public static GuiHolder from(InventoryHolder holder) {
        return holder instanceof GuiHolder h ? h : null;
    }
}
