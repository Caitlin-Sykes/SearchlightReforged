package com.csykes.searchlight.features.brightness;

import com.csykes.searchlight.Searchlight;
import com.csykes.searchlight.features.searchlight.SearchlightBlock;
import com.csykes.searchlight.features.searchlight.SearchlightBlockEntity;
import com.csykes.searchlight.utils.lighting.AbstractLightBlock;
import com.csykes.searchlight.utils.lighting.BrightnessStage;
import com.mat.api.BlockHandle;
import com.mat.api.TestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;

import com.csykes.searchlight.features.wall_light.WallLightBlockEntity;
import net.minecraft.gametest.framework.GameTestAssertException;

@GameTestHolder(Searchlight.MODID)
public class LightBrightnessGameTest {

    /**
     * Tests that right-clicking a light block with Glowstone Dust increases its brightness stage,
     * and right-clicking with Redstone decreases its brightness stage.
     */
    @GameTest
    public static void testLightBrightnessAdjustment(GameTestHelper helper) {
        TestContext context = new TestContext(helper);

        BlockHandle lamp = context.placeBlock("searchlight:colour_lamp_white");

        lamp.verifyBlockEntity(WallLightBlockEntity.class, be -> {
            if (be.getBrightness() != BrightnessStage.MEDIUM) {
                throw new GameTestAssertException("Expected initial MEDIUM brightness, but was " + be.getBrightness());
            }
            int emission = lamp.getBlock().getLightEmission(lamp.getBlockState(), helper.getLevel(), lamp.getAbsolutePos());
            if (emission != BrightnessStage.MEDIUM.getLightLevel()) {
                throw new GameTestAssertException("Expected light emission " + BrightnessStage.MEDIUM.getLightLevel() + " but was " + emission);
            }
        })
        // Increase to HIGH with glowstone dust
        .rightClickWithItem("minecraft:glowstone_dust")
        .waitTicks(1)
        .verifyBlockEntity(WallLightBlockEntity.class, be -> {
            if (be.getBrightness() != BrightnessStage.HIGH) {
                throw new GameTestAssertException("Expected HIGH brightness, but was " + be.getBrightness());
            }
            int emission = lamp.getBlock().getLightEmission(lamp.getBlockState(), helper.getLevel(), lamp.getAbsolutePos());
            if (emission != BrightnessStage.HIGH.getLightLevel()) {
                throw new GameTestAssertException("Expected light emission " + BrightnessStage.HIGH.getLightLevel() + " but was " + emission);
            }
        })
        // Increase to ULTRA with glowstone dust
        .rightClickWithItem("minecraft:glowstone_dust")
        .waitTicks(1)
        .verifyBlockEntity(WallLightBlockEntity.class, be -> {
            if (be.getBrightness() != BrightnessStage.ULTRA) {
                throw new GameTestAssertException("Expected ULTRA brightness, but was " + be.getBrightness());
            }
            int emission = lamp.getBlock().getLightEmission(lamp.getBlockState(), helper.getLevel(), lamp.getAbsolutePos());
            if (emission != BrightnessStage.ULTRA.getLightLevel()) {
                throw new GameTestAssertException("Expected light emission " + BrightnessStage.ULTRA.getLightLevel() + " but was " + emission);
            }
        })
        // Decrease back to HIGH with redstone
        .rightClickWithItem("minecraft:redstone")
        .waitTicks(1)
        .verifyBlockEntity(WallLightBlockEntity.class, be -> {
            if (be.getBrightness() != BrightnessStage.HIGH) {
                throw new GameTestAssertException("Expected HIGH brightness, but was " + be.getBrightness());
            }
            int emission = lamp.getBlock().getLightEmission(lamp.getBlockState(), helper.getLevel(), lamp.getAbsolutePos());
            if (emission != BrightnessStage.HIGH.getLightLevel()) {
                throw new GameTestAssertException("Expected light emission " + BrightnessStage.HIGH.getLightLevel() + " but was " + emission);
            }
        })
        // Decrease to MEDIUM with redstone
        .rightClickWithItem("minecraft:redstone")
        .waitTicks(1)
        .verifyBlockEntity(WallLightBlockEntity.class, be -> {
            if (be.getBrightness() != BrightnessStage.MEDIUM) {
                throw new GameTestAssertException("Expected MEDIUM brightness, but was " + be.getBrightness());
            }
            int emission = lamp.getBlock().getLightEmission(lamp.getBlockState(), helper.getLevel(), lamp.getAbsolutePos());
            if (emission != BrightnessStage.MEDIUM.getLightLevel()) {
                throw new GameTestAssertException("Expected light emission " + BrightnessStage.MEDIUM.getLightLevel() + " but was " + emission);
            }
        })
        // Decrease to LOW with redstone
        .rightClickWithItem("minecraft:redstone")
        .waitTicks(1)
        .verifyBlockEntity(WallLightBlockEntity.class, be -> {
            if (be.getBrightness() != BrightnessStage.LOW) {
                throw new GameTestAssertException("Expected LOW brightness, but was " + be.getBrightness());
            }
            int emission = lamp.getBlock().getLightEmission(lamp.getBlockState(), helper.getLevel(), lamp.getAbsolutePos());
            if (emission != BrightnessStage.LOW.getLightLevel()) {
                throw new GameTestAssertException("Expected light emission " + BrightnessStage.LOW.getLightLevel() + " but was " + emission);
            }
        });

        context.execute();
    }

