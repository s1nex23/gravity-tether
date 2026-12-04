package com.gravitytether.client;

import com.gravitytether.GravityTether;
import com.gravitytether.registry.ModContent;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

final class GravityArmorRenderer {
    private GravityArmorRenderer() {}

    static void register() {
        var outer = createModel(false);
        var inner = createModel(true);
        ArmorRenderer.register((matrices, vertices, stack, entity, slot, modelLight, contextModel) -> {
            var armor = slot == EquipmentSlot.LEGS ? inner : outer;
            contextModel.copyPropertiesTo(armor);
            armor.setAllVisible(false);
            switch (slot) {
                case HEAD -> armor.head.visible = true;
                case CHEST -> {
                    armor.body.visible = true;
                    armor.rightArm.visible = true;
                    armor.leftArm.visible = true;
                }
                case LEGS, FEET -> {
                    armor.body.visible = slot == EquipmentSlot.LEGS;
                    armor.rightLeg.visible = true;
                    armor.leftLeg.visible = true;
                }
                default -> { return; }
            }
            ArmorRenderer.renderPart(matrices, vertices, modelLight, stack, armor,
                    GravityTether.id(slot == EquipmentSlot.LEGS ? "textures/models/armor/gravity_layer_2.png"
                            : "textures/models/armor/gravity_layer_1.png"));
        }, ModContent.GRAVITY_HELMET, ModContent.GRAVITY_CHESTPLATE,
                ModContent.GRAVITY_LEGGINGS, ModContent.REPULSOR_BOOTS);
    }

    private static HumanoidModel<LivingEntity> createModel(boolean inner) {
        var mesh = HumanoidModel.createMesh(new CubeDeformation(inner ? 0.5F : 1), 0);
        var root = mesh.getRoot();
        if (inner) {
            addKnee(root.getChild("right_leg"));
            addKnee(root.getChild("left_leg"));
        } else {
            var head = root.getChild("head");
            head.addOrReplaceChild("visor", CubeListBuilder.create()
                    .texOffs(0, 32).addBox(-4, -6.5F, -6, 8, 3, 2)
                    .texOffs(24, 32).addBox(-3, -5.5F, -6.5F, 6, 1, 1), PartPose.ZERO);
            head.addOrReplaceChild("crest", CubeListBuilder.create()
                    .texOffs(0, 44).addBox(-1, -11, -2, 2, 3, 6), PartPose.ZERO);
            addHorn(head, "left_horn", 4, 0.42F);
            addHorn(head, "right_horn", -4, -0.42F);

            var body = root.getChild("body");
            body.addOrReplaceChild("plastron", CubeListBuilder.create()
                    .texOffs(0, 32).addBox(-4.5F, 1, -4, 9, 6, 2), PartPose.ZERO);
            body.addOrReplaceChild("reactor", CubeListBuilder.create()
                    .texOffs(24, 32).addBox(-1.5F, -1.5F, -1, 3, 3, 1)
                    .texOffs(24, 40).addBox(-0.75F, -0.75F, -1.5F, 1.5F, 1.5F, 1),
                    PartPose.offsetAndRotation(0, 4, -4, 0, 0, (float) Math.PI / 4));
            addPauldron(root.getChild("right_arm"), -2, -0.24F);
            addPauldron(root.getChild("left_arm"), 2, 0.24F);
        }
        return new HumanoidModel<>(LayerDefinition.create(mesh, 64, 64).bakeRoot());
    }

    private static void addHorn(PartDefinition head, String name, float x, float tilt) {
        head.addOrReplaceChild(name, CubeListBuilder.create()
                .texOffs(0, 44).addBox(-1, -4, -1, 2, 4, 3)
                .texOffs(24, 40).addBox(-0.5F, -5, -0.5F, 1, 2, 2),
                PartPose.offsetAndRotation(x, -7, 0, -0.35F, 0, tilt));
    }

    private static void addPauldron(PartDefinition arm, float x, float tilt) {
        arm.addOrReplaceChild("pauldron", CubeListBuilder.create()
                    .texOffs(34, 44).addBox(-3.5F, -1, -4, 7, 4, 8)
                .texOffs(0, 44).addBox(-2.5F, -2, -3, 5, 2, 6)
                .texOffs(24, 40).addBox(-2, 0, -4.25F, 4, 1, 1),
                PartPose.offsetAndRotation(x, -2, 0, 0, 0, tilt));
    }

    private static void addKnee(PartDefinition leg) {
        leg.addOrReplaceChild("knee", CubeListBuilder.create()
                .texOffs(0, 32).addBox(-2.5F, 3, -3.5F, 5, 4, 2)
                .texOffs(24, 32).addBox(-1.5F, 4, -4, 3, 1, 1)
                .texOffs(0, 44).addBox(-2, 7, -3, 4, 4, 1), PartPose.ZERO);
    }
}
