package com.bd.blooddonorfinder.shared.utils;

import java.math.BigDecimal;

public class GeoUtils {

    public static double haversine(double lat1, double lat2, double lon1, double lon2){
        // this method returns the distance between two geo points in Km
        final int R = 6371;

        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                        Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    public static double sanitizeGeoUnit(BigDecimal unit){
        return Double.parseDouble(String.valueOf(unit));
    }
}
