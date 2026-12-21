package app.tune.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import java.util.concurrent.ConcurrentHashMap

/**
 * Some YouTube links only open with the headers of the client that fetched them (its
 * User-Agent above all) and answer 403 otherwise. The player looks them up here by link.
 */
object StreamHeaders {

    private val byUrl = ConcurrentHashMap<String, Map<String, String>>()

    fun put(url: String, headers: Map<String, String>) {
        byUrl[url] = headers
    }

    @OptIn(UnstableApi::class)
    fun dataSourceFactory(context: Context): DataSource.Factory =
        ResolvingDataSource.Factory(DefaultDataSource.Factory(context)) { spec ->
            byUrl[spec.uri.toString()]?.let(spec::withAdditionalHeaders) ?: spec
        }
}
