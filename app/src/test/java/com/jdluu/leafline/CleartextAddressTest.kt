package com.jdluu.leafline

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When Leafline warns that a password would cross the network unencrypted. */
class CleartextAddressTest {

    @Test
    fun plainHttpToAPublicServerIsWarnedAbout() {
        assertTrue(sendsCredentialsInTheClear("http://books.example.com/opds"))
        assertTrue(sendsCredentialsInTheClear("HTTP://203.0.113.7:8083/opds"))
        assertTrue(sendsCredentialsInTheClear("http://[2001:db8::1]/opds"))
    }

    @Test
    fun httpsIsNever() {
        assertFalse(sendsCredentialsInTheClear("https://books.example.com/opds"))
    }

    @Test
    fun theHomeNetworkIsLeftAlone() {
        listOf(
            "http://localhost:8083/opds",
            "http://127.0.0.1/opds",
            "http://10.0.0.5/opds",
            "http://172.20.1.2/opds",
            "http://192.168.1.20:8083/opds",
            "http://169.254.3.4/opds",
            "http://100.101.102.103/opds",
            "http://calibre/opds",
            "http://nas.local:8083/opds",
            "http://nas.lan/opds",
            "http://nas.home.arpa/opds",
            "http://[::1]/opds",
            "http://[fe80::1]/opds",
            "http://[fd12:3456::1]/opds"
        ).forEach { assertFalse(it, sendsCredentialsInTheClear(it)) }
    }

    @Test
    fun addressesJustOutsidePrivateRangesAreWarnedAbout() {
        assertTrue(sendsCredentialsInTheClear("http://172.32.0.1/opds"))
        assertTrue(sendsCredentialsInTheClear("http://192.169.0.1/opds"))
        assertTrue(sendsCredentialsInTheClear("http://100.128.0.1/opds"))
    }

    @Test
    fun anUnfinishedAddressIsLeftToTheFieldsOwnCheck() {
        assertFalse(sendsCredentialsInTheClear(""))
        assertFalse(sendsCredentialsInTheClear("http://"))
        assertFalse(sendsCredentialsInTheClear("not a url"))
    }
}
