package tw.bols.webdisplay;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class WebDisplayMod implements ModInitializer {
    public static final String MOD_ID = "webdisplay";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ModBlocks.initialize();
        ModBlockEntities.initialize();
        LOGGER.info("WebDisplay common initialization complete.");
    }
}
