package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkConnectionManagerTest {

    @Test
    fun `online only when both device network and server are up`() {
        val status = ConnectionStatus(isDeviceOnline = true, isServerReachable = true)
        assertTrue(status.isOnline)
        assertFalse(status.isOffline)
        assertEquals(OfflineReason.NONE, status.offlineReason)
    }

    @Test
    fun `offline when device is offline even if server reachability was true`() {
        val status = ConnectionStatus(isDeviceOnline = false, isServerReachable = true)
        assertFalse(status.isOnline)
        assertTrue(status.isOffline)
        assertEquals(OfflineReason.NO_DEVICE_NETWORK, status.offlineReason)
    }

    @Test
    fun `offline when server is unreachable even if device network is online`() {
        val status = ConnectionStatus(isDeviceOnline = true, isServerReachable = false)
        assertFalse(status.isOnline)
        assertTrue(status.isOffline)
        assertEquals(OfflineReason.SERVER_UNREACHABLE, status.offlineReason)
    }

    @Test
    fun `offline when both device network and server are down`() {
        val status = ConnectionStatus(isDeviceOnline = false, isServerReachable = false)
        assertFalse(status.isOnline)
        assertTrue(status.isOffline)
        assertEquals(OfflineReason.BOTH_UNAVAILABLE, status.offlineReason)
    }
}
