package com.geely.drivemem.core.data.home

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.media.AudioManager
import android.os.IBinder
import android.util.Log
import com.geely.drivemem.core.common.DaDispatchers
import com.geely.drivemem.core.common.Dispatcher
import com.geely.drivemem.core.model.home.VolumeState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Media volume, read and written. The ONE write Drive Assist makes, approved by the person
 * (2026-12-11) for the Home Volume card: it only changes the media volume, nothing on the car.
 */
interface VolumeRepository {
    /** Current volume, kept in sync with changes made elsewhere (steering wheel, system UI). */
    fun observe(): Flow<VolumeState>

    suspend fun set(level: Int): VolumeState
}

/**
 * Tries the car audio service first (volume group of media), as the head unit's own volume UI
 * uses; when that is missing or refuses (its permission is for system apps), falls back to
 * AudioManager's music stream. Calls on the car service go through reflection, getters plus
 * setGroupVolume only.
 */
@Singleton
internal class SystemVolumeRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(DaDispatchers.IO) private val io: CoroutineDispatcher,
) : VolumeRepository {

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** null = not tried yet, false = unusable for good. */
    @Volatile private var carUsable: Boolean? = null
    @Volatile private var carAudio: Any? = null
    @Volatile private var mediaGroup: Int = 0

    override fun observe(): Flow<VolumeState> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                launch { trySend(read()) }
            }
        }
        context.registerReceiver(receiver, IntentFilter(VOLUME_CHANGED))
        // The car audio path does not always broadcast: poll as well, cheaply.
        val poll = launch {
            while (true) {
                trySend(read())
                delay(1500)
            }
        }
        awaitClose {
            poll.cancel()
            runCatching { context.unregisterReceiver(receiver) }
        }
    }.distinctUntilChanged().flowOn(io)

    override suspend fun set(level: Int): VolumeState = withContext(io) {
        val ca = car()
        if (ca != null) {
            val max = callInt(ca, "getGroupMaxVolume", mediaGroup)
            if (max != null) {
                val ok = runCatching {
                    ca.javaClass.getMethod("setGroupVolume", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                        .invoke(ca, mediaGroup, level.coerceIn(0, max), AudioManager.FLAG_SHOW_UI)
                }.onFailure { Log.w(TAG, "car setGroupVolume refused, using AudioManager: $it") }.isSuccess
                if (ok) return@withContext read()
                carUsable = false
            }
        }
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, level.coerceIn(0, max), AudioManager.FLAG_SHOW_UI) }
            .onFailure { Log.w(TAG, "setStreamVolume failed: $it") }
        read()
    }

    private fun read(): VolumeState {
        car()?.let { ca ->
            val max = callInt(ca, "getGroupMaxVolume", mediaGroup)
            val cur = callInt(ca, "getGroupVolume", mediaGroup)
            if (max != null && cur != null && max > 0) return VolumeState(cur, max, true, "car")
        }
        return runCatching {
            VolumeState(audio.getStreamVolume(AudioManager.STREAM_MUSIC), audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), true, "system")
        }.getOrDefault(VolumeState())
    }

    private fun callInt(target: Any, name: String, arg: Int): Int? = runCatching {
        target.javaClass.getMethod(name, Int::class.javaPrimitiveType).invoke(target, arg) as Int
    }.getOrNull()

    /** CarAudioManager, or null when the car service is missing or refused us. */
    @Synchronized
    private fun car(): Any? {
        if (carUsable == false) return null
        carAudio?.let { return it }
        return runCatching {
            val carClass = Class.forName("android.car.Car")
            val car = carClass.getMethod("createCar", Context::class.java, ServiceConnection::class.java).invoke(
                null,
                context,
                object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, service: IBinder?) = Unit
                    override fun onServiceDisconnected(name: ComponentName?) {
                        carAudio = null
                    }
                },
            )!!
            carClass.getMethod("connect").invoke(car)
            var tries = 0
            while (tries++ < 30 && carClass.getMethod("isConnected").invoke(car) != true) Thread.sleep(100)
            val manager = carClass.getMethod("getCarManager", String::class.java).invoke(car, "audio")!!
            // USAGE_MEDIA = 1.
            mediaGroup = callInt(manager, "getVolumeGroupIdForUsage", 1) ?: 0
            // Probe a getter: a SecurityException here means the car path is closed to us.
            manager.javaClass.getMethod("getGroupMaxVolume", Int::class.javaPrimitiveType).invoke(manager, mediaGroup)
            carUsable = true
            carAudio = manager
            manager
        }.onFailure {
            Log.i(TAG, "car audio not usable, falling back to AudioManager: $it")
            carUsable = false
        }.getOrNull()
    }

    private companion object {
        const val TAG = "DA-Volume"
        const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    }
}
