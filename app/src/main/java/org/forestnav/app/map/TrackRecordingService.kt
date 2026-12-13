package org.forestnav.app.map

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import org.forestnav.app.MapActivity
import org.gcap.core.nav.TrackJournal
import java.io.File

/**
 * Feeds [TrackSession] from its own GPS listener so recording does not depend on the map
 * screen being alive. Everything it starts, [onDestroy] ends, whichever way it stopped.
 */
class TrackRecordingService : Service() {
    private var locationManager: LocationManager? = null
    private var locationListener: LocationListener? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must be up within seconds of startForegroundService, so before anything else.
        val shown = runCatching { startAsForeground(createNotification(0, "Recording a track")) }.isSuccess

        if (intent?.action == ACTION_STOP) {
            // nothing is thrown away: the journal stays and the next start offers the track back
            TrackSession.endKeepingJournal()
            stopSelf()
            return START_NOT_STICKY
        }

        if (TrackSession.recorder == null) {
            // restarted by the system after the process was killed
            val resumed = runCatching {
                TrackSession.resume(TrackJournal(journalFile(this)), SystemClock.elapsedRealtime())
            }.getOrNull()
            if (resumed == null) {
                Log.i(TAG, "restarted with nothing to resume; stopping")
                stopSelf()
                return START_NOT_STICKY
            }
            Log.i(TAG, "resumed recording from journal: ${resumed.count} points")
        }
        if (!shown) {
            // recent Android can refuse a foreground start from the background; nothing recorded so far is lost
            Log.w(TAG, "could not go foreground; ending, journal kept")
            TrackSession.endKeepingJournal()
            stopSelf()
            return START_NOT_STICKY
        }

        TrackSession.onKept = { count -> updateNotification(count) }
        startLocationUpdates()
        updateNotification(TrackSession.recorder?.count ?: 0)
        return START_STICKY
    }

    override fun onDestroy() {
        stopLocationUpdates()
        TrackSession.onKept = null
        runCatching {
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE)
            else @Suppress("DEPRECATION") stopForeground(true)
        }
        runCatching {
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
        }
        super.onDestroy()
    }

    private fun startAsForeground(n: Notification) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
    }

    private fun startLocationUpdates() {
        if (locationListener != null) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        locationManager = lm
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                // same clock as the screen's listener, so a fix both hear is counted once
                TrackSession.feed(
                    location.latitude, location.longitude,
                    location.elapsedRealtimeNanos / 1_000_000L,
                )
            }

            @Deprecated("Required on API < 29; the platform no longer calls it.")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        locationListener = listener
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 1f, listener)
        } catch (e: SecurityException) {
            Log.w(TAG, "no location permission", e)
            locationListener = null
        }
    }

    private fun stopLocationUpdates() {
        val l = locationListener ?: return
        runCatching { locationManager?.removeUpdates(l) }
        locationListener = null
        locationManager = null
    }

    private fun updateNotification(count: Int) {
        runCatching {
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .notify(NOTIFICATION_ID, createNotification(count, "Recording a track"))
        }
    }

    private fun createNotification(count: Int, title: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MapActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, TrackRecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText("$count point(s) kept. Tap to open the map.")
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, "Stop recording", stop)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Track Recording", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Shown while a track is being recorded"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "TrackRecordingService"
        private const val CHANNEL_ID = "TrackRecordingChannel"
        private const val NOTIFICATION_ID = 1
        const val ACTION_STOP = "org.forestnav.app.STOP_RECORDING"

        /** Where the recording is journalled: private to the app, never the shared project folder. */
        fun journalFile(context: Context): File = File(context.filesDir, "track_recovery.log")
    }
}
