package tw.bols.webdisplay.network;

import java.nio.charset.StandardCharsets;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record DisplayUrlResultPayload(BlockPos pos, boolean accepted, String message, String url)
        implements CustomPacketPayload {
    public static final Type<DisplayUrlResultPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath("webdisplay", "display_url_result")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, DisplayUrlResultPayload> CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, DisplayUrlResultPayload::pos,
                    ByteBufCodecs.BOOL, DisplayUrlResultPayload::accepted,
                    ByteBufCodecs.stringUtf8(256), DisplayUrlResultPayload::message,
                    ByteBufCodecs.stringUtf8(2048), DisplayUrlResultPayload::url,
                    DisplayUrlResultPayload::new
            );

    public DisplayUrlResultPayload {
        if (pos == null || message == null || url == null
                || message.getBytes(StandardCharsets.UTF_8).length > 256
                || url.getBytes(StandardCharsets.UTF_8).length > 2048) {
            throw new IllegalArgumentException("Invalid WebDisplay result payload.");
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
