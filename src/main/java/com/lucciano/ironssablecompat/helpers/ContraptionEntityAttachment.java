package com.lucciano.ironssablecompat.helpers;

import java.util.UUID;
import org.joml.Vector3d;

/**
 * Duck interface for entities that need to track contraption movement (visual effects, summon animations).
 */
public interface ContraptionEntityAttachment {
    void ironssablecompat$attachToContraption(UUID subLevelId, double localX, double localY, double localZ);

    UUID ironssablecompat$getContraptionId();

    Vector3d ironssablecompat$getContraptionLocalPos();

    boolean ironssablecompat$isAttachedToContraption();
}
