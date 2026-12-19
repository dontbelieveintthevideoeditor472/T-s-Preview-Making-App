package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Loads the bundled TVSim displacement map baked from the user's uploaded
 * tv_sim_displacement_map_9dfbe04e.mov (600 frames @ 30fps, 240 scanline rows, 19.98s).
 */
class TvSimMapRepository(private val context: Context) {

    @Volatile
    private var cachedMap: TvSimMapData? = null

    suspend fun loadDisplacementMap(): TvSimMapData = withContext(Dispatchers.IO) {
        cachedMap?.let { return@withContext it }

        val bytes = context.assets.open(ASSET_NAME).use { it.readBytes() }
        require(bytes.size >= HEADER_SIZE) { "TVSim displacement asset is truncated" }

        val magic = String(bytes, 0, 4, Charsets.US_ASCII)
        require(magic == "TVSM") { "Invalid TVSim displacement asset header: $magic" }

        val header = ByteBuffer.wrap(bytes, 4, 8).order(ByteOrder.LITTLE_ENDIAN)
        val frames = header.short.toInt() and 0xFFFF
        val rows = header.short.toInt() and 0xFFFF
        val durationSec = header.float

        val expectedPayload = frames * rows
        require(bytes.size >= HEADER_SIZE + expectedPayload) {
            "TVSim payload mismatch: expected $expectedPayload bytes"
        }

        val pixels = bytes.copyOfRange(HEADER_SIZE, HEADER_SIZE + expectedPayload)
        var sum = 0L
        for (b in pixels) {
            sum += (b.toInt() and 0xFF)
        }
        val meanNormalized = if (pixels.isNotEmpty()) {
            (sum.toDouble() / pixels.size / 255.0).toFloat()
        } else {
            0.5f
        }

        TvSimMapData(
            frames = frames,
            rows = rows,
            durationSec = durationSec.coerceAtLeast(1f),
            pixels = pixels,
            meanNormalized = meanNormalized,
        ).also { cachedMap = it }
    }

    companion object {
        const val ASSET_NAME = "tvsim_displacement_map.bin"
        const val SOURCE_DISPLAY_NAME = "tv_sim_displacement_map_9dfbe04e.mov"
        private const val HEADER_SIZE = 12
    }
}
