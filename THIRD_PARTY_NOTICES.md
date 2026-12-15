# Third-party notices

Forest Navigator's own code is under the MIT licence (see `LICENSE`). It uses the components
below, each under its own licence.

## Shipped in the app

| Component | Version | Licence |
|---|---|---|
| Kotlin standard library | 2.0.20 | Apache License 2.0 |
| AndroidX core-ktx | 1.13.1 | Apache License 2.0 |
| AndroidX appcompat | 1.7.0 | Apache License 2.0 |
| AndroidX documentfile | 1.0.1 | Apache License 2.0 |
| Material Components for Android | 1.12.0 | Apache License 2.0 |
| org.json (JSON-java) | 20231013 (core), 20240303 (app) | Public domain |

## Build and test only (not shipped)

| Component | Version | Licence |
|---|---|---|
| Gradle and its wrapper | 8.9 | Apache License 2.0 |
| Android Gradle Plugin | 8.5.2 | Apache License 2.0 |
| JUnit 4 (`:app` tests) | 4.13.2 | Eclipse Public License 1.0 |
| JUnit 5 Jupiter (`:gcap-core` tests) | 5.10.2 | Eclipse Public License 2.0 |

## Basemap tools (`tools/basemap/`, run on a computer, not part of the app)

The scripts call these tools; none of them is included in this repository.

| Tool | Licence |
|---|---|
| GDAL / OGR (with Python bindings) | MIT |
| QGIS Python API (`render.py`) | GNU GPL v2 or later |
| shapely | BSD 3-Clause |
| NumPy, SciPy | BSD 3-Clause |

## Map data

No map or survey data is included in this repository. The basemap the tools build uses:

- **OpenStreetMap**: © OpenStreetMap contributors, available under the Open Database Licence
  (ODbL) 1.0. A map image rendered from it must credit "© OpenStreetMap contributors".
- **Natural Resources Canada, Medium Resolution Digital Elevation Model (MRDEM)**: contains
  information licensed under the Open Government Licence – Canada.

The survey layers the app opens and the real-data tests read (`FORNAV_DATA`) are supplied by
the user and are not distributed with the project.
