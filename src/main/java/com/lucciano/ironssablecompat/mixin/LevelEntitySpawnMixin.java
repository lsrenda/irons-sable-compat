package com.lucciano.ironssablecompat.mixin;

import com.lucciano.ironssablecompat.helpers.ContraptionEntityAttachment;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Automatically attaches whitelisted visual effect entities to contraptions when they spawn.
 */
@Mixin(Level.class)
public class LevelEntitySpawnMixin {

    /**
     * Checks if an entity should be tracked to follow contraption movement.
     * Returns true for visual effect entities that don't have their own AI/movement.
     */
    private static boolean shouldTrackEntity(Entity entity) {
        String entityId = EntityType.getKey(entity.getType()).toString();

        // Track Iron's Spells visual effect entities
        if (entityId.startsWith("irons_spellbooks:")) {
            // Whitelist known visual effects (expand as needed)
            if (entityId.contains("arrow") ||
                entityId.contains("projectile") ||
                entityId.contains("magic_missile") ||
                entityId.contains("magic_arrow") ||
                entityId.contains("fire_breath") ||
                entityId.contains("ice_block") ||
                entityId.contains("poison_cloud") ||
                entityId.contains("summon_horse") ||
                entityId.contains("devour_jaw") ||
                entityId.contains("portal")) {
                return false; // These have their own movement logic
            }

            // Track everything else from Iron's Spells (visual effects, summon circles, etc.)
            return true;
        }

        return false;
    }

    @Inject(
        method = "addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z",
        at = @At("HEAD")
    )
    private void ironssablecompat$attachToContraption(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!shouldTrackEntity(entity)) {
            return;
        }

        Level level = (Level) (Object) this;
        Vec3 spawnPos = entity.position();

        // Check if spawn position is inside a sublevel
        SubLevel subLevel = Sable.HELPER.getContaining(level, spawnPos);
        if (subLevel == null) {
            subLevel = Sable.HELPER.getContaining(level, spawnPos.add(0, -0.5, 0));
        }

        if (subLevel != null) {
            // Convert world position to contraption-local coordinates
            Vector3d localPos = subLevel.logicalPose().transformPositionInverse(
                new Vector3d(spawnPos.x, spawnPos.y, spawnPos.z)
            );

            // Attach entity to contraption
            ((ContraptionEntityAttachment) entity).ironssablecompat$attachToContraption(
                subLevel.getUniqueId(),
                localPos.x,
                localPos.y,
                localPos.z
            );
        }
    }
}
