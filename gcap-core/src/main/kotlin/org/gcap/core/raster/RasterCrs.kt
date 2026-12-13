package org.gcap.core.raster

import org.gcap.core.nav.Utm

/**
 * Archive CRS classification for raster basemaps.
 *
 * Only Web Mercator (EPSG:3857) and matching UTM zones are supported as basemaps;
 * everything else is skipped.
 */
enum class RasterCrs {
    WEB_MERCATOR,
    UTM_MATCH,
    UTM_MISMATCH,
    UNKNOWN;

    companion object {
        /** Supported image formats for raster tiles. */
        private val IMAGE_FORMATS = setOf("png", "jpg", "jpeg", "webp", "tif", "tiff", "geotiff", "")

        fun classify(
            format: String,
            metadata: Map<String, String>,
            prjText: String?,
            workingZone: Int,
        ): RasterCrs {
            val fmt = format.trim().lowercase()

            // Vector archives are not raster basemaps.
            if (fmt == "pbf" || fmt == "mvt" || fmt == "vector") return UNKNOWN

            // UTM zone declared by a sidecar/archive.
            val declaredZone = extractUtmZone(metadata, prjText)
            if (declaredZone != null) {
                if (declaredZone != workingZone) {
                    return UTM_MISMATCH
                }
                // Zone matches working zone → check if UTM
                val srsBlob = buildString {
                    append(metadata["srs"] ?: "")
                    append(' ')
                    append(metadata["coordinate_system"] ?: "")
                    append(' ')
                    append(metadata["crs"] ?: "")
                    append(' ')
                    append(metadata["coordinate-system"] ?: "")
                    append(' ')
                    append(prjText ?: "")
                }.lowercase()
                val utmSignals = listOf("utm", "transverse mercator", "326", "327", "269")
                val isUtm = utmSignals.any { srsBlob.contains(it) }
                if (isUtm) {
                    return UTM_MATCH
                }
            }

            // Spherical Mercator / EPSG:3857 signals.
            val srsBlob = buildString {
                append(metadata["srs"] ?: "")
                append(' ')
                append(metadata["coordinate_system"] ?: "")
                append(' ')
                append(metadata["crs"] ?: "")
                append(' ')
                append(metadata["coordinate-system"] ?: "")
                append(' ')
                append(prjText ?: "")
                append(' ')
                append(metadata["bounds"] ?: "")
            }.lowercase()

            val mercatorSignals = listOf(
                "spherical mercator",
                "web mercator",
                "mercator_auxiliary_sphere",
                "epsg:3857",
                "epsg 3857",
                "epsg:900913",
                "900913",
                "3857",
            )
            val isMercator = mercatorSignals.any { srsBlob.contains(it) }

            if (isMercator && (fmt.isBlank() || fmt in IMAGE_FORMATS)) {
                return WEB_MERCATOR
            }
            return UNKNOWN
        }

        fun isSupported(crs: RasterCrs): Boolean = crs == WEB_MERCATOR || crs == UTM_MATCH

        private fun extractUtmZone(metadata: Map<String, String>, prjText: String?): Int? {
            for (key in listOf("utm_zone", "zone", "utmZone", "working_zone")) {
                val v = metadata[key]
                val n = v?.trim()?.toIntOrNull()
                if (n != null) return n
            }
            for (key in listOf("srs", "crs", "coordinate_system", "coordinate-system")) {
                val v = metadata[key]
                val z = zoneFromEpsgString(v)
                if (z != null) return z
            }
            val z = zoneFromEpsgString(prjText)
            if (z != null) return z
            val z2 = zoneFromPrj(prjText)
            if (z2 != null) return z2
            return null
        }

        private fun zoneFromEpsgString(s: String?): Int? {
            if (s == null) return null
            var m = Regex("EPSG\\s*[: ]?\\s*32[67](\\d{2})", RegexOption.IGNORE_CASE).find(s)
            if (m != null) return m.groupValues[1].toIntOrNull()?.let { if (it == 0) null else it }
            m = Regex("EPSG\\s*[: ]?\\s*269(\\d{2})", RegexOption.IGNORE_CASE).find(s)
            if (m != null) return m.groupValues[1].toIntOrNull()?.let { if (it == 0) null else it }
            return null
        }

        private fun zoneFromPrj(s: String?): Int? {
            if (s == null) return null
            val m = Regex("(?i)utm[^0-9]*zone[^0-9]*(\\d+)").find(s)
            if (m != null) return m.groupValues[1].toIntOrNull()
            val m2 = Regex("(?i)zone[^0-9]*(\\d+)").find(s)
            if (m2 != null) return m2.groupValues[1].toIntOrNull()
            return null
        }
    }
}