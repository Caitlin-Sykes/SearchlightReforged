package com.csykes.searchlight.features.searchlight;

import com.csykes.searchlight.Searchlight;
import com.csykes.searchlight.utils.SearchlightUtil;
import com.csykes.searchlight.utils.lighting.AbstractLightBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import com.csykes.searchlight.utils.lighting.AddressableLight;
import com.csykes.searchlight.utils.lighting.BrightnessStage;
import com.csykes.searchlight.utils.lighting.LightRequest;
import com.csykes.searchlight.utils.lighting.LightMode;
import net.minecraft.world.item.DyeColor;

public class SearchlightBlockEntity extends BlockEntity implements AddressableLight {
    private @Nullable BlockPos lightSourcePos;
    private @Nullable Vec3 customBeamDirection;
    private String address = "";
    private BrightnessStage brightness = BrightnessStage.MEDIUM;
    private LightRequest lightRequest = LightRequest.RELEASE;
    private LightMode lightMode = LightMode.FIXTURE;

    // Client-side rendering interpolation
    private double clientPitch = Double.NaN;
    private double clientYaw = Double.NaN;
    private long lastRenderTimeMs = 0;

    public SearchlightBlockEntity(BlockPos blockPos, BlockState blockState) {
        super(Searchlight.SEARCHLIGHT_BE.get(), blockPos, blockState);
    }

    @Override
    public String getAddress() {
        return address;
    }

    @Override
    public void setAddress(String address) {
        this.address = address;
        setChanged();
    }

    @Override
    public BrightnessStage getBrightness() {
        return brightness;
    }

