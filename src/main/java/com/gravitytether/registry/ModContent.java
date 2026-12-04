package com.gravitytether.registry;

import com.gravitytether.GravityTether;
import com.gravitytether.item.GravityChargerBlock;
import com.gravitytether.item.GravityCapacitorItem;
import com.gravitytether.item.GravityArmorItem;
import com.gravitytether.item.GravityChargerMenu;
import com.gravitytether.item.GravityTooltips;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import com.gravitytether.item.GravityChargerEntity;
import com.gravitytether.item.GravityEnergyItem;
import com.gravitytether.item.GravitySwordItem;
import com.gravitytether.item.GravityPickaxeItem;
import com.gravitytether.item.GravityGrenadeItem;
import com.gravitytether.item.GravityHarpoonItem;
import com.gravitytether.item.RecallBeaconItem;
import com.gravitytether.item.RepulsorBootsItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.level.block.entity.BlockEntityType;
import com.gravitytether.item.GravityWellBlock;
import com.gravitytether.item.GravityWellItem;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class ModContent {
	public static final Item GRAVITY_HARPOON = registerItem("gravity_harpoon",
		new GravityHarpoonItem(new Item.Properties().stacksTo(1)));
	public static final Block GRAVITY_WELL = Registry.register(BuiltInRegistries.BLOCK,
		GravityTether.id("gravity_well"),
		new GravityWellBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).noOcclusion()));
	public static final Item GRAVITY_WELL_ITEM = registerItem("gravity_well",
		new GravityWellItem(GRAVITY_WELL, new Item.Properties().stacksTo(1)));
	public static final Item GRAVITY_GUN = registerItem("gravity_gun", new GravityEnergyItem(new Item.Properties().stacksTo(1)));
	public static final Item GRAVITY_SWORD = registerItem("gravity_sword", new GravitySwordItem(new Item.Properties().fireResistant()));
	public static final Item GRAVITY_PICKAXE = registerItem("gravity_pickaxe", new GravityPickaxeItem(new Item.Properties().fireResistant()));
    public static final Item GRAVITY_CAPACITOR = registerItem("gravity_capacitor",
            new GravityCapacitorItem(new Item.Properties().stacksTo(1).fireResistant()));
	public static final Item RECALL_BEACON = registerItem("recall_beacon",
		new RecallBeaconItem(new Item.Properties().stacksTo(1)));
	public static final Item GRAVITY_CORE = registerItem("gravity_core", describedItem());
	public static final Item SINGULARITY_CORE = registerItem("singularity_core", describedItem());
	public static final Item TETHER_ANCHOR = registerItem("tether_anchor", describedItem());

	public static final Item GRAVITY_GRENADE = registerItem("gravity_grenade",
        new GravityGrenadeItem(new Item.Properties().stacksTo(16)));
    public static final Item GRAVITY_HELMET = registerArmor("gravity_helmet", ArmorItem.Type.HELMET);
    public static final Item GRAVITY_CHESTPLATE = registerArmor("gravity_chestplate", ArmorItem.Type.CHESTPLATE);
    public static final Item GRAVITY_LEGGINGS = registerArmor("gravity_leggings", ArmorItem.Type.LEGGINGS);
    public static final Item REPULSOR_BOOTS = registerItem("repulsor_boots",
        new RepulsorBootsItem(new Item.Properties().fireResistant()));

    public static final Block GRAVITY_CHARGER = Registry.register(BuiltInRegistries.BLOCK,
            GravityTether.id("gravity_charger"),
            new GravityChargerBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).noOcclusion()));
    public static final Item GRAVITY_CHARGER_ITEM = registerItem("gravity_charger",
            new BlockItem(GRAVITY_CHARGER, new Item.Properties()) {
                @Override
                public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level,
                        java.util.List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
                    GravityTooltips.append(stack, tooltip);
                }
            });
    public static final MenuType<GravityChargerMenu> GRAVITY_CHARGER_MENU =
            Registry.register(BuiltInRegistries.MENU, GravityTether.id("gravity_charger"),
                    new MenuType<>(GravityChargerMenu::new, FeatureFlags.VANILLA_SET));
    public static final BlockEntityType<GravityChargerEntity> GRAVITY_CHARGER_ENTITY =
            Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, GravityTether.id("gravity_charger"),
                    BlockEntityType.Builder.of(GravityChargerEntity::new, GRAVITY_CHARGER).build(null));

	public static final SoundEvent HARPOON_FIRE = registerSound("harpoon_fire");
	public static final SoundEvent HARPOON_HIT = registerSound("harpoon_hit");
	public static final SoundEvent TETHER_LINK = registerSound("tether_link");
	public static final SoundEvent WELL_ACTIVATE = registerSound("well_activate");

	private ModContent() {
	}

	public static void initialize() {
		GravityPickaxeItem.initialize();
		GravitySwordItem.initialize();
		CreativeModeTab tab = FabricItemGroup.builder()
			.title(Component.translatable("itemGroup.gravitytether"))
			.icon(() -> new ItemStack(GRAVITY_HARPOON))
			.displayItems((parameters, output) -> {
				output.accept(GRAVITY_HARPOON);
				output.accept(GRAVITY_GUN);
				output.accept(GRAVITY_SWORD);
				output.accept(GRAVITY_PICKAXE);
				output.accept(RECALL_BEACON);
				output.accept(GRAVITY_WELL_ITEM);
				output.accept(GRAVITY_CORE);
                output.accept(SINGULARITY_CORE);
                output.accept(GRAVITY_CHARGER_ITEM);
                output.accept(GRAVITY_CAPACITOR);
				output.accept(TETHER_ANCHOR);
                output.accept(GRAVITY_GRENADE);
                output.accept(GRAVITY_HELMET);
                output.accept(GRAVITY_CHESTPLATE);
                output.accept(GRAVITY_LEGGINGS);
                output.accept(REPULSOR_BOOTS);
			})
			.build();
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, GravityTether.id("main"), tab);
	}

    private static Item registerArmor(String id, ArmorItem.Type type) {
        return registerItem(id, new GravityArmorItem(type, new Item.Properties().fireResistant()));
    }

	private static Item describedItem() {
        return new Item(new Item.Properties()) {
            @Override
            public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level,
                    java.util.List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
                GravityTooltips.append(stack, tooltip);
            }
        };
    }

    private static Item registerItem(String name, Item item) {
		return Registry.register(BuiltInRegistries.ITEM, GravityTether.id(name), item);
	}

	private static SoundEvent registerSound(String name) {
		ResourceLocation id = GravityTether.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}
}
