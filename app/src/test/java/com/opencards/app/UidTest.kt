// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UidTest {
    @Test
    fun normalizeRemovesSeparatorsAndUppercases() {
        assertEquals("11BB22CC", Uid.normalize(" 11:bb:22:cc "))
        assertEquals("", Uid.normalize(null))
    }

    @Test
    fun validAcceptsSupportedByteLengths() {
        assertTrue(Uid.valid("11BB22CC"))
        assertTrue(Uid.valid("04AABBCCDDEEFF"))
        assertEquals(20, Uid.normalize("04:11:22:33:44:55:66:77:88:99").length)
        assertTrue(Uid.valid("04:11:22:33:44:55:66:77:88:99"))

        assertFalse(Uid.valid(""))
        assertFalse(Uid.valid("1122"))
        assertFalse(Uid.valid("1122334455"))
        assertFalse(Uid.valid("0011223344556677889900"))
    }

    @Test
    fun formatGroupsBytes() {
        assertEquals("11:BB:22:CC", Uid.format("11bb22cc"))
        assertEquals("04:11:22:33:44:55:66:77:88:99",
            Uid.format("04112233445566778899"))
        assertEquals("", Uid.format(""))
    }

    @Test
    fun setPacketBuildsNciConfiguration() {
        assertEquals("20020701330411223344", Uid.setPacket("11:22:33:44"))
        assertEquals("20020D01330A04112233445566778899",
            Uid.setPacket("04:11:22:33:44:55:66:77:88:99"))
    }

    @Test
    fun maskHidesTheWholeUid() {
        assertEquals("########", Uid.mask())
    }
}
