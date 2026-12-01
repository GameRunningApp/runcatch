
package com.cookandroid.runcatch.environment;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class EnvironmentMatcher {

    private static final double EARTH_RADIUS = 6371000.0;

    // 환경별 인식 반경(m)
    private static final double PARK_RADIUS = 100.0;
    private static final double FOREST_RADIUS = 100.0;
    private static final double RIVER_RADIUS = 50.0;
    private static final double LAKE_RADIUS = 150.0;
    private static final double SPORTS_GROUND_RADIUS = 50.0;
    private static final double GREEN_SPACE_RADIUS = 50.0;
    private static final double MOUNTAIN_RADIUS = 100.0;
    private static final double WETLAND_RADIUS = 100.0;
    private static final double TRAIL_RADIUS = 20.0;

    /**
     * 현재 GPS 좌표와 일치하는 환경 카테고리들을 반환한다.
     *
     * 하나의 OSM 객체가 여러 카테고리를 가지면
     * 각 카테고리를 개별적으로 판정한다.
     */
    public static Set<String> findMatchedCategories(
            double latitude,
            double longitude,
            List<EnvironmentFeature> features
    ) {

        Set<String> matchedCategories = new HashSet<>();

        if (features == null || features.isEmpty()) {
            return matchedCategories;
        }

        for (EnvironmentFeature feature : features) {

            if (feature == null) {
                continue;
            }

            List<String> categories = feature.getCategories();

            if (categories == null || categories.isEmpty()) {
                continue;
            }

            // OSM 객체에 포함된 모든 카테고리 개별 판정
            for (String category : categories) {

                double radius = getRadius(category);

                if (radius <= 0) {
                    continue;
                }

                if (isMatched(
                        latitude,
                        longitude,
                        feature,
                        radius
                )) {

                    matchedCategories.add(category);
                }
            }
        }

        return matchedCategories;
    }

    /**
     * Geometry 유형에 따라 실제 매칭 여부를 판정한다.
     */
    private static boolean isMatched(
            double latitude,
            double longitude,
            EnvironmentFeature feature,
            double radius
    ) {

        String geometryType = feature.getGeometryType();

        if (geometryType == null) {
            return false;
        }

        switch (geometryType) {

            case EnvironmentFeature.POINT:

                // Point는 GPS와 실제 좌표 사이의 거리
                return calculateDistance(
                        latitude,
                        longitude,
                        feature.getLatitude(),
                        feature.getLongitude()
                ) <= radius;

            case EnvironmentFeature.LINE_STRING:
            case EnvironmentFeature.MULTI_LINE_STRING:

                // 모든 선분 중 최단거리
                return calculateDistanceToLines(
                        latitude,
                        longitude,
                        feature.getLineParts()
                ) <= radius;

            case EnvironmentFeature.POLYGON:
            case EnvironmentFeature.MULTI_POLYGON:

                // 영역 내부 또는 경계 주변인지 판정
                return isInsideOrNearPolygon(
                        latitude,
                        longitude,
                        feature.getPolygonParts(),
                        radius
                );

            default:

                return false;
        }
    }

    /**
     * 환경 카테고리별 인식 반경 반환
     */
    private static double getRadius(String category) {

        if (category == null) {
            return 0;
        }

        switch (category) {

            case EnvironmentFeature.PARK:
                return PARK_RADIUS;

            case EnvironmentFeature.FOREST:
                return FOREST_RADIUS;

            case EnvironmentFeature.RIVER:
                return RIVER_RADIUS;

            case EnvironmentFeature.LAKE:
                return LAKE_RADIUS;

            case EnvironmentFeature.SPORTS_GROUND:
                return SPORTS_GROUND_RADIUS;

            case EnvironmentFeature.GREEN_SPACE:
                return GREEN_SPACE_RADIUS;

            case EnvironmentFeature.MOUNTAIN:
                return MOUNTAIN_RADIUS;

            case EnvironmentFeature.WETLAND:
                return WETLAND_RADIUS;

            case EnvironmentFeature.TRAIL:
                return TRAIL_RADIUS;

            default:
                return 0;
        }
    }

    /**
     * MultiLineString을 포함한 모든 선형 geometry의 최단거리
     */
    private static double calculateDistanceToLines(
            double latitude,
            double longitude,
            List<List<double[]>> lineParts
    ) {

        if (lineParts == null || lineParts.isEmpty()) {
            return Double.MAX_VALUE;
        }

        double minDistance = Double.MAX_VALUE;

        for (List<double[]> line : lineParts) {

            if (line == null || line.size() < 2) {
                continue;
            }

            for (int i = 0; i < line.size() - 1; i++) {

                double[] start = line.get(i);
                double[] end = line.get(i + 1);

                if (start == null || end == null) {
                    continue;
                }

                double distance = calculatePointToSegmentDistance(
                        latitude,
                        longitude,
                        start[0],
                        start[1],
                        end[0],
                        end[1]
                );

                minDistance = Math.min(minDistance, distance);
            }
        }

        return minDistance;
    }

    /**
     * GPS 좌표가 Polygon 또는 MultiPolygon 내부인지,
     * 또는 외곽 경계로부터 반경 이내인지 판정한다.
     *
     * Polygon의 첫 번째 ring은 외곽선,
     * 나머지 ring은 내부 구멍이다.
     */
    private static boolean isInsideOrNearPolygon(
            double latitude,
            double longitude,
            List<List<List<double[]>>> polygonParts,
            double radius
    ) {

        if (polygonParts == null || polygonParts.isEmpty()) {
            return false;
        }

        for (List<List<double[]>> polygon : polygonParts) {

            if (polygon == null || polygon.isEmpty()) {
                continue;
            }

            List<double[]> outerRing = polygon.get(0);

            if (outerRing == null || outerRing.size() < 4) {
                continue;
            }

            // 외곽선 내부인지 확인
            boolean insideOuter = isPointInsideRing(
                    latitude,
                    longitude,
                    outerRing
            );

            // 외곽선 외부라면 경계까지 거리 확인
            if (!insideOuter) {

                double distance = calculateDistanceToRing(
                        latitude,
                        longitude,
                        outerRing
                );

                if (distance <= radius) {
                    return true;
                }

                continue;
            }

            // 외곽선 내부라면 내부 구멍인지 확인
            boolean insideHole = false;

            for (int i = 1; i < polygon.size(); i++) {

                List<double[]> holeRing = polygon.get(i);

                if (holeRing == null || holeRing.size() < 4) {
                    continue;
                }

                if (isPointInsideRing(
                        latitude,
                        longitude,
                        holeRing
                )) {

                    insideHole = true;
                    break;
                }
            }

            // 외곽선 내부이고 내부 구멍이 아니라면 매칭
            if (!insideHole) {
                return true;
            }

            // 내부 구멍에 있다면 구멍 경계까지의 거리로 판정
            for (int i = 1; i < polygon.size(); i++) {

                List<double[]> holeRing = polygon.get(i);

                if (holeRing == null || holeRing.size() < 4) {
                    continue;
                }

                double distance = calculateDistanceToRing(
                        latitude,
                        longitude,
                        holeRing
                );

                if (distance <= radius) {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * GPS 좌표가 다각형 ring 내부에 있는지 확인한다.
     *
     * Ray Casting 알고리즘 사용
     */
    private static boolean isPointInsideRing(
            double latitude,
            double longitude,
            List<double[]> ring
    ) {

        if (ring == null || ring.size() < 4) {
            return false;
        }

        boolean inside = false;

        int j = ring.size() - 1;

        for (int i = 0; i < ring.size(); i++) {

            double[] current = ring.get(i);
            double[] previous = ring.get(j);

            double currentLat = current[0];
            double currentLon = current[1];

            double previousLat = previous[0];
            double previousLon = previous[1];

            boolean intersects =
                    ((currentLat > latitude) != (previousLat > latitude))
                            &&
                            (longitude <
                                    (previousLon - currentLon)
                                            * (latitude - currentLat)
                                            / (previousLat - currentLat)
                                            + currentLon);

            if (intersects) {
                inside = !inside;
            }

            j = i;
        }

        return inside;
    }

    /**
     * GPS 좌표와 다각형 ring 경계 사이의 최단거리
     */
    private static double calculateDistanceToRing(
            double latitude,
            double longitude,
            List<double[]> ring
    ) {

        if (ring == null || ring.size() < 2) {
            return Double.MAX_VALUE;
        }

        double minDistance = Double.MAX_VALUE;

        for (int i = 0; i < ring.size(); i++) {

            double[] start = ring.get(i);
            double[] end = ring.get((i + 1) % ring.size());

            if (start == null || end == null) {
                continue;
            }

            double distance = calculatePointToSegmentDistance(
                    latitude,
                    longitude,
                    start[0],
                    start[1],
                    end[0],
                    end[1]
            );

            minDistance = Math.min(minDistance, distance);
        }

        return minDistance;
    }

    /**
     * GPS 좌표와 선분 사이의 최단거리
     *
     * 지구 곡률을 고려한 국소 평면 좌표를 이용한다.
     */
    private static double calculatePointToSegmentDistance(
            double latitude,
            double longitude,
            double startLatitude,
            double startLongitude,
            double endLatitude,
            double endLongitude
    ) {

        double referenceLatitude =
                Math.toRadians(latitude);

        double metersPerDegreeLatitude =
                Math.PI * EARTH_RADIUS / 180.0;

        double metersPerDegreeLongitude =
                metersPerDegreeLatitude
                        * Math.cos(referenceLatitude);

        // GPS를 원점으로 하는 평면 좌표
        double startX =
                (startLongitude - longitude)
                        * metersPerDegreeLongitude;

        double startY =
                (startLatitude - latitude)
                        * metersPerDegreeLatitude;

        double endX =
                (endLongitude - longitude)
                        * metersPerDegreeLongitude;

        double endY =
                (endLatitude - latitude)
                        * metersPerDegreeLatitude;

        // 선분 벡터
        double dx = endX - startX;
        double dy = endY - startY;

        double lengthSquared = dx * dx + dy * dy;

        // 선분 길이가 0인 경우
        if (lengthSquared == 0) {
            return Math.sqrt(
                    startX * startX + startY * startY
            );
        }

        // GPS에서 선분으로 내린 수선의 위치
        double t = -(
                startX * dx + startY * dy
        ) / lengthSquared;

        // 선분 바깥으로 나가지 않도록 제한
        t = Math.max(0, Math.min(1, t));

        double closestX = startX + t * dx;
        double closestY = startY + t * dy;

        return Math.sqrt(
                closestX * closestX
                        + closestY * closestY
        );
    }

    /**
     * 두 좌표 사이의 Haversine 거리(m)
     */
    public static double calculateDistance(
            double latitude1,
            double longitude1,
            double latitude2,
            double longitude2
    ) {

        double lat1 = Math.toRadians(latitude1);
        double lat2 = Math.toRadians(latitude2);

        double deltaLat =
                Math.toRadians(latitude2 - latitude1);

        double deltaLon =
                Math.toRadians(longitude2 - longitude1);

        double a =
                Math.sin(deltaLat / 2)
                        * Math.sin(deltaLat / 2)
                        + Math.cos(lat1)
                        * Math.cos(lat2)
                        * Math.sin(deltaLon / 2)
                        * Math.sin(deltaLon / 2);

        double c = 2 * Math.atan2(
                Math.sqrt(a),
                Math.sqrt(1 - a)
        );

        return EARTH_RADIUS * c;
    }
}
