# Render the MTB-topo basemap in tiles with PyQGIS.
# usage: python3 -P render.py DATA_DIR OUT_DIR PX_M CORE_PX tile_index... | all/N/K (every Nth tile from K)
import os, sys, math
os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")
from qgis.core import (
    QgsApplication, QgsVectorLayer, QgsRasterLayer, QgsMapSettings, QgsMapRendererCustomPainterJob,
    QgsRectangle, QgsCoordinateReferenceSystem, QgsRuleBasedRenderer, QgsSymbol, QgsFillSymbol,
    QgsLineSymbol, QgsMarkerSymbol, QgsSimpleLineSymbolLayer, QgsPalLayerSettings, QgsTextFormat,
    QgsTextBufferSettings, QgsVectorLayerSimpleLabeling, QgsRuleBasedLabeling, QgsUnitTypes, QgsProperty,
    QgsSymbolLayer, QgsLabelingEngineSettings, QgsWkbTypes, Qgis,
)
from qgis.PyQt.QtGui import QImage, QPainter, QColor, QFont
from qgis.PyQt.QtCore import QSize, Qt

DATA, OUT, PX, CORE = sys.argv[1], sys.argv[2], float(sys.argv[3]), int(sys.argv[4])
E0, N0, E1, N1 = 362000.0, 5427000.0, 561000.0, 5564000.0
BUF = 256
COLS = math.ceil((E1 - E0) / PX / CORE); ROWS = math.ceil((N1 - N0) / PX / CORE)

qgs = QgsApplication([], False); qgs.initQgis()
CRS = QgsCoordinateReferenceSystem("EPSG:26910")
PXU = QgsUnitTypes.RenderPixels

def vl(path, name):
    l = QgsVectorLayer(path, name, "ogr")
    assert l.isValid(), path
    return l

def tag(k):
    return "regexp_substr(\"other_tags\", '\"%s\"=>\"([^\"]*)\"')" % k

def fill(color, outline=None, width=0.0):
    s = QgsFillSymbol.createSimple({"color": color, "outline_style": "no" if outline is None else "solid",
                                     "outline_color": outline or color, "outline_width": str(width)})
    s.symbolLayer(0).setStrokeWidthUnit(PXU)
    return s

def line(*layers):
    # each layer: (color, width_px, dash or None)
    s = QgsLineSymbol()
    s.deleteSymbolLayer(0)
    for color, w, dash in layers:
        sl = QgsSimpleLineSymbolLayer(QColor(color), w)
        sl.setWidthUnit(PXU)
        sl.setPenCapStyle(Qt.RoundCap if dash is None else Qt.FlatCap)
        sl.setPenJoinStyle(Qt.RoundJoin)
        if dash:
            sl.setUseCustomDashPattern(True); sl.setCustomDashVector(dash); sl.setCustomDashPatternUnit(PXU)
        s.appendSymbolLayer(sl)
    return s

def rules(layer, items, else_symbol=None):
    root = QgsRuleBasedRenderer.Rule(None)
    for label, expr, sym in items:
        root.appendChild(QgsRuleBasedRenderer.Rule(sym, 0, 0, expr, label))
    layer.setRenderer(QgsRuleBasedRenderer(root))

def text(size, color="#222222", buf="#ffffff", bold=False, italic=False, bufw=1.2):
    f = QgsTextFormat()
    font = QFont("DejaVu Sans"); font.setBold(bold); font.setItalic(italic)
    f.setFont(font); f.setSize(size); f.setSizeUnit(PXU); f.setColor(QColor(color))
    b = QgsTextBufferSettings(); b.setEnabled(True); b.setSize(bufw); b.setSizeUnit(PXU); b.setColor(QColor(buf))
    b.setOpacity(0.85)
    f.setBuffer(b)
    return f

