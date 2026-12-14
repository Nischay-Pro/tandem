package app.tandemforactual.wear.tiles

import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.WatchStore
import app.tandemforactual.wear.link.SummaryPulls
import com.google.common.util.concurrent.ListenableFuture

private const val RESOURCES_VERSION = "1"

/** Draws a tile from the summary already on the watch, and asks the phone for a fresh one in the background when it's stale. */
abstract class SummaryTileService : TileService() {
    protected abstract fun layout(
        request: RequestBuilders.TileRequest,
        summary: WatchSummary?,
        linked: Boolean,
    ): LayoutElement

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val store = WatchStore.load(this)
        SummaryPulls.pullIfStale(this)
        val linked = store.linkStatus.value != LinkStatus.UNLINKED
        val tile =
            TileBuilders.Tile
                .Builder()
                .setResourcesVersion(RESOURCES_VERSION)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout(requestParams, store.summary.value, linked)))
                .build()
        return done(tile)
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        done(
            ResourceBuilders.Resources
                .Builder()
                .setVersion(RESOURCES_VERSION)
                .build(),
        )

    private fun <T : Any> done(value: T): ListenableFuture<T> =
        CallbackToFutureAdapter.getFuture { completer ->
            completer.set(value)
            "tile"
        }
}

class LeftToSpendTileService : SummaryTileService() {
    override fun layout(
        request: RequestBuilders.TileRequest,
        summary: WatchSummary?,
        linked: Boolean,
    ): LayoutElement = leftToSpendLayout(this, request.deviceConfiguration, summary, linked)
}

class NextBillTileService : SummaryTileService() {
    override fun layout(
        request: RequestBuilders.TileRequest,
        summary: WatchSummary?,
        linked: Boolean,
    ): LayoutElement = nextBillLayout(this, request.deviceConfiguration, summary, linked)
}
