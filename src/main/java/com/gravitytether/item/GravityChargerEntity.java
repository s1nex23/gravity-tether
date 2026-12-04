package com.gravitytether.item;

import com.gravitytether.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class GravityChargerEntity extends BlockEntity implements MenuProvider {
    public static final int CAPACITY = 10_000;
    private static final int TRANSFER_PER_TICK = 25;
    private int energy;
    private final SimpleContainer inventory = new SimpleContainer(2);

    public int energy() {
        return energy;
    }

    public GravityChargerEntity(BlockPos pos, BlockState state) {
        super(ModContent.GRAVITY_CHARGER_ENTITY, pos, state);
        inventory.addListener(container -> setChanged());
    }

    SimpleContainer inventory() {
        return inventory;
    }

    public void addEnergy(int amount) {
        int updated = Mth.clamp(energy + amount, 0, CAPACITY);
        if (energy != updated) {
            energy = updated;
            setChanged();
        }
    }

    static int fuelValue(ItemStack stack) {
        if (stack.is(ModContent.GRAVITY_CORE)) return 1_500;
        if (stack.is(ModContent.SINGULARITY_CORE)) return CAPACITY;
        return 0;
    }

    static boolean isChargeable(ItemStack stack) {
        return GravityEnergy.isChargeable(stack);
    }

    void tick() {
        ItemStack fuel = inventory.getItem(0);
        int value = fuelValue(fuel);
        if (value > 0 && value <= CAPACITY - energy) {
            inventory.removeItem(0, 1);
            addEnergy(value);
        }

        ItemStack tool = inventory.getItem(1);
        if (energy == 0 || !isChargeable(tool)) return;
        int charge = GravityEnergy.get(tool);
        int transfer = Math.min(TRANSFER_PER_TICK, Math.min(energy, GravityEnergy.capacity(tool) - charge));
        if (transfer > 0) {
            GravityEnergy.set(tool, charge + transfer);
            addEnergy(-transfer);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.gravitytether.gravity_charger");
    }

    @Override
    public GravityChargerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new GravityChargerMenu(id, playerInventory, inventory, new DataSlot() {
            @Override
            public int get() {
                return energy;
            }

            @Override
            public void set(int value) {
                // ???? ?????????????? ???????? ???????????? ?????????????????? ??????????????.
            }
        }, viewer -> level != null && level.getBlockEntity(worldPosition) == this
                && viewer.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                        worldPosition.getZ() + 0.5) <= 64);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energy = Mth.clamp(tag.getInt("GravityEnergy"), 0, CAPACITY);
        inventory.setItem(0, ItemStack.of(tag.getCompound("Fuel")));
        inventory.setItem(1, ItemStack.of(tag.getCompound("Tool")));
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("GravityEnergy", energy);
        tag.put("Fuel", inventory.getItem(0).save(new CompoundTag()));
        tag.put("Tool", inventory.getItem(1).save(new CompoundTag()));
    }
}

