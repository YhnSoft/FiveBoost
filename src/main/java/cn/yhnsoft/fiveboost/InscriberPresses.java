package cn.yhnsoft.fiveboost;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class InscriberPresses {
    private static final TagKey<Item> TAG = TagKey.create(Registries.ITEM,
            new ResourceLocation("ae2", "inscriber_presses"));

    private InscriberPresses() {}

    static boolean isAvailable() {
        return BuiltInRegistries.ITEM.getTag(TAG).filter(presses -> presses.size() > 0).isPresent();
    }

    static ItemStack pick(RandomSource random) {
        return BuiltInRegistries.ITEM.getTag(TAG)
                .flatMap(presses -> presses.getRandomElement(random))
                .map(press -> new ItemStack(press.value()))
                .orElse(ItemStack.EMPTY);
    }

    static ItemStack icon() {
        return BuiltInRegistries.ITEM.getTag(TAG)
                .filter(presses -> presses.size() > 0)
                .map(presses -> new ItemStack(presses.get(0).value()))
                .orElse(ItemStack.EMPTY);
    }
}
