package com.company.ops.monitoring;

public enum AlertOperator {
    GREATER_THAN,
    GREATER_OR_EQUAL,
    LESS_THAN,
    LESS_OR_EQUAL;

    public boolean matches(double observed, double threshold) {
        return switch (this) {
            case GREATER_THAN -> observed > threshold;
            case GREATER_OR_EQUAL -> observed >= threshold;
            case LESS_THAN -> observed < threshold;
            case LESS_OR_EQUAL -> observed <= threshold;
        };
    }
}
