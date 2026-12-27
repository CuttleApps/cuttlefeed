@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package io.github.shoalapps.blobfish.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.media3.common.MediaItem
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager.PreloadStatus
import androidx.media3.exoplayer.source.preload.TargetPreloadStatusControl
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import java.io.File

/** How videos are fetched: as sharp as the screen can show from the first second, and the next ones before you get to them. */
internal object VideoLoading {
    /** Android's Data Saver, turned on by you: the only thing that makes the app ask for smaller videos. */
    fun saving(context: Context) = context.getSystemService(ConnectivityManager::class.java).restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED

    /**
     * Players usually start small and work their way up. This one takes the connection for fast until
     * it has measured it, so it starts at the top and only steps down if the video would stop. One
     * for the whole app, so what it measured counts for the next video too.
     */
    private var measured: DefaultBandwidthMeter? = null
    fun meter(context: Context) = measured ?: DefaultBandwidthMeter.Builder(context.applicationContext).setInitialBitrateEstimate(200_000_000L).build().also { measured = it }

    /** Picks the largest size that this screen can show, whichever way it's held: anything beyond would only cost data. */
    fun sizes(context: Context) = DefaultTrackSelector(context, AdaptiveTrackSelection.Factory(1_000, 10_000, 10_000, .9f)).apply {
        if (saving(context)) parameters = buildUponParameters().setMaxVideoSize(Int.MAX_VALUE, 360).build()
    }

    fun player(context: Context): ExoPlayer = ExoPlayer.Builder(context).setBandwidthMeter(meter(context)).setTrackSelector(sizes(context)).build()

    /** Videos you've swiped past, so going back or watching again doesn't fetch them again. Android clears it when space runs out. */
    private var kept: SimpleCache? = null
    private fun cache(app: Context) = kept ?: SimpleCache(File(app.cacheDir, "videos"), LeastRecentlyUsedCacheEvictor(200L * 1024 * 1024), StandaloneDatabaseProvider(app)).also { kept = it }

    /** One player for a list you swipe through, and what gets the videos around the one you're watching ready. */
    class Swiping(context: Context) {
        private var at = 0
        private val saving = saving(context)
        private val ahead: DefaultPreloadManager
        val player: ExoPlayer

        init {
            val web = CacheDataSource.Factory().setCache(cache(context.applicationContext)).setUpstreamDataSourceFactory(DefaultDataSource.Factory(context))
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            val builder = DefaultPreloadManager.Builder(context, TargetPreloadStatusControl<Int, PreloadStatus> { wanted(it) })
                .setMediaSourceFactory(DefaultMediaSourceFactory(web))
                .setBandwidthMeter(meter(context))
                .setTrackSelectorFactory { sizes(it) }
                // Never much further ahead than this in one video, so there's time for the next.
                .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(10_000, 20_000, 500, 2_000).setBackBuffer(20_000, true).build())
            ahead = builder.build()
            player = builder.buildExoPlayer()
        }

        /** Five seconds of the next video, a little of the two after it and the one before. */
        private fun wanted(index: Int): PreloadStatus = when (index - at) {
            1 -> PreloadStatus.specifiedRangeLoaded(if (saving) 2_000L else 5_000L)
            -1, 2, 3 -> if (saving) PreloadStatus.PRELOAD_STATUS_NOT_PRELOADED else PreloadStatus.specifiedRangeLoaded(2_000L)
            else -> PreloadStatus.PRELOAD_STATUS_NOT_PRELOADED
        }

        fun add(items: List<MediaItem>, from: Int) = ahead.addMediaItems(items, List(items.size) { from + it })
        fun clear() = ahead.reset()

        /** Goes to the video at [index], from what's already here if it's been made ready. */
        fun show(item: MediaItem, index: Int) {
            val ready = ahead.getMediaSource(item)
            if (ready != null) player.setMediaSource(ready) else player.setMediaItem(item)
            player.prepare()
            at = index
            ahead.setCurrentPlayingIndex(index)
            ahead.invalidate()
        }

        fun release() { player.release(); ahead.release() }
    }
}
