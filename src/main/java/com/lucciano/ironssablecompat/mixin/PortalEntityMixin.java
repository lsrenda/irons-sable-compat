package com.lucciano.ironssablecompat.mixin;

import com.lucciano.ironssablecompat.helpers.PortalContraptionAttachment;
import com.lucciano.ironssablecompat.helpers.SableUnloadedSubLevelCompat;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import io.redspace.ironsspellbooks.entity.spells.portal.PortalEntity;
import java.lang.ref.WeakReference;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Resolves portal teleport destinations from extreme->world coords at teleport time,
 * and keeps portals attached to moving Sable contraptions.
 */
@Mixin(PortalEntity.class)
public class PortalEntityMixin implements PortalContraptionAttachment {

    @Unique
    private UUID ironssablecompat$subLevelId;
    @Unique
    private double ironssablecompat$localX;
    @Unique
    private double ironssablecompat$localY;
    @Unique
    private double ironssablecompat$localZ;
    @Unique
    private WeakReference<ServerSubLevel> ironssablecompat$cachedSubLevel;

    @Override
    public void ironssablecompat$attachToSubLevel(UUID subLevelId, double localX, double localY, double localZ) {
        this.ironssablecompat$subLevelId = subLevelId;
        this.ironssablecompat$localX = localX;
        this.ironssablecompat$localY = localY;
        this.ironssablecompat$localZ = localZ;
        this.ironssablecompat$cachedSubLevel = null;
    }

    @Override
    public UUID ironssablecompat$getSubLevelId() {
        return this.ironssablecompat$subLevelId;
    }

    @Override
    public Vector3d ironssablecompat$getLocalPosition() {
        if (this.ironssablecompat$subLevelId == null) {
            return null;
        }
        return new Vector3d(this.ironssablecompat$localX, this.ironssablecompat$localY, this.ironssablecompat$localZ);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void ironssablecompat$followContraption(CallbackInfo ci) {
        if (this.ironssablecompat$subLevelId == null) {
            return;
        }
        PortalEntity self = (PortalEntity) (Object) this;
        if (!(self.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        ServerSubLevel subLevel = this.ironssablecompat$resolveSubLevel(serverLevel);
        if (subLevel == null || subLevel.isRemoved()) {
            return;
        }

        Vector3d worldPos = subLevel.logicalPose().transformPosition(
            new Vector3d(this.ironssablecompat$localX, this.ironssablecompat$localY, this.ironssablecompat$localZ)
        );
        if (self.position().distanceToSqr(worldPos.x, worldPos.y, worldPos.z) > 1.0e-6) {
            self.setPos(worldPos.x, worldPos.y, worldPos.z);
        }
    }

    @Inject(method = "addAdditionalSaveData", at = @At("HEAD"))
    private void ironssablecompat$saveAttachment(CompoundTag tag, CallbackInfo ci) {
        if (this.ironssablecompat$subLevelId != null) {
            tag.putUUID("ironssablecompat_sublevel", this.ironssablecompat$subLevelId);
            tag.putDouble("ironssablecompat_lx", this.ironssablecompat$localX);
            tag.putDouble("ironssablecompat_ly", this.ironssablecompat$localY);
            tag.putDouble("ironssablecompat_lz", this.ironssablecompat$localZ);
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("HEAD"))
    private void ironssablecompat$loadAttachment(CompoundTag tag, CallbackInfo ci) {
        if (tag.hasUUID("ironssablecompat_sublevel")) {
            this.ironssablecompat$subLevelId = tag.getUUID("ironssablecompat_sublevel");
            this.ironssablecompat$localX = tag.getDouble("ironssablecompat_lx");
            this.ironssablecompat$localY = tag.getDouble("ironssablecompat_ly");
            this.ironssablecompat$localZ = tag.getDouble("ironssablecompat_lz");
            this.ironssablecompat$cachedSubLevel = null;
        }
    }

    @Unique
    private ServerSubLevel ironssablecompat$resolveSubLevel(ServerLevel level) {
        if (this.ironssablecompat$cachedSubLevel != null) {
            ServerSubLevel cached = this.ironssablecompat$cachedSubLevel.get();
            if (cached != null && !cached.isRemoved() && cached.getLevel() == level) {
                return cached;
            }
        }
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container != null) {
            for (ServerSubLevel candidate : container.getAllSubLevels()) {
                if (this.ironssablecompat$subLevelId.equals(candidate.getUniqueId())) {
                    this.ironssablecompat$cachedSubLevel = new WeakReference<>(candidate);
                    return candidate;
                }
            }
        }
        return null;
    }

    @Redirect(
        method = "lambda$checkForEntitiesToTeleport$1",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;teleportTo(DDD)V"
        )
    )
    private void redirectPortalTeleport(Entity instance, double x, double y, double z) {
        Level level = instance.level();
        if (SubLevelContainer.getContainer(level) == null) {
            instance.teleportTo(x, y, z);
            return;
        }
        Vec3 resolved = SableUnloadedSubLevelCompat.resolveDestination(level, new Vec3(x, y + 0.5, z));
        instance.teleportTo(resolved.x, resolved.y, resolved.z);
    }

    @ModifyArgs(
        method = "lambda$checkForEntitiesToTeleport$1",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/portal/DimensionTransition;<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;FFLnet/minecraft/world/level/portal/DimensionTransition$PostDimensionTransition;)V"
        )
    )
    private void fixDimensionTransitionArgs(Args args) {
        ServerLevel level = args.get(0);
        Vec3 dest = args.get(1);
        Vec3 resolved = SableUnloadedSubLevelCompat.resolveDestination(level, dest);
        args.set(1, resolved);
    }
}
