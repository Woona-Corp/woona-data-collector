package com.example.myapplication.storage

import com.example.myapplication.protocol.WoonaV2StorageCodec
import org.junit.Assert.assertTrue
import org.junit.Test

class V2StoredSourceSequenceDiagnosticsTest {
    private fun record(stream: Int, source: Long, flags: Int = 1) = WoonaV2StorageCodec.StoredRecord(
        sessionSequence = 9L,
        recordSequence = 0L,
        sourceSequence = source,
        timestampUs = 1L,
        nativeRateHz = 1_000L,
        sampleCount = 1,
        flags = flags,
        streamId = stream,
        format = 1,
        channelCount = 1,
        samples = byteArrayOf(0, 0),
    )

    @Test fun reportsPerStreamAcquisitionGapsWithoutMixingStreams() {
        val diagnostics = V2StoredSourceSequenceDiagnostics()
        diagnostics.observe(record(1, 10L))
        diagnostics.observe(record(2, 100L))
        diagnostics.observe(record(1, 13L, flags = 3))
        diagnostics.observe(record(2, 101L))

        val summary = diagnostics.summary()
        assertTrue(summary.contains("source_sequence_gap_events=1"))
        assertTrue(summary.contains("missing_source_blocks=2"))
        assertTrue(summary.contains("producer_discontinuities=1"))
        assertTrue(summary.contains("1:1/2/1"))
        assertTrue(summary.contains("2:0/0/0"))
    }
}
