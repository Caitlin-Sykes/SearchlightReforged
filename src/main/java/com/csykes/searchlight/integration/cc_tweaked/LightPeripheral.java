package com.csykes.searchlight.integration.cc_tweaked;

import com.csykes.searchlight.Searchlight;
import com.csykes.searchlight.features.centre_light.CentreLightBlock;
import com.csykes.searchlight.features.corner_light.CornerLightBlock;
import com.csykes.searchlight.features.edge_light.EdgeLightBlock;
import com.csykes.searchlight.features.edge_light.EdgeLightChainHelper;
import com.csykes.searchlight.features.edge_light.EdgeLightChainHelper.PixelTarget;
import com.csykes.searchlight.features.edge_light.EdgeLightData;
import com.csykes.searchlight.features.rod_light.RodLightChainHelper;
import com.csykes.searchlight.features.rod_light.RodLightChainHelper.RodPixelTarget;
import com.csykes.searchlight.features.rod_light.RodLightData;
import com.csykes.searchlight.features.searchlight.SearchlightBlock;
import com.csykes.searchlight.features.searchlight.SearchlightBlockEntity;
import com.csykes.searchlight.features.wall_light.WallLightBlockEntity;
import com.csykes.searchlight.utils.lighting.*;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.registries.DeferredBlock;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Light Block Peripheral - Allows for remote control of individual lighting blocks.
 */
public class LightPeripheral implements IPeripheral {
    private final BlockEntity tile;
    private final String type;

    public LightPeripheral(BlockEntity tile, String type) {
        this.tile = tile;
        this.type = type;
    }

    @NotNull
    @Override
    public String getType() {
        return this.type;
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return this == other || (other instanceof LightPeripheral o && o.tile == tile);
    }

    private BlockEntity getTile() {
        Level world = tile.getLevel();
        if (world != null) {
            BlockEntity current = world.getBlockEntity(tile.getBlockPos());
            if (current != null) return current;
        }
        return tile;
    }

