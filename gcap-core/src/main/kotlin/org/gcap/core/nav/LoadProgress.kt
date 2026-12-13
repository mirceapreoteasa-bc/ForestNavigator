package org.gcap.core.nav

/**
 * The "Loading… 3/5" count for the first load of a map. Main thread only.
 *
 * Every layer counts when it is finished, whatever happened to it: drawn, skipped because it could not be
 * read, or failed. Counting only the successes left the label stuck at 3/5 for the rest of the session.
 * A load that is replaced by a newer one never finishes, so [abandon] clears its label.
 */
class LoadProgress {
    private var seq = NONE
    private var total = 0
    private var done = 0

    sealed class Update {
        /** Show this text. */
        class Show(val text: String) : Update()
        /** Everything has finished: take the label down. */
        object Finished : Update()
        /** Not the load being shown; leave the label alone. */
        object Ignore : Update()
    }

    val active: Boolean get() = seq != NONE

    fun begin(seq: Long, total: Int) {
        this.seq = seq
        this.total = total
        this.done = 0
    }

    fun layerFinished(forSeq: Long): Update {
        if (seq == NONE || forSeq != seq) return Update.Ignore
        done++
        if (done >= total) {
            seq = NONE
            return Update.Finished
        }
        return Update.Show("Loading… $done/$total")
    }

    /** True when the load being counted is not [newSeq], i.e. the label belongs to a load that has been replaced. */
    fun supersededBy(newSeq: Long): Boolean = seq != NONE && seq != newSeq

    fun abandon() {
        seq = NONE
    }

    private companion object {
        const val NONE = -1L
    }
}
