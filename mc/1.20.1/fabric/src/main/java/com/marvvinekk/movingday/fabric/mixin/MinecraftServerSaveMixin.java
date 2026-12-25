package com.marvvinekk.movingday.fabric.mixin;

import com.marvvinekk.movingday.events.CommonEvents;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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