    private static BrightnessStage parseBrightness(Object value) {
        if (value instanceof Number numVal) {
            return BrightnessStage.fromId(Math.clamp(numVal.intValue(), 0, 4));
        }
        if (value instanceof String strVal) {
            try {
                return BrightnessStage.valueOf(strVal.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                for (BrightnessStage stage : BrightnessStage.values()) {
                    if (stage.getName().equalsIgnoreCase(strVal) || stage.name().equalsIgnoreCase(strVal)) {
                        return stage;
                    }
                }
            }
        }
        return BrightnessStage.MEDIUM;
    }

    private static LightRequest parseLightRequest(Object value) {
        if (value instanceof Boolean boolVal) {
            return boolVal ? LightRequest.ON : LightRequest.OFF;
        }
        if (value instanceof String strVal) {
            try {
                return LightRequest.valueOf(strVal.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                for (LightRequest req : LightRequest.values()) {
                    if (req.name().equalsIgnoreCase(strVal)) {
                        return req;
                    }
                }
            }
        }
        if (value instanceof LightRequest lr) {
            return lr;
        }
        return LightRequest.RELEASE;
    }

    /**
     * Sets the brightness level of the light fixture.
     * If this block is part of a connected light fixture structure, all connected lights in the fixture
     * are updated accordingly.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * light.setBrightness(4) -- set to maximum brightness
     * ```
     *
     * @param levelArg The brightness level to set (0 to 4 or stage name e.g. "high").
     */
    @LuaFunction(mainThread = true)
    public final void setBrightness(Object levelArg) {
        Level world = tile.getLevel();
        BlockPos pos = tile.getBlockPos();
        if (world == null) return;

        BlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        BrightnessStage stage = parseBrightness(levelArg);

        if (block instanceof AbstractLightBlock alb) {
            for (BlockPos connectedPos : alb.getConnectedLights(world, pos, state)) {
                BlockEntity be = world.getBlockEntity(connectedPos);
                if (be instanceof AddressableLight light) {
                    light.setBrightness(stage);
                    be.setChanged();
                    BlockState s = world.getBlockState(connectedPos);
                    world.sendBlockUpdated(connectedPos, s, s, 3);
                    world.getLightEngine().checkBlock(connectedPos);
                }
            }
        } else {
            BlockEntity activeTile = getTile();
            if (activeTile instanceof AddressableLight light) {
                light.setBrightness(stage);
                activeTile.setChanged();
                world.sendBlockUpdated(pos, state, state, 3);
                world.getLightEngine().checkBlock(pos);
                if (activeTile instanceof SearchlightBlockEntity searchlight && searchlight.getLightSourcePos() != null) {
                    world.getLightEngine().checkBlock(searchlight.getLightSourcePos());
                }
            }
        }
    }

    /**
     * Gets the current brightness level of the light.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * local brightness = light.getBrightness()
     * print("Current brightness: " .. brightness)
     * ```
     *
     * @return The brightness level identifier (0 to 4), or 0 if unaddressable.
     */
    @LuaFunction(mainThread = true)
    public final int getBrightness() {
        BlockEntity activeTile = getTile();
        if (activeTile instanceof AddressableLight light) {
            return light.getBrightness().getId();
        }
        return 0;
    }

    /**
     * Sets the lit override state for this light fixture.
     * Updates the requested state on this light and all connected blocks in the fixture.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * light.setLit("ON")      -- force the light to turn on
     * light.setLit(true)      -- force the light to turn on
     * light.setLit("OFF")     -- force the light to turn off
     * light.setLit("RELEASE") -- revert to redstone/default control
     * ```
     *
     * @param litArg The light state request: boolean (true/false) or string ("ON", "OFF", "RELEASE").
     */
    @LuaFunction(mainThread = true)
    public final void setLit(Object litArg) {
        Level world = tile.getLevel();
        BlockPos pos = tile.getBlockPos();
        if (world == null) return;

        LightRequest lit = parseLightRequest(litArg);
        BlockState state = world.getBlockState(pos);
        Block block = state.getBlock();

        if (block instanceof AbstractLightBlock abstractLightBlock) {
            for (BlockPos connectedPos : abstractLightBlock.getConnectedLights(world, pos, state)) {
                BlockEntity be = world.getBlockEntity(connectedPos);
                if (be instanceof AddressableLight light) {
                    light.setLightRequest(lit);
                    be.setChanged();
                    BlockState s = world.getBlockState(connectedPos);
                    world.sendBlockUpdated(connectedPos, s, s, 3);
                    abstractLightBlock.updateLitState(world, connectedPos, s);
                }
            }
        }
    }

    /**
     * Checks whether the light block is currently emitting light.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * if light.isLit() then
     * print("The light is currently ON")
     * else
     * print("The light is currently OFF")
     * end
     * ```
     *
     * @return {@code true} if the block's lit blockstate property is true, {@code false} otherwise.
     */
    @LuaFunction(mainThread = true)
    public final boolean isLit() {
        BlockState state = getTile().getBlockState();
        if (state.hasProperty(AbstractLightBlock.LIT)) {
            return state.getValue(AbstractLightBlock.LIT);
        }
        return false;
    }

    /**
     * Changes the color of the light fixture to the specified color.
     * Depending on the fixture mode (FIXTURE vs SEPARATE), this will recolor either the entire
     * connected fixture or only this individual block while preserving addresses and settings.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * local success = light.setColor("cyan")
     * if not success then
     * print("Failed to change color")
     * end
     * ```
     *
     * @param colorName The name of the color to change to (e.g. "white", "red", "cyan", or Dyenamics color names like "aquamarine").
     * @return {@code true} if the color change was successful, {@code false} otherwise.
     */
    @LuaFunction(mainThread = true)
    public final boolean setColor(String colorName) {
        Level world = tile.getLevel();
        BlockPos pos = tile.getBlockPos();
        if (world == null || world.isClientSide) return false;

        BlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        String normalizedColor = colorName.toLowerCase();

        Block newBlock = null;
        if (block instanceof AbstractLightBlock lightBlock) {
            newBlock = lightBlock.getBlockForColor(normalizedColor);
        }

        if (newBlock != null && newBlock != block) {
            AbstractLightBlock alb = (AbstractLightBlock) block;
            BlockEntity oldAnchorBe = world.getBlockEntity(pos);
            LightMode fixtureMode = (oldAnchorBe instanceof AddressableLight al) ? al.getLightMode() : LightMode.FIXTURE;

            List<BlockPos> targets = (fixtureMode == LightMode.SEPARATE) ? List.of(pos) : alb.getConnectedLights(world, pos, state);
            for (BlockPos targetPos : targets) {
                String address = "";
                BrightnessStage oldBrightness = BrightnessStage.MEDIUM;
                LightRequest oldLightRequest = LightRequest.RELEASE;
                LightMode oldLightMode = fixtureMode;
                BlockEntity oldBe = world.getBlockEntity(targetPos);
                if (oldBe instanceof AddressableLight addressable) {
                    address = addressable.getAddress();
                    oldBrightness = addressable.getBrightness();
                    oldLightRequest = addressable.getLightRequest();
                    oldLightMode = addressable.getLightMode();
                }

                BlockState s = world.getBlockState(targetPos);
                BlockState ns = copyMatchingProperties(s, newBlock.defaultBlockState());
                world.setBlockAndUpdate(targetPos, ns);
                world.updateNeighborsAt(targetPos, newBlock);

                BlockEntity newBe = world.getBlockEntity(targetPos);
                if (newBe instanceof AddressableLight addressable) {
                    addressable.setAddress(address);
                    addressable.setBrightness(oldBrightness);
                    addressable.setLightRequest(oldLightRequest);
                    addressable.setLightMode(oldLightMode);
                    if (newBe instanceof SearchlightBlockEntity newSearchlight && oldBe instanceof SearchlightBlockEntity oldSearchlight) {
                        newSearchlight.setBeamDirection(oldSearchlight.getBeamDirection());
                    }
                    newBe.setChanged();
                    world.sendBlockUpdated(targetPos, ns, ns, 3);
                    world.getLightEngine().checkBlock(targetPos);
                }
            }
            return true;
        }

        return false;
    }

    /**
     * Gets the current color name of this light block.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * local color = light.getColor()
     * print("Light color: " .. color)
     * ```
     *
     * @return The color name (e.g. "white", "red", "aquamarine", or wall material like "iron"), or "unknown" if undetermined.
     */
    @LuaFunction(mainThread = true)
    public final String getColor() {
        BlockEntity activeTile = getTile();
        BlockState state = activeTile.getBlockState();
        Block block = state.getBlock();

        if (block instanceof SearchlightBlock) {
            if (activeTile instanceof SearchlightBlockEntity searchlightBe) {
                return searchlightBe.getColor().getName();
            }
        }

        if (block instanceof AbstractColoredLightBlock coloredBlock) {
            if (coloredBlock.getBlockColor() != null) {
                return coloredBlock.getBlockColor().getName();
            }
            if (coloredBlock.getDyenamicColor() != null) {
                return coloredBlock.getDyenamicColor();
            }
        }

        for (Map.Entry<String, DeferredBlock<Block>> entry : Searchlight.WALL_LIGHTS.entrySet()) {
            if (entry.getValue().get() == block) {
                return entry.getKey();
            }
        }

        return "unknown";
    }

    @SuppressWarnings("unchecked")
    private static BlockState copyMatchingProperties(BlockState from, BlockState to) {
        BlockState result = to;
        for (Property<?> property : from.getProperties()) {
            if (result.hasProperty(property)) {
                result = copyProperty(from, result, (Property) property);
            }
        }
        return result;
    }

    private static <T extends Comparable<T>> BlockState copyProperty(BlockState from, BlockState to, Property<T> property) {
        return to.setValue(property, from.getValue(property));
    }

    private static int parseIndex(Object key) {
        if (key instanceof Number n) {
            return n.intValue() - 1;
        }
        if (key != null) {
            try {
                return Integer.parseInt(key.toString().trim()) - 1;
            } catch (NumberFormatException ignored) {
            }
        }
        return -1;
    }

    private void updateEdgeBlockAverageVariant(Level world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof EdgeLightBlock currentBlock)) return;

        BlockEntity be = world.getBlockEntity(pos);
        if (!(be instanceof WallLightBlockEntity wbe)) return;

        EdgeLightData data = wbe.getEdgeLightData();
        boolean hasLit = data.hasAnyLitEdge(state);
        String avgColor = data.getAverageColor(state);
        if (avgColor == null) {
            avgColor = "white";
        }

        Block newBlock = currentBlock.getBlockForColor(avgColor);
        if (newBlock != null && newBlock != currentBlock) {
            BlockState newState = copyMatchingProperties(state, newBlock.defaultBlockState());
            if (newState.hasProperty(AbstractLightBlock.LIT)) {
                newState = newState.setValue(AbstractLightBlock.LIT, hasLit);
            }

            String oldAddress = wbe.getAddress();
            BrightnessStage oldBrightness = wbe.getBrightness();
            LightRequest oldLightRequest = wbe.getLightRequest();
            LightMode oldLightMode = wbe.getLightMode();
            EdgeLightData oldData = new EdgeLightData(data);

            world.setBlockAndUpdate(pos, newState);
            world.updateNeighborsAt(pos, newBlock);

            BlockEntity newBe = world.getBlockEntity(pos);
            if (newBe instanceof WallLightBlockEntity newWbe) {
                newWbe.setAddress(oldAddress);
                newWbe.setBrightness(oldBrightness);
                newWbe.setLightRequest(oldLightRequest);
                newWbe.setLightMode(oldLightMode);
                newWbe.setEdgeLightData(oldData);
                newBe.setChanged();
                world.sendBlockUpdated(pos, newState, newState, 3);
                world.getLightEngine().checkBlock(pos);
            }
        } else {
            if (state.hasProperty(AbstractLightBlock.LIT) && state.getValue(AbstractLightBlock.LIT) != hasLit) {
                BlockState newState = state.setValue(AbstractLightBlock.LIT, hasLit);
                world.setBlockAndUpdate(pos, newState);
            }
            wbe.setChanged();
            world.sendBlockUpdated(pos, state, state, 3);
            world.getLightEngine().checkBlock(pos);
        }
    }

