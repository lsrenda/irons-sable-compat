package com.lucciano.ironssablecompat.mixin;

import com.lucciano.ironssablecompat.telekinesis.ContraptionTelekinesisData;
import com.lucciano.ironssablecompat.telekinesis.ContraptionTelekinesisHandler;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.spells.eldritch.TelekinesisSpell;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TelekinesisSpell.class, remap = false)
public abstract class TelekinesisSpellMixin {

    @Shadow
    private int getRange(int spellLevel, LivingEntity entity) {
        return 0;
    }

    @Inject(method = "checkPreCastConditions", at = @At("RETURN"), cancellable = true)
    private void ironssablecompat$tryAcquireContraption(
        Level level,
        int spellLevel,
        LivingEntity entity,
        MagicData magicData,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (!cir.getReturnValueZ() && !level.isClientSide) {
            double range = this.getRange(spellLevel, entity);
            if (ContraptionTelekinesisHandler.tryAcquireContraption(level, entity, magicData, range)) {
                cir.setReturnValue(true);
            }
        }
    }

    @Inject(method = "onServerCastTick", at = @At("HEAD"), cancellable = true)
    private void ironssablecompat$tickContraptionTelekinesis(
        Level level,
        int spellLevel,
        LivingEntity entity,
        MagicData magicData,
        CallbackInfo ci
    ) {
        if (magicData != null
            && magicData.getAdditionalCastData() instanceof ContraptionTelekinesisData data
            && level instanceof ServerLevel serverLevel
        ) {
            if (magicData.getCastDurationRemaining() % 2 == 0) {
                double range = this.getRange(spellLevel, entity);
                ContraptionTelekinesisHandler.tickContraptionHold(serverLevel, entity, data, range);
            }
            ci.cancel();
        }
    }
}
