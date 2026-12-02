package tw.bols.webdisplay;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tw.bols.webdisplay.network.WebDisplayNetworking;

public final class WebDisplayMod implements ModInitializer {
    public static final String MOD_ID = "webdisplay";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ModBlocks.initialize();
        ModBlockEntities.initialize();
        WebDisplayNetworking.initialize();
        LOGGER.info("WebDisplay common initialization complete.");
    }
}
