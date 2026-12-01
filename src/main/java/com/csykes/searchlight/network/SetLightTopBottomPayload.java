package com.csykes.searchlight.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SetLightTopBottomPayload(BlockPos pos, boolean isTopFacing) implements CustomPacketPayload {
    public static final Type<SetLightTopBottomPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("searchlight", "set_light_top_bottom"));

    public static final StreamCodec<FriendlyByteBuf, SetLightTopBottomPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SetLightTopBottomPayload::pos,
            ByteBufCodecs.BOOL, SetLightTopBottomPayload::isTopFacing,
            SetLightTopBottomPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
