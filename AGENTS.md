# AGENTS.md

Forest Navigator — Android app for forestry field navigation. Kotlin, two Gradle modules.

## Commands

```bash
# full check (the order that matters: core first, it is where the logic lives)
./gradlew :gcap-core:test :app:testArmor30DebugUnitTest :app:assembleArmor30Debug

# one test class — the fastest useful loop (~4s)
./gradlew :gcap-core:test --tests "org.gcap.core.nav.TransitTransitionTest"

# failure detail (gradle output is terse; the XML has the messages)
python3 -c "import xml.etree.ElementTree as ET; \
r=ET.parse('gcap-core/build/test-results/test/TEST-<FQCN>.xml').getroot(); \
print(r.get('tests'),'tests',r.get('failures'),'failures'); \
[print('FAIL',t.get('name'),(t.find('failure').get('message') or '')[:200]) \
 for t in r.iter('testcase') if t.find('failure') is not None]"
```

## Traps

**The two modules use different JUnit versions.** `:gcap-core` is JUnit 5
(`useJUnitPlatform()`, `org.junit.jupiter.*`). `:app` is JUnit 4 (`org.junit.*`).
Writing jupiter imports into an `:app` test fails to compile. Copy the imports from a
sibling test in the same module, never across modules.

**`FlightPlan` has three builders and only one is current.** `buildFromFlownLines`
(pipeline: join → fillet → heal → blend the real `flight_path`) is what the app calls.
`buildTraced` (A\* routing) and `buildByRule` are **superseded** — they were rejected
because they cut across ground the pilot avoided. `build(calls)` is the straight-line
fallback when `flight_path.shp` is missing. Read top-down you will hit the dead A\*
version first; don't wire it.

**One installer per device.** The app has four flavours, one per field device, each with `minSdk` and
`targetSdk` equal to that device's Android version so an installer is refused on the wrong phone:
`bv9800` (Android 9), `bv5200` (12), `active8` (13), `armor30` (15). Task names follow:
`assembleBv5200Debug`, `testActive8DebugUnitTest`. The device name lives in
`app/src/<flavour>/java/org/forestnav/app/map/DeviceFlavor.kt`, not in `BuildConfig`: enabling `BuildConfig`
makes Gradle run javac, which needs `jlink`, and this machine's JDK 21 has none. For the same reason
`compileSdk` stays 34 (35 needs `jlink` too); `targetSdk` 35 builds fine against it.

**Release builds sign only with a keystore set outside the repo.** `app/build.gradle.kts` reads
`FORESTNAV_KEYSTORE`, `FORESTNAV_KEY_ALIAS`, `FORESTNAV_STORE_PASSWORD` and `FORESTNAV_KEY_PASSWORD`
from `~/.gradle/gradle.properties`; without them a release APK is unsigned. Debug APKs install fine.

## Constraints

**No `INTERNET` permission.** The manifest declares only `ACCESS_FINE_LOCATION` and
`ACCESS_COARSE_LOCATION`. This is deliberate — the app must work with no signal. All map
data is read from the device via SAF. Do not add a network dependency or permission
without the user asking.

**Emulator layer loading needs a manual folder pick.** The SAF picker does not open
automatically on the headless emulator; the known workaround is drawer → Downloads →
SELECT. This is why "verified on emulator" claims in the design doc often stop at "picker
lists the points" rather than "layers drawn". Recorded in
`docs/NAVIGATION_REQUIREMENTS.md` (~line 697).

**Real-data tests write outside the repo.** Many test classes read the survey layers and
several write shapefiles to `~/ForestNavigator/flight_plan_export`. They skip themselves via
`Assumptions.assumeTrue` when the data is absent. Every path comes from the test-side `RealData`
object (one per module), never a literal: `FORNAV_ROOT` (default `~/ForestNavigator`),
`FORNAV_DATA` (default `$FORNAV_ROOT/FOR_NAV`), `FORNAV_EXPORT`, `FORNAV_BASEMAP`.
`:gcap-core` tests are configured for a 3 GB heap because of them — leave that alone.