def label_rule(expr, field_expr, fmt, placement, prio=5, curved=False, dist=0):
    s = QgsPalLayerSettings()
    s.fieldName = field_expr; s.isExpression = True
    s.setFormat(fmt)
    s.placement = placement
    s.priority = prio
    s.dist = dist; s.distUnits = PXU
    if curved:
        s.placement = Qgis.LabelPlacement.Curved
        s.repeatDistance = 600; s.repeatDistanceUnit = PXU
        # on the line, but read the right way up whichever way the line was drawn
        s.lineSettings().setPlacementFlags(Qgis.LabelLinePlacementFlags(Qgis.LabelLinePlacementFlag.OnLine | Qgis.LabelLinePlacementFlag.MapOrientation))
        s.upsidedownLabels = QgsPalLayerSettings.Upright
    r = QgsRuleBasedLabeling.Rule(s); r.setFilterExpression(expr)
    return r

def labeling(layer, rs):
    root = QgsRuleBasedLabeling.Rule(None)
    for r in rs: root.appendChild(r)
    layer.setLabeling(QgsRuleBasedLabeling(root)); layer.setLabelsEnabled(True)

osm = os.path.join(DATA, "osm_lm.gpkg")
mp = vl(osm + "|layername=multipolygons", "area")
ln = vl(osm + "|layername=lines", "lines")
pt = vl(osm + "|layername=points", "points")
sea = vl(os.path.join(DATA, "sea.gpkg") + "|layername=sea", "sea")
ct = vl(os.path.join(DATA, "contours_topo.gpkg") + "|layername=contour", "contours")
hs = QgsRasterLayer(os.path.join(DATA, "hillshade_topo.tif"), "hillshade")
assert hs.isValid()

WATER = "#a9cbe2"
nat, lu, lei = '"natural"', '"landuse"', '"leisure"'
rules(mp, [
    ("glacier", f"{nat}='glacier'", fill("#f4f8fb", "#7fb3d5", 0.8)),
    ("forest", f"{nat}='wood' or {lu}='forest'", fill("#c9dfb8")),
    ("scrub", f"{nat} in ('scrub','heath')", fill("#d9e6c3")),
    ("grass", f"{nat} in ('grassland','meadow') or {lu} in ('grass','meadow','recreation_ground','village_green')", fill("#e3edcf")),
    ("rock", f"{nat} in ('bare_rock','scree','shingle','cliff')", fill("#dcd9d3")),
    ("wetland", f"{nat}='wetland'", fill("#d3e6e2")),
    ("farm", f"{lu} in ('farmland','orchard','vineyard','farmyard','allotments','greenhouse_horticulture')", fill("#efebd2")),
    ("urban", f"{lu} in ('residential','commercial','retail')", fill("#e6e0d9")),
    ("industrial", f"{lu} in ('industrial','railway','quarry','landfill','brownfield','construction')", fill("#e2dbe2")),
    ("park", f"{lei} in ('park','golf_course','pitch')", fill("#d8ebc7")),
    ("building", "\"building\" is not null", fill("#d9d0c9", "#c4b6ab", 0.4)),
    ("water", f"{nat}='water' or \"water\" is not null or {lu} in ('reservoir','basin') or \"waterway\" = 'riverbank'", fill(WATER, "#7fb3d5", 0.6)),
    ("protected", f"\"boundary\" in ('national_park','protected_area') or {lei}='nature_reserve'", fill("#00000000", "#5a8f3c", 1.6)),
])
# water drawn over the hillshade-shaded landcover again would be shaded; keep it simple: sea and lakes above the shade
rules(sea, [("sea", "TRUE", fill(WATER, "#7fb3d5", 0.6))])
water_only = vl(osm + "|layername=multipolygons", "water")
water_only.setSubsetString("natural='water' or water is not null or landuse in ('reservoir','basin')")
rules(water_only, [("water", "TRUE", fill(WATER, "#7fb3d5", 0.6))])

hs.renderer().setOpacity(0.5) if hasattr(hs.renderer(), "setOpacity") else None
hs.setBlendMode(QPainter.CompositionMode_Multiply)
hs.renderer().setOpacity(0.42)

rules(ct, [
    ("index", "\"ele\" % 100 = 0", line(("#a5784a", 1.0, None))),
    ("minor", "\"ele\" % 100 <> 0", line(("#c4a07a", 0.45, None))),
])
for l in (ct,): l.setOpacity(0.8)
labeling(ct, [label_rule("\"ele\" % 100 = 0", "to_int(\"ele\")", text(9, "#8a6236", "#f4efe6", bufw=1.0),
                         Qgis.LabelPlacement.Line, prio=1, curved=True)])

