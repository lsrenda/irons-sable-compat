# Iron's Spells x Sable Compat

> ⚠️ Temporary compatibility mod until Iron's Spells 'n Spellbooks or Sable officially
> integrates full Sable Companion support.

Fixes Iron's Spells teleportation, raycasting, particles, portals, and touch-digging on Sable contraptions (`ServerSubLevel` / `SubLevel`), and adds **Contraption Telekinesis** with weight-proportional physics forces.

Note on Portal Frames: portal frames do not crash, though they disconnect if contraption physics are toggled and only work cleanly in supported directions.

## Tested Versions

| Mod | Version | Notes |
|---|---|---|
| Minecraft | 1.21.1 | |
| NeoForge | 21.1.172 | |
| Iron's Spells 'n Spellbooks | **3.16.4** | Hard-pinned — verify mixins before updating |
| Iron's Lib | **2.4.0** | Required by Iron's Spells 3.16.4 |
| Sable | **2.0.6** | Hard-pinned — verify physics/sublevel APIs before updating |
| Sable Companion API | 1.6.0 | Bundled inside this mod (JiJ) |

> **⚠️ Do NOT blindly auto-update Iron's Spells or Sable.** This mod uses Mixins that target
> specific internal methods. If either mod changes its internals, mixins may fail to apply,
> targeting may break, or server startup may crash.

## Features

- **Contraption-Aware Spells & Raycasting**: Projects sublevel coordinates into world space for `Utils.handleSpellTeleport`, `Utils.raycastForBlock`, `Utils.getTargetBlock`, `RaycastBuilder.performRaycast`, `MagicManager.spawnParticles`, `TouchDigSpell`, `PortalSpell`, `PortalEntity`, `PortalFrameBlock`, and `PortalFrameBlockEntity` (including unloaded sublevel chunk-holding compatibility).
- **Contraption Telekinesis (`TelekinesisSpell`)**:
  - When no `LivingEntity` is targeted, casting **Telekinesis** raycasts against Sable contraptions (`ServerSubLevel`) within spell range.
  - **Force & Weight Model** (40% reduced from Zombie baseline):
    - In Sable 2.0.6, `#c:storage_blocks` (including `minecraft:iron_block`) have a mass of `4.0` per block.
    - A **3×3×3 cube of iron blocks** (`27 × 4.0 = 108.0` mass) is used as the `REFERENCE_MASS` (`108.0`).
    - Contraptions at or below `108.0` mass float via anti-gravity (`-gravity * mass * dt`) and track the caster's hold point with **40% reduced** velocity gain (`7.2 * offset` blocks/s, was `12.0`), tracking rate (`1.726 s^-1`, was `2.877`), and max speed (`14.4` blocks/s, was `24.0`) compared to Zombie telekinesis, plus gentle angular damping.
    - **Logarithmic mass scaling with floor**: Heavy contraptions use `weightScale = max(0.20, min(1.0, REFERENCE_MASS / log10(mass + 10)))` with separate speed (√weightScale) and force (weightScale) scaling. This keeps even massive structures controllable while maintaining realistic inertia.
      - 3×3×3 (108 mass): **100% speed** (reference)
      - 10×10×10 (~4000 mass): **~35% speed** (vs 2.7% with linear scaling)
      - Massive structures: **≥20% minimum speed** (never frozen)
    - **Player-collision guard**: Computes a minimum safe distance (`max(6.0, contraption_half_extent + 3.5)`) and prevents the contraption from pulling into the caster by projecting out inward velocity components and adding a gentle outward push when too close.
- **Contraption-Stuck Portals (`PortalSpell`, `PortalEntity`)**:
  - `PortalEntity` (both entrance and exit portals) spawn in world coordinates but attach to the underlying contraption's local pose (including NBT persistence).
  - Portals follow the contraption as it moves/rotates, and teleport destinations resolve cleanly when teleporting to or from a moving contraption.
  - **Client-side interpolation**: Portal rendering position interpolates smoothly with the contraption's client-side pose (60fps) instead of snapping to server tick updates (20fps), eliminating visual lag.
  - **Known limitation**: Portal orientation (yaw/pitch) does not currently rotate with the contraption—portals maintain their initial facing direction even as the contraption rotates.
- **Contraption-Stuck Portal Frames (`PortalFrameBlock`, `PortalFrameBlockEntity`)**:
  - Portal frames dynamically detect whether they're on a contraption every tick and store appropriate coordinates (local if on contraption, world if not).
  - Frames maintain portal connections as contraptions move and are self-correcting (no persistent state to manage).
  - **Known limitation**: Frames may still disconnect when contraption physics are toggled; a future update may add persistent attachment tracking.

## Known Issues

- **Summon animations and visual effect entities** spawned on contraptions remain fixed in space until the summoned entity is fully spawned and can move. (The automatic entity tracking system had NeoForge obfuscation issues and is temporarily disabled until a working solution is found.)
- **Portal orientation** (yaw/pitch) does not rotate with contraptions—portals maintain their initial facing direction.
- **Portal frames** may disconnect when contraption physics are toggled; they work reliably during normal contraption movement but require reconnection after physics state changes.

## Fragility Assumptions

This mod assumes:
- **Sable / Sable Companion APIs** (`Sable.HELPER`, `SubLevel.logicalPose()`, `ServerSubLevel.getMassTracker()`, `RigidBodyHandle`, `DimensionPhysicsData`, `ForgeSablePrePhysicsTickEvent`, `SubLevelContainer`, `SubLevelOccupancySavedData`, `SubLevelHoldingChunk*`) remain compatible.
- **Iron's Spells internals** (`Utils`, `RaycastBuilder`, `MagicManager`, `ClientMagicData`, `PortalEntity`, `PortalSpell`, `PortalFrameBlock`, `PortalFrameBlockEntity`, `TouchDigSpell`, `TelekinesisSpell`) remain stable at the targeted method signatures.

## Disclaimer

- Not affiliated with iron431 (Iron's Spells) or ryanhcode (Sable)
- Use at your own risk
- **This mod will become obsolete once Iron's Spells or Sable ships official support**
