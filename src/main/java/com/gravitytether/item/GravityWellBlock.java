package com.gravitytether.item;

import com.gravitytether.mechanic.GravityWellManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class GravityWellBlock extends Block {
    public static final EnumProperty<Mode> MODE = EnumProperty.create("mode", Mode.class);
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    private static final BooleanProperty POWERED = BooleanProperty.create("powered");
    private static final BooleanProperty AUTOMATIC = BooleanProperty.create("automatic");
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 11, 15);

    public GravityWellBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(MODE, Mode.SINGULARITY)
                .setValue(ACTIVE, false).setValue(POWERED, false).setValue(AUTOMATIC, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MODE, ACTIVE, POWERED, AUTOMATIC);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        boolean powered = context.getLevel().hasNeighborSignal(context.getClickedPos());
        return defaultBlockState().setValue(ACTIVE, true).setValue(POWERED, powered)
                .setValue(AUTOMATIC, powered).setValue(MODE, powered ? Mode.LIFT : Mode.SINGULARITY);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moving) {
        super.onPlace(state, level, pos, previous, moving);
        if (!previous.is(this) && level instanceof ServerLevel world) {
            Mode mode = state.getValue(MODE);
            GravityWellManager.activateBlock(world, pos, mode == Mode.LIFT, mode == Mode.SLAM,
                    state.getValue(AUTOMATIC));
            world.scheduleTick(pos, this, 1);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
            BlockPos neighborPos, boolean moving) {
        if (level instanceof ServerLevel world) {
            applyRedstone(state, world, pos);
            world.scheduleTick(pos, this, 1);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        state = applyRedstone(state, world, pos);
        if (state.getValue(AUTOMATIC)) {
            GravityWellManager.keepAutomaticField(world, pos, state.getValue(MODE) == Mode.LIFT);
        }
        boolean active = GravityWellManager.hasActiveBlockField(world, pos);
        if (state.getValue(ACTIVE) != active) {
            world.setBlock(pos, state.setValue(ACTIVE, active), Block.UPDATE_CLIENTS);
        }
        world.scheduleTick(pos, this, 1);
    }

    private BlockState applyRedstone(BlockState state, ServerLevel world, BlockPos pos) {
        boolean powered = world.hasNeighborSignal(pos);
        if (powered != state.getValue(POWERED) || powered && state.getValue(MODE) != Mode.LIFT) {
            return startField(world, pos, state.setValue(POWERED, powered).setValue(AUTOMATIC, true)
                    .setValue(MODE, powered ? Mode.LIFT : Mode.SINGULARITY));
        }
        return state;
    }

    private BlockState startField(ServerLevel world, BlockPos pos, BlockState state) {
        Mode mode = state.getValue(MODE);
        GravityWellManager.activateBlock(world, pos, mode == Mode.LIFT, mode == Mode.SLAM,
                state.getValue(AUTOMATIC));
        BlockState active = state.setValue(ACTIVE, true);
        world.setBlock(pos, active, Block.UPDATE_CLIENTS);
        return active;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        return activate(state, level, pos, player);
    }

    public InteractionResult activate(BlockState state, Level level, BlockPos pos, Player player) {
        if (level instanceof ServerLevel world) {
            state = applyRedstone(state, world, pos);
            if (player.isShiftKeyDown()) {
                if (!state.getValue(POWERED)) {
                    Mode mode = switch (state.getValue(MODE)) {
                        case SINGULARITY -> Mode.SLAM;
                        case SLAM -> Mode.LIFT;
                        case LIFT -> Mode.SINGULARITY;
                    };
                    state = state.setValue(MODE, mode).setValue(AUTOMATIC, false);
                }
                player.displayClientMessage(state.getValue(MODE).label(), true);
            }
            startField(world, pos, state);
            world.scheduleTick(pos, this, 1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public enum Mode implements StringRepresentable {
        SINGULARITY("singularity", "Сингулярность", ChatFormatting.LIGHT_PURPLE),
        LIFT("lift", "Подъём", ChatFormatting.AQUA),
        SLAM("slam", "Удар", ChatFormatting.RED);

        private final String id;
        private final String fallback;
        private final ChatFormatting color;

        Mode(String id, String fallback, ChatFormatting color) {
            this.id = id;
            this.fallback = fallback;
            this.color = color;
        }

        public Component label() {
            return Component.translatableWithFallback("message.gravitytether.well." + id, fallback).withStyle(color);
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }
}
