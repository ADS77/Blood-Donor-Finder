package com.bd.blooddonorfinder.shared.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Coordinates as other people may know them: about 1 km precise, enough to say
 * "nearby" without giving away somebody's home.
 */
public final class ApproximateLocation {

    /** 0.01 degree is about 1.1 km. */
    private static final int COORDINATE_SCALE = 2;

    private ApproximateLocation() {
    }

    public static double round(double coordinate) {
        return round(BigDecimal.valueOf(coordinate)).doubleValue();
    }

    public static BigDecimal round(BigDecimal coordinate) {
        return coordinate == null ? null : coordinate.setScale(COORDINATE_SCALE, RoundingMode.HALF_UP);
    }
}
