package cn.yhnsoft.fiveboost.mixin;

import cn.yhnsoft.fiveboost.BrushDropMultiplier;
import cn.yhnsoft.fiveboost.BrushTiming;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BrushableBlockEntity.class)
public abstract class BrushableBlockEntityMixin implements BrushDropMultiplier {
    @Unique
    private int fiveboost$dropMultiplier = 1;

    @Override
    public void fiveboost$completeWithMultiplier(Player player, int multiplier) {
        int previous = this.fiveboost$dropMultiplier;
        this.fiveboost$dropMultiplier = multiplier;
        try {
            ((BrushableBlockEntityAccessor) this).fiveboost$complete(player);
        } finally {
            this.fiveboost$dropMultiplier = previous;
        }
    }

    @Redirect(method = "dropContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean fiveboost$multiplyDrop(Level level, Entity entity) {
        int multiplier = this.fiveboost$dropMultiplier;
        if (multiplier <= 1 || !(entity instanceof ItemEntity drop)) return level.addFreshEntity(entity);

        ItemStack original = drop.getItem().copy();
        if (!level.addFreshEntity(drop)) return false;

        // Vanilla already picked the drop and its quantity. Copy only those emitted items.
        for (int remaining = original.getCount() * (multiplier - 1); remaining > 0;) {
            int count = Math.min(remaining, original.getMaxStackSize());
            var extra = new ItemEntity(level, drop.getX(), drop.getY(), drop.getZ(), original.copyWithCount(count));
            extra.setDeltaMovement(drop.getDeltaMovement());
            level.addFreshEntity(extra);
            remaining -= count;
        }
        return true;
    }

    @Inject(method = "brush", at = @At("HEAD"), cancellable = true)
    private void fiveboost$useTimingGame(long gameTime, Player player, Direction direction,
                                          CallbackInfoReturnable<Boolean> callback) {
        var state = ((BrushableBlockEntity) (Object) this).getBlockState();
        if (BrushTiming.isQteBrush(player.getUseItem())
                && (state.is(Blocks.SUSPICIOUS_SAND) || state.is(Blocks.SUSPICIOUS_GRAVEL))) {
            callback.setReturnValue(false);
        }
    }
}
