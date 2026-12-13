package com.lucciano.ironssablecompat.mixin;

import com.lucciano.ironssablecompat.helpers.PortalContraptionAttachment;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.sublevel.SubLevel;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.capabilities.magic.RecastInstance;
import io.redspace.ironsspellbooks.entity.spells.portal.PortalData;
import io.redspace.ironsspellbooks.entity.spells.portal.PortalEntity;
import io.redspace.ironsspellbooks.spells.ender.PortalSpell;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(PortalSpell.class)
public class PortalSpellMixin {

    @Unique
    private static final ThreadLocal<SubLevel> ironssablecompat$lastSpawnSubLevel = new ThreadLocal<>();

    private static Vec3 worldToExtreme(Level level, Vec3 pos) {
        Vec3 projected = SableCompanion.INSTANCE.projectOutOfSubLevel(level, pos);
        if (projected.distanceToSqr(pos) > 0.01) {
            return pos;
        }

        SubLevelAccess subLevel = SableCompanion.INSTANCE.getContaining(level, pos);
        if (subLevel == null) {
            subLevel = SableCompanion.INSTANCE.getContaining(level, pos.add(0, -0.5, 0));
        }
        if (subLevel != null) {
            return subLevel.logicalPose().transformPositionInverse(pos);
        }

        return pos;
    }

    /**
     * Keep PortalEntity in world coordinates so players/entities can interact with it and see it,
     * while PortalEntityMixin sticks it to the contraption's local coordinates every tick.
     */
    @ModifyArgs(
        method = "handleEntityPortal",
        at = @At(
            value = "INVOKE",
            target = "Lio/redspace/ironsspellbooks/spells/ender/PortalSpell;setupPortalEntity(Lnet/minecraft/world/level/Level;Lio/redspace/ironsspellbooks/entity/spells/portal/PortalData;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/Vec3;F)Lio/redspace/ironsspellbooks/entity/spells/portal/PortalEntity;"
        )
    )
    private void fixSetupPortalEntityArgs(Args args) {
        Level level = args.get(0);
        Vec3 spawnPos = args.get(3);

        // Check if the original spawn position is inside a sublevel BEFORE projecting.
        SubLevel subLevel = Sable.HELPER.getContaining(level, spawnPos);
        if (subLevel == null) {
            subLevel = Sable.HELPER.getContaining(level, spawnPos.add(0, -0.5, 0));
        }
        ironssablecompat$lastSpawnSubLevel.set(subLevel);

        Vec3 worldPos = SableCompanion.INSTANCE.projectOutOfSubLevel(level, spawnPos);
        args.set(3, worldPos);
    }

    @Inject(method = "setupPortalEntity", at = @At("RETURN"))
    private void attachPortalToContraption(
        Level level,
        PortalData portalData,
        Player owner,
        Vec3 spawnPos,
        float rotation,
        CallbackInfoReturnable<PortalEntity> cir
    ) {
        PortalEntity portal = cir.getReturnValue();
        if (portal == null || level.isClientSide) {
            return;
        }

        // Retrieve the sublevel detected before we projected the spawn position to world coords.
        SubLevel subLevel = ironssablecompat$lastSpawnSubLevel.get();
        ironssablecompat$lastSpawnSubLevel.remove();

        if (subLevel != null) {
            Vec3 portalWorldPos = portal.position();
            Vector3d localPos = subLevel.logicalPose().transformPositionInverse(
                new Vector3d(portalWorldPos.x, portalWorldPos.y, portalWorldPos.z)
            );
            ((PortalContraptionAttachment) portal).ironssablecompat$attachToSubLevel(
                subLevel.getUniqueId(),
                localPos.x,
                localPos.y,
                localPos.z
            );
        }
    }

    @ModifyArgs(
        method = "handleEntityPortal",
        at = @At(
            value = "INVOKE",
            target = "Lio/redspace/ironsspellbooks/entity/spells/portal/PortalPos;of(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/phys/Vec3;F)Lio/redspace/ironsspellbooks/entity/spells/portal/PortalPos;"
        )
    )
    private void fixPortalPosOfArgs(
        Args args,
        RecastInstance recastInstance,
        Level level,
        int i,
        LivingEntity livingEntity,
        CastSource castSource,
        MagicData magicData,
        Player player,
        ServerLevel serverLevel,
        BlockHitResult blockHitResult
    ) {
        Vec3 pos = args.get(1);
        Vec3 dest = worldToExtreme(level, pos);
        args.set(1, dest);
    }
}
