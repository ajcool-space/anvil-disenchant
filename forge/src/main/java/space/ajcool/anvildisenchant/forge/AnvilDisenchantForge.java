package space.ajcool.anvildisenchant.forge;

import net.minecraftforge.fml.common.Mod;
import space.ajcool.anvildisenchant.AnvilDisenchant;

@Mod(AnvilDisenchant.MOD_ID)
public class AnvilDisenchantForge
{
    public AnvilDisenchantForge()
    {
        AnvilDisenchant.init();
    }
}