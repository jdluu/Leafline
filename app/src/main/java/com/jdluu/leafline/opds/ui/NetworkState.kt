package com.jdluu.leafline.opds.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext

internal data class NetworkState(val connected: Boolean, val metered: Boolean) {
    fun waitReason(wifiOnly: Boolean): WaitReason? = when {
        !connected -> WaitReason.CONNECTION
        wifiOnly && metered -> WaitReason.WIFI
        else -> null
    }
}

internal enum class WaitReason { CONNECTION, WIFI }

@Composable
internal fun rememberNetworkState(): State<NetworkState> {
    val context = LocalContext.current.applicationContext
    return produceState(initialValue = currentNetworkState(context), context) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                value = stateOf(capabilities)
            }

            override fun onLost(network: Network) {
                value = stateOf(null)
            }
        }
        connectivity.registerDefaultNetworkCallback(callback)
        awaitDispose { connectivity.unregisterNetworkCallback(callback) }
    }
}

private fun currentNetworkState(context: Context): NetworkState {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    return stateOf(connectivity.getNetworkCapabilities(connectivity.activeNetwork))
}

private fun stateOf(capabilities: NetworkCapabilities?) = NetworkState(
    connected = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
    metered = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false
)
