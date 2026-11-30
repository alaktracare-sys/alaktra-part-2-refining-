package com.example.util

import android.content.Context
import kotlinx.coroutines.flow.Flow

/**
 * Compatibility facade delegating to [NetworkConnectionManager], which combines
 * Android device connectivity AND backend server reachability (OR-offline).
 */
object NetworkMonitor {

    fun isOnline(context: Context): Boolean =
        NetworkConnectionManager.isOnline(context)

    fun observeNetwork(context: Context): Flow<Boolean> =
        NetworkConnectionManager.observeOnline(context)
}
