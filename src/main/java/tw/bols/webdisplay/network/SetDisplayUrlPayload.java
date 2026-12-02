package tw.bols.webdisplay.network;

import java.nio.charset.StandardCharsets;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record SetDisplayUrlPayload(BlockPos pos, String url) implements CustomPacketPayload {
    public static final Type<SetDisplayUrlPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath("webdisplay", "set_display_url")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, SetDisplayUrlPayload> CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, SetDisplayUrlPayload::pos,
                    ByteBufCodecs.stringUtf8(2048), SetDisplayUrlPayload::url,
                    SetDisplayUrlPayload::new
            );

    public SetDisplayUrlPayload {
        if (pos == null || url == null || url.getBytes(StandardCharsets.UTF_8).length > 2048) {
            throw new IllegalArgumentException("Invalid WebDisplay URL payload.");
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
