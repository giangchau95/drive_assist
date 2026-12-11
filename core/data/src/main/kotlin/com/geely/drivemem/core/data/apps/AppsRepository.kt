package com.geely.drivemem.core.data.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.drawable.toBitmap
import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.Dispatcher
import com.geely.drivemem.core.data.ota.InstalledVersionSource
import com.geely.drivemem.core.data.ota.ModeHelperContract
import com.geely.drivemem.core.data.ota.UpdatePolicy
import com.geely.drivemem.core.model.OtaFailure
import com.geely.drivemem.core.model.apps.CatalogApp
import com.geely.drivemem.core.model.apps.InstalledApp
import com.geely.drivemem.core.model.apps.StoreBlock
import com.geely.drivemem.core.model.apps.StoreStatus
import com.geely.drivemem.core.network.CatalogNetworkDataSource
import com.geely.drivemem.core.vehicle.VehicleStateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Apps tab: the catalog, what is installed, and install/uninstall through ModeHelper (AppsView). */
interface AppsRepository {
    suspend fun catalog(): Result<List<CatalogApp>>

    fun installed(pkg: String): InstalledApp?

    /** STORE_STATUS broadcasts as (package, status), while collected. */
    fun storeStatus(): Flow<Pair<String, StoreStatus>>

    /** null = request sent to ModeHelper. */
    fun install(pkg: String): StoreBlock?
    fun uninstall(pkg: String): StoreBlock?

    /** Why a store action would be refused right now, checked before the uninstall confirmation. */
    fun storeBlock(): StoreBlock?

    /** false when the app has no launcher screen. */
    fun open(pkg: String): Boolean

    /** Installed icon, else cached or downloaded catalog icon. */
    suspend fun icon(app: CatalogApp): Bitmap?
}

/** Sends one store broadcast to ModeHelper and listens for its replies. */
interface StoreClient {
    fun send(action: String, pkg: String)
    fun statusEvents(): Flow<Pair<String, StoreStatus>>
}

internal class BroadcastStoreClient @Inject constructor(
    @ApplicationContext private val context: Context,
) : StoreClient {

    override fun send(action: String, pkg: String) {
        val intent = Intent(action)
            .setPackage(ModeHelperContract.PACKAGE)
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            .putExtra(ModeHelperContract.EXTRA_PKG, pkg)
        context.sendBroadcast(intent)
    }

    override fun statusEvents(): Flow<Pair<String, StoreStatus>> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val pkg = intent.getStringExtra(ModeHelperContract.EXTRA_PKG) ?: return
                val status = StoreStatus(
                    state = intent.getStringExtra("state").orEmpty(),
                    message = intent.getStringExtra("msg"),
                    percent = intent.getIntExtra("percent", 0),
                )
                trySend(pkg to status)
            }
        }
        context.registerReceiver(receiver, IntentFilter(ModeHelperContract.ACTION_STORE_STATUS))
        awaitClose { runCatching { context.unregisterReceiver(receiver) } }
    }
}

@Singleton
internal class DefaultAppsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val network: CatalogNetworkDataSource,
    private val store: StoreClient,
    private val versions: InstalledVersionSource,
    private val vehicle: VehicleStateRepository,
    @Dispatcher(DaDispatchers.IO) private val io: CoroutineDispatcher,
) : AppsRepository {

    private val icons = ConcurrentHashMap<String, Bitmap>()

    override suspend fun catalog(): Result<List<CatalogApp>> = runCatching { network.fetchCatalog() }

    override fun installed(pkg: String): InstalledApp? = try {
        val info = context.packageManager.getPackageInfo(pkg, 0)
        InstalledApp(info.longVersionCode, info.versionName ?: "?")
    } catch (_: Throwable) {
        null
    }

    override fun storeStatus(): Flow<Pair<String, StoreStatus>> = store.statusEvents()

    override fun install(pkg: String): StoreBlock? = sendIfAllowed(ModeHelperContract.ACTION_INSTALL_APP, pkg)

    override fun uninstall(pkg: String): StoreBlock? = sendIfAllowed(ModeHelperContract.ACTION_UNINSTALL_APP, pkg)

    override fun storeBlock(): StoreBlock? = AppsPolicy.storeBlock(
        UpdatePolicy.installBlock(vehicle.state.value),
        versions.read().helperVersionCode,
    )

    private fun sendIfAllowed(action: String, pkg: String): StoreBlock? {
        storeBlock()?.let { return it }
        return try {
            store.send(action, pkg)
            null
        } catch (t: Throwable) {
            StoreBlock.Failed("Could not start: $t")
        }
    }

    override fun open(pkg: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    override suspend fun icon(app: CatalogApp): Bitmap? = withContext(io) {
        if (installed(app.pkg) != null) {
            try {
                return@withContext context.packageManager.getApplicationIcon(app.pkg).toBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
            } catch (_: Throwable) {
            }
        }
        icons[app.pkg]?.let { return@withContext it }
        val file = File(context.cacheDir, "storeicon-${app.pkg}.png")
        if (file.exists()) {
            BitmapFactory.decodeFile(file.absolutePath)?.let {
                icons[app.pkg] = it
                return@withContext it
            }
        }
        val bytes = network.fetchIcon(app.icon) ?: return@withContext null
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
        runCatching { file.writeBytes(bytes) }
        icons[app.pkg] = bitmap
        bitmap
    }
}

/** The rules of AppsView.helperProblem as a pure function. */
object AppsPolicy {

    /** A "start" with no reply from ModeHelper for this long is shown as an error. */
    const val START_TIMEOUT_MS = 20_000L

    fun storeBlock(vehicleBlock: OtaFailure?, helperVersionCode: Long): StoreBlock? = when {
        vehicleBlock == OtaFailure.NotParked -> StoreBlock.NotParked
        vehicleBlock == OtaFailure.Charging -> StoreBlock.Charging
        vehicleBlock != null -> StoreBlock.VehicleStateUnknown
        helperVersionCode < 0 -> StoreBlock.HelperMissing
        helperVersionCode < ModeHelperContract.MIN_VC_STORE -> StoreBlock.HelperOutdated
        else -> null
    }

    /** A request that ModeHelper never acknowledged turns into an error after 20 s. */
    fun timedOut(status: StoreStatus?, nowMs: Long): Boolean {
        val started = status?.startedAtMs ?: return false
        return status.state == StoreStatus.START && nowMs - started > START_TIMEOUT_MS
    }
}
