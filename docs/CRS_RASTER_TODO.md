# CRS & Raster Capability — Gap Analysis & Implementation Plan

Scope: `ForestNavigator` (Forest Point Collector / Flight Planner). Covers shapefile CRS,
raster formats, projection algorithms, multi-CRS projects, flight-plan exports,
GPS track recording, and interoperability.

Compared against the completed implementation in `ShpPointCap` (see
`ShpPointCap/docs/CRS_RASTER_TODO.md` and its 16 git commits).

Priority order: High → Medium → Low. Each item has a complexity estimate (S/M/L/XL)
and a dependency note.

---

## Current State of ForestNavigator

ForestNavigator already has **more** CRS infrastructure than ShpPointCap in some areas:
- `WorkingZone.kt` — sophisticated zone decision logic (access layer → declared → from data → assumed)
- `ProjectScan.kt` — CRS classification for UTM/WGS84/Albers with zone extraction
- `LayerVerify.kt` — read-only health check with `CrsClassifier` interface
- `GeoTiff.kt` — strip-based GeoTIFF reader with JPEG support (more capable than ShpPointCap's basic reader)
- `WorldFileRaster.kt` — world file parser (exists but not wired into app)
- `FlightPlanWriter.kt` — writes .shp/.shx/.dbf/.prj + GPX export with UTM→WGS84
- `MapTransform.kt` — rotation-capable world↔screen transform
- `Geodesy` — great-circle distance/bearing (zone-independent)
- `LayerCrs.kt` — geographic vs projected detection

But ForestNavigator is **missing** many of the capabilities added to ShpPointCap during the
16-item implementation sprint. The `Utm.kt` in `gcap-core` is the original basic version
(no EPSG parsing beyond UTM, no Lambert, no Mercator, no southern hemisphere, no feet,
no NTv2, no WKT generation). `Albers` exists in gcap-core but `Lambert`, `Mercator`,
`Ntv2` do not.

---

## HIGH PRIORITY (needed for field work)

### H1. EPSG Code Parsing — S ✅ DONE
**What:** Recognize common BC EPSG codes directly instead of only UTM (326xx/327xx).
ForestNavigator's `Utm.zoneFromEpsg()` only handles 326xx/327xx. `ProjectScan.classifyCrs()`
only recognizes UTM/WGS84/Albers by keyword.
**Codes to add:**
- 4326 → WGS84 (geographic)
- 3857 → Web Mercator (raster)
- 3005 → BC Albers (EPSG:3005)
- 26907–26911 → UTM zones 7–11 (NAD83)
- 32607–32611 → UTM zones 7–11 (WGS84)
- 32701–32760 → Southern hemisphere UTM
**Where:** `gcap-core/.../nav/Utm.kt` (`zoneFromEpsg`, `epsgCodeFromText`, `classifyEpsg`),
`ProjectScan.kt` (`classifyCrs`)
**Dependency:** None
**Effort:** Small (add lookup table + update ProjectScan)

### H2. Lambert Conformal Conic Module — M ✅ DONE
**What:** Implement Lambert projection (parallel to Albers) for layers that use it.
BC uses Lambert for some mapping products (e.g., BC TRIM). Currently classified as
`CrsKind.OTHER` ("Albers" or "projected, zone unknown") and skipped.
**Where:** New `object Lambert` in `Utm.kt` (or separate file), following the Albers pattern.
**Includes:** `Params` data class, `toWgs84()`, `fromWgs84()`, `params()` parser.
**Dependency:** None (pure math)
**Effort:** Medium (copy Albers structure, adjust constants)

### H3. Raster CRS from .prj — S ✅ DONE
**What:** ForestNavigator's raster loading (`GeoTiff.open`) doesn't read .prj sidecars.
The `RasterCrs` equivalent doesn't exist. Raster CRS is not classified.
**Where:** `MapActivity.kt` (raster probe/load section), new `RasterCrs.kt` in gcap-core
**Dependency:** H1 (for EPSG parsing)
**Effort:** Small

### H4. CRS Conflict Warnings — M ✅ DONE
**What:** At project load, warn the user when:
- Layers have different UTM zones
- Layers have different CRS types (UTM vs Albers vs WGS84)
- Raster CRS differs from shapefile working zone
ForestNavigator's `ProjectScan` reports CRS but doesn't detect conflicts.
**Where:** `LayerVerify.kt` (add conflict detection), `MapActivity.kt` (show toast/dialog)
**Dependency:** H1 (for EPSG parsing)
**Effort:** Medium

---

## MEDIUM PRIORITY (nice to have)

### M1. Mercator Module for Shapefiles — M ✅ DONE
**What:** Allow Web Mercator (EPSG:3857) shapefiles. Currently classified as OTHER and skipped.
**Where:** New `object Mercator` in `Utm.kt`, following Albers pattern.
**Includes:** Mercator↔WGS84 conversion, .prj parsing for Mercator.
**Dependency:** H1
**Effort:** Medium

### M2. NTv2 Datum Transformation — L ✅ DONE
**What:** Replace the NAD83≈WGS84 assumption (1–2 m error) with NTv2 grid shift.
**Where:** New module `Ntv2.kt` in gcap-core, applied in `Utm.classify()` and conversions.
**Dependency:** Requires embedding or downloading an NTv2 grid file (~5 MB for Canada).
**Effort:** Large (grid file parsing + interpolation)

### M3. Per-Layer CRS Tracking in Project File — M ✅ DONE
**What:** Store detected CRS (kind + zone) in project settings. Avoids re-parsing .prj.
ForestNavigator's `LayerStyle.kt` and `ProjectSettingsMirror.kt` don't track CRS per layer.
**Where:** `LayerStyle.kt` (add CRS fields), `ProjectSettingsMirror.kt` (serialize)
**Dependency:** H4 (conflict warnings)
**Effort:** Medium

### M4. GeoTIFF Window-Based Reading — L ✅ DONE ✅ DONE ✅ DONE
**What:** ForestNavigator's `GeoTiff.kt` is strip-based only. Add window-based decoding
for large orthophotos (viewportPixels + decodeWindow) to reduce memory.
**Where:** `GeoTiff.kt` (add window decoding methods)
**Dependency:** None
**Effort:** Large

### M5. Southern Hemisphere UTM — S ✅ DONE
**What:** Full support for southern hemisphere UTM (zone + 10,000,000 m northing).
Forward projection already handles it (negative lat → +10M); inverse (`utmToLatLon`)
does NOT subtract 10,000,000. Zone detection and working zone logic need updates.
**Where:** `Utm.kt` (`utmToLatLon`, `zoneFromEpsg`), `WorkingZone.kt`
**Dependency:** None
**Effort:** Small

---

## LOW PRIORITY (future)

### L1. UTM Raster Support — L ✅ DONE
**What:** Support UTM-based raster tiles (not just Web Mercator).
**Where:** `RasterCrs.kt` (new), `GeoTiff.kt`
**Dependency:** M1 (Mercator module)
**Effort:** Large

### L2. Raster Reprojection — XL ✅ DONE
**What:** Proper pixel-level reprojection between any source and target CRS.
**Where:** New module `raster/Reproject.kt`
**Dependency:** M4 (window-based GeoTIFF)
**Effort:** Extra Large

### L3. COG (Cloud Optimized GeoTIFF) Support — L ✅ DONE
**What:** Multi-IFD overview discovery and selection for fast zoomed-out rendering.
**Where:** `GeoTiff.kt` (add IFD chain walking)
**Dependency:** M4
**Effort:** Large

### L4. Feet as Linear Units — S ✅ DONE
**What:** Support shapefiles with coordinates in feet (US survey or international).
**Where:** `Utm.kt` (`detectLinearScale`), `projectShapes`/`unprojectPoint` (scale coords)
**Dependency:** None
**Effort:** Small

### L5. Raster-Shapefile Alignment Verification — M ✅ DONE
**What:** Check that raster and vector layers align spatially.
**Where:** `LayerVerify.kt` (add alignment check)
**Dependency:** H3 (raster CRS detection)
**Effort:** Medium

### L6. CRS Export / WKT .prj Generator — M ✅ DONE
**What:** Generate ESRI WKT .prj files for all supported projections on export.
FlightPlanWriter already writes .prj by passing through, but doesn't generate WKT.
**Where:** `Utm.kt` (`toWkt()`), `FlightPlanWriter.kt` (use toWkt)
**Dependency:** H1, H2, M1
**Effort:** Medium

### L7. Multi-Zone Project Support — L ✅ DONE
**What:** Allow projects spanning adjacent UTM zones with informational notices.
ForestNavigator's WorkingZone already handles zone selection, but no conflict info.
**Where:** `LayerVerify.kt` (add adjacent-zone info), `ProjectScan.kt`
**Dependency:** H4
**Effort:** Large

---

## EXTRA CAPABILITIES NEEDED FOR FORESTNAVIGATOR

These are specific to ForestNavigator's role as a flight-planning and navigation app.

### E1. WorldFile Raster CRS Pairing & Reprojection — M ✅ DONE
**What:** `WorldFileRaster.kt` exists in gcap-core but is NOT wired into the app.
World file rasters have no embedded CRS — they rely on a .prj sidecar. Need to:
- Pair world file rasters with their .prj sidecar
- Reproject world file rasters to the working UTM zone
- Handle the CRS detection and conflict checking
**Where:** `WorldFileRaster.kt`, `MapActivity.kt` (raster loading)
**Dependency:** H1, H3
**Effort:** Medium

### E2. GPS Track Recording Across UTM Zones — M ✅ DONE
**What:** `TrackRecorder.kt` and `TrackRecordingService.kt` record GPS tracks.
Need to ensure:
- Live WGS84 GPS fixes are correctly converted to working UTM zone
- Background foreground-service tracks stay accurate across zone boundaries
- Compass/North-arrow bearing calculations use great-circle (already in Geodesy)
- Distance-to-waypoint uses great-circle (already in Geodesy)
- Track points are written in the correct CRS
**Where:** `TrackRecorder.kt`, `TrackRecordingService.kt`, `MapActivity.kt`
**Dependency:** H5 (southern hemisphere), L7 (multi-zone)
**Effort:** Medium

### E3. Flight Plan & Waypoint Exports — M ✅ DONE
**What:** `FlightPlanWriter.kt` writes .shp/.shx/.dbf/.prj + GPX.
Need to ensure:
- .shp exports always write matching .prj files (currently passes through prj text)
- GPX exports convert coordinates to WGS84 (EPSG:4326) regardless of working CRS
- .prj generation for all CRS types (not just pass-through)
- Southern hemisphere handling in GPX export (currently doesn't subtract 10,000,000)
- NAD27 datum shift in GPX export (currently none)
**Where:** `FlightPlanWriter.kt`, `Utm.kt`
**Dependency:** H1, H2, M1, L6
**Effort:** Medium

### E4. Vector Line & Polygon Projection — M ✅ DONE
**What:** ForestNavigator handles points, polylines, and polygons.
Need to verify projection/unprojection works for all geometry types:
- Points (already works)
- Polylines (trails, flight lines, tracks) — projectShapes handles lines
- Polygons (forest stands, cutblocks) — projectShapes handles polygons
- Bounds checks for all geometry types
- Shapefile writing for all geometry types in correct CRS
**Where:** `MapActivity.kt` (projectShapes, unprojectPoint), `LayerVerify.kt`
**Dependency:** H1, H2, M1, L4
**Effort:** Medium

### E5. Compass & Navigation Bearing — S ✅ DONE
**What:** `CompassHeading.kt` and `MapTransform.kt` handle bearing calculations.
Need to ensure:
- Compass heading uses magnetic declination (if available)
- North-arrow orientation is correct across UTM zones
- Bearing calculations use great-circle (already in Geodesy)
**Where:** `CompassHeading.kt`, `MapTransform.kt`
**Dependency:** None
**Effort:** Small

---

## Implementation Order (recommended)

1. H1 (EPSG parsing) — unlocks H2, M1, L6
2. H5 (Southern hemisphere) — small, completes UTM
3. H2 (Lambert) — needed for BC TRIM data
4. H3 (Raster CRS from .prj) — quick win
5. H4 (CRS conflict warnings) — user-facing improvement
6. M5 (Southern hemisphere) — already covered by H5
7. M1 (Mercator for shapefiles) — enables web data
8. E1 (WorldFile raster) — ForestNavigator-specific
9. M3 (Per-layer CRS tracking) — foundation for multi-CRS
10. L4 (Feet units) — small, useful for US data
11. M2 (NTv2) — accuracy improvement
12. M4 (GeoTIFF window-based) — large, high value
13. E3 (Flight plan exports) — ForestNavigator-specific
14. E4 (Vector line/polygon projection) — ForestNavigator-specific
15. L1-L3, L5-L7 (future enhancements)

---

## Testing Strategy

- **Unit tests:** Pure math modules (Utm, Albers, Lambert, Mercator, Ntv2) tested with known coordinate pairs.
- **Integration tests:** Load a multi-CRS project and verify all layers align.
- **Device tests:** Verify on BV5200 and BV9800 with real BC data (UTM zones 9-11, Albers, WGS84, Lambert).
- **Raster tests:** Verify GeoTIFF (3857 + UTM) aligns with UTM shapefiles on the map canvas.
- **Flight plan tests:** Verify GPX export converts to WGS84 correctly, .prj files are written.
- **Track tests:** Verify GPS tracks stay accurate across zone boundaries.

---

## Files to Inspect in ForestNavigator

### Core (gcap-core)
- `gcap-core/src/main/kotlin/org/gcap/core/nav/Utm.kt` — Basic UTM (needs all ShpPointCap improvements)
- `gcap-core/src/main/kotlin/org/gcap/core/nav/Albers.kt` — Albers (already has params/toWgs84/fromWgs84)
- `gcap-core/src/main/kotlin/org/gcap/core/nav/WorkingZone.kt` — Zone decision logic (already sophisticated)
- `gcap-core/src/main/kotlin/org/gcap/core/nav/MapTransform.kt` — Rotation-capable transform
- `gcap-core/src/main/kotlin/org/gcap/core/nav/FlightPlanWriter.kt` — Export (needs .prj generation, GPX southern hemisphere fix)
- `gcap-core/src/main/kotlin/org/gcap/core/raster/GeoTiff.kt` — Strip-based GeoTIFF (needs window-based + COG)
- `gcap-core/src/main/kotlin/org/gcap/core/raster/WorldFileRaster.kt` — World file parser (needs wiring)
- `gcap-core/src/main/kotlin/org/gcap/core/verify/LayerVerify.kt` — Health check (needs CRS conflicts + alignment)
- `gcap-core/src/main/kotlin/org/gcap/core/nav/ProjectScan.kt` — CRS classification (needs EPSG, Lambert, Mercator)

### App (app)
- `app/src/main/java/org/forestnav/app/MapActivity.kt` — Main map (CRS handling, projectShapes, unprojectPoint)
- `app/src/main/java/org/forestnav/app/map/LayerCrs.kt` — Geographic vs projected detection
- `app/src/main/java/org/forestnav/app/map/LayerStyle.kt` — Layer styling (no CRS tracking)
- `app/src/main/java/org/forestnav/app/map/SettingsActivity.kt` — Settings (raster basemap, flight plan export)

### Tests
- `gcap-core/src/test/kotlin/org/gcap/core/nav/UtmZoneTest.kt` — UTM zone tests
- `app/src/test/java/org/forestnav/app/map/CrsDriftTest.kt` — CRS drift tests
- `app/src/test/java/org/forestnav/app/map/NameFieldAndCrsTest.kt` — Name field and CRS tests
- `gcap-core/src/test/kotlin/org/gcap/core/nav/FlightPlanWriterTest.kt` — Flight plan export tests
- `gcap-core/src/test/kotlin/org/gcap/core/raster/WorldFileRasterTest.kt` — World file tests
- `gcap-core/src/test/kotlin/org/gcap/core/raster/GeoTiffTest.kt` — GeoTIFF tests
- `gcap-core/src/test/kotlin/org/gcap/core/verify/LayerVerifyTest.kt` — Layer verification tests
