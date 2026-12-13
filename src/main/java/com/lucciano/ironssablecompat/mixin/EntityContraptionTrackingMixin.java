package com.lucciano.ironssablecompat.mixin;

import com.lucciano.ironssablecompat.helpers.ContraptionEntityAttachment;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.lang.ref.WeakReference;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes entities track contraption movement when attached via ContraptionEntityAttachment.
 */
@Mixin(Entity.class)
public class EntityContraptionTrackingMixin implements ContraptionEntityAttachment {

    @Unique
    private UUID ironssablecompat$contraptionId;
    @Unique
    private double ironssablecompat$contraptionLocalX;
    @Unique
    private double ironssablecompat$contraptionLocalY;
    @Unique
    private double ironssablecompat$contraptionLocalZ;
    @Unique
    private WeakReference<ServerSubLevel> ironssablecompat$cachedContraption;

    @Override
    public void ironssablecompat$attachToContraption(UUID subLevelId, double localX, double localY, double localZ) {
        this.ironssablecompat$contraptionId = subLevelId;
        this.ironssablecompat$contraptionLocalX = localX;
        this.ironssablecompat$contraptionLocalY = localY;
        this.ironssablecompat$contraptionLocalZ = localZ;
        this.ironssablecompat$cachedContraption = null;
    }

    @Override
    public UUID ironssablecompat$getContraptionId() {
        return this.ironssablecompat$contraptionId;
    }

    @Override
    public Vector3d ironssablecompat$getContraptionLocalPos() {
        if (this.ironssablecompat$contraptionId == null) {
            return null;
        }
        return new Vector3d(
            this.ironssablecompat$contraptionLocalX,
            this.ironssablecompat$contraptionLocalY,
            this.ironssablecompat$contraptionLocalZ
        );
    }

    @Override
    public boolean ironssablecompat$isAttachedToContraption() {
        return this.ironssablecompat$contraptionId != null;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void ironssablecompat$updateContraptionPosition(CallbackInfo ci) {
        if (this.ironssablecompat$contraptionId == null) {
            return;
        }

        Entity self = (Entity) (Object) this;
        if (!(self.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        ServerSubLevel subLevel = this.ironssablecompat$resolveContraption(serverLevel);
        if (subLevel == null || subLevel.isRemoved()) {
            // Contraption no longer exists, detach
            this.ironssablecompat$contraptionId = null;
            return;
        }

        // Transform local position to world coordinates using contraption's current pose
        Vector3d worldPos = subLevel.logicalPose().transformPosition(
            new Vector3d(
                this.ironssablecompat$contraptionLocalX,
                this.ironssablecompat$contraptionLocalY,
                this.ironssablecompat$contraptionLocalZ
            )
        );

        // Only update if position changed significantly to avoid jitter
        if (self.position().distanceToSqr(worldPos.x, worldPos.y, worldPos.z) > 1.0e-6) {
            self.setPos(worldPos.x, worldPos.y, worldPos.z);
        }
    }

    @Inject(method = "saveWithoutId", at = @At("RETURN"))
    private void ironssablecompat$saveContraptionAttachment(CompoundTag tag, CallbackInfoReturnable<CompoundTag> cir) {
        if (this.ironssablecompat$contraptionId != null) {
            tag.putUUID("ironssablecompat_contraption", this.ironssablecompat$contraptionId);
            tag.putDouble("ironssablecompat_clx", this.ironssablecompat$contraptionLocalX);
            tag.putDouble("ironssablecompat_cly", this.ironssablecompat$contraptionLocalY);
            tag.putDouble("ironssablecompat_clz", this.ironssablecompat$contraptionLocalZ);
        }
    }

    @Inject(method = "load", at = @At("RETURN"))
    private void ironssablecompat$loadContraptionAttachment(CompoundTag tag, CallbackInfo ci) {
        if (tag.hasUUID("ironssablecompat_contraption")) {
            this.ironssablecompat$contraptionId = tag.getUUID("ironssablecompat_contraption");
            this.ironssablecompat$contraptionLocalX = tag.getDouble("ironssablecompat_clx");
            this.ironssablecompat$contraptionLocalY = tag.getDouble("ironssablecompat_cly");
            this.ironssablecompat$contraptionLocalZ = tag.getDouble("ironssablecompat_clz");
            this.ironssablecompat$cachedContraption = null;
        }
    }

    @Unique
    private ServerSubLevel ironssablecompat$resolveContraption(ServerLevel level) {
        if (this.ironssablecompat$cachedContraption != null) {
            ServerSubLevel cached = this.ironssablecompat$cachedContraption.get();
            if (cached != null && !cached.isRemoved() && cached.getLevel() == level) {
                return cached;
            }
        }

        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container != null) {
            for (ServerSubLevel candidate : container.getAllSubLevels()) {
                if (this.ironssablecompat$contraptionId.equals(candidate.getUniqueId())) {
                    this.ironssablecompat$cachedContraption = new WeakReference<>(candidate);
                    return candidate;
                }
            }
        }
        return null;
    }
}