## Where things live

- `gcap-core` — all navigation logic, pure Kotlin/JVM, unit-testable without a device.
  Button layout lives here too (`nav/MainGrid.kt`), deliberately, so the grid is testable.
- `app` — Android layer. `MapActivity` is the single activity and holds essentially
  everything: grid, map canvas, GPS, navigation, flight plan, network building.
- `docs/NAVIGATION_REQUIREMENTS.md` — the design document. Sections 9 (built and tested),
  10 (staged build order) and 11 (open questions) are the ones to read.

Java 21 toolchain for `:gcap-core`, JVM target 17 for `:app`.

## Sources of truth, and which ones lie

`MainGrid.kt` is authoritative for the grid: cell IDs, button IDs and labels. The user's
design lives in `forest_navigator_ODS.ods`, `settings_1.ods` and `layer_settings.ods`, and
they refer to cells by ID (`C1`, `A21`, `B3`). **Those ODS files lag the code** — they
contain no reference to `FLIGHT`, `Flight Path`, `on_air` or `on_ground`, so the air-mode
work is code-only. Treat the ODS as design *intent* and `MainGrid.kt` as current state.

The design doc is stale on numbers: section 9 claims "58 tests, 0 failures" when the
suite is far larger. Trust the executable source over any prose count.

To read an ODS (they are zips):

```bash
unzip -p forest_navigator_ODS.ods content.xml | grep -oP '<text:p[^>]*>.{0,80}Record track'
```

Text is split across XML runs, so a plain `grep` for a multi-word value can miss it
entirely. Verify a lookup actually returns before concluding a value is absent.

## Licence and third-party material

MIT (`LICENSE`); dependencies and data sources are listed in `THIRD_PARTY_NOTICES.md` — update it
when a dependency is added. No map, imagery or survey data goes into the repository: the Google
orthophoto test (`RealJpegRasterTest`) keeps its reference PNG in the survey folder for that reason.
Build outputs, APKs, `local.properties` and `graphify-out/` are git-ignored.

## Conventions

- No comments unless asked. Comments that exist carry *why*, not *what*.
- Real-data behaviour belongs in a `*RealDataTest` that prints its measurements to
  stdout; `testLogging { showStandardStreams = true }` makes them visible.
- Prefer fixing a model over tuning a threshold — three separate threshold sweeps in this
  repo each looked like progress and each was a symptom of a wrong assumption.
