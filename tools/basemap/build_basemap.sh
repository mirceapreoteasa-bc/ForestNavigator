#!/bin/bash
# Builds the Lower Mainland MTB-topo basemap and DEM for the app, from OpenStreetMap and NRCan's MRDEM-30.
#
#   tools/basemap/build_basemap.sh [WORK_DIR]
#
# Needs GDAL (with Python bindings), QGIS 3.34+ Python, shapely and numpy. Downloads about 1.3 GB the first time
# (the BC OSM extract, and the part of MRDEM under the area read over HTTP); later runs reuse them, so delete
# british-columbia-latest.osm.pbf to pick up newer OSM. Takes about 25 minutes on 32 cores.
#
# Output in WORK_DIR, to copy into the phone's map folder:
#   lower_mainland_mtb_5m.tif + .prj   the basemap: 5 m, JPEG, 256 px tiles, overviews down to 320 m
#   lower_mainland_dem_25m.tif + .prj  ground heights for the app's DEM readouts, whole metres
# Map data (c) OpenStreetMap contributors (ODbL); elevation: Natural Resources Canada, MRDEM (Open Government Licence).
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
WORK=${1:-$HOME/ForestNavigator/basemap_build}
mkdir -p "$WORK"; cd "$WORK"

# The area: the union of roads, access, trails and grid in FOR_NAV, rounded out to the kilometre. The DEM and the
# render frame are 5 km wider so hillshade and labels at the edge have ground to work from.
E0=362000; N0=5427000; E1=561000; N1=5564000
PX=5; TILE=4000

[ -f british-columbia-latest.osm.pbf ] ||
  curl -fSL -o british-columbia-latest.osm.pbf https://download.geofabrik.de/north-america/canada/british-columbia-latest.osm.pbf

if [ ! -f dem_utm10_25m.tif ]; then
  GDAL_DISABLE_READDIR_ON_OPEN=EMPTY_DIR GDAL_HTTP_MULTIRANGE=YES gdalwarp -q -t_srs EPSG:26910 \
    -te $((E0-2000)) $((N0-2000)) $((E1+2000)) $((N1+2000)) -tr 25 25 -r bilinear -srcnodata -32767 -dstnodata -32767 \
    -ot Float32 -co TILED=YES -co COMPRESS=DEFLATE -co PREDICTOR=3 -wo NUM_THREADS=ALL_CPUS -multi \
    /vsicurl/https://canelevation-dem.s3.ca-central-1.amazonaws.com/mrdem-30/mrdem-30-dtm.tif dem_utm10_25m.tif
fi

if [ ! -f osm_lm.gpkg ]; then
  OSM_CONFIG_FILE="$HERE/osmconf.ini" OSM_MAX_TMPFILE_SIZE=4000 ogr2ogr -f GPKG osm_lm.gpkg british-columbia-latest.osm.pbf \
    -spat -125.01 48.93 -122.07 50.27 -t_srs EPSG:26910 -lco SPATIAL_INDEX=YES -gt 65536 points lines multipolygons
fi

# terrain: hillshade from a 10 m resample (smoother than the 25 m cells), contours on land only (the sea floor
# made the contour file 900 MB)
[ -f dem_10m.tif ] || gdalwarp -q -tr 10 10 -r cubicspline -co TILED=YES -co COMPRESS=DEFLATE -co PREDICTOR=3 \
  -wo NUM_THREADS=ALL_CPUS dem_utm10_25m.tif dem_10m.tif
[ -f hillshade_10m.tif ] || gdaldem hillshade -q -multidirectional -z 1.6 -co TILED=YES -co COMPRESS=DEFLATE dem_10m.tif hillshade_10m.tif
if [ ! -f contours_20m.gpkg ]; then
  gdal_calc.py --quiet -A dem_utm10_25m.tif --calc="where(A>0.5,A,-32767)" --NoDataValue=-32767 --type=Float32 \
    --co=COMPRESS=DEFLATE --co=TILED=YES --outfile=dem_land.tif
  gdal_contour -q -a ele -i 20 -f GPKG dem_land.tif contours_20m.gpkg
