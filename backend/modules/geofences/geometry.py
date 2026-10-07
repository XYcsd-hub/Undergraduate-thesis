import json
import math
from core.errors import BusinessError, fail

def polygon_points(value):
    try:
        points = json.loads(value) if isinstance(value, str) else value
        if not isinstance(points, list) or not 3 <= len(points) <= 501:
            raise ValueError()
        points = [tuple(p) for p in points]
        if points[0] == points[-1]:
            points.pop()
        if len(set(points)) != len(points) or not 3 <= len(points) <= 500:
            raise ValueError()
        for p in points:
            if len(p) != 2 or any(isinstance(x, bool) or not isinstance(x, (float, int)) or not math.isfinite(x) for x in p):
                raise ValueError()
            if not -180 <= p[0] <= 180 or not -90 <= p[1] <= 90:
                raise ValueError()
        if abs(sum(a[0]*b[1]-b[0]*a[1] for a,b in zip(points, points[1:]+points[:1]))) < 1e-12:
            raise ValueError()
        segments = list(zip(points, points[1:] + points[:1]))
        for i, (a,b) in enumerate(segments):
            for j, (c,d) in enumerate(segments):
                if j <= i+1 or (i == 0 and j == len(segments)-1):
                    continue
                if segments_intersect(a,b,c,d):
                    raise ValueError()
        return points
    except (ValueError, TypeError, IndexError):
        fail(400, "多边形必须为有效、无自交的经纬度单环（3至500个顶点）")

def cross(a,b,c):
    return (b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0])

def on_segment(a,b,p):
    return abs(cross(a,b,p)) <= 1e-10 and min(a[0],b[0])-1e-10 <= p[0] <= max(a[0],b[0])+1e-10 and min(a[1],b[1])-1e-10 <= p[1] <= max(a[1],b[1])+1e-10

def segments_intersect(a,b,c,d):
    return (cross(a,b,c)*cross(a,b,d) < 0 and cross(c,d,a)*cross(c,d,b) < 0) or any((on_segment(a,b,c),on_segment(a,b,d),on_segment(c,d,a),on_segment(c,d,b)))

def validate_geofence(values):
    coordinates = values.get("coordinates")
    circle = [values.get(k) for k in ("centerLatitude", "centerLongitude", "radius")]
    if coordinates not in (None, "", []):
        if any(v is not None for v in circle):
            fail(400, "请选择圆形或多边形其中一种围栏")
        values["coordinates"] = json.dumps(polygon_points(coordinates), separators=(",", ":"))
    elif not all(v is not None for v in circle):
        fail(400, "圆形围栏需要圆心和半径")
    else:
        values["coordinates"] = None

def contains_point(fence, lat, lon):
    if lat is None or lon is None:
        return False
    if fence.coordinates:
        try:
            points = polygon_points(fence.coordinates)
        except BusinessError:
            return False  # Historical malformed shapes remain available for administrator review.
        p = (lon, lat)
        inside = False
        for a,b in zip(points, points[1:]+points[:1]):
            if on_segment(a,b,p):
                return True
            if (a[1] > lat) != (b[1] > lat) and lon < (b[0]-a[0])*(lat-a[1])/(b[1]-a[1])+a[0]:
                inside = not inside
        return inside
    if any(v is None for v in (fence.centerLatitude, fence.centerLongitude, fence.radius)):
        return False
    a = math.sin(math.radians(lat-fence.centerLatitude)/2)**2 + math.cos(math.radians(lat))*math.cos(math.radians(fence.centerLatitude))*math.sin(math.radians(lon-fence.centerLongitude)/2)**2
    return 6371000*2*math.asin(math.sqrt(min(1,max(0,a)))) <= fence.radius + 1e-7
