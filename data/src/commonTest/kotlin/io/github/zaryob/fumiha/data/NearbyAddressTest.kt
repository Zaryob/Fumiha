package io.github.zaryob.fumiha.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NearbyAddressTest {
    @Test
    fun addressesOfTheSameNetworkAreNearby() {
        for (host in listOf("192.168.1.113", "10.0.2.2", "172.20.10.6", "172.31.255.1", "169.254.7.9", "127.0.0.1",
            "fe80::1c2b:3aff:fe4d:5e6f", "fe80::1%wlan0", "[fd12:3456::7]", "FD00::1", "::1")) {
            assertTrue(isNearbyAddress(host), host)
        }
    }

    @Test
    fun namesAndAddressesOutOnTheInternetAreNot() {
        for (host in listOf("93.184.216.34", "172.32.0.1", "172.15.0.1", "192.169.1.1", "100.64.0.1", "8.8.8.8",
            "example.com", "localhost", "192.168.1", "192.168.1.1.5", "192.168.1.256", "192.168.01x.1", "",
            "2001:db8::1", "::ffff:8.8.8.8", "fe80", "10.0.0.1.example.com", "0x0a.0.0.1")) {
            assertFalse(isNearbyAddress(host), host)
        }
    }
}