IMBA = tag("mtb:scale:imba"); MTB = "\"mtb_scale\""
DIFF = (f"coalesce(to_int(left({IMBA},1)), case when left({MTB},1) in ('0','1') then 1 "
        f"when left({MTB},1)='2' then 2 when left({MTB},1)='3' then 3 when left({MTB},1) in ('4','5','6') then 4 end)")
hw = '"highway"'
POWER = tag("power")
TRAILS = f"{hw} in ('path','footway','bridleway','cycleway','steps')"
OFFICIAL = "(\"surface\" in ('paved','asphalt','concrete','paving_stones') or " + tag("footway") + " in ('sidewalk','crossing'))"
rules(ln, [
    ("river", "\"waterway\" in ('river','canal')", line(("#6fa8d6", 2.2, None))),
    ("stream", "\"waterway\" in ('stream','ditch','drain') and coalesce(\"intermittent\",'no')<>'yes'", line(("#7db3dd", 0.9, None))),
    ("stream-int", "\"waterway\" in ('stream') and \"intermittent\"='yes'", line(("#7db3dd", 0.8, [4, 3]))),
    ("power", f"{POWER} in ('line','minor_line')", line(("#7a5c8e", 0.9, None))),
    ("aerialway", "\"aerialway\" is not null", line(("#444444", 1.0, None), ("#444444", 3.0, [1, 12]))),
    ("motorway", f"{hw} in ('motorway','motorway_link','trunk','trunk_link')", line(("#8a5a2b", 4.2, None), ("#e98b3a", 3.0, None))),
    ("primary", f"{hw} in ('primary','primary_link','secondary','secondary_link')", line(("#8c7b4a", 3.6, None), ("#f6d36b", 2.4, None))),
    ("minor", f"{hw} in ('tertiary','tertiary_link','unclassified','residential','living_street')", line(("#9a948a", 2.6, None), ("#ffffff", 1.6, None))),
    ("service", f"{hw}='service'", line(("#b3ada3", 1.6, None), ("#ffffff", 0.8, None))),
    ("track1", f"{hw}='track' and coalesce(\"tracktype\",'') in ('grade1','grade2')", line(("#8b5a2b", 1.6, None))),
    ("track", f"{hw}='track' and coalesce(\"tracktype\",'') not in ('grade1','grade2')", line(("#8b5a2b", 1.5, [6, 3]))),
    ("urban-path", f"{TRAILS} and {OFFICIAL}", line(("#9c9389", 0.7, [3, 2]))),
    ("trail-1", f"{TRAILS} and not {OFFICIAL} and {DIFF} <= 1", line(("#ffffff", 2.6, None), ("#2e9d3a", 1.5, None))),
    ("trail-2", f"{TRAILS} and not {OFFICIAL} and {DIFF} = 2", line(("#ffffff", 2.6, None), ("#1f5fbf", 1.5, None))),
    ("trail-3", f"{TRAILS} and not {OFFICIAL} and {DIFF} = 3", line(("#ffffff", 2.6, None), ("#111111", 1.5, None))),
    ("trail-4", f"{TRAILS} and not {OFFICIAL} and {DIFF} >= 4", line(("#ffffff", 2.8, None), ("#111111", 1.6, None), ("#d62020", 0.6, None))),
    ("trail", f"{TRAILS} and not {OFFICIAL} and {DIFF} is null", line(("#b0302a", 1.2, [5, 2]))),
    ("rail", "\"railway\" in ('rail','light_rail','narrow_gauge') and \"tunnel\" is null", line(("#666666", 2.0, None), ("#ffffff", 1.0, [6, 6]))),
])
labeling(ln, [
    label_rule(f"\"waterway\" in ('river','canal') and \"name\" is not null", '"name"', text(10, "#2f6f9f", italic=True), Qgis.LabelPlacement.Line, 4, True),
    label_rule(f"{hw} in ('motorway','trunk','primary','secondary') and \"name\" is not null", '"name"', text(9, "#333333"), Qgis.LabelPlacement.Line, 3, True),
    label_rule(f"{hw} in ('track','path','bridleway','cycleway') and \"name\" is not null and not {OFFICIAL}", '"name"', text(9, "#5b2a10", "#fffdf8"), Qgis.LabelPlacement.Line, 6, True),
])

