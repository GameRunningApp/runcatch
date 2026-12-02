
package com.cookandroid.runcatch.environment;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class EnvironmentDataLoader {

    private static final String TAG = "EnvironmentDataLoader";
    private static final String FILE_NAME = "environment_data.json";

    public static ArrayList<EnvironmentFeature> load(Context context) {

        ArrayList<EnvironmentFeature> features = new ArrayList<>();

        Map<String, Integer> categoryCounts = new HashMap<>();
        Map<String, Integer> geometryCounts = new HashMap<>();

        int skippedCount = 0;

        try (
                InputStream inputStream =
                        context.getAssets().open(FILE_NAME);

                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(
                                inputStream,
                                StandardCharsets.UTF_8
                        )
                )
        ) {

            // JSON 파일 전체 읽기
            StringBuilder jsonBuilder = new StringBuilder();
            String line;

            while ((line = reader.readLine()) != null) {
                jsonBuilder.append(line);
            }

            // 새 환경 JSON 파싱
            JSONObject root = new JSONObject(jsonBuilder.toString());
            JSONArray featureArray = root.getJSONArray("features");

            for (int i = 0; i < featureArray.length(); i++) {

                JSONObject item = featureArray.optJSONObject(i);

                if (item == null) {
                    skippedCount++;
                    continue;
                }

                // OSM 기본 정보
                String osmType = item.optString("osm_type", "");
                long osmId = item.optLong("osm_id", -1);

                // 환경 카테고리 목록
                JSONArray categoryArray = item.optJSONArray("categories");

                if (categoryArray == null || categoryArray.length() == 0) {
                    skippedCount++;
                    continue;
                }

                List<String> categories = new ArrayList<>();

                for (int j = 0; j < categoryArray.length(); j++) {

                    String category = categoryArray.optString(j, "");

                    if (!category.isEmpty()
                            && !categories.contains(category)) {
                        categories.add(category);
                    }
                }

                if (categories.isEmpty()) {
                    skippedCount++;
                    continue;
                }

                // 환경 이름
                String name = item.optString("name", "");

                // Geometry 정보
                JSONObject geometryObject =
                        item.optJSONObject("geometry");

                if (geometryObject == null) {
                    skippedCount++;
                    continue;
                }

                String geometryType =
                        geometryObject.optString("type", "");

                JSONArray coordinates =
                        geometryObject.optJSONArray("coordinates");

                if (coordinates == null) {
                    skippedCount++;
                    continue;
                }

                double latitude = 0;
                double longitude = 0;

                // 선형 geometry
                List<List<double[]>> lineParts = null;

                // 다각형 geometry
                List<List<List<double[]>>> polygonParts = null;

                boolean validGeometry = false;

                switch (geometryType) {

                    case EnvironmentFeature.POINT: {

                        double[] point = parseCoordinate(coordinates);

                        if (point == null) {
                            break;
                        }

                        latitude = point[0];
                        longitude = point[1];

                        validGeometry = true;
                        break;
                    }

                    case EnvironmentFeature.LINE_STRING: {

                        List<double[]> path =
                                parseCoordinateList(coordinates);

                        if (path.size() < 2) {
                            break;
                        }

                        lineParts = new ArrayList<>();
                        lineParts.add(path);

                        latitude = path.get(0)[0];
                        longitude = path.get(0)[1];

                        validGeometry = true;
                        break;
                    }

                    case EnvironmentFeature.MULTI_LINE_STRING: {

                        lineParts = new ArrayList<>();

                        for (int j = 0; j < coordinates.length(); j++) {

                            JSONArray lineArray =
                                    coordinates.optJSONArray(j);

                            if (lineArray == null) {
                                continue;
                            }

                            List<double[]> path =
                                    parseCoordinateList(lineArray);

                            if (path.size() >= 2) {
                                lineParts.add(path);
                            }
                        }

                        if (lineParts.isEmpty()) {
                            break;
                        }

                        double[] firstPoint = lineParts.get(0).get(0);

                        latitude = firstPoint[0];
                        longitude = firstPoint[1];

                        validGeometry = true;
                        break;
                    }

                    case EnvironmentFeature.POLYGON: {

                        List<List<double[]>> polygon =
                                parsePolygonCoordinates(coordinates);

                        if (polygon == null) {
                            break;
                        }

                        polygonParts = new ArrayList<>();
                        polygonParts.add(polygon);

                        double[] firstPoint = polygon.get(0).get(0);

                        latitude = firstPoint[0];
                        longitude = firstPoint[1];

                        validGeometry = true;
                        break;
                    }

                    case EnvironmentFeature.MULTI_POLYGON: {

                        polygonParts = new ArrayList<>();

                        for (int j = 0; j < coordinates.length(); j++) {

                            JSONArray polygonArray =
                                    coordinates.optJSONArray(j);

                            if (polygonArray == null) {
                                continue;
                            }

                            List<List<double[]>> polygon =
                                    parsePolygonCoordinates(polygonArray);

                            if (polygon != null) {
                                polygonParts.add(polygon);
                            }
                        }

                        if (polygonParts.isEmpty()) {
                            break;
                        }

                        double[] firstPoint =
                                polygonParts.get(0).get(0).get(0);

                        latitude = firstPoint[0];
                        longitude = firstPoint[1];

                        validGeometry = true;
                        break;
                    }

                    default:

                        Log.w(TAG,
                                "지원하지 않는 geometry 유형: "
                                        + geometryType);
                        break;
                }

                if (!validGeometry) {
                    skippedCount++;
                    continue;
                }

                // EnvironmentFeature 생성
                EnvironmentFeature feature =
                        new EnvironmentFeature(
                                osmType,
                                osmId,
                                categories,
                                name,
                                geometryType,
                                latitude,
                                longitude,
                                lineParts,
                                polygonParts
                        );

                features.add(feature);

                // 카테고리별 로딩 수 집계
                for (String category : categories) {

                    Integer count = categoryCounts.get(category);

                    categoryCounts.put(
                            category,
                            count == null ? 1 : count + 1
                    );
                }

                // Geometry 유형별 로딩 수 집계
                Integer geometryCount =
                        geometryCounts.get(geometryType);

                geometryCounts.put(
                        geometryType,
                        geometryCount == null ? 1 : geometryCount + 1
                );
            }

            // 로딩 결과 로그
            Log.d(TAG, "환경 데이터 로딩 성공");
            Log.d(TAG, "전체 환경 데이터: " + features.size() + "개");
            Log.d(TAG, "제외된 데이터: " + skippedCount + "개");

            Log.d(TAG, "카테고리별 데이터:");

            for (Map.Entry<String, Integer> entry
                    : categoryCounts.entrySet()) {

                Log.d(TAG,
                        entry.getKey() + ": " + entry.getValue() + "개");
            }

            Log.d(TAG, "Geometry 유형별 데이터:");

            for (Map.Entry<String, Integer> entry
                    : geometryCounts.entrySet()) {

                Log.d(TAG,
                        entry.getKey() + ": " + entry.getValue() + "개");
            }

        } catch (Exception e) {

            Log.e(TAG, "환경 데이터 로딩 실패", e);
        }

        return features;
    }

    // GeoJSON 좌표 하나를 [위도, 경도] 순서로 변환
    private static double[] parseCoordinate(JSONArray coordinate) {

        if (coordinate == null || coordinate.length() < 2) {
            return null;
        }

        try {

            // GeoJSON은 [경도, 위도] 순서
            double longitude = coordinate.getDouble(0);
            double latitude = coordinate.getDouble(1);

            return new double[]{
                    latitude,
                    longitude
            };

        } catch (Exception e) {

            return null;
        }
    }

    // LineString 좌표 배열 파싱
    private static List<double[]> parseCoordinateList(
            JSONArray coordinates
    ) {

        List<double[]> points = new ArrayList<>();

        for (int i = 0; i < coordinates.length(); i++) {

            JSONArray coordinate =
                    coordinates.optJSONArray(i);

            double[] point = parseCoordinate(coordinate);

            if (point != null) {
                points.add(point);
            }
        }

        return points;
    }


    // Polygon 좌표 파싱
    // 첫 번째 ring은 반드시 외곽선이어야 하며,
    // 나머지 ring은 내부 구멍으로 보관
    private static List<List<double[]>> parsePolygonCoordinates(
            JSONArray coordinates
    ) {

        List<List<double[]>> rings = new ArrayList<>();

        for (int i = 0; i < coordinates.length(); i++) {

            JSONArray ringArray =
                    coordinates.optJSONArray(i);

            if (ringArray == null) {
                if (i == 0) {
                    return null;
                }
                continue;
            }

            List<double[]> ring =
                    parseCoordinateList(ringArray);

            // 첫 번째 외곽선이 잘못되었다면
            // 해당 Polygon 전체를 사용하지 않음
            if (i == 0) {

                if (ring.size() < 4) {
                    return null;
                }

                rings.add(ring);

            } else {

                // 내부 구멍은 유효한 경우에만 추가
                if (ring.size() >= 4) {
                    rings.add(ring);
                }
            }
        }

        if (rings.isEmpty()) {
            return null;
        }

        return rings;
    }
}
