# Proposed Fixes for Contraption Compatibility Issues

## Issue 1: Summon Animations Stay Fixed in Space

### Problem
When summoning entities (zombies, skeletons, vex, etc.) on a moving contraption:
- The summon animation/visual effects spawn at the contraption's current position
- As the contraption moves, the animation stays fixed in world space
- The summoned entity only "attaches" once it's fully spawned and can receive velocity updates

### Root Cause
Iron's Spells likely spawns temporary visual effect entities (particles, summon circles, beam effects) that don't receive any position updates. These are probably one of:
1. `AbstractSpellCastingMob` summon animations
2. Particle effects spawned via `MagicManager.spawnParticles()`
3. Custom visual effect entities

### Proposed Solutions

#### **Solution A: Generic Entity Attachment System (Comprehensive)**

Create a general-purpose system that tracks ANY entity spawned on a contraption:

```java
@Mixin(Level.class)
public class LevelEntitySpawnMixin {
    
    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void trackContraptionSpawn(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        // Check if entity spawn position is inside a sublevel
        SubLevel subLevel = Sable.HELPER.getContaining((Level)(Object)this, entity.position());
        
        if (subLevel != null) {
            // Tag entity with contraption tracking component
            ((ContraptionEntityAttachment) entity).ironssablecompat$attachToSubLevel(
                subLevel.getUniqueId(),
                entity.position()
            );
        }
    }
}

@Mixin(Entity.class)
public class EntityContraptionTrackingMixin implements ContraptionEntityAttachment {
    
    @Unique
    private UUID ironssablecompat$subLevelId;
    @Unique
    private Vector3d ironssablecompat$localPos;
    
    @Inject(method = "tick", at = @At("HEAD"))
    private void updateContraptionPosition(CallbackInfo ci) {
        if (this.ironssablecompat$subLevelId == null) return;
        
        Entity self = (Entity) (Object) this;
        ServerSubLevel subLevel = findSubLevel(self.level(), ironssablecompat$subLevelId);
        
        if (subLevel != null) {
            Vector3d worldPos = subLevel.logicalPose().transformPosition(ironssablecompat$localPos);
            self.setPos(worldPos.x, worldPos.y, worldPos.z);
        }
    }
}
```

**Pros:**
- Fixes ALL entity types automatically (summons, projectiles, visual effects)
- Future-proof against new Iron's Spells entities
- Clean, centralized solution

**Cons:**
- Performance impact: tracks every entity spawned on contraptions
- May interfere with entities that have their own movement logic
- Needs careful filtering to avoid tracking projectiles/living entities that should move independently

#### **Solution B: Targeted Fix for Visual Effects (Surgical)**

Only track entities that are purely visual (don't have AI, don't move on their own):

```java
@Mixin(MagicManager.class)
public class MagicManagerParticleMixin {
    
    @ModifyArgs(
        method = "spawnParticles",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addParticle(...)V")
    )
    private void projectParticlePosition(Args args) {
        Level level = args.get(0);
        double x = args.get(1);
        double y = args.get(2);
        double z = args.get(3);
        
        Vec3 pos = new Vec3(x, y, z);
        Vec3 worldPos = SableCompanion.INSTANCE.projectOutOfSubLevel(level, pos);
        
        args.set(1, worldPos.x);
        args.set(2, worldPos.y);
        args.set(3, worldPos.z);
    }
}
```

Then create specific mixins for known summon animation entities:
- `SummonHorseRenderer`
- `SummonCircleEntity` (if exists)
- Any custom visual effect entities

**Pros:**
- Surgical, minimal performance impact
- No interference with normal entity movement
- Clear which entities are affected

