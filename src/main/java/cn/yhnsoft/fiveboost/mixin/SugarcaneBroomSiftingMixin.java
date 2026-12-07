package cn.yhnsoft.fiveboost.mixin;

import cn.yhnsoft.fiveboost.BrushTiming;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.miterekindled.sifting.SiftHandler", remap = false)
abstract class SugarcaneBroomSiftingMixin {
    @Inject(method = "onRightClickBlock", at = @At("HEAD"), cancellable = true, remap = false)
    private void fiveboost$useSandTimingGame(PlayerInteractEvent.RightClickBlock event, CallbackInfo callback) {
        if (BrushTiming.isSandSiftingClick(event)) callback.cancel();
    }

    @Inject(method = "onUseTick", at = @At("HEAD"), cancellable = true, remap = false)
    private void fiveboost$keepBrushing(LivingEntityUseItemEvent.Tick event, CallbackInfo callback) {
        if (event.getEntity().level().isClientSide() && BrushTiming.isShortenedBroomUse(event.getItem(), event.getDuration())) {
            callback.cancel();
        }
    }
}
