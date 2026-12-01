package com.csykes.searchlight.features.mineable;

import com.csykes.searchlight.Searchlight;
import com.mat.api.TestContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;

@GameTestHolder(Searchlight.MODID)
public class LightMineableGameTest {

    @GameTest
    public static void testLightBlocksMineableWithPickaxeAndNeedsStone(GameTestHelper helper) {
        TestContext context = new TestContext(helper);

        Searchlight.BLOCKS.getEntries().forEach(blockHolder -> {
            Block block = blockHolder.get();
            if (block != Searchlight.LIGHT_SOURCE_BLOCK.get()) {
                BlockState state = block.defaultBlockState();
                if (!state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
                    throw new GameTestAssertException("Block " + BuiltInRegistries.BLOCK.getKey(block) + " is not mineable with pickaxe!");
                }
                if (!state.is(BlockTags.NEEDS_STONE_TOOL)) {
                    throw new GameTestAssertException("Block " + BuiltInRegistries.BLOCK.getKey(block) + " does not have needs_stone_tool tag!");
                }
                if (!state.requiresCorrectToolForDrops()) {
                    throw new GameTestAssertException("Block " + BuiltInRegistries.BLOCK.getKey(block) + " does not require correct tool for drops!");
                }
            }
        });

        context.execute();
    }
}
