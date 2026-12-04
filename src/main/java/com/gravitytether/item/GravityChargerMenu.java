package com.gravitytether.item;

import com.gravitytether.registry.ModContent;
import java.util.function.Predicate;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class GravityChargerMenu extends AbstractContainerMenu {
    private final DataSlot energy;
    private final Predicate<Player> access;

    public GravityChargerMenu(int id, Inventory playerInventory) {
        this(id, playerInventory, new SimpleContainer(2), DataSlot.standalone(), player -> true);
    }

    GravityChargerMenu(int id, Inventory playerInventory, Container inventory, DataSlot energy,
            Predicate<Player> access) {
        super(ModContent.GRAVITY_CHARGER_MENU, id);
        this.energy = addDataSlot(energy);
        this.access = access;
        addSlot(new Slot(inventory, 0, 55, 42) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return GravityChargerEntity.fuelValue(stack) > 0;
            }
        });
        addSlot(new Slot(inventory, 1, 120, 42) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return GravityChargerEntity.isChargeable(stack);
            }
        });

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(playerInventory, 9 + row * 9 + column, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(playerInventory, column, 8 + column * 18, 142));
        }
    }

    public int energy() {
        return energy.get();
    }

    @Override
    public boolean stillValid(Player player) {
        return access.test(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;
        if (index < 2) {
            moved = moveItemStackTo(stack, 2, slots.size(), true);
        } else if (slots.get(0).mayPlace(stack)) {
            moved = moveItemStackTo(stack, 0, 1, false);
        } else if (slots.get(1).mayPlace(stack)) {
            moved = moveItemStackTo(stack, 1, 2, false);
        } else {
            moved = index < 29 ? moveItemStackTo(stack, 29, 38, false)
                    : moveItemStackTo(stack, 2, 29, false);
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
