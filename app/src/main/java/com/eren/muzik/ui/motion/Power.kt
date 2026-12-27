package com.eren.muzik.ui.motion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eren.muzik.settings.BatterySaver
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Şu an geçerli pil tasarrufu; ekranların hepsi buradan okur. Şarja takılınca kapanabilir ([BatterySaver]). */
object Power {
    var saver by mutableStateOf(BatterySaver.OFF)
}

/** Telefon şarjda mı? */
fun chargingFlow(context: Context): Flow<Boolean> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(from: Context, intent: Intent) {
            trySend(intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
        }
    }
    // Yapışkan yayındır: ilk değer kaydolunca hemen gelir.
    context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED)
    awaitClose { context.unregisterReceiver(receiver) }
}.distinctUntilChanged()
