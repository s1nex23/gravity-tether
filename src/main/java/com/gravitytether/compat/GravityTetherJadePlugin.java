package com.gravitytether.compat;

import com.gravitytether.GravityTether;
import com.gravitytether.item.GravityChargerBlock;
import com.gravitytether.item.GravityChargerEntity;
import com.gravitytether.item.GravityWellBlock;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.config.IPluginConfig;

public final class GravityTetherJadePlugin implements IWailaPlugin {
    private static final String ENERGY = "GravityEnergy";

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(ChargerProvider.INSTANCE, GravityChargerEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(WellProvider.INSTANCE, GravityWellBlock.class);
        registration.registerBlockComponent(ChargerProvider.INSTANCE, GravityChargerBlock.class);
    }

    private enum WellProvider implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public ResourceLocation getUid() {
            return GravityTether.id("well_mode");
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            var mode = accessor.getBlockState().getValue(GravityWellBlock.MODE);
            tooltip.add(Component.translatable("jade.gravitytether.well_mode",
                    Component.translatable("jade.gravitytether.mode." + mode.getSerializedName())));
        }
    }

    private enum ChargerProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public ResourceLocation getUid() {
            return GravityTether.id("charger_energy");
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof GravityChargerEntity charger) {
                data.putInt(ENERGY, charger.energy());
            }
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (data.contains(ENERGY)) {
                tooltip.add(Component.translatable("jade.gravitytether.charger_energy",
                        data.getInt(ENERGY), GravityChargerEntity.CAPACITY));
            }
        }
    }
}
