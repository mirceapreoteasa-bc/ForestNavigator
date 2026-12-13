# Forest Navigator changes of 2026-12-06, and what to carry over to ShpPointCap

## Forest Navigator (FOR_NAV): what changed today

Commits `d6ae46c` and `62fceee` on `test-cli-workflows`. Details in `docs/CHANGES-2026-12-06.md`.

1. **Three-mode review fixes** (trail, road, helicopter): choosing helicopter clears the old road or trail
   selection and its routing jobs. Straight-line navigation keeps its toast. The readout says
   "Adjust bearing" and falls back to the compass when there is no course. The dial letters turn with the
   map axis.
2. **One installer per device**: flavours `bv9800` (Android 9), `bv5200` (12), `active8` (13) and
   `armor30` (15), each with `minSdk` equal to `targetSdk` so the wrong phone refuses it. The device name
   is in `DeviceFlavor.kt`, not `BuildConfig`, because the JDK has no `jlink`.
3. **Two-finger zoom** (with a Settings toggle), **centre lock** (double-tap Centre me) and **finer zoom
   steps** (`ZoomLadder` replaces doubling and halving).
4. **DEM ground heights**: an Int16 GeoTIFF DEM read for "Ground nnn m" and route elevation.
5. **Device-test fixes**: frame-budget early return, map rotation of the raster, and a raster refused
   after its first draw.
6. **Raster reader**:
   - Tiled and JPEG-YCbCr GeoTIFFs.
   - Internal overviews (`GeoTiffPyramid.levelFor`), reading only the coarsest level still as sharp as
     the screen.
   - Tile tables read once.
   - Padded edge tiles handled.
   - Big-endian doubles fixed.
   - Only the tiles in view are stitched.
   - Decoding happens at the raster's own size when zoomed past it.
   - A zoom step redraws in about 2.5 s on the phones (it took 110–178 s before).
7. **Lower Mainland basemap** (`tools/basemap/`):
   - 5 m MTB-topo from OSM and NRCan MRDEM, 164 MB, with overviews down to 320 m.
   - A plain street map in towns; hillshade and 20 m contours on forests, parks and hills.
   - On all three phones, with the 25 m DEM.

## ShpPointCap today (read, nothing changed)

- **Flavours**: `standard` (Android 8+, targetSdk 35) and `bv9800` (Android 9).
- **Zoom**: Zoom + and − halve and double the scale (`MapActivity.zoomIn/zoomOut`). There is no pinch;
  touch is tap or pan only.
- **Map orientation**: north-up only; `MapCanvasView` has no rotation.
- **Raster basemap ("Phase 6")**: MBTiles works.
  - The GeoTIFF branch is **half-wired**:
    - It reads the whole file into memory (`File(path).readBytes()`), so a 164 MB basemap would run the
      phone out of memory.
    - It knows no JPEG compression (only none, LZW, Deflate, PackBits).
    - It sets `rasterLayerToSet = null`, so a GeoTIFF that opens is **never drawn**.
  - The file is chosen with the SAF picker but opened as a plain `java.io.File` path. Check this on a
    phone.
- **Elevation**: the GPS altitude is shown as "Elevation"; there is no DEM.
- It already has the safety and speed work done in FOR_NAV before today: ProgressRun boxes, exact layer
  names, the GPX fix, ZoneCache, and streamed copy.

## Proposed changes for ShpPointCap, in order of value

| # | Change | Why for a point collector | Size |
|---|--------|---------------------------|------|
| 1 | **Make GeoTIFF basemaps work**: port FOR_NAV's `GeoTiff` + `GeoTiffPyramid` + `ByteSource` (reads only the tiles in view, from SAF), JPEG-YCbCr via Android's decoder, and draw it under the layers; open the file through SAF, not `java.io.File` | The basemap is what you place points against; today a GeoTIFF loads and shows nothing | Large: the core of the work |
| 2 | **Use the same Lower Mainland basemap** (`lower_mainland_mtb_5m.tif` + `.prj`) in `Documents/SHP_CAP` | Built already, no extra work; the urban/topo look suits collecting too | Copy only |
| 3 | **Finer zoom steps** (port `ZoomLadder`: 1:500, 750, 1000, 1500, 2000 …) | Doubling jumps from 1:1000 to 1:2000; placing a point needs the step between | Small |
| 4 | **Two-finger zoom** (with the Settings toggle, off by default) | Quicker than buttons when gloves allow; the toggle covers rugged phones whose touch misreads in rain | Medium: it must not turn a pinch into a tap that adds a point |
| 5 | **One installer per device** (`bv5200`, `active8`, `armor30` beside `bv9800`; keep `standard` for any other phone) | The same phones are in the field; an installer refuses the wrong phone | Small–medium |
| 6 | **Centre lock** (double-tap the follow / Centre button keeps the map on the GPS fix while zooming) | Useful when walking to a point; ShpPointCap already has follow and pan modes, so this may be a small addition to follow mode | Small |
| 7 | **Frame-budget fix and raster-refusal fix** | Only if #1 is done: they are bugs in the drawing path that #1 brings over | Comes with #1 |
| 8 | **GestureDriver instrumentation** for phone tests | Lets pinch and zoom be tested on the phones over adb | Small, test-only |

### Not proposed

- **Three-mode navigation, routing, the compass dial, "Adjust bearing" and helicopter flight plans**:
  these are navigation only, and ShpPointCap does not navigate.
- **Map rotation (course-up, compass-up)**: the collector is north-up. The rotation fix only matters if
  rotation is added, and for marking points north-up is the safer default.
- **DEM, optional**:
  - It would be useful in one way: writing a **ground elevation attribute** (`Z_DEM`) on each collected
    point. GPS altitude on these phones is often off by 10–30 m, while the 25 m DEM is within a few metres
    on open ground.
  - It would not help with drawing, collecting or navigating.
  - If elevation is not recorded in your forms, skip it.
  - If it is, it is a small port (`DemElevation` plus the DEM file) once #1 brings the reader over.

## Suggested order in ShpPointCap

1. #1 and #2 together, tested on the BV5200 with the basemap file.
2. #3, then #4, then #6.
3. #5 when installers are next rebuilt.
4. DEM only if you decide you want the `Z_DEM` attribute.
