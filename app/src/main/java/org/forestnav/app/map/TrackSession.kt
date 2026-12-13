package org.forestnav.app.map

import org.gcap.core.nav.TrackJournal
import org.gcap.core.nav.Utm

/**
 * Owned by the process, not the screen: the map screen can be destroyed while the phone is
 * locked, and a recording held by it used to die with it. Every kept fix also goes to the
 * [TrackJournal], so a killed process loses nothing.
 */
object TrackSession {

    enum class State {
        /** A journal on disk may still hold a recording to recover. */
        IDLE,
        RECORDING,
        /** Stopped and waiting to be saved or discarded; the journal stays until then. */
        PENDING,
    }

    @Volatile var state: State = State.IDLE
        private set

    @Volatile var recorder: TrackRecorder? = null
        private set

    @Volatile var layer: String = "tracks"
        private set

    private var journal: TrackJournal? = null
    private var guard = FixGuard()
    private var zone: Int = Utm.ASSUMED_ZONE
    private var southern: Boolean = false

    @Volatile var onKept: ((count: Int) -> Unit)? = null

    /**
     * The screen's listener for each kept position, so the track can be drawn as it grows. Separate from [onKept]
     * (the service's notification) and not cleared by [reset], because it belongs to the screen, not to a recording.
     */
    @Volatile var onPoint: ((e: Double, n: Double) -> Unit)? = null

    val isRecording: Boolean get() = state == State.RECORDING && recorder?.recording == true

    /** False when the journal could not be written (storage full): the recording runs, but a kill would lose it. */
    @Volatile var journalWorking: Boolean = true
        private set

    fun reset() {
        state = State.IDLE
        recorder = null
        journal = null
        guard = FixGuard()
        onKept = null
        journalWorking = true
    }

    /** The journal is started before the seed point is taken, so even that point is protected. */
    fun start(
        journal: TrackJournal,
        layer: String,
        zone: Int,
        southern: Boolean,
        intervalSec: Int,
        minDistanceM: Double,
        maxJumpM: Double,
        seedE: Double,
        seedN: Double,
        nowElapsedMs: Long,
        nowWallMs: Long = System.currentTimeMillis(),
    ): TrackRecorder {
        this.journal = journal
        this.layer = layer
        this.zone = zone
        this.southern = southern
        guard = FixGuard()
        journalWorking = runCatching {
            journal.begin(
                TrackJournal.Header(layer, zone, southern, nowWallMs, intervalSec, minDistanceM, maxJumpM),
            )
        }.isSuccess
        val r = buildRecorder(intervalSec, minDistanceM, maxJumpM)
        r.start()
        r.addFix(seedE, seedN, nowElapsedMs)
        guard.accept(nowElapsedMs)
        recorder = r
        state = State.RECORDING
        return r
    }

    fun resume(journal: TrackJournal, nowElapsedMs: Long): TrackRecorder? {
        val rec = journal.read() ?: return null
        if (rec.points.isEmpty()) return null
        val h = rec.header
        this.journal = journal
        this.layer = h.layer
        this.zone = h.zone
        this.southern = h.southern
        journalWorking = true
        guard = FixGuard()
        val r = buildRecorder(h.intervalSec, h.minDistanceM, h.maxJumpM)
        r.restore(rec.points, recording = true, nowElapsedMs = nowElapsedMs)
        recorder = r
        state = State.RECORDING
        return r
    }

    fun recoveredRecorder(rec: TrackJournal.Recovered): TrackRecorder {
        val h = rec.header
        val r = TrackRecorder(h.intervalSec, h.minDistanceM, h.maxJumpM, h.zone, h.southern)
        r.restore(rec.points, recording = false, nowElapsedMs = Long.MAX_VALUE)
        return r
    }

    /** Both the screen's and the service's listener call this; a reading already seen is ignored without counting as skipped. */
    fun feed(lat: Double, lon: Double, elapsedMs: Long): Boolean {
        val r = recorder ?: return false
        if (state != State.RECORDING) return false
        if (!guard.accept(elapsedMs)) return false
        val (e, n) = Utm.wgs84ToUtmZone(lat, lon, zone)
        val kept = r.addFix(e, n, elapsedMs)
        if (kept) {
            onKept?.invoke(r.count)
            r.lastPoint()?.let { onPoint?.invoke(it[0], it[1]) }
        }
        return kept
    }

    fun adoptRecovered(journal: TrackJournal, rec: TrackJournal.Recovered): TrackRecorder {
        this.journal = journal
        this.layer = rec.header.layer
        this.zone = rec.header.zone
        this.southern = rec.header.southern
        val r = recoveredRecorder(rec)
        recorder = r
        state = State.PENDING
        return r
    }

    fun stopForDecision(): TrackRecorder? {
        val r = recorder ?: return null
        r.stop()
        state = State.PENDING
        return r
    }

    fun finish(deleteJournal: Boolean) {
        recorder?.stop()
        if (deleteJournal) journal?.clear()
        recorder = null
        journal = null
        state = State.IDLE
    }

    /** For endings nobody decided (the notification's Stop, the app closing): the next start offers the track back. */
    fun endKeepingJournal() {
        recorder?.stop()
        recorder = null
        journal = null
        state = State.IDLE
    }

    private fun buildRecorder(intervalSec: Int, minDistanceM: Double, maxJumpM: Double): TrackRecorder {
        val j = journal
        return TrackRecorder(
            intervalSec, minDistanceM, maxJumpM, zone, southern,
            onKept = { e, n, atMs, wallMs ->
                // a full disk must not stop the recording itself
                runCatching { j?.append(TrackJournal.Point(e, n, atMs, wallMs)) }
            },
        )
    }
}