**Cons:**
- Needs updating for each new visual effect type
- May miss edge cases
- Particles will still spawn in world space (but at least they're instantaneous)

#### **Solution C: Hybrid Approach (Recommended)**

1. **Particles**: Project to world space (Solution B) - they're instantaneous so no tracking needed
2. **Summon animations**: Use whitelist-based entity tracking (Solution A but filtered)
3. **Summoned mobs**: Let vanilla/Sable handle (they already work once spawned)

```java
@Mixin(Level.class)
public class LevelEntitySpawnMixin {
    
    private static final Set<String> VISUAL_EFFECT_ENTITIES = Set.of(
        "ironsspellbooks:summon_circle",
        "ironsspellbooks:magic_arrow_projectile", // if visual
        // Add more as discovered
    );
    
    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void trackVisualEffects(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        // Only track whitelisted visual effect entities
        if (!VISUAL_EFFECT_ENTITIES.contains(EntityType.getKey(entity.getType()).toString())) {
            return;
        }
        
        SubLevel subLevel = Sable.HELPER.getContaining((Level)(Object)this, entity.position());
        if (subLevel != null) {
            ((ContraptionEntityAttachment) entity).ironssablecompat$attachToSubLevel(
                subLevel.getUniqueId(),
                entity.position()
            );
        }
    }
}
```

---

## Issue 2: Telekinesis on Contraptions Feels Too Slow/Heavy

### Problem
Even with the 40% reduction, telekinesis might still feel unresponsive or sluggish, especially with:
- Large contraptions (mass scaling makes them very slow)
- Fast-moving contraptions (tracking can't keep up)
- Player collision (the safety guard might push too aggressively)

### Current Implementation Issues

1. **Mass scaling is too aggressive**: A 10×10×10 contraption has mass ~4000 (1000 blocks × 4.0), giving weightScale = 108/4000 = 2.7% speed
2. **No minimum speed floor**: Extremely heavy contraptions become nearly immovable
3. **Tracking rate doesn't account for contraption inertia**: Large contraptions have angular momentum that fights the stabilization

### Proposed Solutions

#### **Fix A: Add Minimum Speed Floor**

```java
// In ContraptionTelekinesisHandler.java
private static final double MIN_WEIGHT_SCALE = 0.15; // Never slower than 15% speed

double weightScale = Math.max(MIN_WEIGHT_SCALE, Math.min(1.0, REFERENCE_MASS / mass));
```

**Result**: Even a massive 10×10×10 contraption would move at 15% speed instead of 2.7%

#### **Fix B: Logarithmic Mass Scaling**

```java
// In ContraptionTelekinesisHandler.java
double weightScale = Math.min(1.0, REFERENCE_MASS / Math.log10(mass + 10));
```

**Result**: More gradual falloff for heavy contraptions
- 108 mass: 100% speed (unchanged)
- 1000 mass: ~36% speed (vs 11% linear)
- 4000 mass: ~30% speed (vs 2.7% linear)

#### **Fix C: Separate Force and Speed Scaling**

```java
// Strong forces but capped speed
double forceScale = Math.min(1.0, REFERENCE_MASS / mass); // Keep full force scaling
double speedScale = Math.max(0.3, forceScale); // But cap speed reduction at 70%

Vector3d desiredVel = new Vector3d(hold.targetPos).sub(worldCom)
    .mul(ZOMBIE_VELOCITY_GAIN * speedScale);
double maxSpeed = MAX_BASE_SPEED * speedScale;

Vector3d moveImpulse = desiredVel.sub(currentVel).mul(mass * forceScale * trackAlpha);
```

**Result**: Heavy contraptions still accelerate slowly (realistic) but can eventually reach decent speeds

#### **Fix D: Increase Base Values for Contraptions Only**

```java
// In ContraptionTelekinesisHandler.java
private static final double CONTRAPTION_VELOCITY_GAIN = 10.0; // Higher than zombie (7.2)
private static final double CONTRAPTION_TRACK_RATE = 2.5;    // Higher than zombie (1.726)
private static final double MAX_CONTRAPTION_SPEED = 20.0;    // Higher than zombie (14.4)
```

**Rationale**: Contraptions don't dodge or run away like zombies, so they can use higher base values

#### **Recommended: Combination Fix**

```java
// 1. Logarithmic scaling for heavy contraptions
double logScale = Math.min(1.0, REFERENCE_MASS / Math.log10(mass + 10));

// 2. Apply minimum floor
double weightScale = Math.max(0.20, logScale); // Never below 20%

// 3. Separate force vs speed
double forceScale = weightScale;
double speedScale = Math.sqrt(weightScale); // Square root gives better feel

// 4. Apply to physics
Vector3d desiredVel = offset.mul(ZOMBIE_VELOCITY_GAIN * speedScale);
Vector3d moveImpulse = deltaVel.mul(mass * forceScale * trackAlpha);
```

---

## Issue 3: Portal Frames Disconnect/Break on Contraptions

### Problem
Portal frames (`PortalFrameBlock` + `PortalFrameBlockEntity`) have several issues on contraptions:
1. The frame blocks stay in place but lose connection to their portal pair
2. `PortalFrameBlockEntity.serverTick` stores extreme (local) coordinates, but those don't update as the contraption moves
3. The portal only works in certain orientations relative to contraption rotation

### Root Cause Analysis

Looking at `PortalFrameBlockEntityMixin.serverTick()`:

```java
Vec3 extremeLoc = entity.getPortalLocation().add(0, 0.1, 0);
PortalPos newPos = PortalPos.of(level.dimension(), extremeLoc, rotation);
```

This assumes:
- `entity.getPortalLocation()` returns sublevel-local coords (it might not)
- The stored `extremeLoc` is static and doesn't need updating as contraption moves
- The `PortalData` stored in `PortalManager` has the latest contraption position

### Proposed Solutions

#### **Fix A: Store SubLevel UUID in PortalFrameBlockEntity**

Extend the block entity to remember which contraption it's on:

```java
@Mixin(PortalFrameBlockEntity.class)
public class PortalFrameBlockEntityMixin {
    
    @Unique
    private UUID ironssablecompat$subLevelId;
    @Unique
    private Vector3d ironssablecompat$localPortalPos;
    
    @Inject(method = "serverTick", at = @At("HEAD"))
    private static void updateContraptionPortalPosition(
        Level level, BlockPos pos, BlockState blockState, 
        PortalFrameBlockEntity entity, CallbackInfo ci
    ) {
        // Detect if frame is on a contraption
        SubLevel subLevel = Sable.HELPER.getContaining(level, Vec3.atCenterOf(pos));
        
        if (subLevel != null) {
            // Store local position relative to contraption
            Vector3d worldPos = entity.getPortalLocation().toVector3d();
            Vector3d localPos = subLevel.logicalPose().transformPositionInverse(worldPos);
            
            ((PortalFrameContraptionData) entity).setContraptionData(
                subLevel.getUniqueId(), localPos
            );
        }
        
        // Update portal position in PortalManager
        UUID uuid = entity.getUUID();
        if (uuid != null && subLevel != null) {
            Vector3d localPos = ((PortalFrameContraptionData) entity).getLocalPosition();
            Vector3d worldPos = subLevel.logicalPose().transformPosition(localPos);
            
            PortalData portalData = PortalManager.INSTANCE.getPortalData(uuid);
            if (portalData != null) {
                // Store as extreme coords for destination resolution
                Vec3 extremePos = new Vec3(localPos.x, localPos.y, localPos.z);
                boolean isPrimary = uuid.equals(portalData.portalEntityId1);
                float rotation = isPrimary ? portalData.globalPos1.rotation() 
                                           : portalData.globalPos2.rotation();
                
                PortalPos newPos = PortalPos.of(level.dimension(), extremePos, rotation);
                if (isPrimary) {
                    portalData.globalPos1 = newPos;
                } else {
                    portalData.globalPos2 = newPos;
                }
            }
        }
    }
}
```

#### **Fix B: Dynamic Frame Detection**

Instead of storing state, dynamically detect and update every tick:

```java
@Inject(method = "serverTick", at = @At("HEAD"))
private static void dynamicContraptionUpdate(
    Level level, BlockPos pos, BlockState blockState, 
    PortalFrameBlockEntity entity, CallbackInfo ci
) {
    Vec3 worldPortalPos = entity.getPortalLocation();
    SubLevel subLevel = Sable.HELPER.getContaining(level, worldPortalPos);
    
    Vec3 storagePos;
    if (subLevel != null) {
        // On contraption: store local coords
        storagePos = subLevel.logicalPose().transformPositionInverse(
            new Vector3d(worldPortalPos.x, worldPortalPos.y, worldPortalPos.z)
        ).toVec3();
    } else {
        // Not on contraption: store world coords
        storagePos = worldPortalPos;
    }
    
    // Update PortalManager with appropriate coordinates
    UUID uuid = entity.getUUID();
    if (uuid != null && level instanceof ServerLevel) {
        PortalData portalData = PortalManager.INSTANCE.getPortalData(uuid);
        if (portalData != null) {
            boolean isPrimary = uuid.equals(portalData.portalEntityId1);
            float rotation = isPrimary ? portalData.globalPos1.rotation() 
                                       : portalData.globalPos2.rotation();
            
            PortalPos newPos = PortalPos.of(level.dimension(), storagePos.add(0, 0.1, 0), rotation);
            if (isPrimary) {
                portalData.globalPos1 = newPos;
            } else {
                portalData.globalPos2 = newPos;
            }
        }
    }
}
```

#### **Fix C: Frame Rotation Support**

Handle portal frame orientation changes as contraption rotates:

```java
// Store initial frame orientation relative to contraption
@Unique
private float ironssablecompat$localRotation;

// In serverTick:
if (subLevel != null) {
    // Calculate world rotation from contraption rotation + local offset
    Quaternion contraptionRot = subLevel.logicalPose().getRotation();
    float worldRotation = contraptionRot.toEulerYXZ() + ironssablecompat$localRotation;
    
    PortalPos newPos = PortalPos.of(level.dimension(), storagePos, worldRotation);
}
```

#### **Recommended: Fix B (Dynamic Detection)**

This is simplest and most robust:
- No persistent state to manage
- Works immediately when contraption starts/stops moving
- Self-correcting if anything goes wrong

---

## Implementation Priority

1. **Summons (Solution C - Hybrid)**: Medium complexity, high user impact
2. **Telekinesis (Combination Fix)**: Low complexity, medium user impact  
3. **Portal Frames (Fix B - Dynamic)**: Low complexity, low user impact (frames are niche)

## Testing Checklist

### Summons
- [ ] Summon a zombie on a moving contraption - animation should follow
- [ ] Summon multiple entities - all animations track correctly
- [ ] Summon while contraption is rotating - animations maintain relative position

### Telekinesis
- [ ] 3×3×3 iron contraption: should feel responsive (100% speed)
- [ ] 10×10×10 iron contraption: should still be controllable (20-30% speed)
- [ ] Massive structure: should move but feel heavy
- [ ] Fast-moving contraption: tracking should keep up without jitter

### Portal Frames
- [ ] Place frame on contraption, create portal pair
- [ ] Move contraption - portal should stay functional
- [ ] Rotate contraption - portal should maintain connection
- [ ] Save/load world - portal frames should remember contraption attachment
