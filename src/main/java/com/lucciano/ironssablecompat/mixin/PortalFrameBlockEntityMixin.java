package com.lucciano.ironssablecompat.mixin;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import io.redspace.ironsspellbooks.block.portal_frame.PortalFrameBlockEntity;
import io.redspace.ironsspellbooks.capabilities.magic.PortalManager;
import io.redspace.ironsspellbooks.entity.spells.portal.PortalData;
import io.redspace.ironsspellbooks.entity.spells.portal.PortalPos;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.UUID;
@Mixin(PortalFrameBlockEntity.class)
public class PortalFrameBlockEntityMixin {
    @Inject(method = "serverTick", at = @At("HEAD"))
    private static void onServerTick(Level level, BlockPos pos, BlockState blockState, PortalFrameBlockEntity entity, CallbackInfo ci) {
        UUID uuid = entity.getUUID();
        if (uuid != null && level instanceof ServerLevel serverLevel) {
            PortalData portalData = PortalManager.INSTANCE.getPortalData(uuid);
            if (portalData != null) {
                Vec3 worldPortalPos = entity.getPortalLocation().add(0, 0.1, 0);

                // Dynamically detect if frame is on a contraption
                SubLevel subLevel = Sable.HELPER.getContaining(level, worldPortalPos);
                if (subLevel == null) {
                    subLevel = Sable.HELPER.getContaining(level, worldPortalPos.add(0, -0.5, 0));
                }

                Vec3 storagePos;
                if (subLevel != null) {
                    // On contraption: store local (extreme) coordinates
                    Vector3d localPos = subLevel.logicalPose().transformPositionInverse(
                        new Vector3d(worldPortalPos.x, worldPortalPos.y, worldPortalPos.z)
                    );
                    storagePos = new Vec3(localPos.x, localPos.y, localPos.z);
                } else {
                    // Not on contraption: store world coordinates as-is
                    storagePos = worldPortalPos;
                }

                boolean isPrimary = uuid.equals(portalData.portalEntityId1);
                PortalPos currentPos = isPrimary ? portalData.globalPos1 : portalData.globalPos2;
                float rotation = currentPos != null ? currentPos.rotation() : 0f;

                PortalPos newPos = PortalPos.of(level.dimension(), storagePos, rotation);
                if (isPrimary) {
                    portalData.globalPos1 = newPos;
                } else {
                    portalData.globalPos2 = newPos;
                }
            }
        }
    }
}
