package com.example.myapplication.storage

import com.example.myapplication.protocol.V2Frame
import com.example.myapplication.protocol.WoonaV2Codec
import com.example.myapplication.protocol.WoonaV2StorageCodec
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V2StorageTransferCoordinatorTest {
    private fun buffer(size: Int) = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
    private fun frame(type: Int, payload: ByteArray, requestId: Long = 7L) =
        V2Frame(type, 0, 100L, requestId, payload)

    private fun catalog(vararg sequences: Long): V2Frame {
        val payload = buffer(16 + sequences.size * 32)
            .put(0).put(sequences.size.toByte()).put(32).put(0).putInt(0).putLong(0)
        sequences.forEach { sequence ->
            payload.putLong(sequence).putLong(1_000L).putInt(120).putInt(0x6f)
                .putInt(4).put(1).put(1).putShort(0)
        }
        return frame(WoonaV2StorageCodec.SESSIONS_RESPONSE, payload.array())
    }

    private fun accepted(session: Long, start: Long, total: Long) = frame(
        WoonaV2StorageCodec.START_TRANSFER_RESPONSE,
        buffer(24).put(0).put(0).putShort(0).putInt(start.toInt())
            .putLong(session).putLong(total).array(),
    )

    private fun record(session: Long, record: Long, source: Long) = frame(
        WoonaV2Codec.STORED_DATA,
        buffer(42).putLong(session).putInt(record.toInt()).putInt(source.toInt())
            .putLong(10_000L + record).putInt(1_000).putShort(1).putShort(1)
            .put(1).put(1).put(1).put(0).putShort(2).putShort(0).putShort(12).array(),
        requestId = 0L,
    )

    private fun end(session: Long, total: Long) = frame(
        WoonaV2Codec.STORED_TRANSFER_END,
        buffer(24).put(0).put(1).putShort(0).putInt(total.toInt())
            .putLong(session).putLong(total).array(),
        requestId = 0L,
    )

    @Test fun refreshKeepsLastValidatedCatalogUntilReplacementCompletes() {
        val updates = mutableListOf<V2StorageTransferCoordinator.Snapshot>()
        val coordinator = V2StorageTransferCoordinator({ _, _ -> }, { 0L }, {}, updates::add)

        coordinator.refresh()
        coordinator.onFrame(catalog(9L, 8L))
        assertEquals(listOf(9L, 8L), updates.last().sessions.map { it.sequence })

        coordinator.refresh()
        assertTrue(updates.last().busy)
        assertEquals(listOf(9L, 8L), updates.last().sessions.map { it.sequence })
        coordinator.interrupted("timeout")
        assertEquals(listOf(9L, 8L), updates.last().sessions.map { it.sequence })

        coordinator.refresh()
        coordinator.onFrame(catalog())
        assertFalse(updates.last().busy)
        assertTrue(updates.last().sessions.isEmpty())
    }

    @Test fun durableDuplicateIsIdempotentAndSourceSequenceGapIsNotTransferGap() {
        val persisted = mutableListOf<Long>()
        val updates = mutableListOf<V2StorageTransferCoordinator.Snapshot>()
        val coordinator = V2StorageTransferCoordinator(
            sendRequest = { _, _ -> },
            firstMissing = { 2L },
            persist = { persisted += requireNotNull(WoonaV2StorageCodec.parseRecord(it)).recordSequence },
            onUpdate = updates::add,
        )

        coordinator.download(99L)
        coordinator.onFrame(accepted(99L, 2L, 4L))
        coordinator.onFrame(record(99L, 1L, 41L)) // replay of an already durable record
        assertEquals(2L, updates.last().savedRecords)
        coordinator.onFrame(record(99L, 2L, 90L))
        coordinator.onFrame(record(99L, 3L, 400L)) // source gap is acquisition diagnostics only
        coordinator.onFrame(end(99L, 4L))

        assertEquals(listOf(1L, 2L, 3L), persisted)
        assertTrue(updates.last().completed)
        assertEquals(99L, updates.last().completedSession)
        assertEquals(4L, updates.last().savedRecords)
        assertNull(updates.last().error)
    }

    @Test fun duplicateActionsDoNotResetTransferAndStopBeforeStartIsHonored() {
        val requests = mutableListOf<Int>()
        val updates = mutableListOf<V2StorageTransferCoordinator.Snapshot>()
        val coordinator = V2StorageTransferCoordinator({ type, _ -> requests += type }, { 0L }, {}, updates::add)
        coordinator.download(7)
        coordinator.refresh()
        coordinator.download(8)
        coordinator.stop()
        coordinator.onFrame(accepted(7, 0, 3))
        coordinator.stop()
        assertEquals(listOf(WoonaV2Codec.START_STORED_TRANSFER, WoonaV2Codec.STOP_STORED_TRANSFER), requests)
        coordinator.onFrame(frame(WoonaV2StorageCodec.STOP_TRANSFER_RESPONSE, buffer(16).putLong(0).putLong(7).array()))
        assertFalse(updates.last().busy)
        assertFalse(updates.last().completed)
        assertNull(updates.last().error)
    }

    @Test fun shortEndCannotCompleteTransferWithLargerAcceptedTotal() {
        val updates = mutableListOf<V2StorageTransferCoordinator.Snapshot>()
        val coordinator = V2StorageTransferCoordinator({ _, _ -> }, { 2L }, {}, updates::add)
        coordinator.download(7)
        coordinator.onFrame(accepted(7, 2, 5))
        coordinator.onFrame(end(7, 2))
        assertFalse(updates.last().completed)
        assertTrue(updates.last().error.orEmpty().contains("total changed"))
    }

    @Test fun forwardRecordGapStillFailsClosed() {
        val updates = mutableListOf<V2StorageTransferCoordinator.Snapshot>()
        val coordinator = V2StorageTransferCoordinator({ _, _ -> }, { 2L }, {}, updates::add)

        coordinator.download(99L)
        coordinator.onFrame(accepted(99L, 2L, 5L))
        coordinator.onFrame(record(99L, 4L, 12L))

        assertFalse(updates.last().busy)
        assertTrue(updates.last().error.orEmpty().contains("got 4, expected 2"))
    }
}