## Recently Solved
- 2026-12-13 16:58 Two map modes, as in ShpPointCap (the user's request). GPS-centred (Centre me, the default): the map follows the fix, a one-finger drag does not move it, a two-finger zoom scales about the middle (what the old double-press Centre lock did). Pan mode (Pan): a one-finger drag moves the map, a two-finger zoom scales about the fingers, and following stops until Centre me. Go to / a revealed MOB stays put the same way until Pan or Centre me. The double-press Centre lock, its "Centre LOCKED" label and amber face are GONE (Centre me is one press now). On/off by the icon's colour: Centre me's dot red in the GPS-centred mode (`centreOn()`, `ic_locate_me_on.xml`), Pan's hand red while Pan mode is on (`panOn()`, `ic_pan_hand_on.xml`). `panMode` drives `MapCanvasView.centreLocked = !panMode`. Installed and compiled on the Armor 30, Active 8 and BV5200; on the Active 8: map opens with a red dot, a one-finger drag does not move it, Pan → red hand + toast and a drag pans, Centre me → red dot, black hand, map back on the fix; Close map → both icons plain. Two-finger zoom in each mode NOT checked on a phone. docs/CHANGES-2026-12-06.md still describes the old lock.
- Verified builds and tests pass (assembleDebug, testAndroid9DebugUnitTest)
- CRS handling confirmed for all UTM zones 7-11
- Referenced as the reference implementation for ShpPointCap/GCapAndroid CRS porting

## Build Reminder
Whenever source code is modified to solve a bug or add a feature, remind the user if the installer/APK needs to be rebuilt and update the 'Latest Build' timestamp in AGENTS.md.

## Latest Build
- app-armor30-debug.apk / app-active8-debug.apk / app-bv5200-debug.apk / app-bv9800-debug.apk: 2026-12-13 16:58 (14–15 MB) — GPS-centred / Pan modes with red dot / red hand; installed and compiled (`cmd package compile -m speed-profile`) on the Armor 30, Active 8 and BV5200; copies `ForestNavigator-<phone>-20261213-1658.apk` in both installer folders; the 14:46 builds are in `release/archive/…-before-icon-states-20261213-1446.apk` and each installer folder's `previous/`, the never-installed 16:56 ones in `release/archive/…-before-pan-mode-20261213-1656.apk`
- app-android12-release.apk / app-android9-release.apk: 2026-10-28 16:53 (5.1 MB, old)

## Build & Installer Freshness Rules
- **Post-Edit Check:** After modifying any source code file (`.py`, `.kt`, `.java`, `.js`, `.html`, `.css`, Gradle, or config), check the modification timestamp of the newest installer/package in the project (`.apk`, `.deb`, `.AppImage`, `.whl`, or `install*.sh`).
- **Flag Stale Builds:** If any edited source file is newer than the latest installer, warn the user immediately at the end of your response and offer to rebuild the package.
- **Keep Only One Active Build:** When rebuilding an installer, move older builds into an `archive/` subfolder so only the newest installer stays in `dist/`, `release/`, or `build/outputs/`.
- **Log Latest Build:** Update the status line below whenever a new installer is built or a major issue is solved:
  - **Latest Solved Issue:** 2026-12-13 16:58: GPS-centred mode (Centre me) and Pan mode (Pan) as in ShpPointCap, the double-press Centre lock removed, red dot / red hand show the mode (on all three phones). Before that, 2026-12-13: Layer settings lists layers in drawing order, top first (was alphabetical); every dialog outside Settings / Layer settings colours its commands as buttons (`DialogLook` / `StyledBuilder`); main toolbar starts share a cell with their stops; compass bearing fix (`CompassMath`). Commits 4f8ff2d, 461ada6 on `test-cli-workflows`; published as a cleaned copy to GitHub main (cf30796, 9e75322), which has its own history. Before that: Lower Mainland basemap and DEM (2026-12-06 evening): a 5 m MTB-topo GeoTIFF rendered from OSM and NRCan MRDEM by `tools/basemap/build_basemap.sh`, with internal overviews the app now uses; basemap reader and drawing fixes (only the tiles under the window are decoded, the basemap is redrawn after map start, it turns with a course-up or compass-up map). Earlier the same day: device installers, two-finger zoom, centre lock, finer zoom steps, DEM ground heights, and the device-test fixes. See `docs/CHANGES-2026-12-06.md`.
  - **Latest Installer File & Timestamp:** debug APKs `release/app-bv9800-debug.apk`, `app-bv5200-debug.apk`, `app-active8-debug.apk`, `app-armor30-debug.apk`, built 2026-12-13 16:58 (GPS-centred / Pan modes, red Centre-me dot / Pan hand; copies `ForestNavigator-<device>-20261213-1658.apk` in both installer folders; older builds in `release/archive/` and each folder's `previous/`), installed and compiled on the Armor 30, Active 8 and BV5200. The 14:46 build was installed on the Armor 30 Pro, Active 8 Pro and BV5200 (PIN-locked, not looked at), starts on all; BV9800 not installed. The previous build, 2026-12-06 16:49 (uncommitted work at build time: device-test fixes plus basemap overviews and drawing fixes). Installed on the BV5200, Active 8 Pro and Armor 30 Pro, each with `lower_mainland_mtb_5m.tif` and `lower_mainland_dem_25m.tif` in `Documents/FOR_NAV`; the BV9800 build is untested. Release signing needs the keystore passwords.
