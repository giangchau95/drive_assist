package com.geely.drivemem.core.network

import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.Dispatcher
import com.geely.drivemem.core.model.UpdateInfo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

/** Fetches the release description. An interface so ViewModels and repositories can be tested offline. */
interface OtaNetworkDataSource {
    /** Throws IOException (network, HTTP status) or IllegalArgumentException (bad JSON). */
    suspend fun fetchVersionInfo(): UpdateInfo
}

internal class HttpOtaNetworkDataSource @Inject constructor(
    @Dispatcher(DaDispatchers.IO) private val io: CoroutineDispatcher,
) : OtaNetworkDataSource {

    override suspend fun fetchVersionInfo(): UpdateInfo = withContext(io) {
        // ?t= defeats raw.githubusercontent caching, exactly like the smali build.
        val url = URL(OtaEndpoints.VERSION_URL + "?t=" + System.currentTimeMillis())
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", "DriveAssist")
            val code = conn.responseCode
            if (code != 200) throw IOException("HTTP $code")
            val body = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            VersionJsonParser.parse(body)
        } finally {
            conn.disconnect()
        }
    }
}
