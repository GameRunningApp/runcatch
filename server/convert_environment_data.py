#!/usr/bin/env python3
# OSM 환경 데이터를 반경 10km GeoJSON 형태로 변환합니다.
#
# 실행 예시:
#   python -m pip install shapely
#   python convert_environment_data.py environment(2).json environment_data.json
#
# 출력 좌표 순서는 GeoJSON 표준인 [경도, 위도]입니다.

import json
import math
import re
import sys
from collections import Counter
from pathlib import Path

try:
    from shapely.geometry import Point, LineString, Polygon, MultiPolygon
    from shapely.ops import polygonize, transform, unary_union
except ImportError:
    print("오류: Shapely가 설치되어 있지 않습니다.")
    print("현재 실행 중인 Python에 다음 명령으로 설치하세요:")
    print("  python -m pip install shapely")
    sys.exit(1)


CENTER_LAT = 37.6100
CENTER_LON = 126.9960
RADIUS_M = 10000
EARTH_RADIUS_M = 6371000.0
CLIP_RESOLUTION = 64

TRAIL_HIGHWAYS = {"path", "footway", "steps", "track", "pedestrian"}
HIKING_SCALES = {
    "hiking",
    "mountain_hiking",
    "demanding_mountain_hiking",
}
AREA_TAGS = {
    ("leisure", "park"),
    ("landuse", "forest"),
    ("natural", "wood"),
    ("natural", "water"),
    ("water", "lake"),
    ("water", "pond"),
    ("water", "reservoir"),
    ("leisure", "pitch"),
    ("leisure", "stadium"),
    ("leisure", "sports_centre"),
    ("natural", "grassland"),
    ("landuse", "meadow"),
    ("landuse", "grass"),
    ("natural", "wetland"),
    ("waterway", "riverbank"),
}


def categories_for(tags):
    """OSM 태그 하나에서 해당하는 모든 환경 카테고리를 반환합니다."""
    result = []

    if tags.get("leisure") == "park":
        result.append("PARK")

    if tags.get("landuse") == "forest" or tags.get("natural") == "wood":
        result.append("FOREST")

    if tags.get("waterway") in {"river", "stream", "canal", "riverbank"}:
        result.append("RIVER")

    if (
        tags.get("natural") == "water"
        and tags.get("water") in {"lake", "pond", "reservoir"}
    ) or tags.get("water") in {"lake", "pond", "reservoir"}:
        result.append("LAKE")

    if tags.get("leisure") in {"pitch", "stadium", "sports_centre", "track"}:
        result.append("SPORTS_GROUND")

    if tags.get("natural") == "grassland" or tags.get("landuse") in {"meadow", "grass"}:
        result.append("GREEN_SPACE")

    if tags.get("natural") == "peak":
        result.append("MOUNTAIN")

    if tags.get("natural") == "wetland":
        result.append("WETLAND")

    if (
        tags.get("highway") in TRAIL_HIGHWAYS
        and tags.get("sac_scale") in HIKING_SCALES
    ):
        result.append("TRAIL")

    return result


def osm_coords(geometry):
    """OSM geometry 배열을 (경도, 위도) 좌표 목록으로 변환합니다."""
    coords = []
    for item in geometry or []:
        try:
            coords.append((float(item["lon"]), float(item["lat"])))
        except (KeyError, TypeError, ValueError):
            continue
    return coords


def project_geometry(geometry):
    """중심점을 원점으로 하는 지역 평면 좌표(미터)로 투영합니다."""
    lat0 = math.radians(CENTER_LAT)
    scale_x = EARTH_RADIUS_M * math.cos(lat0)
    scale_y = EARTH_RADIUS_M

    def forward(x, y, z=None):
        try:
            # Shapely 2.x의 배열 입력
            return (
                (x - CENTER_LON) * math.pi / 180.0 * scale_x,
                (y - CENTER_LAT) * math.pi / 180.0 * scale_y,
            )
        except TypeError:
            return (
                [(v - CENTER_LON) * math.pi / 180.0 * scale_x for v in x],
                [(v - CENTER_LAT) * math.pi / 180.0 * scale_y for v in y],
            )

    return transform(forward, geometry)


def unproject_geometry(geometry):
    """지역 평면 좌표(미터)를 [경도, 위도] 좌표로 되돌립니다."""
    lat0 = math.radians(CENTER_LAT)
    scale_x = EARTH_RADIUS_M * math.cos(lat0)
    scale_y = EARTH_RADIUS_M

    def backward(x, y, z=None):
        try:
            return (
                x / scale_x * 180.0 / math.pi + CENTER_LON,
                y / scale_y * 180.0 / math.pi + CENTER_LAT,
            )
        except TypeError:
            return (
                [v / scale_x * 180.0 / math.pi + CENTER_LON for v in x],
                [v / scale_y * 180.0 / math.pi + CENTER_LAT for v in y],
            )

    return transform(backward, geometry)


