package com.gravitytether;

import com.gravitytether.mechanic.GravityMechanics;
import com.gravitytether.mechanic.GravityArmor;
import com.gravitytether.registry.ModContent;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GravityTether implements ModInitializer {
	public static final String MOD_ID = "gravitytether";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModContent.initialize();
		GravityMechanics.initialize();
		GravityArmor.initialize();
	}

	public static ResourceLocation id(String path) {
		return new ResourceLocation(MOD_ID, path);
	}
}
