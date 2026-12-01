package com.csykes.searchlight.features.lighting_director;

import com.csykes.searchlight.features.colour_lamp_slab.ColourLampSlabBlock;
import com.csykes.searchlight.features.corner_light.CornerLightBlock;
import com.csykes.searchlight.features.edge_light.EdgeLightBlock;
import com.csykes.searchlight.utils.lighting.AbstractLightBlock;
import com.csykes.searchlight.utils.lighting.AddressableLight;
import com.csykes.searchlight.utils.lighting.BrightnessStage;
import com.csykes.searchlight.utils.lighting.CornerLightStage;
import com.csykes.searchlight.utils.lighting.LightMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

import java.util.List;

public class LightingConfiguratorItem extends Item {
    public LightingConfiguratorItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos clickedPos = context.getClickedPos();
        BlockState state = level.getBlockState(clickedPos);
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();

        if (!(state.getBlock() instanceof AbstractLightBlock alb)) {
            return InteractionResult.PASS;
        }

        if (player != null && player.isShiftKeyDown()) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }

            BlockEntity be = level.getBlockEntity(clickedPos);
            String address = "001";
            LightMode lightMode = LightMode.FIXTURE;
            BrightnessStage brightness = BrightnessStage.ULTRA;

            if (be instanceof AddressableLight addressable) {
                address = addressable.getAddress();
                lightMode = addressable.getLightMode();
                brightness = addressable.getBrightness();
            }

            boolean hasDirections = state.hasProperty(EdgeLightBlock.NORTH)
                    && state.hasProperty(EdgeLightBlock.SOUTH)
                    && state.hasProperty(EdgeLightBlock.EAST)
                    && state.hasProperty(EdgeLightBlock.WEST);

            boolean north = hasDirections && state.getValue(EdgeLightBlock.NORTH);
            boolean south = hasDirections && state.getValue(EdgeLightBlock.SOUTH);
            boolean east = hasDirections && state.getValue(EdgeLightBlock.EAST);
            boolean west = hasDirections && state.getValue(EdgeLightBlock.WEST);

            boolean hasCorner = state.hasProperty(CornerLightBlock.CORNER);
            String corner = hasCorner ? state.getValue(CornerLightBlock.CORNER).getSerializedName() : "";

            boolean hasTopBottom = state.hasProperty(EdgeLightBlock.FACE) || state.hasProperty(ColourLampSlabBlock.TOP_HALF);
            boolean isTopFacing = false;
            if (state.hasProperty(EdgeLightBlock.FACE)) {
                isTopFacing = (state.getValue(EdgeLightBlock.FACE) == AttachFace.CEILING);
            } else if (state.hasProperty(ColourLampSlabBlock.TOP_HALF)) {
                isTopFacing = state.getValue(ColourLampSlabBlock.TOP_HALF);
            }

            boolean finalIsTopFacing = isTopFacing;
            String finalAddress = address;
            LightMode finalLightMode = lightMode;
            BrightnessStage finalBrightness = brightness;
            String blockClassName = state.getBlock().getClass().getName();

            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                tag.putBoolean("has_config", true);
                tag.putString("block_class", blockClassName);
                tag.putString("address", finalAddress);
                tag.putString("light_mode", finalLightMode.name());
                tag.putString("brightness", finalBrightness.name());

                tag.putBoolean("has_directions", hasDirections);
                if (hasDirections) {
                    tag.putBoolean("north", north);
                    tag.putBoolean("south", south);
                    tag.putBoolean("east", east);
                    tag.putBoolean("west", west);
                } else {
                    tag.remove("north");
                    tag.remove("south");
                    tag.remove("east");
                    tag.remove("west");
                }

                tag.putBoolean("has_corner", hasCorner);
                if (hasCorner) {
                    tag.putString("corner", corner);
                } else {
                    tag.remove("corner");
                }

                tag.putBoolean("has_top_bottom", hasTopBottom);
                if (hasTopBottom) {
                    tag.putBoolean("is_top_facing", finalIsTopFacing);
                } else {
                    tag.remove("is_top_facing");
                }
            });

            player.sendSystemMessage(Component.translatable("searchlight.configurator.saved"));
            return InteractionResult.SUCCESS;
        }

        // Normal right-click: apply configuration
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null || !customData.copyTag().getBoolean("has_config")) {
            if (player != null) {
                player.sendSystemMessage(Component.translatable("searchlight.configurator.no_config"));
            }
            return InteractionResult.SUCCESS;
        }

        CompoundTag tag = customData.copyTag();
        if (tag.contains("block_class")) {
            String savedClass = tag.getString("block_class");
            if (!state.getBlock().getClass().getName().equals(savedClass)) {
                if (player != null) {
                    player.sendSystemMessage(Component.translatable("searchlight.configurator.incompatible_type"));
                }
                return InteractionResult.SUCCESS;
            }
        }

        String scopeMode = tag.contains("scope_mode") ? tag.getString("scope_mode") : "connected";
        boolean applyToConnected = !"single".equalsIgnoreCase(scopeMode);

        List<BlockPos> targets;
        if (applyToConnected && alb.isConnectingLight(state)) {
            targets = alb.getConnectedLights(level, clickedPos, state);
        } else {
            targets = List.of(clickedPos);
        }

        String address = tag.getString("address");
        String lightModeStr = tag.getString("light_mode");
        String brightnessStr = tag.getString("brightness");

        boolean hasDirections = tag.getBoolean("has_directions");
        boolean north = tag.getBoolean("north");
        boolean south = tag.getBoolean("south");
        boolean east = tag.getBoolean("east");
        boolean west = tag.getBoolean("west");

        boolean hasCorner = tag.getBoolean("has_corner");
        String cornerStr = tag.getString("corner");

        boolean hasTopBottom = tag.getBoolean("has_top_bottom");
        boolean isTopFacing = tag.getBoolean("is_top_facing");

        for (BlockPos targetPos : targets) {
            BlockState targetState = level.getBlockState(targetPos);
            BlockEntity targetBe = level.getBlockEntity(targetPos);

            if (targetBe instanceof AddressableLight addressable) {
                if (!address.isEmpty()) {
                    addressable.setAddress(address);
                }
                if (!lightModeStr.isEmpty()) {
                    addressable.setLightMode(LightMode.fromString(lightModeStr));
                }
                if (!brightnessStr.isEmpty()) {
                    try {
                        addressable.setBrightness(BrightnessStage.valueOf(brightnessStr.toUpperCase()));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                targetBe.setChanged();
            }

            BlockState updatedState = targetState;
            if (hasDirections && targetState.hasProperty(EdgeLightBlock.NORTH)
                    && targetState.hasProperty(EdgeLightBlock.SOUTH)
                    && targetState.hasProperty(EdgeLightBlock.EAST)
                    && targetState.hasProperty(EdgeLightBlock.WEST)) {
                updatedState = updatedState
                        .setValue(EdgeLightBlock.NORTH, north)
                        .setValue(EdgeLightBlock.SOUTH, south)
                        .setValue(EdgeLightBlock.EAST, east)
                        .setValue(EdgeLightBlock.WEST, west);
            }

            if (hasCorner && targetState.hasProperty(CornerLightBlock.CORNER) && cornerStr != null && !cornerStr.isEmpty()) {
                try {
                    CornerLightStage stage = CornerLightStage.valueOf(cornerStr.toUpperCase());
                    updatedState = updatedState.setValue(CornerLightBlock.CORNER, stage);
                } catch (IllegalArgumentException ignored) {
                }
            }

            if (hasTopBottom) {
                if (targetState.hasProperty(EdgeLightBlock.FACE)) {
                    updatedState = updatedState.setValue(EdgeLightBlock.FACE, isTopFacing ? AttachFace.CEILING : AttachFace.FLOOR);
                }
                if (targetState.hasProperty(ColourLampSlabBlock.TOP_HALF)) {
                    updatedState = updatedState.setValue(ColourLampSlabBlock.TOP_HALF, isTopFacing);
                }
            }

            if (updatedState != targetState) {
                level.setBlock(targetPos, updatedState, 3);
            }
            level.sendBlockUpdated(targetPos, targetState, updatedState, 3);
            level.getLightEngine().checkBlock(targetPos);
            level.updateNeighborsAt(targetPos, updatedState.getBlock());
        }

        alb.updateLitState(level, clickedPos, level.getBlockState(clickedPos));

        if (player != null) {
            player.sendSystemMessage(Component.translatable("searchlight.configurator.applied", targets.size()));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        String currentMode = "connected";
        if (customData != null && customData.copyTag().contains("scope_mode")) {
            currentMode = customData.copyTag().getString("scope_mode");
        }

        String newMode = "single".equalsIgnoreCase(currentMode) ? "connected" : "single";
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putString("scope_mode", newMode);
        });

        Component modeName = Component.translatable("searchlight.configurator.mode." + newMode);
        player.sendSystemMessage(Component.translatable("searchlight.configurator.mode_changed", modeName));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        String scopeMode = "connected";
        boolean hasConfig = false;

        if (customData != null) {
            CompoundTag tag = customData.copyTag();
            if (tag.contains("scope_mode")) {
                scopeMode = tag.getString("scope_mode");
            }
            hasConfig = tag.getBoolean("has_config");

            Component modeLabel = Component.translatable("searchlight.configurator.mode." + scopeMode);
            tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.mode", modeLabel));

            if (hasConfig) {
                String address = tag.getString("address");
                String lightMode = tag.getString("light_mode");
                String brightness = tag.getString("brightness");

                tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.address", address));
                tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.light_mode", lightMode));
                tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.brightness", brightness));

                if (tag.getBoolean("has_directions")) {
                    boolean north = tag.getBoolean("north");
                    boolean south = tag.getBoolean("south");
                    boolean east = tag.getBoolean("east");
                    boolean west = tag.getBoolean("west");
                    StringBuilder sb = new StringBuilder();
                    if (north) sb.append("N ");
                    if (south) sb.append("S ");
                    if (east) sb.append("E ");
                    if (west) sb.append("W ");
                    String dirStr = sb.toString().trim();
                    if (dirStr.isEmpty()) dirStr = "None";
                    tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.directions", dirStr));
                }

                if (tag.getBoolean("has_corner")) {
                    String corner = tag.getString("corner").toLowerCase();
                    Component cornerName = Component.translatable("gui.searchlight.corner." + corner);
                    tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.corner", cornerName));
                }

                if (tag.getBoolean("has_top_bottom")) {
                    boolean isTop = tag.getBoolean("is_top_facing");
                    Component faceName = Component.translatable(isTop ? "gui.searchlight.facing.top" : "gui.searchlight.facing.bottom");
                    tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.facing", faceName));
                }
            } else {
                tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.no_config"));
            }
        } else {
            Component modeLabel = Component.translatable("searchlight.configurator.mode.connected");
            tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.mode", modeLabel));
            tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.no_config"));
        }

        tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.help_save"));
        tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.help_apply"));
        tooltipComponents.add(Component.translatable("searchlight.configurator.tooltip.help_toggle"));
    }
}
