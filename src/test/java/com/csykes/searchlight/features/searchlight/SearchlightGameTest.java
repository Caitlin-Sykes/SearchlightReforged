package com.csykes.searchlight.features.searchlight;

import com.csykes.searchlight.Searchlight;
import com.mat.api.BlockHandle;
import com.mat.api.TestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;

@GameTestHolder(Searchlight.MODID)
public class SearchlightGameTest {

    @GameTest
    public static void testSearchlightPlacementAndReaiming(GameTestHelper helper) {
        TestContext context = new TestContext(helper);

        BlockPos searchlightPos = new BlockPos(1, 1, 1);
        BlockPos wallPos = new BlockPos(1, 1, 5);

        context.placeBlock(wallPos, "minecraft:stone");
        BlockHandle searchlightHandle = context.placeBlock(searchlightPos, "searchlight:searchlight_white");

        searchlightHandle.verifyBlockEntity(SearchlightBlockEntity.class, searchlight -> {
            // Aim towards wall at (1, 1, 5) -> South (+Z)
            boolean aimSuccess = searchlight.setBeamDirection(new Vec3(0, 0, 1));
            context.assertThat(() -> aimSuccess, "Expected aiming searchlight South to succeed");

            BlockPos lightPos = searchlight.getLightSourcePos();
            context.assertThat(() -> lightPos != null, "Expected lightSourcePos to not be null");

            if (lightPos != null) {
                BlockState lightState = helper.getLevel().getBlockState(lightPos);
                context.assertThat(() -> lightState.is(Searchlight.LIGHT_SOURCE_BLOCK.get()),
                        "Expected light source block to be placed in front of stone wall, found: " + lightState);
            }

            // Re-aim searchlight towards +X (East)
            boolean reaimSuccess = searchlight.setBeamDirection(new Vec3(1, 0, 0));
            context.assertThat(() -> reaimSuccess, "Expected re-aiming searchlight East to succeed");

            Vec3 beamDir = searchlight.getBeamDirection();
            context.assertThat(() -> beamDir.x > 0.9, "Expected beam direction to point East (x > 0.9)");
        });

        context.execute();
    }
}
