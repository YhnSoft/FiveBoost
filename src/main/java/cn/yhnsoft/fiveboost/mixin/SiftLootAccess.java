package cn.yhnsoft.fiveboost.mixin;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "com.miterekindled.sifting.SiftLoot", remap = false)
public interface SiftLootAccess {
    @Invoker(value = "roll", remap = false)
    static ItemStack fiveboost$roll(RandomSource random, boolean gravel) {
        throw new AssertionError();
    }
}
