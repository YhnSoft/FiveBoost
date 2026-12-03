package cn.yhnsoft.fiveboost;

import net.minecraftforge.fml.common.Mod;

@Mod(FiveBoost.MOD_ID)
public final class FiveBoost {
    public static final String MOD_ID = "fiveboost";

    public FiveBoost() {
        BrushNetwork.register();
    }
}
