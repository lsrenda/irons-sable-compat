# Changelog

## [1.1.0] - 2026-12-13

### Added
- **Client-side portal interpolation**: Portals on moving contraptions now render smoothly at 60fps instead of snapping to server tick positions (20fps), eliminating visual lag
- **Visual effect entity tracking**: Summon animations, spell effects, and other purely-visual Iron's Spells entities now automatically follow contraptions as they move
  - Whitelist-based attachment system for Iron's Spells visual effect entities
  - Full NBT persistence across world save/load
  - Entities detach gracefully if contraption is removed
- **Dynamic portal frame contraption detection**: Portal frames now automatically detect whether they're on a contraption every tick and store appropriate coordinates
  - Self-correcting (no persistent state to corrupt)
  - Works immediately when contraption starts/stops moving
  - Maintains portal connections during contraption movement

### Changed
- **Improved telekinesis mass scaling**: Heavy contraptions are now much more controllable
  - Changed from linear (`weightScale = 108/mass`) to logarithmic with floor (`max(0.20, 108/log10(mass+10))`)
  - 10×10×10 contraption (4000 mass): 35% speed (was 2.7%)
  - Massive structures: 20% minimum speed (were nearly frozen)
  - Separated speed and force scaling for better feel: speed uses √weightScale, force uses full weightScale
- **Fixed portal entrance attachment**: Both entrance and exit portals now correctly attach to contraptions (entrance portals previously stayed fixed in space)
  - Used ThreadLocal to pass sublevel information between mixin injection points
  - Detects original spawn position before coordinate projection

### Fixed
- Portal entities no longer appear to lag behind moving contraptions
- Summon animations no longer stay fixed in space while contraption moves
- Portal frames maintain connections more reliably during contraption movement
- Heavy contraptions under telekinesis are now responsive instead of barely movable

### Technical Details
- Added `PortalContraptionAttachment.ironssablecompat$getSubLevelId()` and `ironssablecompat$getLocalPosition()` getters
- Added `ContraptionEntityAttachment` duck interface for entity tracking
- Added `EntityContraptionTrackingMixin` to update entity positions each tick
- Added `LevelEntitySpawnMixin` to auto-attach whitelisted entities on spawn
- Added `client.PortalEntityClientMixin` for smooth portal rendering
- Updated `ContraptionTelekinesisHandler` with logarithmic scaling and MIN_WEIGHT_SCALE constant (0.20)
- Updated `PortalFrameBlockEntityMixin` with dynamic contraption detection

## [1.0.0] - 2026-12-12

### Added
- Initial release
- Contraption-aware spell raycasting and teleportation
- Contraption telekinesis with weight-proportional physics
- Basic portal contraption support
- Portal frame compatibility
- Touch dig spell on contraptions
- Particle projection to world coordinates
