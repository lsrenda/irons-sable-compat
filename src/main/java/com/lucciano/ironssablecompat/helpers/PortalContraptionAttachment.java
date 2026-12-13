package com.lucciano.ironssablecompat.helpers;

import java.util.UUID;
import org.joml.Vector3d;

/**
 * Duck interface implemented by {@code PortalEntity} via mixin to stick portals to a Sable contraption.
 */
public interface PortalContraptionAttachment {
    void ironssablecompat$attachToSubLevel(UUID subLevelId, double localX, double localY, double localZ);

    UUID ironssablecompat$getSubLevelId();

    Vector3d ironssablecompat$getLocalPosition();
}
