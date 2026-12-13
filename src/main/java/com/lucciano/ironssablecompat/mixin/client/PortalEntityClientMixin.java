package com.lucciano.ironssablecompat.mixin.client;

import com.lucciano.ironssablecompat.helpers.PortalContraptionAttachment;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import io.redspace.ironsspellbooks.entity.spells.portal.PortalEntity;
import java.util.UUID;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-side mixin that interpolates portal rendering position with contraption movement
 * to eliminate visual lag.
 */
@Mixin(PortalEntity.class)
public class PortalEntityClientMixin {

    @Inject(method = "getPosition", at = @At("HEAD"), cancellable = true)
    private void ironssablecompat$interpolatePortalPosition(float partialTicks, CallbackInfoReturnable<Vec3> cir) {
        PortalEntity self = (PortalEntity) (Object) this;
        PortalContraptionAttachment attachment = (PortalContraptionAttachment) self;

        UUID subLevelId = attachment.ironssablecompat$getSubLevelId();
        if (subLevelId == null) {
            return; // Not attached to contraption, use default position
        }

        Level level = self.level();
        if (level.isClientSide && level instanceof ClientLevel clientLevel) {
            // Find the client-side contraption
            SubLevelContainer container = SubLevelContainer.getContainer(clientLevel);
            if (container != null) {
                for (SubLevel subLevel : container.getAllSubLevels()) {
                    if (subLevelId.equals(subLevel.getUniqueId()) && subLevel instanceof ClientSubLevel clientSubLevel) {
                        Vector3d localPos = attachment.ironssablecompat$getLocalPosition();
                        if (localPos != null) {
                            // Get interpolated contraption pose for smooth rendering
                            Pose3dc interpolatedPose = clientSubLevel.renderPose(partialTicks);
                            Vector3d worldPos = interpolatedPose.transformPosition(new Vector3d(localPos), new Vector3d());
                            cir.setReturnValue(new Vec3(worldPos.x, worldPos.y, worldPos.z));
                        }
                        break;
                    }
                }
            }
        }
    }
}
