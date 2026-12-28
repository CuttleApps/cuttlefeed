package io.github.shoalapps.blobfish.data

import android.content.Context
import android.content.pm.ServiceInfo
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.shoalapps.blobfish.Alerts
import io.github.shoalapps.blobfish.Graph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Podcast episodes kept on the phone, for listening without a connection. An episode goes by its article's key. */
class Episodes(private val dir: File, private val http: OkHttpClient) {
    /** How far each download is, from 0 to 1. */
    private val _coming = MutableStateFlow<Map<String, Float>>(emptyMap())
    val coming: StateFlow<Map<String, Float>> = _coming
    /** The last try at these didn't work. */
    private val _failed = MutableStateFlow<Set<String>>(emptySet())
    val failed: StateFlow<Set<String>> = _failed
    /** Names of the files that are here. */
    private val _here = MutableStateFlow(dir.list().orEmpty().filterNot { it.endsWith(PART) }.toSet())
    val here: StateFlow<Set<String>> = _here

    fun name(key: String) = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)

    /** The episode's file, if it's been downloaded. */
    fun file(key: String): File? = File(dir, name(key)).takeIf { it.isFile }

    /** [alone]: nobody asked for this one just now, so it waits for Wi-Fi and doesn't complain. */
    fun download(context: Context, key: String, title: String, audio: String, alone: Boolean = false) {
        _failed.update { it - key }
        if (!alone) _coming.update { it + (key to 0f) }
        val request = OneTimeWorkRequestBuilder<EpisodeWorker>()
            .setInputData(workDataOf(KEY to key, TITLE to title, ADDRESS to address(audio), ALONE to alone))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (alone) NetworkType.UNMETERED else NetworkType.CONNECTED).setRequiresStorageNotLow(true).build())
            .apply { if (alone) setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES) else setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.SECONDS) }.build()
        WorkManager.getInstance(context).enqueueUniqueWork(name(key), ExistingWorkPolicy.REPLACE, request)
    }

    /** Stops the download, or removes what's been downloaded. */
    fun remove(context: Context, key: String) {
        WorkManager.getInstance(context).cancelUniqueWork(name(key))
        _coming.update { it - key }
        _failed.update { it - key }
        File(dir, name(key)).delete()
        _here.update { it - name(key) }
    }

    /** Lets go of episodes that have left their feeds. */
    fun keepOnly(keys: Set<String>) {
        val names = keys.mapTo(HashSet(), ::name)
        val gone = _here.value - names
        gone.forEach { File(dir, it).delete() }
        if (gone.isNotEmpty()) _here.update { it - gone }
    }

    /** Whole or not at all: servers put different adverts in each time, so two halves needn't fit together. */
    internal suspend fun fetch(key: String, address: String) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val part = File(dir, name(key) + PART)
        _coming.update { it + (key to 0f) }
        try {
            http.newCall(Request.Builder().url(address).build()).execute().use { answer ->
                if (!answer.isSuccessful) throw IOException("HTTP ${answer.code}")
                val body = answer.body ?: throw IOException("Nothing came")
                // A sign-in page or an apology isn't an episode.
                if (body.contentType()?.type == "text") throw IOException("Not a sound file")
                val length = body.contentLength()
                var done = 0L
                var shown = 0
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    val from = body.byteStream()
                    while (true) {
                        ensureActive()
                        val n = from.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        val percent = if (length > 0) (done * 100 / length).toInt() else 0
                        if (percent != shown) { shown = percent; _coming.update { if (key in it) it + (key to percent / 100f) else it } }
                    }
                }
                if (done == 0L || length > 0 && done != length) throw IOException("Only part of it came")
            }
            ensureActive()
            if (!part.renameTo(File(dir, name(key)))) throw IOException("Couldn't keep the file")
            _here.update { it + name(key) }
            _coming.update { it - key }
        } finally {
            part.delete()
        }
    }

    /** You've been told it didn't work. */
    fun told(key: String) = _failed.update { it - key }

    /** It isn't on its way any more, for now or for good. */
    internal fun stopped(key: String) = _coming.update { it - key }

    internal fun gaveUp(key: String) {
        _coming.update { it - key }
        _failed.update { it + key }
    }

    companion object {
        internal const val KEY = "key"
        internal const val TITLE = "title"
        internal const val ADDRESS = "address"
        internal const val ALONE = "alone"
        private const val PART = ".part"

        /** Android refuses unprotected addresses, and nearly every podcast server answers on both. */
        fun address(audio: String) = audio.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
    }
}

/** Downloads one episode, and carries on with it if you leave the app. */
class EpisodeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val key = inputData.getString(Episodes.KEY) ?: return Result.failure()
        val address = inputData.getString(Episodes.ADDRESS) ?: return Result.failure()
        val alone = inputData.getBoolean(Episodes.ALONE, false)
        return try {
            coroutineScope {
                val showing = launch { show(key, inputData.getString(Episodes.TITLE).orEmpty()) }
                Graph.episodes.fetch(key, address)
                showing.cancel()
            }
            Result.success()
        } catch (_: IOException) {
            when {
                runAttemptCount < (if (alone) 9 else 3) -> Result.retry()
                alone -> Result.failure()
                else -> { Graph.episodes.gaveUp(key); Result.failure() }
            }
        } catch (_: IllegalArgumentException) {
            // Not an address at all.
            if (!alone) Graph.episodes.gaveUp(key)
            Result.failure()
        } finally {
            // Until it tries again, which can take hours, you can still ask for it yourself.
            if (alone) Graph.episodes.stopped(key)
        }
    }

    /** Says how far it is in a notification. With one, Android lets it take longer than ten minutes. */
    private suspend fun show(key: String, title: String) {
        Graph.episodes.coming.map { it[key] ?: 0f }.distinctUntilChanged().collect { share ->
            try {
                setForeground(ForegroundInfo(Graph.episodes.name(key).hashCode(), Alerts.downloading(applicationContext, key, title, share), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC))
            } catch (e: CancellationException) {
                throw e
            } catch (_: IllegalStateException) {
                // Android doesn't allow it for one that starts while the app is closed. It downloads without.
            }
            // Android drops notifications that change more often.
            delay(1000)
        }
    }
}
