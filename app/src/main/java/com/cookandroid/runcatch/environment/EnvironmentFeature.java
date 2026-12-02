
package com.cookandroid.runcatch.environment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class EnvironmentFeature {

    // 환경 종류. 서버 running_record.environment 값과 같다.
    public static final String PARK = "PARK";
    public static final String FOREST = "FOREST";
    public static final String RIVER = "RIVER";
    public static final String LAKE = "LAKE";
    public static final String CITY = "CITY";

    // 추가 환경 종류
    public static final String SPORTS_GROUND = "SPORTS_GROUND";
    public static final String GREEN_SPACE = "GREEN_SPACE";
    public static final String MOUNTAIN = "MOUNTAIN";
    public static final String WETLAND = "WETLAND";
    public static final String TRAIL = "TRAIL";

    // OSM geometry 종류
    public static final String POINT = "Point";
    public static final String LINE_STRING = "LineString";
    public static final String MULTI_LINE_STRING = "MultiLineString";
    public static final String POLYGON = "Polygon";
    public static final String MULTI_POLYGON = "MultiPolygon";

    // OSM 객체 종류 (way, relation 등)
    private String osmType;

    // OSM 객체 ID
    private long osmId;

    // 환경 카테고리 목록
    // 하나의 OSM 객체가 여러 환경에 속할 수 있음
    private List<String> categories;

    // 기존 코드 호환용 대표 카테고리
    private String category;

    // 환경 이름
    private String name;

    // Point geometry 또는 기존 코드 호환용 대표 좌표
    private double latitude;
    private double longitude;

    // geometry 종류
    private String geometryType;

    // 기존 코드 호환용 선형 geometry
    // 각 배열은 [위도, 경도] 순서
    private List<double[]> geometry;

    // LineString / MultiLineString 좌표
    // 바깥쪽 목록은 선분 묶음, 안쪽 목록은 연속된 좌표
    private List<List<double[]>> lineParts;

    // Polygon / MultiPolygon 좌표
    // 바깥쪽 목록은 다각형, 중간 목록은 외곽선 및 내부 구멍,
    // 안쪽 목록은 연속된 좌표
    private List<List<List<double[]>>> polygonParts;

    // 기존 생성자
    public EnvironmentFeature(
            String osmType,
            long osmId,
            String category,
            String name,
            double latitude,
            double longitude
    ) {
        this(
                osmType,
                osmId,
                category,
                name,
                latitude,
                longitude,
                null
        );
    }

    // 기존 전체 생성자
    // 기존 하천 좌표 데이터와의 호환성을 유지
    public EnvironmentFeature(
            String osmType,
            long osmId,
            String category,
            String name,
            double latitude,
            double longitude,
            List<double[]> geometry
    ) {
        this.osmType = osmType;
        this.osmId = osmId;
        this.category = category;
        this.categories = new ArrayList<>();

        if (category != null) {
            this.categories.add(category);
        }

        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.geometry = geometry;

        if (geometry != null && !geometry.isEmpty()) {
            this.geometryType = LINE_STRING;

            List<double[]> path = new ArrayList<>(geometry);
            this.lineParts = new ArrayList<>();
            this.lineParts.add(path);
        }
    }

    // 새 JSON용 생성자
    public EnvironmentFeature(
            String osmType,
            long osmId,
            List<String> categories,
            String name,
            String geometryType,
            double latitude,
            double longitude,
            List<List<double[]>> lineParts,
            List<List<List<double[]>>> polygonParts
    ) {
        this.osmType = osmType;
        this.osmId = osmId;

        this.categories = categories != null
                ? new ArrayList<>(categories)
                : new ArrayList<>();

        // 기존 단일 카테고리 접근 코드와의 호환용
        this.category = this.categories.isEmpty()
                ? null
                : this.categories.get(0);

        this.name = name;
        this.geometryType = geometryType;
        this.latitude = latitude;
        this.longitude = longitude;
        this.lineParts = lineParts;
        this.polygonParts = polygonParts;

        // 기존 하천 geometry 접근 코드와의 호환용
        if (lineParts != null && !lineParts.isEmpty()) {
            this.geometry = lineParts.get(0);
        }
    }

    public String getOsmType() {
        return osmType;
    }

    public long getOsmId() {
        return osmId;
    }

    // 기존 단일 카테고리 반환
    public String getCategory() {
        return category;
    }

    // 새 복수 카테고리 반환
    public List<String> getCategories() {
        return Collections.unmodifiableList(categories);
    }

    public String getName() {
        return name;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    // 기존 선형 geometry 반환
    public List<double[]> getGeometry() {
        return geometry;
    }

    public String getGeometryType() {
        return geometryType;
    }

    // LineString / MultiLineString 반환
    public List<List<double[]>> getLineParts() {
        return lineParts;
    }

    // Polygon / MultiPolygon 반환
    public List<List<List<double[]>>> getPolygonParts() {
        return polygonParts;
    }
}
