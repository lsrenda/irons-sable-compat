package com.lucciano.ironssablecompat.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents Immersive Armors from crashing when trying to register armor materials
 * too late in the loading sequence (after registries are frozen).
 *
 * This is a workaround for a bug in Immersive Armors where it attempts to register
 * content during the client tick event instead of during proper registration phase.
 */
@Pseudo
@Mixin(targets = "immersive_armors.neoforge.NeoForgeBusEvents", remap = false)
public class ImmersiveArmorsClientFixMixin {

    @Inject(
        method = "onClientStart",
        at = @At("HEAD"),
        cancellable = true,
        remap = false,
        require = 0
    )
    private static void skipBrokenInitialization(CallbackInfo ci) {
        // Cancel the event handler that tries to register armor materials too late
        // This prevents the crash but Immersive Armors won't function properly
        System.out.println("[IronsSableCompat] Preventing Immersive Armors initialization crash (Immersive Armors will not function)");
        ci.cancel();
    }
}
