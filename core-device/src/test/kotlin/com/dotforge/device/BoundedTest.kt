package com.dotforge.device

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class BoundedTest {
    @Test fun readsAStreamUnderTheLimit() {
        val data = ByteArray(40_000) { (it % 251).toByte() }
        assertArrayEquals(data, Bounded.bytes(ByteArrayInputStream(data), 40_000))
    }

    @Test(expected = Bounded.TooBig::class) fun stopsAStreamOverTheLimit() {
        Bounded.bytes(ByteArrayInputStream(ByteArray(40_001)), 40_000)
    }

    @Test fun readsText() {
        assertEquals("héllo", Bounded.text(ByteArrayInputStream("héllo".toByteArray()), 100))
    }
}