def way_geometry(element, categories):
    coords = osm_coords(element.get("geometry"))
    if not coords:
        return None

    # 면적을 나타내는 태그를 가진 닫힌 way만 Polygon으로 만듭니다.
    tags = element.get("tags", {})
    is_closed = len(coords) >= 4 and coords[0] == coords[-1]
    is_area_tagged = any(tags.get(k) == v for k, v in AREA_TAGS)

    if is_closed and is_area_tagged:
        try:
            polygon = Polygon(coords)
            if polygon.is_valid and not polygon.is_empty and polygon.area > 0:
                return polygon
        except Exception:
            pass

    if len(coords) >= 2:
        try:
            line = LineString(coords)
            if not line.is_empty and line.length > 0:
                return line
        except Exception:
            pass
    return None


def polygons_from_relation(relation):
    """multipolygon relation의 outer/inner 멤버를 가능한 한 보존해 Polygon으로 구성합니다."""
    by_role = {"outer": [], "inner": []}

    for member in relation.get("members", []):
        role = member.get("role")
        if role not in by_role:
            continue
        coords = osm_coords(member.get("geometry"))
        if len(coords) >= 2:
            try:
                by_role[role].append(LineString(coords))
            except Exception:
                continue

    def make_role_polygons(lines):
        if not lines:
            return []
        # 닫힌 멤버는 직접 Polygon으로 만들고, 분할된 멤버는 polygonize로 연결합니다.
        found = []
        open_lines = []
        for line in lines:
            points = list(line.coords)
            if len(points) >= 4 and points[0] == points[-1]:
                try:
                    poly = Polygon(points)
                    if poly.is_valid and poly.area > 0:
                        found.append(poly)
                        continue
                except Exception:
                    pass
            open_lines.append(line)

        if open_lines:
            try:
                merged = unary_union(open_lines)
                found.extend(list(polygonize(merged)))
            except Exception:
                pass
        return [p for p in found if not p.is_empty and p.area > 0]

    outers = make_role_polygons(by_role["outer"])
    inners = make_role_polygons(by_role["inner"])
    if not outers:
        return None

    outer_union = unary_union(outers)
    if inners:
        inner_union = unary_union(inners)
        try:
            outer_union = outer_union.difference(inner_union)
        except Exception:
            pass

    if outer_union.is_empty:
        return None
    return outer_union


def geometry_to_geojson(geometry):
    """클리핑 결과를 앱에서 읽을 GeoJSON geometry 구조로 변환합니다."""
    geometry = unproject_geometry(geometry)
    kind = geometry.geom_type

    if kind == "Point":
        return {"type": "Point", "coordinates": [geometry.x, geometry.y]}

    if kind == "LineString":
        return {
            "type": "LineString",
            "coordinates": [[x, y] for x, y in geometry.coords],
        }

    if kind == "MultiLineString":
        return {
            "type": "MultiLineString",
            "coordinates": [
                [[x, y] for x, y in part.coords]
                for part in geometry.geoms
                if len(part.coords) >= 2
            ],
        }

    if kind == "Polygon":
        return {
            "type": "Polygon",
            "coordinates": [
                [[x, y] for x, y in ring.coords]
                for ring in [geometry.exterior, *geometry.interiors]
            ],
        }

    if kind == "MultiPolygon":
        return {
            "type": "MultiPolygon",
            "coordinates": [
                [
                    [[x, y] for x, y in ring.coords]
                    for ring in [polygon.exterior, *polygon.interiors]
                ]
                for polygon in geometry.geoms
                if not polygon.is_empty
            ],
        }

    # GeometryCollection 등 예상하지 못한 타입은 조용히 잘못 변환하지 않고 제외합니다.
    return None


def relation_member_way_ids(relation):
    """Overpass의 _fullGeom12345 형식 ref에서 relation 구성 way ID를 추출합니다."""
    ids = set()
    for member in relation.get("members", []):
        if member.get("type") != "way":
            continue
        ref = str(member.get("ref", ""))
        match = re.search(r"(?:_fullGeom)?(\d+)$", ref)
        if match:
            ids.add(int(match.group(1)))
    return ids


