package com.csykes.searchlight.features.lighting_director;

import com.csykes.searchlight.Searchlight;
import com.csykes.searchlight.features.corner_light.CornerLightBlock;
import com.csykes.searchlight.features.edge_light.EdgeLightBlock;
import com.csykes.searchlight.features.wall_light.WallLightBlockEntity;
import com.csykes.searchlight.utils.lighting.AddressableLight;
import com.csykes.searchlight.utils.lighting.BrightnessStage;
import com.csykes.searchlight.utils.lighting.CornerLightStage;
import com.csykes.searchlight.utils.lighting.LightMode;
import com.mat.api.BlockHandle;
import com.mat.api.TestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Direction;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.neoforged.neoforge.gametest.GameTestHolder;

@GameTestHolder(Searchlight.MODID)
public class LightingConfiguratorGameTest {

    @GameTest
    public static void testConfiguratorCopyAndApply(GameTestHelper helper) {
        TestContext context = new TestContext(helper);

        BlockPos sourcePos = new BlockPos(1, 1, 1);
        BlockPos targetPos = new BlockPos(2, 1, 1);

        BlockHandle sourceHandle = context.placeBlock(sourcePos, "searchlight:edge_light_white");
        BlockHandle targetHandle = context.placeBlock(targetPos, "searchlight:edge_light_white");

        context.queueAction(h -> {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);

            // Set up source edge light state and BE
            BlockPos absSource = helper.absolutePos(sourcePos);
            BlockPos absTarget = helper.absolutePos(targetPos);

            BlockState sourceState = helper.getLevel().getBlockState(absSource);
            BlockState updatedSourceState = sourceState
                    .setValue(EdgeLightBlock.NORTH, true)
                    .setValue(EdgeLightBlock.SOUTH, false)
                    .setValue(EdgeLightBlock.EAST, true)
                    .setValue(EdgeLightBlock.WEST, false);
            helper.getLevel().setBlock(absSource, updatedSourceState, 3);

            if (helper.getLevel().getBlockEntity(absSource) instanceof AddressableLight be) {
                be.setAddress("042");
                be.setLightMode(LightMode.SEPARATE);
                be.setBrightness(BrightnessStage.HIGH);
            }

            // Create configurator item
            ItemStack tool = new ItemStack(Searchlight.LIGHTING_CONFIGURATOR.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);

            // Shift right-click source to copy
            player.setShiftKeyDown(true);
            UseOnContext copyContext = new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(absSource), Direction.UP, absSource, false));
            tool.useOn(copyContext);

            // Verify copied custom data
            CustomData customData = tool.get(DataComponents.CUSTOM_DATA);
            if (customData == null || !customData.copyTag().getBoolean("has_config")) {
                throw new GameTestAssertException("Configurator failed to save light configuration");
            }
            if (!"042".equals(customData.copyTag().getString("address"))) {
                throw new GameTestAssertException("Expected copied address '042', got " + customData.copyTag().getString("address"));
            }
            if (!"SEPARATE".equals(customData.copyTag().getString("light_mode"))) {
                throw new GameTestAssertException("Expected copied mode 'SEPARATE', got " + customData.copyTag().getString("light_mode"));
            }
            if (!customData.copyTag().getBoolean("north") || customData.copyTag().getBoolean("south")) {
                throw new GameTestAssertException("Expected North=true, South=false in copied directions");
            }

