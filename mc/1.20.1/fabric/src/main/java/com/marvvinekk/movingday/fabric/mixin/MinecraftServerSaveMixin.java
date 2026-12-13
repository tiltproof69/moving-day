package com.marvvinekk.movingday.fabric.mixin;

import com.marvvinekk.movingday.events.CommonEvents;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * SPEC 7.3, Fabric 1.20.1 only: Fabric API 0.92 has no "after save" event ({@code ServerLifecycleEvents.AFTER_SAVE}
 * exists from 1.21), so this hooks the end of {@code MinecraftServer.saveEverything} (autosave and {@code /save-all}).
 * Opened parcels are confirmed only when the save reported success.
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerSaveMixin {
    @Inject(method = "saveEverything", at = @At("RETURN"))
    private void movingday$afterSave(boolean suppressLog, boolean flush, boolean forced,
                                     CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())) {
            CommonEvents.worldSaved((MinecraftServer) (Object) this, flush);
        }
    }
}
