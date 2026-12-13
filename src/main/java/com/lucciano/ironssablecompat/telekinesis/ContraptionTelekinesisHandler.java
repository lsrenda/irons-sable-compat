package com.lucciano.ironssablecompat.telekinesis;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import org.joml.Vector3d;

/**
 * Handles acquiring, tracking, and applying physics forces to Sable contraptions ({@link ServerSubLevel})
 * targeted by Iron's Spells' Telekinesis spell.
 *
 * <p>Force model:
 * <ul>
 *   <li>A 3x3x3 cube of iron blocks has 27 blocks * 4.0 mass/block = {@value #REFERENCE_MASS} mass in Sable.</li>
 *   <li>Contraptions at or below {@value #REFERENCE_MASS} use the base velocity gain and tracking rate
 *       (tuned 40% gentler than raw Zombie telekinesis to prevent player-collision launches).</li>
 *   <li>Heavier contraptions scale via logarithmic scaling with a {@value #MIN_WEIGHT_SCALE} floor
 *       to keep even massive structures controllable.</li>
 *   <li>Speed and force scale separately: speed uses sqrt(weightScale) for better feel,
 *       force uses full weightScale for realistic inertia.</li>
 * </ul>
 */
public final class ContraptionTelekinesisHandler {
    /** Mass of a 3x3x3 cube of iron blocks in Sable (27 blocks * 4.0 super_heavy mass). */
    public static final double REFERENCE_MASS = 108.0;

    /** Minimum speed scaling - even massive contraptions move at least this fast. */
    private static final double MIN_WEIGHT_SCALE = 0.20;

    private static final float BASE_MIN_DISTANCE = 6.0f;
    private static final double PLAYER_CLEARANCE = 3.5;
    private static final double ZOMBIE_VELOCITY_GAIN = 7.2; // 12.0 * 0.60 (40% reduced)
    private static final double ZOMBIE_TRACK_RATE = 1.726;  // 2.877 * 0.60 (40% reduced)
    private static final double MAX_BASE_SPEED = 14.4;      // 24.0 * 0.60 (40% reduced)
    private static final double ANGULAR_DAMP_RATE = 0.6;
    private static final long HOLD_TIMEOUT_TICKS = 6L;

    private static final Map<UUID, ActiveHold> ACTIVE_HOLDS = new ConcurrentHashMap<>();

    private ContraptionTelekinesisHandler() {}

    /**
     * Raycasts for a Sable contraption when no LivingEntity was targeted by Telekinesis.
     */
    public static boolean tryAcquireContraption(
        Level level,
        LivingEntity caster,
        MagicData magicData,
        double range
    ) {
        Vec3 eyePos = caster.getEyePosition();
        Vec3 look = caster.getLookAngle();
        Vec3 endPos = eyePos.add(look.scale(range));

        BlockHitResult hit = level.clip(new ClipContext(
            eyePos,
            endPos,
            ClipContext.Block.OUTLINE,
            ClipContext.Fluid.NONE,
            caster
        ));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }

        // Sable's BlockGetterMixin returns SubLevel-local BlockPos and location when clipping a contraption.
        SubLevel hitSubLevel = Sable.HELPER.getContaining(level, hit.getBlockPos());
        if (!(hitSubLevel instanceof ServerSubLevel serverSubLevel) || serverSubLevel.isRemoved()) {
            return false;
        }

        RigidBodyHandle handle = RigidBodyHandle.of(serverSubLevel);
        if (handle == null || !handle.isValid()) {
            return false;
        }

        float minSafeDist = computeMinSafeDistance(serverSubLevel);
        Vector3d worldCom = getWorldCenterOfMass(serverSubLevel);
        double comDist = eyePos.distanceTo(new Vec3(worldCom.x, worldCom.y, worldCom.z));
        float initialDist = (float) Math.max(minSafeDist, comDist);

