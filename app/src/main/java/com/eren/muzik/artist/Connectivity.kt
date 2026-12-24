package com.eren.muzik.artist

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * İnternet veren bir ağa bağlı mı? Uçak modundan çıkınca kendiliğinden true olur. Android'in "doğrulandı" işaretine
 * bakılmaz: reklam engelleyen DNS Google'ın deneme adresini kapatınca internet çalışsa da o işaret gelmez.
 */
fun onlineFlow(context: Context): Flow<Boolean> = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    fun NetworkCapabilities.reachesInternet() =
        hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && !hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(capabilities.reachesInternet())
        }

        override fun onLost(network: Network) {
            trySend(false)
        }
    }
    // İlk değer gerçek durum olmalı: bir kez soranlar (first) yalnız bunu görür.
    trySend(manager.getNetworkCapabilities(manager.activeNetwork)?.reachesInternet() == true)
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()
