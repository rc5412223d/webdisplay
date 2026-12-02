package tw.bols.webdisplay;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class WebDisplayBlockEntity extends BlockEntity {
    private static final int MAX_URL_LENGTH = 2048;

    private String url = "";
    private UUID owner;

    public WebDisplayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WEB_DISPLAY, pos, state);
    }

    public String getUrl() {
        return url;
    }

    public UUID getOwner() {
        return owner;
    }

    public boolean isOwner(UUID playerId) {
        return owner != null && owner.equals(playerId);
    }

    public void configure(String newUrl, UUID newOwner) {
        String safeUrl = newUrl == null ? "" : newUrl.trim();
        if (safeUrl.getBytes(StandardCharsets.UTF_8).length > MAX_URL_LENGTH) {
            throw new IllegalArgumentException("URL exceeds " + MAX_URL_LENGTH + " UTF-8 bytes.");
        }
        if (!safeUrl.isBlank() && !WebDisplayUrlPolicy.isAllowed(safeUrl)) {
            throw new IllegalArgumentException("Only valid absolute HTTP(S) URLs are allowed.");
        }

        boolean changed = !url.equals(safeUrl) || (owner == null && newOwner != null);
        if (!changed) {
            return;
        }

        url = safeUrl;
        if (owner == null && newOwner != null) {
            owner = newOwner;
        }
        setChanged();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("webdisplay_url", url);
        if (owner != null) {
            output.putString("webdisplay_owner", owner.toString());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        String loadedUrl = input.getStringOr("webdisplay_url", "");
        url = loadedUrl.isBlank() || WebDisplayUrlPolicy.isAllowed(loadedUrl) ? loadedUrl : "";

        String ownerValue = input.getStringOr("webdisplay_owner", "");
        try {
            owner = ownerValue.isBlank() ? null : UUID.fromString(ownerValue);
        } catch (IllegalArgumentException ignored) {
            owner = null;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }
}
