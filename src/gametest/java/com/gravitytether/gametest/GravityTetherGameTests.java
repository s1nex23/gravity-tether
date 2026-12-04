package com.gravitytether.gametest;

import com.mojang.authlib.GameProfile;
import com.gravitytether.GravityTether;
import com.gravitytether.item.GravityChargerEntity;
import com.gravitytether.item.GravityEnergy;
import com.gravitytether.item.GravitySwordItem;
import com.gravitytether.mechanic.GravityArmor;
import com.gravitytether.mechanic.GravityMechanics;
import com.gravitytether.mechanic.GravityWellManager;
import com.gravitytether.mechanic.TetherAnchor;
import com.gravitytether.mechanic.TetherManager;
import com.gravitytether.registry.ModContent;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class GravityTetherGameTests {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void wellItemPlacesRegisteredBlock(GameTestHelper test) {
        test.assertTrue(ModContent.GRAVITY_WELL.asItem() == ModContent.GRAVITY_WELL_ITEM,
                "Колодцу должен соответствовать его предмет");
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void craftingRecipesLoad(GameTestHelper test) {
        var recipes = test.getLevel().getRecipeManager();
        for (String id : new String[] {"gravity_harpoon", "gravity_well", "gravity_core", "tether_anchor",
                "gravity_sword", "gravity_pickaxe", "gravity_helmet", "gravity_chestplate", "gravity_leggings",
                "repulsor_boots", "gravity_capacitor"}) {
            test.assertTrue(recipes.byKey(GravityTether.id(id)).isPresent(), "Отсутствует рецепт " + id);
        }
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void gravityWaveDamagesAndPushesEnemies(GameTestHelper test) {
        var player = survivalPlayer(test);
        var start = test.absoluteVec(new Vec3(1.5, 2.5, 1.5));
        player.setPos(start.x, start.y, start.z);
        player.setShiftKeyDown(true);
        var sword = new ItemStack(ModContent.GRAVITY_SWORD);
        player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        var enemy = test.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(3.5, 2.5, 1.5));
        var distant = test.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(5.5, 2.5, 5.5));
        float initialHealth = enemy.getHealth();
        float distantHealth = distant.getHealth();

        sword.use(test.getLevel(), player, InteractionHand.MAIN_HAND);

        test.assertTrue(enemy.getHealth() < initialHealth && enemy.getDeltaMovement().x > 0.9,
                "Грави-волна должна ранить врага и отбросить его от игрока");
        test.assertTrue(distant.getHealth() == distantHealth,
                "Грави-волна не должна поражать цели за пределами пяти блоков");
        test.assertTrue(GravityEnergy.get(sword) == 9_850, "Грави-волна должна расходовать 150 GE");
        player.discard();
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void freshChestplateDoesNotGlide(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel();
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModContent.GRAVITY_CHESTPLATE));
        player.setOnGround(false);
        player.setDeltaMovement(0, -0.5, 0);

        test.assertFalse(GravityArmor.canGlide(player), "Парение нового нагрудника должно быть выключено");
        player.discard();
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void singularityPullsAndHighlightsPassiveMobs(GameTestHelper test) {
        var player = survivalPlayer(test);
        var start = test.absoluteVec(new Vec3(1.5, 2.5, 1.5));
        player.setPos(start.x, start.y, start.z);
        player.setYRot(0);
        player.setXRot(0);
        player.setShiftKeyDown(true);
        var sword = new ItemStack(ModContent.GRAVITY_SWORD);
        player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        var pig = test.spawnWithNoFreeWill(EntityType.PIG, new Vec3(3.5, 2.5, 1.5));

        GravitySwordItem.toggleMode(player, InteractionHand.MAIN_HAND);
        sword.use(test.getLevel(), player, InteractionHand.MAIN_HAND);

        test.assertTrue(pig.hasEffect(MobEffects.GLOWING) && pig.getDeltaMovement().x < 0
                        && pig.getDeltaMovement().z > 0,
                "Сингулярный стяг должен подсветить моба и притянуть его к точке перед игроком");
        test.assertTrue(GravityEnergy.get(sword) == 9_850, "Сингулярный стяг должен расходовать 150 GE");
        player.discard();
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void capacitorChargesOnlyWhenEnabled(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel();
        var capacitor = new ItemStack(ModContent.GRAVITY_CAPACITOR);
        var gun = new ItemStack(ModContent.GRAVITY_GUN);
        player.getInventory().setItem(0, capacitor);
        player.getInventory().setItem(1, gun);
        test.assertTrue(GravityEnergy.capacity(capacitor) == 50_000, "Аккумулятор должен вмещать 50 000 GE");
        GravityEnergy.transfer(gun, capacitor, 10_000);
        capacitor.inventoryTick(test.getLevel(), player, 0, true);
        test.assertTrue(GravityEnergy.get(gun) == 0, "Выключенный аккумулятор не должен передавать GE");

        player.setShiftKeyDown(true);
        capacitor.use(test.getLevel(), player, InteractionHand.MAIN_HAND);
        capacitor.inventoryTick(test.getLevel(), player, 0, true);
        int recovered = GravityEnergy.get(gun);
        test.assertTrue(recovered > 0 && GravityEnergy.get(capacitor) == 10_000 - recovered,
                "Аккумулятор должен заряжать пушку с сохранением общего заряда");
        player.discard();
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void chargerFillsCapacitorBeyondToolCapacity(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel();
        var pos = new BlockPos(2, 2, 2);
        test.setBlock(pos, ModContent.GRAVITY_CHARGER);
        var charger = (GravityChargerEntity) test.getLevel().getBlockEntity(test.absolutePos(pos));
        var capacitor = new ItemStack(ModContent.GRAVITY_CAPACITOR);
        GravityEnergy.transfer(new ItemStack(ModContent.GRAVITY_GUN), capacitor, 10_000);
        var target = charger.createMenu(1, player.getInventory(), player).getSlot(1);
        test.assertTrue(target.mayPlace(capacitor), "Зарядник должен принимать аккумулятор");
        target.set(capacitor);
        charger.addEnergy(25);
        test.runAfterDelay(3, () -> {
            test.assertTrue(GravityEnergy.get(capacitor) == 10_025 && charger.energy() == 0,
                    "Зарядник должен передавать GE в аккумулятор выше лимита обычного инструмента");
            player.discard();
            test.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void drillWorksOnSoftBlocks(GameTestHelper test) {
        var drill = new ItemStack(ModContent.GRAVITY_PICKAXE);
        for (var block : new Block[] {Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.SAND,
                Blocks.GRAVEL, Blocks.CLAY, Blocks.SNOW_BLOCK, Blocks.PODZOL, Blocks.NETHERRACK}) {
            var state = block.defaultBlockState();
            test.assertTrue(drill.getDestroySpeed(state) > 1 && drill.isCorrectToolForDrops(state),
                    "Бур должен быстро добывать блок " + block);
        }
        test.assertTrue(drill.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()) == 1
                        && drill.getDestroySpeed(Blocks.OAK_LEAVES.defaultBlockState()) == 1,
                "Бур должен медленно добывать дерево и листву");
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void drillMinesSoftBlocksInAreaMode(GameTestHelper test) {
        var player = survivalPlayer(test);
        var drill = new ItemStack(ModContent.GRAVITY_PICKAXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, drill);
        player.setShiftKeyDown(true);
        drill.use(test.getLevel(), player, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);

        var center = new BlockPos(3, 3, 4);
        var absolute = test.absolutePos(center);
        player.setPos(absolute.getX() + 0.5, absolute.getY() + 0.5 - player.getEyeHeight(), absolute.getZ() - 2);
        player.setYRot(0);
        player.setXRot(0);
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                test.setBlock(center.offset(x, y, 0), x == 0 ? Blocks.PODZOL : Blocks.CLAY);
            }
        }

        test.assertTrue(player.gameMode.destroyBlock(absolute), "Бур должен разрушить центральный блок");
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                test.assertBlockPresent(Blocks.AIR, center.offset(x, y, 0));
            }
        }
        player.discard();
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void liftRaisesDrops(GameTestHelper test) {
        Vec3 center = test.absoluteVec(new Vec3(3.5, 2.5, 3.5));
        ItemEntity drop = drop(test, center);

        GravityWellManager.place(test.getLevel(), center, true);
        test.runAfterDelay(3, () -> {
            test.assertTrue(drop.getY() > center.y, "Поле подъёма должно поднимать дроп");
            drop.discard();
            test.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 80)
    public void tetherPullsMobsAndDamagesThemOnce(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        var first = test.spawnWithNoFreeWill(EntityType.PIG, new Vec3(1.5, 2.5, 3.5));
        var second = test.spawnWithNoFreeWill(EntityType.PIG, new Vec3(5.5, 2.5, 3.5));
        first.setNoGravity(true);
        second.setNoGravity(true);
        float initialHealth = first.getHealth();
        double initialDistance = first.distanceToSqr(second);

        TetherManager.hit(owner, TetherAnchor.entity(first));
        TetherManager.hit(owner, TetherAnchor.entity(second));
        test.runAfterDelay(5, () -> test.assertTrue(first.distanceToSqr(second) < initialDistance,
                "Энергетическая связка должна стягивать мобов"));
        test.runAfterDelay(55, () -> {
            test.assertTrue(first.getHealth() == initialHealth - 4.0F
                            && second.getHealth() == initialHealth - 4.0F,
                    "Столкновение должно нанести каждому мобу урон ровно один раз");
            owner.discard();
            first.discard();
            second.discard();
            test.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void harpoonProtectsOnlyTheFirstFall(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel();
        Vec3 start = test.absoluteVec(new Vec3(1.5, 2.5, 3.5));
        player.setPos(start.x, start.y, start.z);
        BlockPos target = new BlockPos(5, 3, 3);
        test.setBlock(target, Blocks.STONE);

        GravityMechanics.hit(player, blockAnchor(test, target), false);
        test.assertTrue(player.getDeltaMovement().x > 0, "Гарпун должен тянуть игрока к блоку");
        var damageSources = test.getLevel().damageSources();
        var damageHook = ServerLivingEntityEvents.ALLOW_DAMAGE.invoker();
        test.assertTrue(damageHook.allowDamage(player, damageSources.generic(), 3),
                "Защита не должна блокировать обычный урон");
        test.assertFalse(damageHook.allowDamage(player, damageSources.fall(), 3),
                "Первый урон от падения должен быть погашен");
        test.assertTrue(damageHook.allowDamage(player, damageSources.fall(), 3),
                "Защита должна расходоваться после первого падения");
        player.discard();
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void harpoonStepsOverFenceWhileAirborne(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel();
        Vec3 start = test.absoluteVec(new Vec3(2.5, 2, 3.5));
        player.setPos(start.x, start.y, start.z);
        player.setOnGround(false);
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModContent.GRAVITY_LEGGINGS));
        test.setBlock(new BlockPos(3, 2, 3), Blocks.OAK_FENCE);
        BlockPos target = new BlockPos(6, 4, 3);
        test.setBlock(target, Blocks.STONE);

        GravityMechanics.hit(player, blockAnchor(test, target), false);
        player.move(MoverType.SELF, new Vec3(1.1, 0, 0));
        test.assertTrue(Math.abs(player.getY() - start.y - 1.5) < 0.001,
                "Поножи должны поднять летящего игрока над забором");
        player.discard();
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void glideTurnsAgainstPreviousVelocity(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel();
        player.setYRot(0);
        player.setDeltaMovement(0, -0.5, -0.25);
        for (int tick = 0; tick < 8; tick++) {
            GravityArmor.glide(player, new Vec3(0, 0, 1));
        }
        Vec3 velocity = player.getDeltaMovement();
        test.assertTrue(velocity.z >= 0.24 && velocity.y < 0 && velocity.y >= -0.12,
                "Планирование должно развернуть игрока и сохранить скорость при снижении");
        player.discard();
        test.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void removedBlockBreaksTether(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        var mob = test.spawnWithNoFreeWill(EntityType.PIG, new Vec3(3.5, 2.5, 3.5));
        mob.setNoGravity(true);
        BlockPos target = new BlockPos(3, 6, 3);
        test.setBlock(target, Blocks.STONE);
        TetherManager.hit(owner, TetherAnchor.entity(mob));
        TetherManager.hit(owner, blockAnchor(test, target));

        test.runAfterDelay(3, () -> {
            test.assertTrue(mob.getDeltaMovement().y > 0, "Потолочный якорь должен тянуть моба вверх");
            test.destroyBlock(target);
            mob.setDeltaMovement(Vec3.ZERO);
        });
        test.runAfterDelay(6, () -> {
            test.assertTrue(mob.getDeltaMovement().lengthSqr() < 0.0001,
                    "Разрушенный блок не должен тянуть моба");
            owner.discard();
            mob.discard();
            test.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, timeoutTicks = 260)
    public void singularityPullsDropsAndExpires(GameTestHelper test) {
        Vec3 center = test.absoluteVec(new Vec3(3.5, 3.5, 3.5));
        Vec3 start = center.add(2, 0, 0);
        ItemEntity drop = drop(test, start);
        GravityWellManager.place(test.getLevel(), center, false);

        test.runAfterDelay(4, () -> {
            test.assertTrue(drop.position().distanceToSqr(center) < start.distanceToSqr(center),
                    "Сингулярность должна притягивать дроп к центру");
            drop.discard();
        });
        test.runAfterDelay(241, () -> {
            ItemEntity freshDrop = drop(test, start);
            test.runAfterDelay(4, () -> {
                test.assertTrue(freshDrop.position().distanceToSqr(start) < 0.0001,
                        "Поле должно исчезнуть через 240 тиков");
                freshDrop.discard();
                test.succeed();
            });
        });
    }

    private static ServerPlayer survivalPlayer(GameTestHelper test) {
        var level = test.getLevel();
        var server = level.getServer();
        var player = new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), "test-gravity"));
        server.getPlayerList().placeNewPlayer(new Connection(PacketFlow.SERVERBOUND), player);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static ItemEntity drop(GameTestHelper test, Vec3 position) {
        ItemEntity drop = new ItemEntity(test.getLevel(), position.x, position.y, position.z,
                new ItemStack(Items.COBBLESTONE), 0, 0, 0);
        drop.setNoGravity(true);
        test.getLevel().addFreshEntity(drop);
        return drop;
    }

    private static TetherAnchor blockAnchor(GameTestHelper test, BlockPos relativePos) {
        BlockPos pos = test.absolutePos(relativePos);
        Vec3 lowerFace = Vec3.atBottomCenterOf(pos);
        return TetherAnchor.block(test.getLevel(), new BlockHitResult(lowerFace, Direction.DOWN, pos, false));
    }
}
