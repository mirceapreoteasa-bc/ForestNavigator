# The urban zone, drawn as a plain street map; everything else (and parks, forest and reserves inside towns) gets
# the topo treatment. Writes urban.gpkg (the zone), topo.gpkg (its complement in the frame), contours clipped to
# topo, and a hillshade faded out over the urban zone.
import numpy as np
from osgeo import gdal, ogr, osr
import shapely
from shapely import wkb
from shapely.ops import unary_union
from scipy import ndimage

gdal.UseExceptions(); ogr.UseExceptions()
B = (357000, 5422000, 566000, 5569000)
frame = shapely.box(*B)
CLOSE = 120.0      # gaps narrower than twice this between built-up blocks are filled: streets, rail yards, a creek
MIN_URBAN = 300_000.0    # m2; a lone subdivision in the hills smaller than this stays topo
MIN_GREEN = 20_000.0     # m2; a pocket park smaller than this is left to the street map

ds = ogr.Open("osm_lm.gpkg")


def polys(where):
    lay = ds.GetLayer("multipolygons"); lay.SetAttributeFilter(where)
    out = []
    for f in lay:
        g = f.GetGeometryRef()
        if g is None: continue
        try:
            s = wkb.loads(bytes(g.ExportToWkb()))
        except shapely.errors.GEOSException:
            continue    # a broken OSM ring (two points); one missing park is better than no map
        if not s.is_valid: s = shapely.make_valid(s)
        s = shapely.union_all([q for q in getattr(s, "geoms", [s]) if q.geom_type in ("Polygon", "MultiPolygon")])
        out.append(s)
    return out


built = unary_union(polys("landuse in ('residential','commercial','retail','industrial','railway','construction')"))
urban = built.buffer(CLOSE, 8).buffer(-CLOSE, 8)
urban = unary_union([p for p in getattr(urban, "geoms", [urban]) if p.area >= MIN_URBAN])
green = polys(
    "leisure in ('park','nature_reserve','golf_course') or landuse in ('forest','cemetery','recreation_ground') "
    "or natural in ('wood','wetland','scrub','grassland','heath') or boundary in ('national_park','protected_area')")
green = unary_union([g for g in green if g.area >= MIN_GREEN])
urban = shapely.intersection(shapely.difference(urban, green), frame)
urban = unary_union([p for p in getattr(urban, "geoms", [urban]) if p.area >= MIN_GREEN])
topo = shapely.difference(frame, urban)
print(f"urban {urban.area / 1e6:.0f} km2, topo {topo.area / 1e6:.0f} km2")

srs = osr.SpatialReference(); srs.ImportFromEPSG(26910)
for name, geom in (("urban", urban), ("topo", topo)):
    drv = ogr.GetDriverByName("GPKG")
    out = drv.CreateDataSource(f"{name}.gpkg")
    lay = out.CreateLayer(name, srs, ogr.wkbMultiPolygon)
    for p in getattr(geom, "geoms", [geom]):
        f = ogr.Feature(lay.GetLayerDefn())
        f.SetGeometry(ogr.ForceToMultiPolygon(ogr.CreateGeometryFromWkb(p.wkb)))
        lay.CreateFeature(f)
    out = None

# hillshade faded to white (no effect under the multiply blend) over the urban zone, with a soft 60 m edge
hs = gdal.Open("hillshade_10m.tif")
gt = hs.GetGeoTransform(); w, h = hs.RasterXSize, hs.RasterYSize
mem = gdal.GetDriverByName("MEM").Create("", w, h, 1, gdal.GDT_Byte)
mem.SetGeoTransform(gt); mem.SetProjection(hs.GetProjection())
gdal.Rasterize(mem, "urban.gpkg", burnValues=[255], allTouched=False)
m = ndimage.gaussian_filter(mem.ReadAsArray().astype(np.float32) / 255.0, sigma=3.0)
a = hs.ReadAsArray().astype(np.float32)
a = 255.0 - (255.0 - a) * (1.0 - m)
out = gdal.GetDriverByName("GTiff").Create("hillshade_topo.tif", w, h, 1, gdal.GDT_Byte,
                                           ["TILED=YES", "COMPRESS=DEFLATE"])
out.SetGeoTransform(gt); out.SetProjection(hs.GetProjection())
out.GetRasterBand(1).WriteArray(np.clip(a, 0, 255).astype(np.uint8)); out = None
print("hillshade_topo.tif written")
