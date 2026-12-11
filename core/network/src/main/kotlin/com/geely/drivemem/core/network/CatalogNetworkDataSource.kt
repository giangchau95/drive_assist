package com.geely.drivemem.core.network

import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.Dispatcher
import com.geely.drivemem.core.model.apps.CatalogApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

/** Apps tab downloads: the catalog and the app icons. */
interface CatalogNetworkDataSource {
    /** Throws IOException (network, HTTP status) or IllegalArgumentException (bad JSON). */
    suspend fun fetchCatalog(): List<CatalogApp>

    /** Icon bytes, or null on any failure or when bigger than 1 MB. */
    suspend fun fetchIcon(url: String): ByteArray?
}

internal class HttpCatalogNetworkDataSource @Inject constructor(
    @Dispatcher(DaDispatchers.IO) private val io: CoroutineDispatcher,
) : CatalogNetworkDataSource {

    override suspend fun fetchCatalog(): List<CatalogApp> = withContext(io) {
        val conn = URL(OtaEndpoints.CATALOG_URL + "?t=" + System.currentTimeMillis()).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.useCaches = false
            val code = conn.responseCode
            if (code != 200) throw IOException("HTTP $code")
            CatalogParser.parse(conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun fetchIcon(url: String): ByteArray? = withContext(io) {
        if (!url.startsWith("https://")) return@withContext null
        runCatching {
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 8_000
                conn.readTimeout = 10_000
                if (conn.responseCode != 200) return@runCatching null
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        if (out.size() > MAX_ICON_BYTES) return@runCatching null
                    }
                }
                out.toByteArray()
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private companion object {
        const val MAX_ICON_BYTES = 1_048_576
    }
}