    private void updateRodBlockAverageVariant(Level world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof AbstractLightBlock currentBlock)) return;

        BlockEntity be = world.getBlockEntity(pos);
        if (!(be instanceof WallLightBlockEntity wbe)) return;

        RodLightData data = wbe.getRodLightData();
        boolean hasLit = data.hasAnyLitSubPixel();
        String avgColor = data.getAverageColor(state);
        if (avgColor == null) {
            avgColor = "white";
        }

        Block newBlock = currentBlock.getBlockForColor(avgColor);
        if (newBlock != null && newBlock != currentBlock) {
            BlockState newState = copyMatchingProperties(state, newBlock.defaultBlockState());
            if (newState.hasProperty(AbstractLightBlock.LIT)) {
                newState = newState.setValue(AbstractLightBlock.LIT, hasLit);
            }

            String oldAddress = wbe.getAddress();
            BrightnessStage oldBrightness = wbe.getBrightness();
            LightRequest oldLightRequest = wbe.getLightRequest();
            LightMode oldLightMode = wbe.getLightMode();
            RodLightData oldData = new RodLightData(data);

            world.setBlockAndUpdate(pos, newState);
            world.updateNeighborsAt(pos, newBlock);

            BlockEntity newBe = world.getBlockEntity(pos);
            if (newBe instanceof WallLightBlockEntity newWbe) {
                newWbe.setAddress(oldAddress);
                newWbe.setBrightness(oldBrightness);
                newWbe.setLightRequest(oldLightRequest);
                newWbe.setLightMode(oldLightMode);
                newWbe.setRodLightData(oldData);
                newBe.setChanged();
                world.sendBlockUpdated(pos, newState, newState, 3);
                world.getLightEngine().checkBlock(pos);
            }
        } else {
            if (state.hasProperty(AbstractLightBlock.LIT) && state.getValue(AbstractLightBlock.LIT) != hasLit) {
                BlockState newState = state.setValue(AbstractLightBlock.LIT, hasLit);
                world.setBlockAndUpdate(pos, newState);
            }
            wbe.setChanged();
            world.sendBlockUpdated(pos, state, state, 3);
            world.getLightEngine().checkBlock(pos);
        }
    }

    private LightMode getLightMode() {
        return (tile instanceof AddressableLight al) ? al.getLightMode() : LightMode.FIXTURE;
    }

    private boolean applyPixelsToFixture(BlockPos anchorPos, Map<?, ?> pixelsTable) {
        Level world = tile.getLevel();
        if (world == null) return false;

        BlockState anchorState = world.getBlockState(anchorPos);
        if (!(anchorState.getBlock() instanceof EdgeLightBlock)) {
            return false;
        }

        if (getLightMode() != LightMode.PIXEL) {
            return false;
        }

        List<PixelTarget> chain = EdgeLightChainHelper.getChain(world, anchorPos);
        if (chain.isEmpty()) return false;

        Set<BlockPos> affectedPositions = new HashSet<>();

        for (Map.Entry<?, ?> entry : pixelsTable.entrySet()) {
            int targetIndex = parseIndex(entry.getKey());
            if (targetIndex >= 0 && targetIndex < chain.size()) {
                PixelTarget target = chain.get(targetIndex);
                BlockEntity be = world.getBlockEntity(target.pos());
                if (be instanceof WallLightBlockEntity wbe) {
                    Object val = entry.getValue();
                    String color = null;
                    boolean lit = true;

                    if (val instanceof String s) {
                        color = s;
                    } else if (val instanceof Map<?, ?> map) {
                        if (map.containsKey("color")) {
                            color = map.get("color").toString();
                        }
                        if (map.containsKey("lit") && map.get("lit") instanceof Boolean b) {
                            lit = b;
                        }
                    } else if (val instanceof Boolean b) {
                        lit = b;
                    }

                    if (color != null) {
                        wbe.getEdgeLightData().setSubPixel(target.edge(), target.subPixelIndex(), color, lit);
                    } else {
                        String curColor = wbe.getEdgeLightData().getSubPixelColor(target.edge(), target.subPixelIndex());
                        wbe.getEdgeLightData().setSubPixel(target.edge(), target.subPixelIndex(), curColor, lit);
                    }
                    wbe.setChanged();
                    affectedPositions.add(target.pos());
                }
            }
        }

        for (BlockPos affectedPos : affectedPositions) {
            updateEdgeBlockAverageVariant(world, affectedPos);
        }

        return true;
    }

    private boolean applyPixelsToRodFixture(BlockPos anchorPos, Map<?, ?> pixelsTable) {
        Level world = tile.getLevel();
        if (world == null) return false;

        BlockState anchorState = world.getBlockState(anchorPos);
        if (!(anchorState.getBlock() instanceof CornerLightBlock || anchorState.getBlock() instanceof CentreLightBlock)) {
            return false;
        }

        if (getLightMode() != LightMode.PIXEL) {
            return false;
        }

        List<RodPixelTarget> chain = RodLightChainHelper.getChain(world, anchorPos);
        if (chain.isEmpty()) return false;

        Set<BlockPos> affectedPositions = new HashSet<>();

        for (Map.Entry<?, ?> entry : pixelsTable.entrySet()) {
            int targetIndex = parseIndex(entry.getKey());
            if (targetIndex >= 0 && targetIndex < chain.size()) {
                RodPixelTarget target = chain.get(targetIndex);
                BlockEntity be = world.getBlockEntity(target.pos());
                if (be instanceof WallLightBlockEntity wbe) {
                    Object val = entry.getValue();
                    String color = null;
                    boolean lit = true;

                    if (val instanceof String s) {
                        color = s;
                    } else if (val instanceof Map<?, ?> map) {
                        if (map.containsKey("color")) {
                            color = map.get("color").toString();
                        }
                        if (map.containsKey("lit") && map.get("lit") instanceof Boolean b) {
                            lit = b;
                        }
                    } else if (val instanceof Boolean b) {
                        lit = b;
                    }

                    if (color != null) {
                        wbe.getRodLightData().setSubPixel(target.subPixelIndex(), color, lit);
                    } else {
                        String curColor = wbe.getRodLightData().getSubPixelColor(target.subPixelIndex());
                        wbe.getRodLightData().setSubPixel(target.subPixelIndex(), curColor, lit);
                    }
                    wbe.setChanged();
                    affectedPositions.add(target.pos());
                }
            }
        }

        for (BlockPos affectedPos : affectedPositions) {
            updateRodBlockAverageVariant(world, affectedPos);
        }

        return true;
    }

    /**
     * Gets the total number of addressable sub-pixels available in this fixture when in PIXEL mode.
     * For edge lights each block segment has multiple sub-pixels along each edge; rod fixtures have sub-pixels along the rod.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * local count = light.getPixelCount()
     * print("Total sub-pixels: " .. count)
     * ```
     *
     * @return The number of controllable sub-pixels in the fixture chain, or 1 if not in PIXEL mode.
     */
    @LuaFunction(mainThread = true)
    public final int getPixelCount() {
        Level world = tile.getLevel();
        if (world == null) return 0;
        BlockPos pos = tile.getBlockPos();
        BlockState state = world.getBlockState(pos);
        if (getLightMode() == LightMode.PIXEL && state.getBlock() instanceof EdgeLightBlock) {
            return EdgeLightChainHelper.getChain(world, pos).size();
        } else if (getLightMode() == LightMode.PIXEL && (state.getBlock() instanceof CornerLightBlock || state.getBlock() instanceof CentreLightBlock)) {
            return RodLightChainHelper.getChain(world, pos).size();
        }
        return 1;
    }

    /**
     * Retrieves information for all sub-pixels in this fixture chain when in PIXEL mode.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * local pixels = light.getPixels()
     * for _, px in ipairs(pixels) do
     * print(string.format("Pixel %d: color=%s, lit=%s", px.index, px.color, tostring(px.lit)))
     * end
     * ```
     *
     * @return A list of tables describing each pixel with properties:
     * {@code index} (1-based), {@code x}, {@code y}, {@code z}, optional {@code edge},
     * {@code sub_pixel}, {@code color}, and {@code lit}. Returns empty list if not in PIXEL mode.
     */
    @LuaFunction(mainThread = true)
    public final List<Map<String, Object>> getPixels() {
        Level world = tile.getLevel();
        List<Map<String, Object>> result = new ArrayList<>();
        if (world == null) return result;
        BlockPos pos = tile.getBlockPos();
        BlockState state = world.getBlockState(pos);
        if (getLightMode() == LightMode.PIXEL && state.getBlock() instanceof EdgeLightBlock) {
            List<PixelTarget> chain = EdgeLightChainHelper.getChain(world, pos);
            for (int i = 0; i < chain.size(); i++) {
                PixelTarget target = chain.get(i);
                Map<String, Object> map = new HashMap<>();
                map.put("index", i + 1);
                map.put("x", target.pos().getX());
                map.put("y", target.pos().getY());
                map.put("z", target.pos().getZ());
                map.put("edge", target.edge().getName());
                map.put("sub_pixel", target.subPixelIndex() + 1);
                BlockEntity be = world.getBlockEntity(target.pos());
                if (be instanceof WallLightBlockEntity wbe) {
                    map.put("color", wbe.getEdgeLightData().getSubPixelColor(target.edge(), target.subPixelIndex()));
                    map.put("lit", wbe.getEdgeLightData().isSubPixelLit(target.edge(), target.subPixelIndex()));
                } else {
                    map.put("color", "white");
                    map.put("lit", true);
                }
                result.add(map);
            }
        } else if (getLightMode() == LightMode.PIXEL && (state.getBlock() instanceof CornerLightBlock || state.getBlock() instanceof CentreLightBlock)) {
            List<RodPixelTarget> chain = RodLightChainHelper.getChain(world, pos);
            for (int i = 0; i < chain.size(); i++) {
                RodPixelTarget target = chain.get(i);
                Map<String, Object> map = new HashMap<>();
                map.put("index", i + 1);
                map.put("x", target.pos().getX());
                map.put("y", target.pos().getY());
                map.put("z", target.pos().getZ());
                map.put("sub_pixel", target.subPixelIndex() + 1);
                BlockEntity be = world.getBlockEntity(target.pos());
                if (be instanceof WallLightBlockEntity wbe) {
                    map.put("color", wbe.getRodLightData().getSubPixelColor(target.subPixelIndex()));
                    map.put("lit", wbe.getRodLightData().isSubPixelLit(target.subPixelIndex()));
                } else {
                    map.put("color", "white");
                    map.put("lit", true);
                }
                result.add(map);
            }
        }
        return result;
    }

    /**
     * Sets the color and lit state of a single sub-pixel by index in a PIXEL-mode fixture.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * light.setPixel(1, "red", true)
     * ```
     *
     * @param pixelIndex The 1-based index of the pixel in the fixture chain.
     * @param color      The color name to apply to the pixel (e.g. "white", "blue", "red").
     * @param litOpt     Optional boolean indicating whether the pixel is lit (defaults to true if omitted).
     * @return {@code true} if the pixel was successfully set, {@code false} otherwise.
     */
    @LuaFunction(mainThread = true)
    public final boolean setPixel(int pixelIndex, String color, Optional<Boolean> litOpt) {
        BlockPos pos = tile.getBlockPos();
        Map<Integer, Object> map = new HashMap<>();
        map.put(pixelIndex, Map.of("color", color, "lit", litOpt.orElse(true)));
        return applyPixelsToFixture(pos, map) || applyPixelsToRodFixture(pos, map);
    }

    /**
     * Updates multiple sub-pixels in bulk for a PIXEL-mode fixture.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * light.setPixels({
     * [1] = "red",
     * [2] = { color = "blue", lit = true },
     * [3] = false -- unlit
     * })
     * ```
     *
     * @param pixelsTable A table mapping 1-based pixel indices to color strings, booleans, or tables with {@code color} and {@code lit}.
     * @return {@code true} if pixels were successfully updated, {@code false} otherwise.
     */
    @LuaFunction(mainThread = true)
    public final boolean setPixels(Map<?, ?> pixelsTable) {
        BlockPos pos = tile.getBlockPos();
        return applyPixelsToFixture(pos, pixelsTable) || applyPixelsToRodFixture(pos, pixelsTable);
    }

    /**
     * Sets the color and lit state of an entire edge on an edge light block.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * light.setEdge("north", "yellow", true)
     * ```
     *
     * @param edgeName The horizontal direction of the edge ("north", "south", "east", or "west").
     * @param color    The color name to apply to the edge.
     * @param litOpt   Optional boolean indicating whether the edge is lit (defaults to true if omitted).
     * @return {@code true} if the edge was updated, {@code false} if invalid direction or not an edge light block.
     */
    @LuaFunction(mainThread = true)
    public final boolean setEdge(String edgeName, String color, Optional<Boolean> litOpt) {
        Level world = tile.getLevel();
        if (world == null) return false;
        BlockPos pos = tile.getBlockPos();
        BlockEntity be = world.getBlockEntity(pos);
        if (!(be instanceof WallLightBlockEntity wbe)) return false;

        Direction dir = Direction.byName(edgeName.toLowerCase(Locale.ROOT));
        if (dir == null || dir.getAxis().isVertical()) return false;

        wbe.getEdgeLightData().setEdge(dir, color, litOpt.orElse(true));
        wbe.setChanged();
        updateEdgeBlockAverageVariant(world, pos);
        return true;
    }

    /**
     * Retrieves the color and lit state of a specific edge on an edge light block.
     * <p>
     * ```lua
     * local light = peripheral.find("light")
     * local edge = light.getEdge("north")
     * print(string.format("Edge north: color=%s, lit=%s", edge.color, tostring(edge.lit)))
     * ```
     *
     * @param edgeName The horizontal direction of the edge ("north", "south", "east", or "west").
     * @return A table with {@code color} and {@code lit} properties, or an empty table if invalid direction or not an edge light block.
     */
    @LuaFunction(mainThread = true)
    public final Map<String, Object> getEdge(String edgeName) {
        Level world = tile.getLevel();
        Map<String, Object> result = new HashMap<>();
        if (world == null) return result;
        BlockPos pos = tile.getBlockPos();
        BlockEntity be = world.getBlockEntity(pos);
        if (!(be instanceof WallLightBlockEntity wbe)) return result;

        Direction dir = Direction.byName(edgeName.toLowerCase(Locale.ROOT));
        if (dir == null || dir.getAxis().isVertical()) return result;

        result.put("color", wbe.getEdgeLightData().getEdgeColor(dir));
        result.put("lit", wbe.getEdgeLightData().isEdgeLit(dir));
        return result;
    }

    /**
     * Aims the searchlight beam directly at the specified world block coordinates.
     * <p>
     * ```lua
     * local light = peripheral.find("search_light")
     * light.setTarget(100, 64, -250)
     * ```
     *
     * @param x Target world X coordinate.
     * @param y Target world Y coordinate.
     * @param z Target world Z coordinate.
     * @return {@code true} if target was successfully set, {@code false} if this is not a searchlight or vector is invalid.
     */
    @LuaFunction(mainThread = true)
    public final boolean setTarget(double x, double y, double z) {
        if (getTile() instanceof SearchlightBlockEntity searchlight) {
            return searchlight.setTarget(x, y, z);
        }
        return false;
    }

    /**
     * Gets the current light source target position coordinates of the searchlight beam.
     * <p>
     * ```lua
     * local light = peripheral.find("search_light")
     * local target = light.getTarget()
     * print(string.format("Target: x=%.1f, y=%.1f, z=%.1f", target.x, target.y, target.z))
     * ```
     *
     * @return A table with {@code x}, {@code y}, {@code z} properties of the light source, or empty if not a searchlight / no target.
     */
    @LuaFunction(mainThread = true)
    public final Map<String, Object> getTarget() {
        Map<String, Object> result = new HashMap<>();
        if (getTile() instanceof SearchlightBlockEntity searchlight) {
            BlockPos targetPos = searchlight.getLightSourcePos();
            if (targetPos != null) {
                result.put("x", targetPos.getX() + 0.5);
                result.put("y", targetPos.getY() + 0.5);
                result.put("z", targetPos.getZ() + 0.5);
            }
        }
        return result;
    }

    /**
     * Sets the pitch and yaw angles in degrees for the searchlight beam.
     * <p>
     * ```lua
     * local light = peripheral.find("search_light")
     * light.setAngle(-15, 180) -- aim slightly upwards towards North
     * ```
     *
     * @param pitch Pitch angle in degrees (-90 straight up, 0 horizontal, 90 straight down).
     * @param yaw   Yaw rotation angle in degrees (0 South, 90 West, 180 North, 270 East).
     * @return {@code true} if angle was set, {@code false} if this is not a searchlight.
     */
    @LuaFunction(mainThread = true)
    public final boolean setAngle(double pitch, double yaw) {
        if (getTile() instanceof SearchlightBlockEntity searchlight) {
            return searchlight.setAngle(pitch, yaw);
        }
        return false;
    }

    /**
     * Gets the current pitch and yaw angles in degrees of the searchlight beam.
     * <p>
     * ```lua
     * local light = peripheral.find("search_light")
     * local angle = light.getAngle()
     * print(string.format("Angle: pitch=%.1f, yaw=%.1f", angle.pitch, angle.yaw))
     * ```
     *
     * @return A table with {@code pitch} and {@code yaw} angles in degrees, or empty if not a searchlight.
     */
    @LuaFunction(mainThread = true)
    public final Map<String, Object> getAngle() {
        Map<String, Object> result = new HashMap<>();
        if (getTile() instanceof SearchlightBlockEntity searchlight) {
            result.put("pitch", searchlight.getPitch());
            result.put("yaw", searchlight.getYaw());
        }
        return result;
    }

    /**
     * Sets the 3D direction vector for the searchlight beam.
     * <p>
     * ```lua
     * local light = peripheral.find("search_light")
     * light.setDirection(0.5, -0.2, 1.0)
     * ```
     *
     * @param dx Direction vector X component.
     * @param dy Direction vector Y component.
     * @param dz Direction vector Z component.
     * @return {@code true} if direction was set, {@code false} if this is not a searchlight or zero vector.
     */
    @LuaFunction(mainThread = true)
    public final boolean setDirection(double dx, double dy, double dz) {
        if (getTile() instanceof SearchlightBlockEntity searchlight) {
            return searchlight.setBeamDirection(new net.minecraft.world.phys.Vec3(dx, dy, dz));
        }
        return false;
    }

    /**
     * Gets the current 3D direction vector of the searchlight beam.
     * <p>
     * ```lua
     * local light = peripheral.find("search_light")
     * local dir = light.getDirection()
     * print(string.format("Direction: dx=%.2f, dy=%.2f, dz=%.2f", dir.dx, dir.dy, dir.dz))
     * ```
     *
     * @return A table with {@code dx}, {@code dy}, {@code dz} properties, or empty if not a searchlight.
     */
    @LuaFunction(mainThread = true)
    public final Map<String, Object> getDirection() {
        Map<String, Object> result = new HashMap<>();
        if (getTile() instanceof SearchlightBlockEntity searchlight) {
            net.minecraft.world.phys.Vec3 dir = searchlight.getBeamDirection();
            result.put("dx", dir.x);
            result.put("dy", dir.y);
            result.put("dz", dir.z);
        }
        return result;
    }
}