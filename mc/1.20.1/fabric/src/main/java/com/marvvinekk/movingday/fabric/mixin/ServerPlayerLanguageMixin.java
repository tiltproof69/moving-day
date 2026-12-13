package com.marvvinekk.movingday.fabric.mixin;

import com.marvvinekk.movingday.fabric.FabricPlatform;
import net.minecraft.network.protocol.game.ServerboundClientInformationPacket;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SPEC 7.3, Fabric 1.20.1 only: vanilla 1.20.1 does not keep the client language on the server (R2 A8), so the
 * language from the client-information packet is recorded per player UUID. Reads nothing else, changes nothing.
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerLanguageMixin {
    @Inject(method = "updateOptions", at = @At("HEAD"))
    private void movingday$captureLanguage(ServerboundClientInformationPacket packet, CallbackInfo ci) {
        FabricPlatform.rememberLanguage(((ServerPlayer) (Object) this).getUUID(), packet.language());
    }
}