    @Override
    public void setBrightness(BrightnessStage brightness) {
        this.brightness = brightness != null ? brightness : BrightnessStage.MEDIUM;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            level.getLightEngine().checkBlock(worldPosition);
            if (lightSourcePos != null) {
                level.getLightEngine().checkBlock(lightSourcePos);
            }
        }
    }

    @Override
    public LightRequest getLightRequest() {
        return lightRequest;
    }

    @Override
    public void setLightRequest(LightRequest lightRequest) {
        this.lightRequest = lightRequest != null ? lightRequest : LightRequest.RELEASE;
        setChanged();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = super.getUpdateTag(provider);
        saveAdditional(tag, provider);
        return tag;
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider lookupProvider) {
        super.onDataPacket(net, pkt, lookupProvider);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookupProvider) {
        super.handleUpdateTag(tag, lookupProvider);
    }

    @Override
    public LightMode getLightMode() {
        return lightMode != null ? lightMode : LightMode.FIXTURE;
    }

    @Override
    public void setLightMode(LightMode lightMode) {
        this.lightMode = lightMode != null ? lightMode : LightMode.FIXTURE;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putString("address", address);
        tag.putString("brightness", brightness.name());
        tag.putString("light_request", lightRequest.name());
        tag.putString("light_mode", getLightMode().name());
        if (customBeamDirection != null) {
            tag.putDouble("beam_dx", customBeamDirection.x);
            tag.putDouble("beam_dy", customBeamDirection.y);
            tag.putDouble("beam_dz", customBeamDirection.z);
        }
        if (lightSourcePos != null) {
            tag.putInt("light_source_x", lightSourcePos.getX());
            tag.putInt("light_source_y", lightSourcePos.getY());
            tag.putInt("light_source_z", lightSourcePos.getZ());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        this.address = tag.getString("address");
        if (tag.contains("brightness")) {
            try {
                this.brightness = BrightnessStage.valueOf(tag.getString("brightness"));
            } catch (IllegalArgumentException e) {
                this.brightness = BrightnessStage.MEDIUM;
            }
        } else {
            this.brightness = BrightnessStage.MEDIUM;
        }
        if (tag.contains("light_request")) {
            try {
                this.lightRequest = LightRequest.valueOf(tag.getString("light_request"));
            } catch (IllegalArgumentException e) {
                this.lightRequest = LightRequest.RELEASE;
            }
        } else {
            this.lightRequest = LightRequest.RELEASE;
        }
        if (tag.contains("light_mode")) {
            this.lightMode = LightMode.fromString(tag.getString("light_mode"));
        } else {
            this.lightMode = LightMode.FIXTURE;
        }
        if (tag.contains("beam_dx") && tag.contains("beam_dy") && tag.contains("beam_dz")) {
            this.customBeamDirection = new Vec3(tag.getDouble("beam_dx"), tag.getDouble("beam_dy"), tag.getDouble("beam_dz")).normalize();
        } else {
            this.customBeamDirection = null;
        }
        if (tag.contains("light_source_x") && tag.contains("light_source_y") && tag.contains("light_source_z")) {
            lightSourcePos = new BlockPos(tag.getInt("light_source_x"), tag.getInt("light_source_y"), tag.getInt("light_source_z"));
        } else {
            lightSourcePos = null;
        }
    }

    public DyeColor getColor() {
        BlockState state = getBlockState();
        if (state.hasProperty(SearchlightBlock.COLOR)) {
            return state.getValue(SearchlightBlock.COLOR);
        }
        return DyeColor.WHITE;
    }

    public void setColor(DyeColor color) {
        if (level != null) {
            BlockState state = getBlockState();
            if (state.hasProperty(SearchlightBlock.COLOR)) {
                level.setBlockAndUpdate(getBlockPos(), state.setValue(SearchlightBlock.COLOR, color));
                if (lightSourcePos != null) {
                    BlockState lightState = level.getBlockState(lightSourcePos);
                    if (lightState.is(Searchlight.LIGHT_SOURCE_BLOCK.get()) && lightState.hasProperty(SearchlightLightSourceBlock.COLOR)) {
                        level.setBlockAndUpdate(lightSourcePos, lightState.setValue(SearchlightLightSourceBlock.COLOR, color));
                    }
                }
            }
        }
    }

    public @Nullable BlockPos getLightSourcePos() {
        return lightSourcePos;
    }

    public @NotNull Vec3 getBeamDirection() {
        if (customBeamDirection != null && !customBeamDirection.equals(Vec3.ZERO)) {
            return customBeamDirection;
        }
        if (lightSourcePos != null) {
            BlockPos delta = lightSourcePos.subtract(getBlockPos());
            if (delta.distSqr(BlockPos.ZERO) > 0) {
                return new Vec3(delta.getX(), delta.getY(), delta.getZ()).normalize();
            }
        }
        return SearchlightUtil.directionToBeamVector(SearchlightUtil.getDirection(getBlockState()));
    }

    public boolean setTarget(double x, double y, double z) {
        Vec3 center = new Vec3(getBlockPos().getX() + 0.5, getBlockPos().getY() + 0.5, getBlockPos().getZ() + 0.5);
        Vec3 dir = new Vec3(x - center.x, y - center.y, z - center.z);
        if (dir.lengthSqr() < 1E-6) return false;
        return setBeamDirection(dir.normalize());
    }

    public boolean setAngle(double pitch, double yaw) {
        double clampedPitch = Math.max(-90.0, Math.min(90.0, pitch));
        double pitchRad = Math.toRadians(clampedPitch);
        double yawRad = Math.toRadians(yaw);
        double x = -Math.sin(yawRad) * Math.cos(pitchRad);
        double y = -Math.sin(pitchRad);
        double z = Math.cos(yawRad) * Math.cos(pitchRad);
        return setBeamDirection(new Vec3(x, y, z).normalize());
    }

    public boolean setBeamDirection(@NotNull Vec3 direction) {
        if (direction.equals(Vec3.ZERO) || direction.lengthSqr() < 1E-6) return false;
        this.customBeamDirection = direction.normalize();
        setChanged();
        boolean placed = raycastAndPlaceLightSource(this.customBeamDirection);
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
        return placed;
    }

    public double getPitch() {
        Vec3 dir = getBeamDirection();
        return Math.toDegrees(-Math.asin(Math.max(-1.0, Math.min(1.0, dir.y))));
    }

    public double getYaw() {
        Vec3 dir = getBeamDirection();
        double yaw = Math.toDegrees(Math.atan2(-dir.x, dir.z));
        if (yaw < 0) yaw += 360.0;
        return yaw;
    }

    public @NotNull Vec3 getRenderBeamDirection() {
        Vec3 targetDir = getBeamDirection();
        if (level == null || !level.isClientSide) {
            return targetDir;
        }

        double targetPitch = getPitch();
        double targetYaw = getYaw();

        if (Double.isNaN(clientPitch) || Double.isNaN(clientYaw)) {
            clientPitch = targetPitch;
            clientYaw = targetYaw;
            lastRenderTimeMs = System.currentTimeMillis();
            return targetDir;
        }

        long now = System.currentTimeMillis();
        long elapsedMs = lastRenderTimeMs > 0 ? (now - lastRenderTimeMs) : 16;
        lastRenderTimeMs = now;

        double deltaSeconds = Math.max(0.001, Math.min(0.2, elapsedMs / 1000.0));
        double factor = 1.0 - Math.exp(-deltaSeconds * 18.0);

        double diffYaw = net.minecraft.util.Mth.wrapDegrees(targetYaw - clientYaw);
        double diffPitch = targetPitch - clientPitch;

        if (Math.abs(diffYaw) < 0.05 && Math.abs(diffPitch) < 0.05) {
            clientYaw = targetYaw;
            clientPitch = targetPitch;
        } else {
            clientYaw = net.minecraft.util.Mth.wrapDegrees(clientYaw + diffYaw * factor);
            clientPitch = clientPitch + diffPitch * factor;
        }

        double pitchRad = Math.toRadians(Math.max(-90.0, Math.min(90.0, clientPitch)));
        double yawRad = Math.toRadians(clientYaw);
        double x = -Math.sin(yawRad) * Math.cos(pitchRad);
        double y = -Math.sin(pitchRad);
        double z = Math.cos(yawRad) * Math.cos(pitchRad);
        return new Vec3(x, y, z).normalize();
    }

    public boolean deleteLightSource() {
        if (level == null || level.isClientSide) return false;
        BlockPos oldLightSourcePos = lightSourcePos;
        this.lightSourcePos = null;
        setChanged();
        if (oldLightSourcePos != null && level.getBlockState(oldLightSourcePos).getBlock() instanceof SearchlightLightSourceBlock) {
            SearchlightUtil.castBlockEntity(level.getBlockEntity(oldLightSourcePos), oldLightSourcePos, (SearchlightLightSourceBlockEntity be) -> {
                be.suppressMovement = true;
            });
            level.setBlock(oldLightSourcePos, Blocks.AIR.defaultBlockState(), 2);
        }
        return true;
    }

    public boolean turnOffLightSource() {
        BlockPos lightPos = getLightSourcePos();
        if (lightPos == null)
            return false;

        if (level != null && !level.isClientSide && level.getBlockState(lightPos).getBlock() instanceof SearchlightLightSourceBlock) {
            SearchlightUtil.castBlockEntity(level.getBlockEntity(lightPos), lightPos, (SearchlightLightSourceBlockEntity be) -> {
                be.suppressMovement = true;
            });
            level.setBlock(lightPos, Blocks.AIR.defaultBlockState(), 2);
        }

        setChanged();
        return true;
    }

    public boolean turnOnLightSource() {
        if (lightSourcePos != null) {
            BlockState currentState = level.getBlockState(lightSourcePos);
            if (currentState.isAir() || currentState.getBlock() instanceof SearchlightLightSourceBlock) {
                return placeLightSource(lightSourcePos);
            }
            return this.raycastAndPlaceLightSource(getBeamDirection());
        }

        return this.raycastAndPlaceLightSource(SearchlightUtil.directionToBeamVector(SearchlightUtil.getDirection(getBlockState())));
    }

    public boolean raycastAndPlaceLightSource(@NotNull Vec3 beamDirection) {
        if (beamDirection.equals(Vec3.ZERO)) return false;
        beamDirection = beamDirection.normalize();
        this.customBeamDirection = beamDirection;
        setChanged();
        BlockPos newLightPos = calculateLightSourcePosition(beamDirection);

        if (getBlockState().getValue(AbstractLightBlock.LIT)) {
            return placeLightSource(newLightPos);
        }

        setLightSourcePos(newLightPos);
        return true;
    }

    public boolean placeLightSource(@Nullable BlockPos newLightPos) {
        if (newLightPos == null) {
            deleteLightSource();
            return false;
        }

        if (level == null || level.isClientSide) return false;

        // Fast path: if the light source is already correctly placed at newLightPos, avoid destructive replace
        if (newLightPos.equals(lightSourcePos) && level.getBlockState(newLightPos).is(Searchlight.LIGHT_SOURCE_BLOCK.get())) {
            BlockEntity existingBe = level.getBlockEntity(newLightPos);
            if (existingBe instanceof SearchlightLightSourceBlockEntity lightBe) {
                lightBe.searchlightBlockPos = getBlockPos();
                return true;
            }
        }

        // If there's an existing light source somewhere else, delete it
        if (lightSourcePos != null && !lightSourcePos.equals(newLightPos)) {
            deleteLightSource();
        }

        BlockState oldBlockState = level.getBlockState(newLightPos);
        DyeColor currentColor = getColor();
        BlockState lightSourceState = Searchlight.LIGHT_SOURCE_BLOCK.get().defaultBlockState().setValue(SearchlightLightSourceBlock.COLOR, currentColor);
        if (!level.setBlock(newLightPos, lightSourceState, 2))
            return false;

        if (!SearchlightUtil.castBlockEntity(level.getBlockEntity(newLightPos), newLightPos, (SearchlightLightSourceBlockEntity lightBlockEntity) -> {
            lightBlockEntity.searchlightBlockPos = getBlockPos();
            setLightSourcePos(newLightPos);
        })) {
            level.setBlock(newLightPos, oldBlockState, 2);
            if (lightSourcePos != null && lightSourcePos.equals(newLightPos)) {
                setLightSourcePos(null);
            }
            return false;
        }
        return true;
    }

    public @Nullable BlockPos calculateLightSourcePosition(@NotNull Vec3 beamDirection) {
        if (beamDirection.equals(Vec3.ZERO) || level == null) return null;
        beamDirection = beamDirection.normalize();
        Vec3 start = new Vec3(getBlockPos().getX() + 0.5, getBlockPos().getY() + 0.5, getBlockPos().getZ() + 0.5);
        Vec3 rayStart = start.add(beamDirection.scale(0.65));
        Vec3 rayEnd = start.add(beamDirection.scale(Searchlight.MAX_DISTANCE));

        BlockHitResult hit = level.clip(new ClipContext(rayStart, rayEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos hitPos = hit.getBlockPos();
            if (hitPos.equals(getBlockPos())) {
                return null;
            }
            BlockPos lightPos = hitPos.relative(hit.getDirection());
            if (lightPos.equals(getBlockPos())) {
                return null;
            }
            if (level.isInWorldBounds(lightPos) && level.isLoaded(lightPos)) {
                BlockState bs = level.getBlockState(lightPos);
                if (bs.isAir() || lightPos.equals(lightSourcePos) || bs.canBeReplaced()) {
                    return lightPos;
                }
            }
            BlockPos moved = SearchlightUtil.moveAwayFromSurfaces(level, lightPos);
            if (moved != null && !moved.equals(getBlockPos()) && level.isInWorldBounds(moved) && level.isLoaded(moved)) {
                BlockState movedState = level.getBlockState(moved);
                if (movedState.isAir() || moved.equals(lightSourcePos) || movedState.canBeReplaced()) {
                    return moved;
                }
            }
            return null;
        } else {
            BlockPos endPos = BlockPos.containing(rayEnd);
            if (level.isInWorldBounds(endPos) && level.isLoaded(endPos) && (level.getBlockState(endPos).isAir() || endPos.equals(lightSourcePos))) {
                return endPos;
            }
        }
        return null;
    }

    protected void setLightSourcePos(@Nullable BlockPos lightSourcePos) {
        this.lightSourcePos = lightSourcePos;
        setChanged();
    }
}