        magicData.setAdditionalCastData(new ContraptionTelekinesisData(
            serverSubLevel.getUniqueId(),
            initialDist,
            minSafeDist
        ));
        return true;
    }

    /**
     * Updates the hold target and distance every 2 server ticks while Telekinesis is channeled.
     */
    public static void tickContraptionHold(
        ServerLevel level,
        LivingEntity caster,
        ContraptionTelekinesisData data,
        double maxRange
    ) {
        ServerSubLevel subLevel = findSubLevel(level, data.getSubLevelId());
        if (subLevel == null || subLevel.isRemoved()) {
            releaseContraptionHold(data.getSubLevelId());
            return;
        }

        float minSafeDist = computeMinSafeDistance(subLevel);
        data.setMinDistance(minSafeDist);

        Vec3 eyePos = caster.getEyePosition();
        Vector3d worldCom = getWorldCenterOfMass(subLevel);
        Vec3 worldComVec = new Vec3(worldCom.x, worldCom.y, worldCom.z);
        double currentDist = eyePos.distanceTo(worldComVec);
        float storedDist = data.getDistance();
        float lerpedDist = Mth.lerp(currentDist > storedDist ? 0.05f : 0.02f, storedDist, (float) currentDist);
        data.setDistance(Math.min((float) Math.max(minSafeDist, maxRange * 1.35), lerpedDist));

        Vec3 holdPoint = eyePos.add(caster.getLookAngle().normalize().scale(data.getDistance()));
        ACTIVE_HOLDS.put(data.getSubLevelId(), new ActiveHold(
            new WeakReference<>(subLevel),
            new Vector3d(holdPoint.x, holdPoint.y, holdPoint.z),
            new Vector3d(eyePos.x, eyePos.y, eyePos.z),
            caster.getBoundingBox().inflate(1.5),
            minSafeDist,
            level.getGameTime()
        ));

        if (caster instanceof ServerPlayer player) {
            double mass = Math.max(1.0, subLevel.getMassTracker().getMass());
            double weightScale = Math.min(1.0, REFERENCE_MASS / mass);
            int pct = (int) Math.round(weightScale * 100.0);
            player.displayClientMessage(
                Component.literal("Telekinesis: " + pct + "% speed (mass " + Math.round(mass) + ")"),
                true
            );
        }
    }

    public static void releaseContraptionHold(UUID subLevelId) {
        if (subLevelId != null) {
            ACTIVE_HOLDS.remove(subLevelId);
        }
    }

    /**
     * Applies anti-gravity, linear tracking, and angular stabilization impulses on every Sable physics substep.
     */
    @SubscribeEvent
    public static void onPrePhysicsTick(ForgeSablePrePhysicsTickEvent event) {
        if (ACTIVE_HOLDS.isEmpty()) {
            return;
        }

        ServerLevel level = event.getPhysicsSystem().getLevel();
        long gameTime = level.getGameTime();
        double dt = event.getTimeStep();
        if (dt <= 0.0) {
            return;
        }

        for (Map.Entry<UUID, ActiveHold> entry : ACTIVE_HOLDS.entrySet()) {
            ActiveHold hold = entry.getValue();
            if (gameTime - hold.lastTick > HOLD_TIMEOUT_TICKS) {
                ACTIVE_HOLDS.remove(entry.getKey(), hold);
                continue;
            }

            ServerSubLevel subLevel = hold.subLevelRef.get();
            if (subLevel == null || subLevel.isRemoved() || subLevel.getLevel() != level) {
                continue;
            }

            RigidBodyHandle handle = RigidBodyHandle.of(subLevel);
            if (handle == null || !handle.isValid()) {
                continue;
            }

            applyTelekinesisStep(level, subLevel, handle, hold, dt);
        }
    }

    private static void applyTelekinesisStep(
        ServerLevel level,
        ServerSubLevel subLevel,
        RigidBodyHandle handle,
        ActiveHold hold,
        double dt
    ) {
        double mass = Math.max(1.0, subLevel.getMassTracker().getMass());

        // Logarithmic scaling with floor for heavy contraptions
        double logScale = Math.min(1.0, REFERENCE_MASS / Math.log10(mass + 10.0));
        double weightScale = Math.max(MIN_WEIGHT_SCALE, logScale);

        // Separate speed and force scaling for better feel
        double speedScale = Math.sqrt(weightScale);
        double forceScale = weightScale;

        Vector3d worldCom = getWorldCenterOfMass(subLevel);

        // Counteract dimension gravity so the contraption floats like a Zombie under ANTIGRAVITY.
        Vector3d gravity = DimensionPhysicsData.getGravity(level, worldCom);
        Vector3d totalLinearImpulse = new Vector3d(gravity).mul(-mass * dt);

        // Desired velocity matches TelekinesisSpell's Zombie velocity scaled by speedScale.
        Vector3d desiredVel = new Vector3d(hold.targetPos).sub(worldCom).mul(ZOMBIE_VELOCITY_GAIN * speedScale);

        // Prevent pulling the contraption into the caster (which would cause collision feedback launches).
        BoundingBox3dc bounds = subLevel.boundingBox();
        double distToCaster = worldCom.distance(hold.casterPos);
        if (bounds.intersects(hold.casterSafetyBox) || distToCaster < hold.minSafeDistance - 0.5) {
            Vector3d awayFromCaster = new Vector3d(worldCom).sub(hold.casterPos);
            if (awayFromCaster.lengthSquared() > 1.0e-6) {
                awayFromCaster.normalize();
                double inward = desiredVel.dot(awayFromCaster);
                if (inward < 0.0) {
                    desiredVel.fma(-inward, awayFromCaster);
                }
                desiredVel.fma(2.0 * speedScale, awayFromCaster);
            } else {
                desiredVel.zero();
            }
        }

        double maxSpeed = MAX_BASE_SPEED * speedScale;
        double desiredSpeedSq = desiredVel.lengthSquared();
        if (desiredSpeedSq > maxSpeed * maxSpeed && desiredSpeedSq > 1.0e-9) {
            desiredVel.mul(maxSpeed / Math.sqrt(desiredSpeedSq));
        }

        Vector3d currentVel = handle.getLinearVelocity(new Vector3d());
        double trackAlpha = Math.min(1.0, ZOMBIE_TRACK_RATE * forceScale * dt);
        Vector3d moveImpulse = desiredVel.sub(currentVel).mul(mass * trackAlpha);
        totalLinearImpulse.add(moveImpulse);

        // Gentle angular damping to keep held contraptions stable.
        Vector3d angularVel = handle.getAngularVelocity(new Vector3d());
        Vector3d angularImpulse = angularVel.mul(-mass * ANGULAR_DAMP_RATE * forceScale * dt);

        handle.applyLinearAndAngularImpulse(totalLinearImpulse, angularImpulse, true);
    }

    private static float computeMinSafeDistance(ServerSubLevel subLevel) {
        BoundingBox3dc bounds = subLevel.boundingBox();
        double halfExtent = 0.5 * Math.max(bounds.width(), Math.max(bounds.height(), bounds.length()));
        return (float) Math.max(BASE_MIN_DISTANCE, halfExtent + PLAYER_CLEARANCE);
    }

    private static Vector3d getWorldCenterOfMass(ServerSubLevel subLevel) {
        Pose3d pose = subLevel.logicalPose();
        Vector3d com = new Vector3d(subLevel.getMassTracker().getCenterOfMass());
        return pose.transformPosition(com);
    }

    private static ServerSubLevel findSubLevel(ServerLevel level, UUID subLevelId) {
        ActiveHold existing = ACTIVE_HOLDS.get(subLevelId);
        if (existing != null) {
            ServerSubLevel cached = existing.subLevelRef.get();
            if (cached != null && !cached.isRemoved() && cached.getLevel() == level) {
                return cached;
            }
        }
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container != null) {
            for (ServerSubLevel candidate : container.getAllSubLevels()) {
                if (subLevelId.equals(candidate.getUniqueId())) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private record ActiveHold(
        WeakReference<ServerSubLevel> subLevelRef,
        Vector3d targetPos,
        Vector3d casterPos,
        AABB casterSafetyBox,
        double minSafeDistance,
        long lastTick
    ) {}
}
