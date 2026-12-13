package com.lucciano.ironssablecompat.telekinesis;

import io.redspace.ironsspellbooks.api.spells.ICastData;
import java.util.UUID;

/**
 * Cast data stored in {@code MagicData} while a player channels Telekinesis on a Sable contraption.
 */
public class ContraptionTelekinesisData implements ICastData {
    private final UUID subLevelId;
    private float distance;
    private float minDistance;

    public ContraptionTelekinesisData(UUID subLevelId, float distance, float minDistance) {
        this.subLevelId = subLevelId;
        this.minDistance = minDistance;
        this.distance = Math.max(minDistance, distance);
    }

    public UUID getSubLevelId() {
        return this.subLevelId;
    }

    public float getDistance() {
        return this.distance;
    }

    public void setDistance(float distance) {
        this.distance = Math.max(this.minDistance, distance);
    }

    public float getMinDistance() {
        return this.minDistance;
    }

    public void setMinDistance(float minDistance) {
        this.minDistance = minDistance;
        if (this.distance < minDistance) {
            this.distance = minDistance;
        }
    }

    @Override
    public void reset() {
        ContraptionTelekinesisHandler.releaseContraptionHold(this.subLevelId);
    }
}
