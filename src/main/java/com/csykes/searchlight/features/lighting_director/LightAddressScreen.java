package com.csykes.searchlight.features.lighting_director;

import com.csykes.searchlight.features.colour_lamp_slab.ColourLampSlabBlock;
import com.csykes.searchlight.features.corner_light.CornerLightBlock;
import com.csykes.searchlight.features.edge_light.EdgeLightBlock;
import com.csykes.searchlight.network.SetLightAddressPayload;
import com.csykes.searchlight.network.SetLightDirectionsPayload;
import com.csykes.searchlight.network.SetLightCornerPayload;
import com.csykes.searchlight.network.SetLightTopBottomPayload;
import com.csykes.searchlight.utils.lighting.AbstractLightBlock;
import com.csykes.searchlight.utils.lighting.AddressableLight;
import com.csykes.searchlight.utils.lighting.CornerLightStage;
import com.csykes.searchlight.utils.lighting.LightMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class LightAddressScreen extends Screen {
    public enum Tab {
        ADDRESS,
        DIRECTIONS
    }

    private final BlockPos lightPos;
    private int digit0 = 0; // Hundreds
    private int digit1 = 0; // Tens
    private int digit2 = 0; // Ones

    private LightMode selectedMode = LightMode.FIXTURE;
    private boolean isConnectingLight = false;
    private boolean isDropdownOpen = false;
    private final List<LightMode> availableModes = new ArrayList<>();

    private boolean isAddressable = false;
    private boolean isDirectionSupported = false;
    private boolean north = false;
    private boolean south = false;
    private boolean east = false;
    private boolean west = false;

    private boolean isCornerSupported = false;
    private CornerLightStage selectedCorner = CornerLightStage.BOTTOM_LEFT;

    private boolean isTopBottomSupported = false;
    private boolean isTopFacing = false;

    private Tab activeTab = Tab.ADDRESS;
    private boolean stateLoaded = false;

    private Button addressTabButton;
    private Button directionsTabButton;
    private final List<Button> addressWidgets = new ArrayList<>();
    private final List<Button> directionWidgets = new ArrayList<>();
    private final List<Button> cornerWidgets = new ArrayList<>();
    private Button modeDropdownButton;
    private Button northButton;
    private Button southButton;
    private Button eastButton;
    private Button westButton;
    private Button facingButton;

    private Button topLeftButton;
    private Button topRightButton;
    private Button bottomLeftButton;
    private Button bottomRightButton;

    // 7-segment bitmask table (segments: a, b, c, d, e, f, g)
    private static final int[] DIGIT_SEGMENTS = {
            0b0111111, // 0: a,b,c,d,e,f
            0b0000110, // 1: b,c
            0b1011011, // 2: a,b,d,e,g
            0b1001111, // 3: a,b,c,d,g
            0b1100110, // 4: b,c,f,g
            0b1101101, // 5: a,c,d,f,g
            0b1111101, // 6: a,c,d,e,f,g
            0b0000111, // 7: a,b,c
            0b1111111, // 8: a,b,c,d,e,f,g
            0b1101111  // 9: a,b,c,d,f,g
    };

    public LightAddressScreen(BlockPos pos) {
        super(Component.translatable("gui.searchlight.light_address.title"));
        this.lightPos = pos;
    }

    @Override
    protected void init() {
        super.init();

        addressWidgets.clear();
        directionWidgets.clear();
        cornerWidgets.clear();
        availableModes.clear();

        if (this.minecraft != null && this.minecraft.level != null) {
            BlockEntity be = this.minecraft.level.getBlockEntity(lightPos);
            BlockState state = this.minecraft.level.getBlockState(lightPos);

            this.isDirectionSupported = state.hasProperty(EdgeLightBlock.NORTH)
                    && state.hasProperty(EdgeLightBlock.SOUTH)
                    && state.hasProperty(EdgeLightBlock.EAST)
                    && state.hasProperty(EdgeLightBlock.WEST);

            this.isCornerSupported = state.hasProperty(CornerLightBlock.CORNER);
            this.isTopBottomSupported = state.hasProperty(EdgeLightBlock.FACE) || state.hasProperty(ColourLampSlabBlock.TOP_HALF);

            if (!stateLoaded) {
                if (this.isDirectionSupported) {
                    this.north = state.getValue(EdgeLightBlock.NORTH);
                    this.south = state.getValue(EdgeLightBlock.SOUTH);
                    this.east = state.getValue(EdgeLightBlock.EAST);
                    this.west = state.getValue(EdgeLightBlock.WEST);
                }
                if (this.isCornerSupported) {
                    this.selectedCorner = state.getValue(CornerLightBlock.CORNER);
                }
                if (this.isTopBottomSupported) {
                    if (state.hasProperty(EdgeLightBlock.FACE)) {
                        this.isTopFacing = (state.getValue(EdgeLightBlock.FACE) == AttachFace.CEILING);
                    } else if (state.hasProperty(ColourLampSlabBlock.TOP_HALF)) {
                        this.isTopFacing = state.getValue(ColourLampSlabBlock.TOP_HALF);
                    }
                }
            }

            if (state.getBlock() instanceof AbstractLightBlock alb && alb.isConnectingLight(state)) {
                this.isConnectingLight = true;
                availableModes.add(LightMode.FIXTURE);
                availableModes.add(LightMode.SEPARATE);
                if (alb.supportsPixelMode(state)) {
                    availableModes.add(LightMode.PIXEL);
                }
            } else {
                this.isConnectingLight = false;
                availableModes.add(LightMode.FIXTURE);
            }

            if (be instanceof AddressableLight addressable) {
                this.isAddressable = true;
                if (!stateLoaded) {
                    String currentAddress = addressable.getAddress();
                    parseAddressDigits(currentAddress);
                    this.selectedMode = addressable.getLightMode();
                }
                if (!availableModes.contains(this.selectedMode)) {
                    this.selectedMode = availableModes.get(0);
                }
            }
            stateLoaded = true;
        }

        int centerX = this.width / 2;
        int centerY = this.height / 2;

        // Tabs above panel
        int tabW = 80;
        int tabH = 20;
        int tabY = centerY - 82;

        addressTabButton = Button.builder(Component.translatable("gui.searchlight.tab.address"), btn -> setTab(Tab.ADDRESS))
                .bounds(centerX - tabW - 2, tabY, tabW, tabH).build();
        directionsTabButton = Button.builder(Component.translatable("gui.searchlight.tab.directions"), btn -> setTab(Tab.DIRECTIONS))
                .bounds(centerX + 2, tabY, tabW, tabH).build();

        this.addRenderableWidget(addressTabButton);
        this.addRenderableWidget(directionsTabButton);

        // Address Tab Widgets
        int panelW = 122;
        int panelX = centerX - panelW / 2;
        int panelY = centerY - 36;

        int digitW = 22;
        int spacing = 14;
        int d0X = panelX + 16;
        int d1X = d0X + digitW + spacing;
        int d2X = d1X + digitW + spacing;

        int btnW = 24;
        int btnH = 18;

        // Top increment buttons
        Button inc0 = Button.builder(Component.literal("▲"), btn -> digit0 = (digit0 + 1) % 10)
                .bounds(d0X - 1, panelY - 22, btnW, btnH).build();
        Button inc1 = Button.builder(Component.literal("▲"), btn -> digit1 = (digit1 + 1) % 10)
                .bounds(d1X - 1, panelY - 22, btnW, btnH).build();
        Button inc2 = Button.builder(Component.literal("▲"), btn -> digit2 = (digit2 + 1) % 10)
                .bounds(d2X - 1, panelY - 22, btnW, btnH).build();

        // Bottom decrement buttons
        Button dec0 = Button.builder(Component.literal("▼"), btn -> digit0 = (digit0 + 9) % 10)
                .bounds(d0X - 1, panelY + 56, btnW, btnH).build();
        Button dec1 = Button.builder(Component.literal("▼"), btn -> digit1 = (digit1 + 9) % 10)
                .bounds(d1X - 1, panelY + 56, btnW, btnH).build();
        Button dec2 = Button.builder(Component.literal("▼"), btn -> digit2 = (digit2 + 9) % 10)
                .bounds(d2X - 1, panelY + 56, btnW, btnH).build();

        addressWidgets.add(inc0);
        addressWidgets.add(inc1);
        addressWidgets.add(inc2);
        addressWidgets.add(dec0);
        addressWidgets.add(dec1);
        addressWidgets.add(dec2);

        for (Button btn : addressWidgets) {
            this.addRenderableWidget(btn);
        }

        // Mode dropdown button
        int dropdownW = 140;
        int dropdownX = centerX - dropdownW / 2;
        int dropdownY = panelY + 78;

        modeDropdownButton = Button.builder(getModeButtonText(), btn -> {
            if (isConnectingLight) {
                isDropdownOpen = !isDropdownOpen;
            }
        }).bounds(dropdownX, dropdownY, dropdownW, 20).build();

        if (!isConnectingLight) {
            modeDropdownButton.active = false;
            modeDropdownButton.setTooltip(Tooltip.create(Component.translatable("gui.searchlight.mode.tooltip.disabled")));
        } else {
            modeDropdownButton.setTooltip(Tooltip.create(Component.translatable("gui.searchlight.mode.tooltip.connecting")));
        }
        this.addRenderableWidget(modeDropdownButton);

        // Direction Tab Widgets
        if (isDirectionSupported) {
            int dirBtnX = centerX - 105;
            int dirBtnW = 95;
            int dirBtnH = 18;
            int startDirY = isTopBottomSupported ? (centerY - 54) : (centerY - 46);
            int stepDirY = isTopBottomSupported ? 22 : 24;

            northButton = Button.builder(getDirectionButtonText(Direction.NORTH, north), btn -> {
                north = !north;
                updateDirectionButtonLabels();
            }).bounds(dirBtnX, startDirY, dirBtnW, dirBtnH).build();

            southButton = Button.builder(getDirectionButtonText(Direction.SOUTH, south), btn -> {
                south = !south;
                updateDirectionButtonLabels();
            }).bounds(dirBtnX, startDirY + stepDirY, dirBtnW, dirBtnH).build();

            eastButton = Button.builder(getDirectionButtonText(Direction.EAST, east), btn -> {
                east = !east;
                updateDirectionButtonLabels();
            }).bounds(dirBtnX, startDirY + stepDirY * 2, dirBtnW, dirBtnH).build();

            westButton = Button.builder(getDirectionButtonText(Direction.WEST, west), btn -> {
                west = !west;
                updateDirectionButtonLabels();
            }).bounds(dirBtnX, startDirY + stepDirY * 3, dirBtnW, dirBtnH).build();

            directionWidgets.add(northButton);
            directionWidgets.add(southButton);
            directionWidgets.add(eastButton);
            directionWidgets.add(westButton);

            if (isTopBottomSupported) {
                facingButton = Button.builder(getFacingButtonText(), btn -> {
                    isTopFacing = !isTopFacing;
                    updateFacingButtonLabel();
                }).bounds(dirBtnX, startDirY + stepDirY * 4, dirBtnW, dirBtnH).build();
                directionWidgets.add(facingButton);
            }

            for (Button btn : directionWidgets) {
                this.addRenderableWidget(btn);
            }
        } else if (isCornerSupported) {
            int cornerBtnX = centerX - 105;
            int cornerBtnW = 95;
            int cornerBtnH = 20;
            int startCornerY = centerY - 46;
            int stepCornerY = 24;

            topLeftButton = Button.builder(getCornerButtonText(CornerLightStage.TOP_LEFT), btn -> {
                selectedCorner = CornerLightStage.TOP_LEFT;
                updateCornerButtonLabels();
            }).bounds(cornerBtnX, startCornerY, cornerBtnW, cornerBtnH).build();

            topRightButton = Button.builder(getCornerButtonText(CornerLightStage.TOP_RIGHT), btn -> {
                selectedCorner = CornerLightStage.TOP_RIGHT;
                updateCornerButtonLabels();
            }).bounds(cornerBtnX, startCornerY + stepCornerY, cornerBtnW, cornerBtnH).build();

            bottomLeftButton = Button.builder(getCornerButtonText(CornerLightStage.BOTTOM_LEFT), btn -> {
                selectedCorner = CornerLightStage.BOTTOM_LEFT;
                updateCornerButtonLabels();
            }).bounds(cornerBtnX, startCornerY + stepCornerY * 2, cornerBtnW, cornerBtnH).build();

            bottomRightButton = Button.builder(getCornerButtonText(CornerLightStage.BOTTOM_RIGHT), btn -> {
                selectedCorner = CornerLightStage.BOTTOM_RIGHT;
                updateCornerButtonLabels();
            }).bounds(cornerBtnX, startCornerY + stepCornerY * 3, cornerBtnW, cornerBtnH).build();

            cornerWidgets.add(topLeftButton);
            cornerWidgets.add(topRightButton);
            cornerWidgets.add(bottomLeftButton);
            cornerWidgets.add(bottomRightButton);

            for (Button btn : cornerWidgets) {
                this.addRenderableWidget(btn);
            }
        } else if (isTopBottomSupported) {
            int dirBtnX = centerX - 105;
            int dirBtnW = 95;
            int dirBtnH = 20;
            int startDirY = centerY - 10;

            facingButton = Button.builder(getFacingButtonText(), btn -> {
                isTopFacing = !isTopFacing;
                updateFacingButtonLabel();
            }).bounds(dirBtnX, startDirY, dirBtnW, dirBtnH).build();

            directionWidgets.add(facingButton);
            this.addRenderableWidget(facingButton);
        }

        // Save & Cancel buttons
        int actionBtnY = centerY + 68;
        this.addRenderableWidget(Button.builder(Component.translatable("gui.searchlight.button.save"), btn -> {
            if (isAddressable) {
                String newAddress = String.format("%d%d%d", digit0, digit1, digit2);
                PacketDistributor.sendToServer(new SetLightAddressPayload(lightPos, newAddress, selectedMode.name()));
            }
            if (isDirectionSupported) {
                PacketDistributor.sendToServer(new SetLightDirectionsPayload(lightPos, north, south, east, west));
            }
            if (isCornerSupported && selectedCorner != null) {
                PacketDistributor.sendToServer(new SetLightCornerPayload(lightPos, selectedCorner.getSerializedName()));
            }
            if (isTopBottomSupported) {
                PacketDistributor.sendToServer(new SetLightTopBottomPayload(lightPos, isTopFacing));
            }
            this.onClose();
        }).bounds(centerX - 82, actionBtnY, 80, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("gui.searchlight.button.cancel"), btn -> {
            this.onClose();
        }).bounds(centerX + 2, actionBtnY, 80, 20).build());

        // Update active tab state
        setTab(activeTab);
    }

    private void setTab(Tab tab) {
        this.activeTab = tab;
        this.isDropdownOpen = false;

        boolean isAddress = (tab == Tab.ADDRESS);
        boolean isDirections = (tab == Tab.DIRECTIONS);

        addressTabButton.active = !isAddress;
        directionsTabButton.active = !isDirections;

        for (Button btn : addressWidgets) {
            btn.visible = isAddress;
        }
        if (modeDropdownButton != null) {
            modeDropdownButton.visible = isAddress;
        }

        for (Button btn : directionWidgets) {
            btn.visible = isDirections && (isDirectionSupported || isTopBottomSupported);
        }

        for (Button btn : cornerWidgets) {
            btn.visible = isDirections && isCornerSupported;
        }
    }

    private Component getFacingButtonText() {
        Component faceName = Component.translatable(isTopFacing ? "gui.searchlight.facing.top" : "gui.searchlight.facing.bottom");
        return Component.translatable("gui.searchlight.facing.button", faceName);
    }

    private void updateFacingButtonLabel() {
        if (facingButton != null) {
            facingButton.setMessage(getFacingButtonText());
        }
    }

    private Component getDirectionButtonText(Direction dir, boolean isLit) {
        Component dirName = Component.translatable("gui.searchlight.direction." + dir.getName().toLowerCase());
        Component status = Component.translatable(isLit ? "gui.searchlight.direction.on" : "gui.searchlight.direction.off");
        return Component.translatable("gui.searchlight.direction.button", dirName, status);
    }

    private void updateDirectionButtonLabels() {
        if (northButton != null) northButton.setMessage(getDirectionButtonText(Direction.NORTH, north));
        if (southButton != null) southButton.setMessage(getDirectionButtonText(Direction.SOUTH, south));
        if (eastButton != null) eastButton.setMessage(getDirectionButtonText(Direction.EAST, east));
        if (westButton != null) westButton.setMessage(getDirectionButtonText(Direction.WEST, west));
    }

    private Component getCornerButtonText(CornerLightStage stage) {
        Component cornerName = Component.translatable("gui.searchlight.corner." + stage.getSerializedName().toLowerCase());
        boolean isSelected = (selectedCorner == stage);
        Component status = Component.translatable(isSelected ? "gui.searchlight.direction.on" : "gui.searchlight.direction.off");
        return Component.translatable("gui.searchlight.direction.button", cornerName, status);
    }

    private void updateCornerButtonLabels() {
        if (topLeftButton != null) topLeftButton.setMessage(getCornerButtonText(CornerLightStage.TOP_LEFT));
        if (topRightButton != null) topRightButton.setMessage(getCornerButtonText(CornerLightStage.TOP_RIGHT));
        if (bottomLeftButton != null) bottomLeftButton.setMessage(getCornerButtonText(CornerLightStage.BOTTOM_LEFT));
        if (bottomRightButton != null) bottomRightButton.setMessage(getCornerButtonText(CornerLightStage.BOTTOM_RIGHT));
    }

    private void parseAddressDigits(String address) {
        if (address == null || address.trim().isEmpty()) {
            digit0 = 0;
            digit1 = 0;
            digit2 = 1;
            return;
        }

        try {
            int val = Integer.parseInt(address.trim());
            val = Math.floorMod(val, 1000);
            digit0 = (val / 100) % 10;
            digit1 = (val / 10) % 10;
            digit2 = val % 10;
            return;
        } catch (NumberFormatException ignored) {
        }

        // Fallback: extract digits from text like "light_12"
        String digitsOnly = address.replaceAll("\\D+", "");
        if (!digitsOnly.isEmpty()) {
            try {
                int val = Integer.parseInt(digitsOnly);
                val = Math.floorMod(val, 1000);
                digit0 = (val / 100) % 10;
                digit1 = (val / 10) % 10;
                digit2 = val % 10;
                return;
            } catch (NumberFormatException ignored) {
            }
        }

        digit0 = 0;
        digit1 = 0;
        digit2 = 1;
    }

    private Component getModeButtonText() {
        Component modeName = Component.translatable("gui.searchlight.mode." + selectedMode.name().toLowerCase());
        return Component.translatable("gui.searchlight.mode.dropdown", isConnectingLight ? Component.literal(modeName.getString() + " ▾") : modeName);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.render(graphics, mouseX, mouseY, partialTicks);

        int centerX = this.width / 2;
        int centerY = this.height / 2;

        graphics.drawCenteredString(this.font, this.title, centerX, centerY - 96, 0xFFFFFFFF);

        if (activeTab == Tab.ADDRESS) {
            renderAddressTab(graphics, centerX, centerY, mouseX, mouseY);
        } else if (activeTab == Tab.DIRECTIONS) {
            if (isDirectionSupported) {
                renderDirectionViewBox(graphics, centerX, centerY);
            } else if (isCornerSupported) {
                renderCornerViewBox(graphics, centerX, centerY);
            } else if (isTopBottomSupported) {
                renderSlabViewBox(graphics, centerX, centerY);
            } else {
                renderUnsupportedViewBox(graphics, centerX, centerY);
            }
        }
    }

    private void renderAddressTab(GuiGraphics graphics, int centerX, int centerY, int mouseX, int mouseY) {
        // Render 7-segment display bezel and panel
        int panelW = 122;
        int panelH = 54;
        int panelX = centerX - panelW / 2;
        int panelY = centerY - 36;

        // Outer border
        graphics.fill(panelX - 2, panelY - 2, panelX + panelW + 2, panelY + panelH + 2, 0xFF444444);
        // Inner bezel
        graphics.fill(panelX - 1, panelY - 1, panelX + panelW + 1, panelY + panelH + 1, 0xFF1E1E1E);
        // Display panel face
        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xFF0A0A0C);

        int digitW = 22;
        int spacing = 14;
        int d0X = panelX + 16;
        int d1X = d0X + digitW + spacing;
        int d2X = d1X + digitW + spacing;
        int digitY = panelY + 6;

        draw7SegmentDigit(graphics, d0X, digitY, digit0);
        draw7SegmentDigit(graphics, d1X, digitY, digit1);
        draw7SegmentDigit(graphics, d2X, digitY, digit2);

        // Render Dropdown options popup overlay if open
        if (isDropdownOpen && modeDropdownButton != null && !availableModes.isEmpty()) {
            graphics.pose().pushPose();
            graphics.pose().translate(0.0f, 0.0f, 400.0f);

            int optW = modeDropdownButton.getWidth();
            int optX = modeDropdownButton.getX();
            int optH = 20;
            int optStartY = modeDropdownButton.getY() + 21;
            int totalH = availableModes.size() * optH;

            // Background & border for dropdown menu
            graphics.fill(optX - 1, optStartY - 1, optX + optW + 1, optStartY + totalH + 1, 0xFF555555);
            graphics.fill(optX, optStartY, optX + optW, optStartY + totalH, 0xF0181818);

            for (int i = 0; i < availableModes.size(); i++) {
                LightMode mode = availableModes.get(i);
                int optY = optStartY + (i * optH);
                boolean hover = mouseX >= optX && mouseX <= optX + optW && mouseY >= optY && mouseY < optY + optH;
                if (hover) {
                    graphics.fill(optX, optY, optX + optW, optY + optH, 0x80444466);
                }
                int col = (selectedMode == mode) ? 0xFFFFFF55 : 0xFFDDDDDD;
                Component label = Component.translatable("gui.searchlight.mode." + mode.name().toLowerCase());
                graphics.drawString(this.font, label, optX + 8, optY + 6, col);
            }

            graphics.pose().popPose();
        }
    }

    private void renderDirectionViewBox(GuiGraphics graphics, int centerX, int centerY) {
        int boxSize = 92;
        int boxX = centerX + 10;
        int boxY = centerY - 46;

        // Outer border
        graphics.fill(boxX - 2, boxY - 2, boxX + boxSize + 2, boxY + boxSize + 2, 0xFF444444);
        // Inner bezel
        graphics.fill(boxX - 1, boxY - 1, boxX + boxSize + 1, boxY + boxSize + 1, 0xFF1E1E1E);
        // Display panel face
        graphics.fill(boxX, boxY, boxX + boxSize, boxY + boxSize, 0xFF0A0A0C);

        // Compass indicator labels
        graphics.drawCenteredString(this.font, "N", boxX + boxSize / 2, boxY + 3, 0xFF888888);
        graphics.drawCenteredString(this.font, "S", boxX + boxSize / 2, boxY + boxSize - 11, 0xFF888888);
        graphics.drawString(this.font, "W", boxX + 4, boxY + boxSize / 2 - 4, 0xFF888888);
        graphics.drawString(this.font, "E", boxX + boxSize - 10, boxY + boxSize / 2 - 4, 0xFF888888);

        int pad = 14;
        int rx0 = boxX + pad;
        int ry0 = boxY + pad;
        int rx1 = boxX + boxSize - pad;
        int ry1 = boxY + boxSize - pad;
        int rod = 8;

        // Inactive channels (ghosted background lines)
        int ghostFill = 0x20353535;
        int ghostBorder = 0x40555555;

        renderChannel(graphics, rx0, ry0, rx1, ry0 + rod, ghostFill, ghostBorder);
        renderChannel(graphics, rx0, ry1 - rod, rx1, ry1, ghostFill, ghostBorder);
        renderChannel(graphics, rx0, ry0, rx0 + rod, ry1, ghostFill, ghostBorder);
        renderChannel(graphics, rx1 - rod, ry0, rx1, ry1, ghostFill, ghostBorder);

        // Lit rods with warm glowing core
        int litGlow = 0xFFFFF2A0;
        int litCore = 0xFFFFFFFF;

        if (north) {
            graphics.fill(rx0, ry0, rx1, ry0 + rod, litGlow);
            graphics.fill(rx0 + 1, ry0 + 2, rx1 - 1, ry0 + rod - 2, litCore);
        }
        if (south) {
            graphics.fill(rx0, ry1 - rod, rx1, ry1, litGlow);
            graphics.fill(rx0 + 1, ry1 - rod + 2, rx1 - 1, ry1 - 2, litCore);
        }
        if (west) {
            graphics.fill(rx0, ry0, rx0 + rod, ry1, litGlow);
            graphics.fill(rx0 + 2, ry0 + 1, rx0 + rod - 2, ry1 - 1, litCore);
        }
        if (east) {
            graphics.fill(rx1 - rod, ry0, rx1, ry1, litGlow);
            graphics.fill(rx1 - rod + 2, ry0 + 1, rx1 - 2, ry1 - 1, litCore);
        }
    }

    private void renderCornerViewBox(GuiGraphics graphics, int centerX, int centerY) {
        int boxSize = 92;
        int boxX = centerX + 10;
        int boxY = centerY - 46;

        // Outer border
        graphics.fill(boxX - 2, boxY - 2, boxX + boxSize + 2, boxY + boxSize + 2, 0xFF444444);
        // Inner bezel
        graphics.fill(boxX - 1, boxY - 1, boxX + boxSize + 1, boxY + boxSize + 1, 0xFF1E1E1E);
        // Display panel face
        graphics.fill(boxX, boxY, boxX + boxSize, boxY + boxSize, 0xFF0A0A0C);

        // Labels
        graphics.drawCenteredString(this.font, "N", boxX + boxSize / 2, boxY + 3, 0xFF888888);
        graphics.drawCenteredString(this.font, "S", boxX + boxSize / 2, boxY + boxSize - 11, 0xFF888888);
        graphics.drawString(this.font, "W", boxX + 4, boxY + boxSize / 2 - 4, 0xFF888888);
        graphics.drawString(this.font, "E", boxX + boxSize - 10, boxY + boxSize / 2 - 4, 0xFF888888);

        int cSize = 22;
        int pad = 14;

        int tlX = boxX + pad;
        int tlY = boxY + pad;
        int trX = boxX + boxSize - pad - cSize;
        int trY = boxY + pad;
        int blX = boxX + pad;
        int blY = boxY + boxSize - pad - cSize;
        int brX = boxX + boxSize - pad - cSize;
        int brY = boxY + boxSize - pad - cSize;

        drawCornerBox(graphics, tlX, tlY, cSize, selectedCorner == CornerLightStage.TOP_LEFT);
        drawCornerBox(graphics, trX, trY, cSize, selectedCorner == CornerLightStage.TOP_RIGHT);
        drawCornerBox(graphics, blX, blY, cSize, selectedCorner == CornerLightStage.BOTTOM_LEFT);
        drawCornerBox(graphics, brX, brY, cSize, selectedCorner == CornerLightStage.BOTTOM_RIGHT);
    }

    private void drawCornerBox(GuiGraphics graphics, int x, int y, int size, boolean isSelected) {
        if (isSelected) {
            int glowFill = 0xFFFFEA75;
            int coreFill = 0xFFFFFBE0;
            graphics.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xAAFFC107);
            graphics.fill(x, y, x + size, y + size, glowFill);
            graphics.fill(x + 2, y + 2, x + size - 2, y + size - 2, coreFill);
        } else {
            graphics.fill(x, y, x + size, y + size, 0x20353535);
            graphics.fill(x, y, x + size, y + 1, 0x40555555);
            graphics.fill(x, y + size - 1, x + size, y + size, 0x40555555);
            graphics.fill(x, y, x + 1, y + size, 0x40555555);
            graphics.fill(x + size - 1, y, x + size, y + size, 0x40555555);
        }
    }

    private void renderSlabViewBox(GuiGraphics graphics, int centerX, int centerY) {
        int boxW = 95;
        int boxH = 92;
        int boxX = centerX + 10;
        int boxY = centerY - 46;

        // Outer border
        graphics.fill(boxX - 2, boxY - 2, boxX + boxW + 2, boxY + boxH + 2, 0xFF444444);
        // Inner bezel
        graphics.fill(boxX - 1, boxY - 1, boxX + boxW + 1, boxY + boxH + 1, 0xFF1E1E1E);
        // Display panel face
        graphics.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0xFF0A0A0C);

        int slabW = boxW - 24;
        int slabH = 28;
        int slabX = boxX + 12;
        int slabY = isTopFacing ? (boxY + 12) : (boxY + boxH - 12 - slabH);

        int glowFill = 0xFFFFEA75;
        int coreFill = 0xFFFFFBE0;

        graphics.fill(slabX - 1, slabY - 1, slabX + slabW + 1, slabY + slabH + 1, 0xAAFFC107);
        graphics.fill(slabX, slabY, slabX + slabW, slabY + slabH, glowFill);
        graphics.fill(slabX + 2, slabY + 2, slabX + slabW - 2, slabY + slabH - 2, coreFill);
    }

    private void renderUnsupportedViewBox(GuiGraphics graphics, int centerX, int centerY) {
        int boxW = 180;
        int boxH = 92;
        int boxX = centerX - boxW / 2;
        int boxY = centerY - 46;

        // Outer border
        graphics.fill(boxX - 2, boxY - 2, boxX + boxW + 2, boxY + boxH + 2, 0xFF444444);
        // Inner bezel
        graphics.fill(boxX - 1, boxY - 1, boxX + boxW + 1, boxY + boxH + 1, 0xFF1E1E1E);
        // Display panel face
        graphics.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0xFF0A0A0C);

        graphics.drawCenteredString(this.font, Component.translatable("gui.searchlight.direction.not_supported"), boxX + boxW / 2, boxY + boxH / 2 - 4, 0xFFAAAAAA);
    }

    private void renderChannel(GuiGraphics graphics, int x0, int y0, int x1, int y1, int fill, int border) {
        graphics.fill(x0, y0, x1, y1, fill);
        graphics.fill(x0, y0, x1, y0 + 1, border);
        graphics.fill(x0, y1 - 1, x1, y1, border);
        graphics.fill(x0, y0, x0 + 1, y1, border);
        graphics.fill(x1 - 1, y0, x1, y1, border);
    }

    private void draw7SegmentDigit(GuiGraphics graphics, int x, int y, int digit) {
        int mask = (digit >= 0 && digit <= 9) ? DIGIT_SEGMENTS[digit] : 0;
        int onColor = 0xFFFF2525;    // Glowing LED red
        int offColor = 0x20350808;   // Ghosted inactive segment

        int w = 22; // digit width
        int h = 42; // digit height
        int t = 3;  // segment thickness
        int halfH = h / 2;

        // a (top)
        graphics.fill(x + t, y, x + w - t, y + t, (mask & 1) != 0 ? onColor : offColor);
        // b (top right)
        graphics.fill(x + w - t, y + t, x + w, y + halfH, (mask & 2) != 0 ? onColor : offColor);
        // c (bottom right)
        graphics.fill(x + w - t, y + halfH + t, x + w, y + h - t, (mask & 4) != 0 ? onColor : offColor);
        // d (bottom)
        graphics.fill(x + t, y + h - t, x + w - t, y + h, (mask & 8) != 0 ? onColor : offColor);
        // e (bottom left)
        graphics.fill(x, y + halfH + t, x + t, y + h - t, (mask & 16) != 0 ? onColor : offColor);
        // f (top left)
        graphics.fill(x, y + t, x + t, y + halfH, (mask & 32) != 0 ? onColor : offColor);
        // g (middle)
        graphics.fill(x + t, y + halfH - t / 2, x + w - t, y + halfH + t / 2 + 1, (mask & 64) != 0 ? onColor : offColor);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (activeTab == Tab.ADDRESS && isDropdownOpen && modeDropdownButton != null && !availableModes.isEmpty()) {
            int optW = modeDropdownButton.getWidth();
            int optX = modeDropdownButton.getX();
            int optH = 20;
            int optStartY = modeDropdownButton.getY() + 21;
            int totalH = availableModes.size() * optH;

            if (mouseX >= optX && mouseX <= optX + optW && mouseY >= optStartY && mouseY < optStartY + totalH) {
                int index = (int) ((mouseY - optStartY) / optH);
                if (index >= 0 && index < availableModes.size()) {
                    selectedMode = availableModes.get(index);
                    isDropdownOpen = false;
                    modeDropdownButton.setMessage(getModeButtonText());
                    return true;
                }
            }
            // Click outside closes dropdown
            isDropdownOpen = false;
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (isDropdownOpen && (keyCode == GLFW.GLFW_KEY_ESCAPE)) {
            isDropdownOpen = false;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