fi
# OSM regional extracts carry no sea polygons: they are built from the coastline
[ -f sea.gpkg ] || python3 -P "$HERE/sea.py"
# towns are a plain street map; the hills, forests and parks (in towns too) get hillshade and contours
[ -f hillshade_topo.tif ] || python3 -P "$HERE/urban.py"
# about 7 minutes: the topo zone is one polygon with thousands of holes
[ -f contours_topo.gpkg ] || ogr2ogr -f GPKG contours_topo.gpkg contours_20m.gpkg contour -clipsrc topo.gpkg \
  -nlt MULTILINESTRING -nln contour

rm -rf tiles; mkdir tiles
for k in $(seq 0 7); do python3 -P "$HERE/render.py" . tiles $PX $TILE all 8 "$k" > /dev/null 2>&1 & done; wait
# a tile missing after the parallel pass is rendered again on its own (render.py skips the ones on disk)
WANT=$(( ( (E1-E0)/PX + TILE-1 ) / TILE * ( ( (N1-N0)/PX + TILE-1 ) / TILE ) ))
[ "$(ls tiles/t*.png | wc -l)" -eq "$WANT" ] || python3 -P "$HERE/render.py" . tiles $PX $TILE all 1 0 > /dev/null 2>&1
[ "$(ls tiles/t*.png | wc -l)" -eq "$WANT" ] || { echo "only $(ls tiles/t*.png | wc -l) of $WANT tiles rendered" >&2; exit 1; }

rm -f lm.vrt lower_mainland_mtb_5m.tif
gdalbuildvrt -q -a_srs EPSG:26910 lm.vrt tiles/t*.png
# YCbCr JPEG at 82: a third of the size of RGB JPEG; the phone decodes it with its own JPEG decoder
gdal_translate -q -b 1 -b 2 -b 3 -projwin $E0 $N1 $E1 $N0 -co TILED=YES -co BLOCKXSIZE=256 -co BLOCKYSIZE=256 \
  -co COMPRESS=JPEG -co JPEG_QUALITY=82 -co PHOTOMETRIC=YCBCR --config GDAL_NUM_THREADS ALL_CPUS lm.vrt lower_mainland_mtb_5m.tif
# the app reads the coarsest overview still as sharp as the screen, so zoomed out it reads kilobytes, not the file
gdaladdo -q -r average --config COMPRESS_OVERVIEW JPEG --config JPEG_QUALITY_OVERVIEW 82 --config PHOTOMETRIC_OVERVIEW YCBCR \
  --config INTERLEAVE_OVERVIEW PIXEL --config GDAL_TIFF_OVR_BLOCKSIZE 256 lower_mainland_mtb_5m.tif 2 4 8 16 32 64

rm -f lower_mainland_dem_25m.tif
gdal_translate -q -ot Int16 -a_nodata -32767 -co TILED=YES -co COMPRESS=DEFLATE -co PREDICTOR=2 -co ZLEVEL=9 \
  dem_utm10_25m.tif lower_mainland_dem_25m.tif

# the app tells the basemap's CRS from a .prj beside it, not from the GeoTIFF's own keys
PRJ='PROJCS["NAD_1983_UTM_Zone_10N",GEOGCS["GCS_North_American_1983",DATUM["D_North_American_1983",SPHEROID["GRS_1980",6378137.0,298.257222101]],PRIMEM["Greenwich",0.0],UNIT["Degree",0.0174532925199433]],PROJECTION["Transverse_Mercator"],PARAMETER["False_Easting",500000.0],PARAMETER["False_Northing",0.0],PARAMETER["Central_Meridian",-123.0],PARAMETER["Scale_Factor",0.9996],PARAMETER["Latitude_Of_Origin",0.0],UNIT["Meter",1.0]]'
echo "$PRJ" > lower_mainland_mtb_5m.prj
echo "$PRJ" > lower_mainland_dem_25m.prj
ls -l lower_mainland_mtb_5m.* lower_mainland_dem_25m.*
