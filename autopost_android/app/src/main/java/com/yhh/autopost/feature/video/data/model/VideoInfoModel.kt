package com.yhh.autopost.feature.video.data.model

import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaFormat

/** What we learn by reading the video file (the Mac tool used ffprobe for this). */
data class VideoInfoModel(
    val displayName: String,
    val sizeBytes: Long,
    val containerMime: String,
    val videoMime: String,
    val width: Int,
    val height: Int,
    val colorTransfer: Int?,
    val profile: Int?,
) {
    /** HDR (HLG / PQ), Dolby Vision, or 10-bit HEVC: what made TikTok fail. */
    val isHdrOr10Bit: Boolean
        get() = colorTransfer == MediaFormat.COLOR_TRANSFER_HLG ||
            colorTransfer == MediaFormat.COLOR_TRANSFER_ST2084 ||
            videoMime == MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION ||
            (
                videoMime == MediaFormat.MIMETYPE_VIDEO_HEVC && profile in setOf(
                    CodecProfileLevel.HEVCProfileMain10,
                    CodecProfileLevel.HEVCProfileMain10HDR10,
                    CodecProfileLevel.HEVCProfileMain10HDR10Plus,
                )
            )

    val shortSide: Int get() = minOf(width, height)

    /** Same rule as the Mac tool's `needs_convert`. */
    val needsConvert: Boolean
        get() = isHdrOr10Bit || videoMime != MediaFormat.MIMETYPE_VIDEO_AVC || shortSide > 1080

    fun describe(): String = buildString {
        append("${width}x$height ${videoMime.substringAfter('/')}")
        if (isHdrOr10Bit) append(" HDR/10-bit")
        append(", ${sizeBytes / 1_000_000} MB")
    }
}
