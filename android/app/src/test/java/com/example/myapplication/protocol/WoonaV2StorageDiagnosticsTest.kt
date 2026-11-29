package com.example.myapplication.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WoonaV2StorageDiagnosticsTest {
    private fun payload(counterOffset: Long = 0L): ByteArray {
        val b = ByteBuffer.allocate(112).order(ByteOrder.LITTLE_ENDIAN)
        b.put(0).put(1).put(2).put(1)
            .putInt(77).putInt(0x6f).putInt(0x7f)
            .putInt((10 + counterOffset).toInt())
            .putInt((11 + counterOffset).toInt())
            .putInt((12 + counterOffset).toInt())
            .putInt((13 + counterOffset).toInt())
            .put(87.toByte()).put(0).put(0).put(0)
            .put(3).put(1).put(2).put(4)
            .putInt(0x6f).putInt(0x12345678)
            .putInt((20 + counterOffset).toInt())
            .putInt((21 + counterOffset).toInt())
            .putInt((22 + counterOffset).toInt())
            .putInt((23 + counterOffset).toInt())
            .putInt((24 + counterOffset).toInt())
            .putInt((25 + counterOffset).toInt())
            .putInt((26 + counterOffset).toInt())
            .putInt((27 + counterOffset).toInt())
            .putInt((28 + counterOffset).toInt())
            .putInt((29 + counterOffset).toInt())
            .putInt((30 + counterOffset).toInt())
            .putInt(0)
            .putLong(0x0102030405060708L)
            .putLong(1_875L + counterOffset)
        return b.array()
    }

    @Test fun decodesEveryFieldOf112ByteDiagnosticStatus() {
        val frame = V2Frame(WoonaV2StorageDiagnostics.STATUS_RESPONSE, 0, 9, 8, payload())
        val status = requireNotNull(WoonaV2StorageDiagnostics.decode(frame))

        assertEquals(77L, status.bootLocalSessionId)
        assertEquals(0x6fL, status.activeStreamMask)
        assertEquals(10L, status.routerDroppedQueueFull)
        assertEquals(11L, status.routerSinkErrors)
        assertEquals(87, status.batteryPercent)
        assertEquals(3, status.measurementPhase)
        assertEquals(0x12345678L, status.driverError)
        assertEquals(20L, status.imuFifoOverrunEvents)
        assertEquals(21L, status.imuIoErrorEvents)
        assertEquals(23L, status.imuMalformedFifoBlocks)
        assertEquals(24L, status.imuAccelBlocksProduced)
        assertEquals(25L, status.imuGyroBlocksProduced)
        assertEquals(26L, status.routerAcceptedBlocks)
        assertEquals(27L, status.routerDeliveredBlocks)
        assertEquals(28L, status.routerDroppedBusy)
        assertEquals(29L, status.storageDroppedBlocks)
        assertEquals(30L, status.storageErrors)
        assertEquals("72623859790382856", status.lastStorageSessionSequence.toString())
        assertEquals("1875", status.storageRecordCount.toString())
        assertEquals(0L, status.diagnosticReserved)

        assertNull(WoonaV2StorageDiagnostics.decode(frame.copy(payload = payload().copyOf(111))))
    }

    @Test fun calculatesDeltaForEveryCounterWithoutDroppingNegativeSessionDeltas() {
        val before = requireNotNull(WoonaV2StorageDiagnostics.decode(
            V2Frame(0x83, 0, 1, 1, payload()),
        ))
        val afterBytes = payload(counterOffset = 7)
        // Latest-session counters are not boot-cumulative and may decrease.
        ByteBuffer.wrap(afterBytes).order(ByteOrder.LITTLE_ENDIAN).putInt(84, 2).putInt(88, 1)
        val after = requireNotNull(WoonaV2StorageDiagnostics.decode(
            V2Frame(0x83, 0, 2, 2, afterBytes),
        ))
        val delta = WoonaV2StorageDiagnostics.delta(before, after).values

        assertEquals(before.counters().keys, delta.keys)
        assertEquals("7", delta.getValue("imu_fifo_overrun_events").toString())
        assertEquals("7", delta.getValue("router_sink_errors").toString())
        assertEquals("-27", delta.getValue("storage_dropped_blocks").toString())
        assertEquals("-29", delta.getValue("storage_errors").toString())
        assertEquals("7", delta.getValue("storage_record_count").toString())
    }

    @Test fun cumulativeU32DeltaSurvivesCounterWrap() {
        val beforeBytes = payload()
        val afterBytes = payload()
        ByteBuffer.wrap(beforeBytes).order(ByteOrder.LITTLE_ENDIAN).putInt(48, -2)
        ByteBuffer.wrap(afterBytes).order(ByteOrder.LITTLE_ENDIAN).putInt(48, 3)
        val before = requireNotNull(WoonaV2StorageDiagnostics.decode(V2Frame(0x83, 0, 1, 1, beforeBytes)))
        val after = requireNotNull(WoonaV2StorageDiagnostics.decode(V2Frame(0x83, 0, 2, 2, afterBytes)))
        assertEquals("5", WoonaV2StorageDiagnostics.delta(before, after).values
            .getValue("imu_fifo_overrun_events").toString())
    }
}