    /**
     * Tests that dyeing lights and adjusting brightness with glowstone/redstone in Survival mode
     * does not consume the items.
     */
    @GameTest
    public static void testDyeAndBrightnessDoNotConsumeItems(GameTestHelper helper) {
        TestContext context = new TestContext(helper);

        BlockPos lampPos = new BlockPos(1, 1, 1);
        BlockPos searchlightPos = new BlockPos(2, 1, 1);

        context.placeBlock(lampPos, "searchlight:colour_lamp_white");
        context.placeBlock(searchlightPos, "searchlight:searchlight_white");

        context.queueAction(h -> {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            BlockPos absLamp = helper.absolutePos(lampPos);
            BlockPos absSearchlight = helper.absolutePos(searchlightPos);

            // Test glowstone dust on lamp
            ItemStack glowstone = new ItemStack(Items.GLOWSTONE_DUST, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, glowstone);
            BlockHitResult glowstoneHit = new BlockHitResult(Vec3.atCenterOf(absLamp), Direction.UP, absLamp, false);
            helper.getLevel().getBlockState(absLamp).useItemOn(player.getItemInHand(InteractionHand.MAIN_HAND), helper.getLevel(), player, InteractionHand.MAIN_HAND, glowstoneHit);

            if (player.getItemInHand(InteractionHand.MAIN_HAND).getCount() != 1) {
                throw new GameTestAssertException("Glowstone dust was consumed when adjusting brightness!");
            }

            // Test redstone dust on lamp
            ItemStack redstone = new ItemStack(Items.REDSTONE, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, redstone);
            BlockHitResult redstoneHit = new BlockHitResult(Vec3.atCenterOf(absLamp), Direction.UP, absLamp, false);
            helper.getLevel().getBlockState(absLamp).useItemOn(player.getItemInHand(InteractionHand.MAIN_HAND), helper.getLevel(), player, InteractionHand.MAIN_HAND, redstoneHit);

            if (player.getItemInHand(InteractionHand.MAIN_HAND).getCount() != 1) {
                throw new GameTestAssertException("Redstone dust was consumed when adjusting brightness!");
            }

            // Test dye on lamp (change to cyan)
            ItemStack cyanDye = new ItemStack(Items.CYAN_DYE, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, cyanDye);
            BlockHitResult dyeHit = new BlockHitResult(Vec3.atCenterOf(absLamp), Direction.UP, absLamp, false);
            helper.getLevel().getBlockState(absLamp).useItemOn(player.getItemInHand(InteractionHand.MAIN_HAND), helper.getLevel(), player, InteractionHand.MAIN_HAND, dyeHit);

            if (player.getItemInHand(InteractionHand.MAIN_HAND).getCount() != 1) {
                throw new GameTestAssertException("Dye was consumed when dyeing lamp!");
            }

            // Verify lamp changed to cyan
            if (!helper.getLevel().getBlockState(absLamp).getBlock().getDescriptionId().contains("cyan")) {
                throw new GameTestAssertException("Expected cyan lamp, but was " + helper.getLevel().getBlockState(absLamp).getBlock());
            }

            // Test dye on searchlight (change to red)
            ItemStack redDye = new ItemStack(Items.RED_DYE, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, redDye);
            BlockHitResult searchlightDyeHit = new BlockHitResult(Vec3.atCenterOf(absSearchlight), Direction.UP, absSearchlight, false);
            helper.getLevel().getBlockState(absSearchlight).useItemOn(player.getItemInHand(InteractionHand.MAIN_HAND), helper.getLevel(), player, InteractionHand.MAIN_HAND, searchlightDyeHit);

            if (player.getItemInHand(InteractionHand.MAIN_HAND).getCount() != 1) {
                throw new GameTestAssertException("Dye was consumed when dyeing searchlight!");
            }

            // Verify searchlight changed color
            SearchlightBlockEntity searchlightBe = (SearchlightBlockEntity) helper.getLevel().getBlockEntity(absSearchlight);
            if (searchlightBe == null || searchlightBe.getColor() != DyeColor.RED) {
                throw new GameTestAssertException("Expected searchlight color RED, but was " + (searchlightBe != null ? searchlightBe.getColor() : "null"));
            }
        });

        context.execute();
    }
}
