package tw.bols.webdisplay;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
    public static final BlockEntityType<WebDisplayBlockEntity> WEB_DISPLAY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(WebDisplayMod.MOD_ID, "web_display"),
            FabricBlockEntityTypeBuilder.create(WebDisplayBlockEntity::new, ModBlocks.WEB_DISPLAY).build()
    );

    public static void initialize() {
        WebDisplayMod.LOGGER.info("WebDisplay block entity registered.");
    }

    private ModBlockEntities() {
    }
}
