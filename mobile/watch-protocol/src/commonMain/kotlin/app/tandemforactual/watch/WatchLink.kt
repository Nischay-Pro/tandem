package app.tandemforactual.watch

/** The phone's end of the watch connection; [publish] with null clears what the watch shows. */
interface WatchLink {
    suspend fun publish(summary: WatchSummary?)
}
