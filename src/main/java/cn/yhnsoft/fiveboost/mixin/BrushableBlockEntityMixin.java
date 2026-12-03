package cn.yhnsoft.fiveboost.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BrushableBlockEntity.class)
public abstract class BrushableBlockEntityMixin {
    @Inject(method = "brush", at = @At("HEAD"), cancellable = true)
    private void fiveboost$useTimingGame(long gameTime, Player player, Direction direction,
                                          CallbackInfoReturnable<Boolean> callback) {
        var state = ((BrushableBlockEntity) (Object) this).getBlockState();
        if (player.getUseItem().is(Items.BRUSH)
                && (state.is(Blocks.SUSPICIOUS_SAND) || state.is(Blocks.SUSPICIOUS_GRAVEL))) {
            callback.setReturnValue(false);
        }
    }
}