def main():
    if len(sys.argv) < 2 or len(sys.argv) > 3:
        print("사용법: python convert_environment_data.py 입력.json [출력.json]")
        sys.exit(2)

    input_path = Path(sys.argv[1])
    output_path = Path(sys.argv[2]) if len(sys.argv) == 3 else Path("environment_data.json")

    if not input_path.is_file():
        print(f"오류: 입력 파일을 찾을 수 없습니다: {input_path}")
        sys.exit(1)

    print(f"[1/5] 원본 JSON 읽기: {input_path}")
    with input_path.open("r", encoding="utf-8") as file:
        source = json.load(file)

    elements = source.get("elements", [])
    print(f"      원본 OSM 객체: {len(elements):,}개")

    clip_area = Point(0, 0).buffer(RADIUS_M, resolution=CLIP_RESOLUTION)
    output_features = []
    skipped = Counter()
    category_counts = Counter()

    # relation을 먼저 구성해 relation에 포함된 way의 중복 출력을 줄입니다.
    print("[2/5] relation의 outer/inner 영역 구성")
    relations = [e for e in elements if e.get("type") == "relation"]
    relation_member_categories = {}
    relation_features = []

    for relation in relations:
        tags = relation.get("tags", {})
        categories = categories_for(tags)
        if not categories:
            continue
        if tags.get("type") != "multipolygon":
            skipped["지원하지 않는 relation type"] += 1
            continue

        geometry = polygons_from_relation(relation)
        if geometry is None:
            skipped["relation geometry 구성 실패"] += 1
            continue

        for way_id in relation_member_way_ids(relation):
            relation_member_categories.setdefault(way_id, set()).update(categories)

        relation_features.append((relation, categories, geometry))

    print(f"      처리 대상 relation: {len(relation_features):,}개")

    # relation이 같은 카테고리로 감싸는 구성 way는 별도 feature로 중복 저장하지 않습니다.
    print("[3/5] node / way / relation geometry 생성 및 중복 정리")
    for element in elements:
        osm_type = element.get("type")
        if osm_type == "relation":
            continue

        tags = element.get("tags", {})
        categories = categories_for(tags)
        if not categories:
            continue

        if osm_type == "way":
            try:
                way_id = int(element.get("id"))
            except (TypeError, ValueError):
                way_id = None
            if way_id is not None and set(categories).intersection(
                relation_member_categories.get(way_id, set())
            ):
                skipped["relation 구성 way 중복"] += 1
                continue
            geometry = way_geometry(element, categories)

        elif osm_type == "node":
            try:
                geometry = Point(float(element["lon"]), float(element["lat"]))
            except (KeyError, TypeError, ValueError):
                geometry = None
        else:
            geometry = None

        if geometry is None:
            skipped["node/way geometry 없음"] += 1
            continue

        output_features.append((element, categories, geometry))

    for relation, categories, geometry in relation_features:
        output_features.append((relation, categories, geometry))

    print(f"      클리핑 전 feature 후보: {len(output_features):,}개")

    # 중심 기준 반경 10km 원으로 실제 geometry를 잘라냅니다.
    print("[4/5] 중심점 기준 반경 10km 클리핑")
    final_features = []

    for element, categories, geometry in output_features:
        try:
            projected = project_geometry(geometry)
            clipped = projected.intersection(clip_area)
            if clipped.is_empty:
                skipped["반경 밖"] += 1
                continue

            # 교차 결과가 GeometryCollection이면 지원하는 구성요소만 추립니다.
            if clipped.geom_type == "GeometryCollection":
                usable = [
                    part for part in clipped.geoms
                    if part.geom_type in {
                        "Point", "LineString", "MultiLineString", "Polygon", "MultiPolygon"
                    } and not part.is_empty
                ]
                if not usable:
                    skipped["클리핑 결과 타입 미지원"] += 1
                    continue
                clipped = unary_union(usable)

            geojson_geometry = geometry_to_geojson(clipped)
            if geojson_geometry is None:
                skipped["클리핑 결과 타입 미지원"] += 1
                continue

            tags = element.get("tags", {})
            feature = {
                "osm_type": element.get("type"),
                "osm_id": element.get("id"),
                "name": tags.get("name"),
                "categories": categories,
                "geometry": geojson_geometry,
            }
            final_features.append(feature)
            category_counts.update(categories)

        except Exception:
            skipped["geometry 처리 오류"] += 1

    result = {
        "metadata": {
            "center": {
                "latitude": CENTER_LAT,
                "longitude": CENTER_LON,
            },
            "radius_m": RADIUS_M,
            "source": "OpenStreetMap Overpass",
            "coordinate_order": "[longitude, latitude]",
            "geometry_types": [
                "Point", "LineString", "MultiLineString", "Polygon", "MultiPolygon"
            ],
        },
        "features": final_features,
    }

    print("[5/5] 변환 결과 저장")
    output_path.parent.mkdir(parents=True, exist_ok=True)
    with output_path.open("w", encoding="utf-8") as file:
        json.dump(result, file, ensure_ascii=False, separators=(",", ":"))

    print()
    print("변환 완료")
    print(f"- 출력 파일: {output_path.resolve()}")
    print(f"- 최종 feature 수: {len(final_features):,}개")
    print("- 카테고리별 feature 수:")
    for category in sorted(category_counts):
        print(f"  {category}: {category_counts[category]:,}개")
    print("- 제외/정리 내역:")
    for reason, count in skipped.most_common():
        print(f"  {reason}: {count:,}개")
    print()
    print("주의: 이 파일은 변환된 OSM geometry 데이터입니다.")
    print("Android에서는 geometry.type 및 categories 배열을 읽도록 로더를 수정해야 합니다.")


if __name__ == "__main__":
    main()