nat_p = '"natural"'
rules(pt, [
    ("peak", f"{nat_p} in ('peak','volcano')", None),
])
pk = QgsMarkerSymbol.createSimple({"name": "triangle", "color": "#5b3a1e", "size": "6", "outline_style": "no"})
pk.symbolLayer(0).setSizeUnit(PXU)
rules(pt, [("peak", f"{nat_p} in ('peak','volcano')", pk)])
labeling(pt, [
    label_rule("\"place\" in ('city')", '"name"', text(16, "#111111", bold=True, bufw=1.8), Qgis.LabelPlacement.OverPoint, 10),
    label_rule("\"place\" in ('town')", '"name"', text(14, "#111111", bold=True, bufw=1.6), Qgis.LabelPlacement.OverPoint, 9),
    label_rule("\"place\" in ('village','suburb')", '"name"', text(12, "#222222", bufw=1.4), Qgis.LabelPlacement.OverPoint, 8),
    label_rule("\"place\" in ('hamlet','neighbourhood','locality')", '"name"', text(10, "#333333", bufw=1.2), Qgis.LabelPlacement.OverPoint, 5),
    label_rule(f"{nat_p} in ('peak','volcano') and \"name\" is not null",
               "\"name\" || coalesce('\\n' || to_int(\"ele\") || ' m', '')", text(10, "#4a2c12", italic=True), Qgis.LabelPlacement.AroundPoint, 7, dist=3),
])
labeling(water_only, [label_rule("\"name\" is not null and $area > 200000", '"name"', text(10, "#2f6f9f", italic=True), Qgis.LabelPlacement.Horizontal, 6)])

LAYERS = [pt, ln, ct, water_only, sea, hs, mp]  # top first

def tile_extent(i):
    c, r = i % COLS, i // COLS
    e = E0 + c * CORE * PX; n = N1 - r * CORE * PX
    return e, n - CORE * PX, e + CORE * PX, n

def render(i):
    out = os.path.join(OUT, "t%03d.png" % i)
    if os.path.exists(out): return
    e0, n0, e1, n1 = tile_extent(i)
    size = CORE + 2 * BUF
    ms = QgsMapSettings()
    ms.setDestinationCrs(CRS); ms.setLayers(LAYERS); ms.setBackgroundColor(QColor("#f1eee6"))
    ms.setOutputSize(QSize(size, size)); ms.setOutputDpi(96)
    ms.setExtent(QgsRectangle(e0 - BUF * PX, n0 - BUF * PX, e1 + BUF * PX, n1 + BUF * PX))
    ms.setFlag(Qgis.MapSettingsFlag.Antialiasing, True)
    les = QgsLabelingEngineSettings(); les.setFlag(Qgis.LabelingFlag.UsePartialCandidates, False)
    ms.setLabelingEngineSettings(les)
    img = QImage(size, size, QImage.Format_RGB32); img.fill(QColor("#f1eee6"))
    p = QPainter(img)
    job = QgsMapRendererCustomPainterJob(ms, p); job.start(); job.waitForFinished(); p.end()
    core = img.copy(BUF, BUF, CORE, CORE)
    tmp = out + ".part.png"; core.save(tmp, "PNG")
    with open(out[:-4] + ".pgw", "w") as w:
        w.write(f"{PX}\n0\n0\n{-PX}\n{e0 + PX / 2}\n{n1 - PX / 2}\n")
    os.replace(tmp, out)
    print("tile", i, flush=True)

args = sys.argv[5:]
if args and args[0] == "all":
    n, k = int(args[1]), int(args[2]); idx = [i for i in range(COLS * ROWS) if i % n == k]
elif args and args[0] == "at":
    e, nn = float(args[1]), float(args[2])
    idx = [int((N1 - nn) // (CORE * PX)) * COLS + int((e - E0) // (CORE * PX))]
else:
    idx = [int(a) for a in args]
os.makedirs(OUT, exist_ok=True)
for i in idx: render(i)
# QgsApplication.exitQgis() segfaults now and then in a headless process; every tile is already on disk by here
sys.stdout.flush()
os._exit(0)
