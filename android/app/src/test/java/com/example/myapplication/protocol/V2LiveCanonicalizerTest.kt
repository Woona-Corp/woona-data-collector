package com.example.myapplication.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class V2LiveCanonicalizerTest {
    @Test
    fun packet_preservesHeaderAndTransposesSamples() {
        val samples = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(10).putShort(20).putShort(30).putShort(40).array()
        val event = WoonaV2LiveSession.Event.Samples(
            frameSequence = 123,
            block = V2LiveData(
                sessionId = 7,
                streamId = 1,
                flags = 1,
                count = 2,
                rateHz = 1000,
                streamSequence = 9,
                timestampUs = 456_789,
                samples = samples,
            ),
            descriptor = V2Stream(id = 1, format = 1, channels = 2, nativeRateHz = 1000),
            sequenceGap = false,
        )

        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            V2LiveCanonicalizer.packet(event.copy(block = event.block.copy(flags = 0)), counter = 123)
        }
        val packet = V2LiveCanonicalizer.packet(event, counter = 123)
        org.junit.Assert.assertTrue(PacketValidator().validate(packet) is PacketValidationResult.Accepted)
        val view = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(123L, view.getInt(7).toLong() and 0xffff_ffffL)
        assertEquals(456L, view.getInt(11).toLong() and 0xffff_ffffL)
        assertEquals(2, packet[16].toInt() and 0xff)
        assertEquals(2, packet[17].toInt() and 0xff)
        assertEquals(2, view.getShort(18).toInt() and 0xffff)
        val expected = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(10).putShort(30).putShort(20).putShort(40).array()
        assertArrayEquals(expected, packet.copyOfRange(22, 30))
    }
}
