package com.example.myapplication.protocol

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Decoder and counter arithmetic for the optional GET_STATUS {0x02} response. */
object WoonaV2StorageDiagnostics {
    const val STATUS_RESPONSE = 0x83
    const val PAYLOAD_SIZE = 112
    val requestPayload: ByteArray get() = byteArrayOf(0x02)

    data class Status(
        val status: Int,
        val protocolMode: Int,
        val sessionMode: Int,
        val linkUp: Boolean,
        val bootLocalSessionId: Long,
        val activeStreamMask: Long,
        val supportedStreamMask: Long,
        val routerDroppedQueueFull: Long,
        val routerSinkErrors: Long,
        val transportDroppedQueueFull: Long,
        val transportTxErrors: Long,
        val batteryPercentRaw: Int,
        val baseReserved: Int,
        val measurementPhase: Int,
        val errorSource: Int,
        val acquisitionError: Int,
        val sessionError: Int,
        val requestedStreamMask: Long,
        val driverError: Long,
        val imuFifoOverrunEvents: Long,
        val imuIoErrorEvents: Long,
        val imuFifoBlocksProcessed: Long,
        val imuMalformedFifoBlocks: Long,
        val imuAccelBlocksProduced: Long,
        val imuGyroBlocksProduced: Long,
        val routerAcceptedBlocks: Long,
        val routerDeliveredBlocks: Long,
        val routerDroppedBusy: Long,
        val storageDroppedBlocks: Long,
        val storageErrors: Long,
        val diagnosticReserved: Long,
        val lastStorageSessionSequence: ULong,
        val storageRecordCount: ULong,
    ) {
        val batteryPercent: Int? get() = batteryPercentRaw.takeIf { it in 0..100 }

        /** Every count-like field in the 112-byte response; identifiers/gauges are excluded. */
        fun counters(): LinkedHashMap<String, BigInteger> = linkedMapOf(
            "router_dropped_queue_full" to BigInteger.valueOf(routerDroppedQueueFull),
            "router_sink_errors" to BigInteger.valueOf(routerSinkErrors),
            "transport_dropped_queue_full" to BigInteger.valueOf(transportDroppedQueueFull),
            "transport_tx_errors" to BigInteger.valueOf(transportTxErrors),
            "imu_fifo_overrun_events" to BigInteger.valueOf(imuFifoOverrunEvents),
            "imu_io_error_events" to BigInteger.valueOf(imuIoErrorEvents),
            "imu_fifo_blocks_processed" to BigInteger.valueOf(imuFifoBlocksProcessed),
            "imu_malformed_fifo_blocks" to BigInteger.valueOf(imuMalformedFifoBlocks),
            "imu_accel_blocks_produced" to BigInteger.valueOf(imuAccelBlocksProduced),
            "imu_gyro_blocks_produced" to BigInteger.valueOf(imuGyroBlocksProduced),
            "router_accepted_blocks" to BigInteger.valueOf(routerAcceptedBlocks),
            "router_delivered_blocks" to BigInteger.valueOf(routerDeliveredBlocks),
            "router_dropped_busy" to BigInteger.valueOf(routerDroppedBusy),
            "storage_dropped_blocks" to BigInteger.valueOf(storageDroppedBlocks),
            "storage_errors" to BigInteger.valueOf(storageErrors),
            "storage_record_count" to storageRecordCount.toString().toBigInteger(),
        )
    }

    data class Capture(
        val capturedAtEpochMs: Long,
        val diagnosticStatusSupported: Boolean,
        val status: Status? = null,
        val error: String? = null,
    )

    data class CounterDelta(val values: LinkedHashMap<String, BigInteger>)

    data class SessionInfoCapture(
        val capturedAtEpochMs: Long,
        val info: WoonaV2StorageCodec.SessionInfo? = null,
        val error: String? = null,
    )

    fun decode(frame: V2Frame): Status? {
        if (frame.type != STATUS_RESPONSE || frame.payload.size != PAYLOAD_SIZE) return null
        val p = frame.payload
        val b = ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN)
        return Status(
            status = u8(p, 0),
            protocolMode = u8(p, 1),
            sessionMode = u8(p, 2),
            linkUp = u8(p, 3) != 0,
            bootLocalSessionId = u32(b, 4),
            activeStreamMask = u32(b, 8),
            supportedStreamMask = u32(b, 12),
            routerDroppedQueueFull = u32(b, 16),
            routerSinkErrors = u32(b, 20),
            transportDroppedQueueFull = u32(b, 24),
            transportTxErrors = u32(b, 28),
            batteryPercentRaw = u8(p, 32),
            baseReserved = u8(p, 33) or (u8(p, 34) shl 8) or (u8(p, 35) shl 16),
            measurementPhase = u8(p, 36),
            errorSource = u8(p, 37),
            acquisitionError = u8(p, 38),
            sessionError = u8(p, 39),
            requestedStreamMask = u32(b, 40),
            driverError = u32(b, 44),
            imuFifoOverrunEvents = u32(b, 48),
            imuIoErrorEvents = u32(b, 52),
            imuFifoBlocksProcessed = u32(b, 56),
            imuMalformedFifoBlocks = u32(b, 60),
            imuAccelBlocksProduced = u32(b, 64),
            imuGyroBlocksProduced = u32(b, 68),
            routerAcceptedBlocks = u32(b, 72),
            routerDeliveredBlocks = u32(b, 76),
            routerDroppedBusy = u32(b, 80),
            storageDroppedBlocks = u32(b, 84),
            storageErrors = u32(b, 88),
            diagnosticReserved = u32(b, 92),
            lastStorageSessionSequence = b.getLong(96).toULong(),
            storageRecordCount = b.getLong(104).toULong(),
        )
    }

    fun delta(before: Status, after: Status): CounterDelta {
        val beforeCounters = before.counters()
        val afterCounters = after.counters()
        check(beforeCounters.keys == afterCounters.keys)
        return CounterDelta(LinkedHashMap<String, BigInteger>().also { result ->
            afterCounters.forEach { (name, value) ->
                var difference = value - beforeCounters.getValue(name)
                if (name in bootCumulativeU32Counters && difference.signum() < 0)
                    difference += U32_MODULUS
                result[name] = difference
            }
        })
    }

    private val bootCumulativeU32Counters = setOf(
        "router_dropped_queue_full", "router_sink_errors",
        "transport_dropped_queue_full", "transport_tx_errors",
        "imu_fifo_overrun_events", "imu_io_error_events", "imu_fifo_blocks_processed",
        "imu_malformed_fifo_blocks", "imu_accel_blocks_produced", "imu_gyro_blocks_produced",
        "router_accepted_blocks", "router_delivered_blocks", "router_dropped_busy",
    )
    private val U32_MODULUS = BigInteger.ONE.shiftLeft(32)

    private fun u8(bytes: ByteArray, at: Int): Int = bytes[at].toInt() and 0xff
    private fun u32(buffer: ByteBuffer, at: Int): Long =
        buffer.getInt(at).toLong() and 0xffff_ffffL
}
