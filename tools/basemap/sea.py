# sea polygons from OSM coastline: polygonize the coastline with the frame, keep the faces whose ground is below sea level
import sys, numpy as np
from osgeo import ogr, gdal, osr
import shapely
from shapely import wkb
from shapely.ops import linemerge, unary_union, polygonize
gdal.UseExceptions(); ogr.UseExceptions()
B = (357000, 5422000, 566000, 5569000)
ds = ogr.Open('osm_lm.gpkg')
lay = ds.GetLayer('lines'); lay.SetAttributeFilter("other_tags LIKE '%\"natural\"=>\"coastline\"%'")
lines = [wkb.loads(bytes(f.GetGeometryRef().ExportToWkb())) for f in lay]
# islands are closed coastline ways, which the OSM driver files as areas
open_ways = list(lines)
lay = ds.GetLayer('multipolygons'); lay.SetAttributeFilter("natural='coastline'")
for f in lay:
    g = wkb.loads(bytes(f.GetGeometryRef().ExportToWkb()))
    for poly in getattr(g, 'geoms', [g]):
        lines.append(shapely.LineString(poly.exterior.coords))
# The BC extract stops at the 49th parallel, and the coastline with it: the frame is closed along the border.
w = osr.SpatialReference(); w.ImportFromEPSG(4326); w.SetAxisMappingStrategy(0)
u = osr.SpatialReference(); u.ImportFromEPSG(26910)
tr = osr.CoordinateTransformation(w, u)
border = [tr.TransformPoint(lon, 49.0)[:2] for lon in np.linspace(-125.2, -121.9, 200)]
canada = shapely.Polygon(border + [(border[-1][0], 5600000), (border[0][0], 5600000)])
frame = shapely.box(*B).intersection(canada)
coast = shapely.intersection(unary_union(lines), frame)
# The clipped ends lie on the frame's edge to within a millimetre, but the edge has no vertex there, so polygonize
# saw them as dangling and the whole frame came out as one face. The edge is given a vertex at every end.
ends = shapely.MultiPoint([pt for g in getattr(coast, 'geoms', [coast]) if not g.is_ring for pt in (g.coords[0], g.coords[-1])])
edge = shapely.snap(frame.boundary, ends, 0.01)
coast = shapely.snap(coast, edge, 0.01)
faces = list(polygonize(unary_union([coast, edge])))
# OSM draws coastline with land on the left: a point just right of each segment is in the sea.
from shapely.strtree import STRtree
tree = STRtree(faces)
votes = [0] * len(faces)
# Only the open ways vote: an island's ring is land inside whatever its outside is, and the many islands in the
# Fraser would otherwise outvote the mainland's own coastline.
for ln_ in open_ways:
    cs = list(ln_.coords)
    for (x0, y0), (x1, y1) in zip(cs[::5], cs[1::5]):
        dx, dy = x1 - x0, y1 - y0; L = (dx * dx + dy * dy) ** 0.5
        if L < 0.5: continue
        mx, my = (x0 + x1) / 2, (y0 + y1) / 2
        # right of the direction of travel is (dy, -dx): sea; left (-dy, dx): land
        for nx, ny, sgn in ((dy / L, -dx / L, 1), (-dy / L, dx / L, -1)):
            for k in tree.query(shapely.Point(mx + 2.0 * nx, my + 2.0 * ny), predicate="intersects"):
                votes[k] += sgn
sea = [p for p, v in zip(faces, votes) if v > 0]
print(len(lines), 'coastline ways,', len(faces), 'faces,', len(sea), 'sea')
drv = ogr.GetDriverByName('GPKG'); out = drv.CreateDataSource('sea.gpkg')
srs = osr.SpatialReference(); srs.ImportFromEPSG(26910)
ol = out.CreateLayer('sea', srs, ogr.wkbMultiPolygon)
for p in sea:
    f = ogr.Feature(ol.GetLayerDefn()); f.SetGeometry(ogr.ForceToMultiPolygon(ogr.CreateGeometryFromWkb(p.wkb))); ol.CreateFeature(f)
out = None
