package space.ajcool.anvildisenchant.fabric;

import net.fabricmc.api.ModInitializer;
import space.ajcool.anvildisenchant.AnvilDisenchant;

public class AnvilDisenchantFabric implements ModInitializer
{
    @Override
    public void onInitialize() {
        AnvilDisenchant.init();
    }
}
