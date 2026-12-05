package tw.bols.webdisplay;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Stores the authoritative URL and layout for one multi-block screen.
 * Non-root tiles keep only the root position; every tile renders a crop of
 * the root browser session.
 */
public final class WebDisplayBlockEntity extends BlockEntity {
    public static final int MAX_SCREEN_WIDTH = 8;
    public static final int MAX_SCREEN_HEIGHT = 8;
    public static final int MAX_SCREEN_TILES = 64;
    private static final int MAX_URL_LENGTH = 2048;

    private String url = "";
    private UUID owner;
    /** Null on the root tile; otherwise points to the screen's bottom-left tile. */
    private BlockPos groupOrigin;
    /** Meaningful only on the root tile. */
    private int groupWidth = 1;
    private int groupHeight = 1;

    public WebDisplayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WEB_DISPLAY, pos, state);
    }

    /**
     * Returns the root tile if it is currently loaded and valid. A missing root
     * makes this tile behave as an independent, blank display rather than
     * dereferencing stale chunk data.
     */
    public WebDisplayBlockEntity getRootDisplay() {
        if (groupOrigin == null || groupOrigin.equals(worldPosition) || level == null) {
            return this;
        }

        BlockEntity root = level.getBlockEntity(groupOrigin);
        return root instanceof WebDisplayBlockEntity display ? display : this;
    }

    public BlockPos getGroupOrigin() {
        return getRootDisplay().getBlockPos().immutable();
    }

    public int getGroupWidth() {
        return getRootDisplay().groupWidth;
    }

    public int getGroupHeight() {
        return getRootDisplay().groupHeight;
    }

    public String getUrl() {
        return getRootDisplay().url;
    }

    public UUID getOwner() {
        return getRootDisplay().owner;
    }

    public boolean isOwner(UUID playerId) {
        UUID currentOwner = getOwner();
        return currentOwner != null && currentOwner.equals(playerId);
    }

    public void configureGroup(String newUrl, UUID newOwner, int width, int height) {
        String safeUrl = newUrl == null ? "" : newUrl.trim();
        if (safeUrl.getBytes(StandardCharsets.UTF_8).length > MAX_URL_LENGTH) {
            throw new IllegalArgumentException("URL exceeds " + MAX_URL_LENGTH + " UTF-8 bytes.");
        }
        if (!safeUrl.isBlank() && !WebDisplayUrlPolicy.isAllowed(safeUrl)) {
            throw new IllegalArgumentException("Only valid absolute HTTP(S) URLs are allowed.");
        }
        validateDimensions(width, height);

        boolean changed = !url.equals(safeUrl)
                || (owner == null && newOwner != null)
                || groupWidth != width
                || groupHeight != height
                || groupOrigin != null;
        if (!changed) {
            return;
        }

        groupOrigin = null;
        url = safeUrl;
        groupWidth = width;
        groupHeight = height;
        if (owner == null && newOwner != null) {
            owner = newOwner;
        }
        setChanged();
    }

    public void linkToGroup(BlockPos rootPos) {
        if (rootPos == null || rootPos.equals(worldPosition)) {
            return;
        }

        groupOrigin = rootPos.immutable();
        // A child tile never owns a separate URL or browser session.
        url = "";
        owner = null;
        groupWidth = 1;
        groupHeight = 1;
        setChanged();
    }

    public void clearGroupLink() {
        if (groupOrigin == null) {
            return;
        }

        groupOrigin = null;
        url = "";
        owner = null;
        groupWidth = 1;
        groupHeight = 1;
        setChanged();
    }

    /**
     * Disbands the entire screen if one of its tiles is removed by a player.
     * The root keeps its URL as a usable single-block display when a child
     * tile is removed. Every surviving child is detached so it cannot later
     * attach itself to an unrelated block placed at the old root position.
     */
    public void disbandGroupForRemoval(BlockPos removedPos) {
        WebDisplayBlockEntity root = getRootDisplay();
        BlockPos origin = root.getBlockPos();
        int width = root.groupWidth;
        int height = root.groupHeight;

        Direction facing = root.getBlockState().getValue(WebDisplayBlock.FACING);
        Direction right = WebDisplayBlock.screenRight(facing);

        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                BlockPos tilePos = origin.relative(right, column).above(row);
                if (tilePos.equals(removedPos) || tilePos.equals(origin)) {
                    continue;
                }

                BlockEntity found = level == null ? null : level.getBlockEntity(tilePos);
                if (found instanceof WebDisplayBlockEntity tile
                        && origin.equals(tile.groupOrigin)) {
                    tile.clearGroupLink();
                }
            }
        }

        if (!origin.equals(removedPos)) {
            root.groupWidth = 1;
            root.groupHeight = 1;
            root.setChanged();
        }
    }

    public static void validateDimensions(int width, int height) {
        if (width < 1 || width > MAX_SCREEN_WIDTH
                || height < 1 || height > MAX_SCREEN_HEIGHT
                || (long) width * height > MAX_SCREEN_TILES) {
            throw new IllegalArgumentException(
                    "Screen dimensions must be 1-8 blocks per side and no more than 64 blocks total."
            );
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("webdisplay_url", url);
        if (owner != null) {
            output.putString("webdisplay_owner", owner.toString());
        }

        BlockPos origin = groupOrigin == null ? worldPosition : groupOrigin;
        output.putInt("webdisplay_group_x", origin.getX());
        output.putInt("webdisplay_group_y", origin.getY());
        output.putInt("webdisplay_group_z", origin.getZ());
        output.putInt("webdisplay_group_width", groupWidth);
        output.putInt("webdisplay_group_height", groupHeight);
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

        BlockPos loadedOrigin = new BlockPos(
                input.getIntOr("webdisplay_group_x", worldPosition.getX()),
                input.getIntOr("webdisplay_group_y", worldPosition.getY()),
                input.getIntOr("webdisplay_group_z", worldPosition.getZ())
        );
        groupOrigin = loadedOrigin.equals(worldPosition) ? null : loadedOrigin;

        int loadedWidth = input.getIntOr("webdisplay_group_width", 1);
        int loadedHeight = input.getIntOr("webdisplay_group_height", 1);
        try {
            validateDimensions(loadedWidth, loadedHeight);
            groupWidth = loadedWidth;
            groupHeight = loadedHeight;
        } catch (IllegalArgumentException ignored) {
            groupWidth = 1;
            groupHeight = 1;
            groupOrigin = null;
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
