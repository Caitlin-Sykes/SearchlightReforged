package com.csykes.searchlight.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SetLightCornerPayload(BlockPos pos, String corner) implements CustomPacketPayload {
    public static final Type<SetLightCornerPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("searchlight", "set_light_corner"));

    public static final StreamCodec<FriendlyByteBuf, SetLightCornerPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SetLightCornerPayload::pos,
            ByteBufCodecs.STRING_UTF8, SetLightCornerPayload::corner,
            SetLightCornerPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
