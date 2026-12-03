package cn.yhnsoft.fiveboost.mixin;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BrushableBlockEntity.class)
public interface BrushableBlockEntityAccessor {
    @Accessor("lootTable")
    ResourceLocation fiveboost$getLootTable();

    @Accessor("item")
    void fiveboost$setItem(ItemStack item);

    @Accessor("hitDirection")
    void fiveboost$setHitDirection(Direction direction);

    @Invoker("brushingCompleted")
    void fiveboost$complete(Player player);
}
