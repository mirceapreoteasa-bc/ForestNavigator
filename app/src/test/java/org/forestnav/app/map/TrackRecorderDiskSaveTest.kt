package org.forestnav.app.map

import org.gcap.core.nav.Utm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TrackRecorderDiskSaveTest {
    
    private fun rec(
        intervalSec: Int = 10, minDistanceM: Double = 5.0, maxJumpM: Double = 1000.0,
    ) = TrackRecorder(intervalSec, minDistanceM, maxJumpM, Utm.ASSUMED_ZONE)

    private fun feed(r: TrackRecorder, vararg pts: Triple<Double, Double, Long>) {
        for ((e, n, t) in pts) r.addFix(e, n, t)
    }

    @Test
    fun testSaveToDiskCreatesFile() {
        val recorder = rec()
        recorder.start()
        // Add some test data
        feed(recorder, Triple(500000.0, 4500000.0, 0L), Triple(500010.0, 4500010.0, 10000L))
        recorder.stop()

        val tempFilePath = "/tmp/test_track.txt"
        try {
            val saveResult = TrackRecorder.saveToDisk(recorder, tempFilePath)
            assertTrue(saveResult)
            
            // Verify file was created
            val file = File(tempFilePath)
            assertTrue(file.exists())
            
            // Verify file is not empty
            assertTrue(file.length() > 0)
        } finally {
            // Cleanup
            TrackRecorder.cleanupTempFile(tempFilePath)
        }
    }

    @Test
    fun testSaveToDiskWithEmptyRecorder() {
        val recorder = rec()
        recorder.start()
        recorder.stop()

        val tempFilePath = "/tmp/empty_track.txt"
        try {
            val saveResult = TrackRecorder.saveToDisk(recorder, tempFilePath)
            assertTrue(saveResult)
            
            // Verify file was created but is empty (no points)
            val file = File(tempFilePath)
            assertTrue(file.exists())
        } finally {
            // Cleanup
            TrackRecorder.cleanupTempFile(tempFilePath)
        }
    }

    @Test
    fun testSaveAndLoadRoundTrip() {
        val recorder = rec()
        recorder.start()
        feed(recorder, Triple(500000.0, 4500000.0, 0L), Triple(500010.0, 4500010.0, 10000L))
        recorder.stop()

        val tempFilePath = "/tmp/roundtrip_track.txt"
        try {
            // Save
            val saveResult = TrackRecorder.saveToDisk(recorder, tempFilePath)
            assertTrue(saveResult)

            // Load into new recorder
            val newRecorder = rec()
            val loadResult = TrackRecorder.loadFromDisk(newRecorder, tempFilePath)
            assertTrue(loadResult)
            
            // Verify loaded data matches original
            assertEquals(recorder.count, newRecorder.count)
            assertEquals(recorder.points.size, newRecorder.points.size)
        } finally {
            // Cleanup
            TrackRecorder.cleanupTempFile(tempFilePath)
        }
    }

    @Test
    fun testCleanupTempFile() {
        val tempFilePath = "/tmp/nonexistent_file.txt"
        val result = TrackRecorder.cleanupTempFile(tempFilePath)
        assertTrue(result) // Should not fail on non-existent file
        
        val tempFile = File("/tmp/test_cleanup.txt")
        tempFile.writeText("test content")
        assertTrue("Test file should exist", tempFile.exists())
        
        val cleanupResult = TrackRecorder.cleanupTempFile(tempFile.absolutePath)
        assertFalse("Test file should be deleted after cleanup", tempFile.exists())
        assertTrue(cleanupResult)
    }
}