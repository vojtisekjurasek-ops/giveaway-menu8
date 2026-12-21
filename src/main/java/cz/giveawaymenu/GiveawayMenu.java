package cz.giveawaymenu;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GiveawayMenu implements ModInitializer {
    public static final String MOD_ID = "giveawaymenu";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("Giveaway Menu nacteno");
    }
}