            // Normal right-click target to apply
            player.setShiftKeyDown(false);
            UseOnContext applyContext = new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(absTarget), Direction.UP, absTarget, false));
            tool.useOn(applyContext);

            // Verify target light state and BE
            BlockState targetState = helper.getLevel().getBlockState(absTarget);
            if (!targetState.getValue(EdgeLightBlock.NORTH) || targetState.getValue(EdgeLightBlock.SOUTH)
                    || !targetState.getValue(EdgeLightBlock.EAST) || targetState.getValue(EdgeLightBlock.WEST)) {
                throw new GameTestAssertException("Target edge light directions were not applied correctly");
            }

            if (helper.getLevel().getBlockEntity(absTarget) instanceof AddressableLight targetBe) {
                if (!"042".equals(targetBe.getAddress())) {
                    throw new GameTestAssertException("Expected target address '042', got " + targetBe.getAddress());
                }
                if (targetBe.getLightMode() != LightMode.SEPARATE) {
                    throw new GameTestAssertException("Expected target mode SEPARATE, got " + targetBe.getLightMode());
                }
                if (targetBe.getBrightness() != BrightnessStage.HIGH) {
                    throw new GameTestAssertException("Expected target brightness HIGH, got " + targetBe.getBrightness());
                }
            } else {
                throw new GameTestAssertException("Target block entity is not AddressableLight");
            }
        });

        context.execute();
    }

    @GameTest
    public static void testConfiguratorModeToggleAndCorner(GameTestHelper helper) {
        TestContext context = new TestContext(helper);

        BlockPos cornerPos = new BlockPos(1, 1, 1);
        BlockHandle cornerHandle = context.placeBlock(cornerPos, "searchlight:corner_light_white");

        context.queueAction(h -> {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            BlockPos absCorner = helper.absolutePos(cornerPos);

            // Set corner light to TOP_RIGHT
            BlockState cornerState = helper.getLevel().getBlockState(absCorner);
            helper.getLevel().setBlock(absCorner, cornerState.setValue(CornerLightBlock.CORNER, CornerLightStage.TOP_RIGHT), 3);

            ItemStack tool = new ItemStack(Searchlight.LIGHTING_CONFIGURATOR.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);

            // Test mode toggle in air
            tool.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            CustomData customData = tool.get(DataComponents.CUSTOM_DATA);
            if (customData == null || !"single".equals(customData.copyTag().getString("scope_mode"))) {
                throw new GameTestAssertException("Expected scope mode to toggle to 'single', got "
                        + (customData == null ? "null" : customData.copyTag().getString("scope_mode")));
            }

            tool.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            customData = tool.get(DataComponents.CUSTOM_DATA);
            if (customData == null || !"connected".equals(customData.copyTag().getString("scope_mode"))) {
                throw new GameTestAssertException("Expected scope mode to toggle back to 'connected'");
            }

            // Copy corner light config
            player.setShiftKeyDown(true);
            UseOnContext copyContext = new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(absCorner), Direction.UP, absCorner, false));
            tool.useOn(copyContext);

            customData = tool.get(DataComponents.CUSTOM_DATA);
            if (customData == null || !customData.copyTag().getBoolean("has_corner")) {
                throw new GameTestAssertException("Expected configurator to save corner data");
            }
            if (!"top_right".equals(customData.copyTag().getString("corner"))) {
                throw new GameTestAssertException("Expected saved corner 'top_right', got " + customData.copyTag().getString("corner"));
            }
        });

        context.execute();
    }

    @GameTest
    public static void testConfiguratorFacingTopBottom(GameTestHelper helper) {
        TestContext context = new TestContext(helper);

        BlockPos sourcePos = new BlockPos(1, 1, 1);
        BlockPos targetPos = new BlockPos(2, 1, 1);

        BlockHandle sourceHandle = context.placeBlock(sourcePos, "searchlight:edge_light_white");
        BlockHandle targetHandle = context.placeBlock(targetPos, "searchlight:edge_light_white");

        context.queueAction(h -> {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            BlockPos absSource = helper.absolutePos(sourcePos);
            BlockPos absTarget = helper.absolutePos(targetPos);

            // Set source edge light to CEILING (top)
            BlockState sourceState = helper.getLevel().getBlockState(absSource);
            helper.getLevel().setBlock(absSource, sourceState.setValue(EdgeLightBlock.FACE, AttachFace.CEILING), 3);

            // Set target edge light to FLOOR (bottom)
            BlockState targetState = helper.getLevel().getBlockState(absTarget);
            helper.getLevel().setBlock(absTarget, targetState.setValue(EdgeLightBlock.FACE, AttachFace.FLOOR), 3);

            ItemStack tool = new ItemStack(Searchlight.LIGHTING_CONFIGURATOR.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);

            // Copy config from source
            player.setShiftKeyDown(true);
            UseOnContext copyContext = new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(absSource), Direction.UP, absSource, false));
            tool.useOn(copyContext);

            CustomData customData = tool.get(DataComponents.CUSTOM_DATA);
            if (customData == null || !customData.copyTag().getBoolean("has_top_bottom") || !customData.copyTag().getBoolean("is_top_facing")) {
                throw new GameTestAssertException("Expected configurator to save top facing property");
            }

            // Apply config to target
            player.setShiftKeyDown(false);
            UseOnContext applyContext = new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(absTarget), Direction.UP, absTarget, false));
            tool.useOn(applyContext);

            BlockState newTargetState = helper.getLevel().getBlockState(absTarget);
            if (newTargetState.getValue(EdgeLightBlock.FACE) != AttachFace.CEILING) {
                throw new GameTestAssertException("Expected target edge light to be updated to CEILING facing");
            }
        });

        context.execute();
    }

    @GameTest
    public static void testConfiguratorIncompatibleLightType(GameTestHelper helper) {
        TestContext context = new TestContext(helper);

        BlockPos edgePos = new BlockPos(1, 1, 1);
        BlockPos wallPos = new BlockPos(2, 1, 1);

        BlockHandle edgeHandle = context.placeBlock(edgePos, "searchlight:edge_light_white");
        BlockHandle wallHandle = context.placeBlock(wallPos, "searchlight:wall_light_iron");

        context.queueAction(h -> {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            BlockPos absEdge = helper.absolutePos(edgePos);
            BlockPos absWall = helper.absolutePos(wallPos);

            // Configure edge light with address "edge_special"
            if (helper.getLevel().getBlockEntity(absEdge) instanceof AddressableLight edgeBe) {
                edgeBe.setAddress("edge_special");
            }

            // Target wall light initially has address "wall_original"
            if (helper.getLevel().getBlockEntity(absWall) instanceof AddressableLight wallBe) {
                wallBe.setAddress("wall_original");
            }

            ItemStack tool = new ItemStack(Searchlight.LIGHTING_CONFIGURATOR.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);

            // Copy from edge light
            player.setShiftKeyDown(true);
            UseOnContext copyContext = new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(absEdge), Direction.UP, absEdge, false));
            tool.useOn(copyContext);

            // Try to apply onto wall light (different light type)
            player.setShiftKeyDown(false);
            UseOnContext applyContext = new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(absWall), Direction.UP, absWall, false));
            tool.useOn(applyContext);

            // Verify wall light address was NOT overwritten
            if (helper.getLevel().getBlockEntity(absWall) instanceof AddressableLight wallBe) {
                if (!"wall_original".equals(wallBe.getAddress())) {
                    throw new GameTestAssertException("Expected wall light to retain 'wall_original' address due to type incompatibility, but was: " + wallBe.getAddress());
                }
            }
        });

        context.execute();
    }
}
