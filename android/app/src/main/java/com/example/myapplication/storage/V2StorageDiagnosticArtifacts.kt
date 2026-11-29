package com.example.myapplication.storage

import com.example.myapplication.protocol.WoonaV2StorageDiagnostics
import java.math.BigInteger
import org.json.JSONObject

/** Stable JSON representation of best-effort V2 STORAGE diagnostic sidecars. */
object V2StorageDiagnosticArtifacts {
    fun statusJson(
        snapshotName: String,
        capture: WoonaV2StorageDiagnostics.Capture,
        before: WoonaV2StorageDiagnostics.Capture? = null,
        storageSessionSequence: Long? = null,
    ): JSONObject {
        require(snapshotName == "before" || snapshotName == "after")
        val json = JSONObject()
            .put("schema", "woona.v2.storage-diagnostic.v1")
            .put("snapshot", snapshotName)
            .put("captured_at_epoch_ms", capture.capturedAtEpochMs)
            .put("wire_payload_bytes", WoonaV2StorageDiagnostics.PAYLOAD_SIZE)
            .put("diagnostic_status_supported", capture.diagnosticStatusSupported)
            .put("valid", capture.status != null)
        storageSessionSequence?.let { json.put("storage_session_seq", it.toString()) }
        capture.error?.let { json.put("error", it) }
        capture.status?.let { status ->
            json.put("status", status.status)
                .put("protocol_mode", status.protocolMode)
                .put("session_mode", status.sessionMode)
                .put("link_up", status.linkUp)
                .put("boot_local_session_id", status.bootLocalSessionId)
                .put("active_stream_mask", status.activeStreamMask)
                .put("supported_stream_mask", status.supportedStreamMask)
                .put("router_dropped_queue_full", status.routerDroppedQueueFull)
                .put("router_sink_errors", status.routerSinkErrors)
                .put("transport_dropped_queue_full", status.transportDroppedQueueFull)
                .put("transport_tx_errors", status.transportTxErrors)
                .put("battery_percent_raw", status.batteryPercentRaw)
                .put("battery_percent", status.batteryPercent ?: JSONObject.NULL)
                .put("base_reserved", status.baseReserved)
                .put("measurement_phase", status.measurementPhase)
                .put("error_source", status.errorSource)
                .put("acquisition_error", status.acquisitionError)
                .put("session_error", status.sessionError)
                .put("requested_stream_mask", status.requestedStreamMask)
                .put("driver_error", status.driverError)
                .put("imu_fifo_overrun_events", status.imuFifoOverrunEvents)
                .put("imu_io_error_events", status.imuIoErrorEvents)
                .put("imu_fifo_blocks_processed", status.imuFifoBlocksProcessed)
                .put("imu_malformed_fifo_blocks", status.imuMalformedFifoBlocks)
                .put("imu_accel_blocks_produced", status.imuAccelBlocksProduced)
                .put("imu_gyro_blocks_produced", status.imuGyroBlocksProduced)
                .put("router_accepted_blocks", status.routerAcceptedBlocks)
                .put("router_delivered_blocks", status.routerDeliveredBlocks)
                .put("router_dropped_busy", status.routerDroppedBusy)
                .put("storage_dropped_blocks", status.storageDroppedBlocks)
                .put("storage_errors", status.storageErrors)
                .put("diagnostic_reserved", status.diagnosticReserved)
                .put("last_storage_session_seq", status.lastStorageSessionSequence.toString())
                .put("storage_record_count", exactJsonNumber(status.storageRecordCount.toString().toBigInteger()))
        }
        if (snapshotName == "after") {
            val beforeStatus = before?.status
            val afterStatus = capture.status
            if (beforeStatus != null && afterStatus != null) {
                val delta = JSONObject()
                WoonaV2StorageDiagnostics.delta(beforeStatus, afterStatus).values.forEach { (name, value) ->
                    delta.put(name, exactJsonNumber(value))
                }
                json.put("delta_from_diag_before", delta)
            } else {
                json.put("delta_from_diag_before", JSONObject.NULL)
                    .put("delta_unavailable_reason", "A valid before and after diagnostic STATUS is required")
            }
        }
        return json
    }

    fun sessionInfoJson(
        capture: WoonaV2StorageDiagnostics.SessionInfoCapture,
        requestedStorageSessionSequence: Long,
    ): JSONObject {
        val json = JSONObject()
            .put("schema", "woona.v2.stored-session-info.v1")
            .put("captured_at_epoch_ms", capture.capturedAtEpochMs)
            .put("requested_storage_session_seq", requestedStorageSessionSequence.toString())
            .put("available", capture.info != null)
        capture.error?.let { json.put("error", it) }
        capture.info?.let { info ->
            json.put("status", info.status)
                .put("state", info.state)
                .put("end_reason", info.endReason)
                .put("reserved", info.reserved)
                .put("stream_mask", info.streamMask)
                .put("storage_session_seq", info.sequence.toString())
                .put("start_timestamp_us", info.startTimestampUs)
                .put("end_timestamp_us", info.endTimestampUs)
                .put("requested_duration_s", info.requestedDurationSeconds)
                .put("dropped_blocks", info.droppedBlocks)
                .put("record_count", info.recordCount)
                .put("sample_payload_bytes", info.samplePayloadBytes)
                .put("server_receipt_id", info.serverReceiptId.toString())
                .put("ack_timestamp_us", info.ackTimestampUs)
                .put("start_generation", info.startGeneration)
                .put("start_lba", info.startLba)
                .put("end_generation", info.endGeneration)
                .put("end_lba", info.endLba)
        }
        return json
    }

    private fun exactJsonNumber(value: BigInteger): Any =
        if (value.bitLength() < 63) value.toLong() else value.toString()
}
