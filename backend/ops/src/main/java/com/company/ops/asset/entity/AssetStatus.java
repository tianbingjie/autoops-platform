package com.company.ops.asset.entity;

public enum AssetStatus {
    ONLINE,
    MAINTENANCE,
    OFFLINE,
    RETIRED;

    public boolean canTransitionTo(AssetStatus target) {
        if (this == target) {
            return true;
        }
        return switch (this) {
            case ONLINE -> target == MAINTENANCE || target == OFFLINE;
            case MAINTENANCE -> target == ONLINE || target == OFFLINE;
            case OFFLINE -> target == ONLINE || target == RETIRED;
            case RETIRED -> false;
        };
    }
}
