package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Artifact format catalogs: resolutions, audio, frame rates.
 */
/** Render resolutions (chunk A, 40 entries). */
public object RenderResolutionChunkA {
    /** Entries in chunk A. */
    public val entries: List<RenderResolutionDescriptor> = listOf(
        RenderResolutionDescriptor(
            name = "240p",
            widthPx = 426,
            heightPx = 240,
            aspectRatio = 1.7750,
            isVertical = false,
            megapixels = 0.10,
        ),
        RenderResolutionDescriptor(
            name = "360p",
            widthPx = 640,
            heightPx = 360,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 0.23,
        ),
        RenderResolutionDescriptor(
            name = "480p",
            widthPx = 854,
            heightPx = 480,
            aspectRatio = 1.7792,
            isVertical = false,
            megapixels = 0.41,
        ),
        RenderResolutionDescriptor(
            name = "720p",
            widthPx = 1280,
            heightPx = 720,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 0.92,
        ),
        RenderResolutionDescriptor(
            name = "1080p",
            widthPx = 1920,
            heightPx = 1080,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 2.07,
        ),
        RenderResolutionDescriptor(
            name = "1440p",
            widthPx = 2560,
            heightPx = 1440,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 3.69,
        ),
        RenderResolutionDescriptor(
            name = "2160p-4K",
            widthPx = 3840,
            heightPx = 2160,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 8.29,
        ),
        RenderResolutionDescriptor(
            name = "4320p-8K",
            widthPx = 7680,
            heightPx = 4320,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 33.18,
        ),
        RenderResolutionDescriptor(
            name = "vertical-720x1280",
            widthPx = 720,
            heightPx = 1280,
            aspectRatio = 0.5625,
            isVertical = true,
            megapixels = 0.92,
        ),
        RenderResolutionDescriptor(
            name = "vertical-1080x1920",
            widthPx = 1080,
            heightPx = 1920,
            aspectRatio = 0.5625,
            isVertical = true,
            megapixels = 2.07,
        ),
        RenderResolutionDescriptor(
            name = "vertical-1440x2560",
            widthPx = 1440,
            heightPx = 2560,
            aspectRatio = 0.5625,
            isVertical = true,
            megapixels = 3.69,
        ),
        RenderResolutionDescriptor(
            name = "square-1080",
            widthPx = 1080,
            heightPx = 1080,
            aspectRatio = 1.0000,
            isVertical = false,
            megapixels = 1.17,
        ),
        RenderResolutionDescriptor(
            name = "square-720",
            widthPx = 720,
            heightPx = 720,
            aspectRatio = 1.0000,
            isVertical = false,
            megapixels = 0.52,
        ),
        RenderResolutionDescriptor(
            name = "portrait-4x5",
            widthPx = 1080,
            heightPx = 1350,
            aspectRatio = 0.8000,
            isVertical = true,
            megapixels = 1.46,
        ),
        RenderResolutionDescriptor(
            name = "landscape-16x9",
            widthPx = 1920,
            heightPx = 1080,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 2.07,
        ),
        RenderResolutionDescriptor(
            name = "ultrawide-21x9",
            widthPx = 2560,
            heightPx = 1080,
            aspectRatio = 2.3704,
            isVertical = false,
            megapixels = 2.76,
        ),
        RenderResolutionDescriptor(
            name = "cinema-2.39",
            widthPx = 2048,
            heightPx = 858,
            aspectRatio = 2.3869,
            isVertical = false,
            megapixels = 1.76,
        ),
        RenderResolutionDescriptor(
            name = "dcp-2k",
            widthPx = 2048,
            heightPx = 1080,
            aspectRatio = 1.8963,
            isVertical = false,
            megapixels = 2.21,
        ),
        RenderResolutionDescriptor(
            name = "dcp-4k",
            widthPx = 4096,
            heightPx = 2160,
            aspectRatio = 1.8963,
            isVertical = false,
            megapixels = 8.85,
        ),
        RenderResolutionDescriptor(
            name = "vga",
            widthPx = 640,
            heightPx = 480,
            aspectRatio = 1.3333,
            isVertical = false,
            megapixels = 0.31,
        ),
        RenderResolutionDescriptor(
            name = "svga",
            widthPx = 800,
            heightPx = 600,
            aspectRatio = 1.3333,
            isVertical = false,
            megapixels = 0.48,
        ),
        RenderResolutionDescriptor(
            name = "xga",
            widthPx = 1024,
            heightPx = 768,
            aspectRatio = 1.3333,
            isVertical = false,
            megapixels = 0.79,
        ),
        RenderResolutionDescriptor(
            name = "wxga",
            widthPx = 1280,
            heightPx = 800,
            aspectRatio = 1.6000,
            isVertical = false,
            megapixels = 1.02,
        ),
        RenderResolutionDescriptor(
            name = "sxga",
            widthPx = 1280,
            heightPx = 1024,
            aspectRatio = 1.2500,
            isVertical = false,
            megapixels = 1.31,
        ),
        RenderResolutionDescriptor(
            name = "uxga",
            widthPx = 1600,
            heightPx = 1200,
            aspectRatio = 1.3333,
            isVertical = false,
            megapixels = 1.92,
        ),
        RenderResolutionDescriptor(
            name = "fhd-plus",
            widthPx = 2160,
            heightPx = 1080,
            aspectRatio = 2.0000,
            isVertical = false,
            megapixels = 2.33,
        ),
        RenderResolutionDescriptor(
            name = "qhd-plus",
            widthPx = 3200,
            heightPx = 1440,
            aspectRatio = 2.2222,
            isVertical = false,
            megapixels = 4.61,
        ),
        RenderResolutionDescriptor(
            name = "watch-466",
            widthPx = 466,
            heightPx = 466,
            aspectRatio = 1.0000,
            isVertical = false,
            megapixels = 0.22,
        ),
        RenderResolutionDescriptor(
            name = "watch-390",
            widthPx = 390,
            heightPx = 390,
            aspectRatio = 1.0000,
            isVertical = false,
            megapixels = 0.15,
        ),
        RenderResolutionDescriptor(
            name = "tv-720p",
            widthPx = 1280,
            heightPx = 720,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 0.92,
        ),
        RenderResolutionDescriptor(
            name = "tv-1080i",
            widthPx = 1920,
            heightPx = 1080,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 2.07,
        ),
        RenderResolutionDescriptor(
            name = "thumbnail-320",
            widthPx = 320,
            heightPx = 180,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 0.06,
        ),
        RenderResolutionDescriptor(
            name = "thumbnail-640",
            widthPx = 640,
            heightPx = 360,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 0.23,
        ),
        RenderResolutionDescriptor(
            name = "cover-1080x1920",
            widthPx = 1080,
            heightPx = 1920,
            aspectRatio = 0.5625,
            isVertical = true,
            megapixels = 2.07,
        ),
        RenderResolutionDescriptor(
            name = "banner-2560x1440",
            widthPx = 2560,
            heightPx = 1440,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 3.69,
        ),
        RenderResolutionDescriptor(
            name = "og-image",
            widthPx = 1200,
            heightPx = 630,
            aspectRatio = 1.9048,
            isVertical = false,
            megapixels = 0.76,
        ),
        RenderResolutionDescriptor(
            name = "twitter-card",
            widthPx = 1200,
            heightPx = 675,
            aspectRatio = 1.7778,
            isVertical = false,
            megapixels = 0.81,
        ),
        RenderResolutionDescriptor(
            name = "linkedin-post",
            widthPx = 1200,
            heightPx = 627,
            aspectRatio = 1.9139,
            isVertical = false,
            megapixels = 0.75,
        ),
        RenderResolutionDescriptor(
            name = "pinterest-pin",
            widthPx = 1000,
            heightPx = 1500,
            aspectRatio = 0.6667,
            isVertical = true,
            megapixels = 1.50,
        ),
        RenderResolutionDescriptor(
            name = "story-1080x1920",
            widthPx = 1080,
            heightPx = 1920,
            aspectRatio = 0.5625,
            isVertical = true,
            megapixels = 2.07,
        ),
    )
}

/** Render resolutions: full catalog aggregated from 1 chunk(s). */
public object RenderResolutionCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<RenderResolutionDescriptor> = RenderResolutionChunkA.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Audio formats (chunk A, 21 entries). */
public object AudioFormatChunkA {
    /** Entries in chunk A. */
    public val entries: List<AudioFormatDescriptor> = listOf(
        AudioFormatDescriptor(
            name = "telephone",
            sampleRateHz = 8000,
            channels = 1,
            bitDepth = 16,
            bytesPerSecond = 16000,
        ),
        AudioFormatDescriptor(
            name = "voip-wideband",
            sampleRateHz = 16000,
            channels = 1,
            bitDepth = 16,
            bytesPerSecond = 32000,
        ),
        AudioFormatDescriptor(
            name = "podcast-mono",
            sampleRateHz = 44100,
            channels = 1,
            bitDepth = 16,
            bytesPerSecond = 88200,
        ),
        AudioFormatDescriptor(
            name = "cd",
            sampleRateHz = 44100,
            channels = 2,
            bitDepth = 16,
            bytesPerSecond = 176400,
        ),
        AudioFormatDescriptor(
            name = "dvd",
            sampleRateHz = 48000,
            channels = 2,
            bitDepth = 16,
            bytesPerSecond = 192000,
        ),
        AudioFormatDescriptor(
            name = "broadcast",
            sampleRateHz = 48000,
            channels = 2,
            bitDepth = 24,
            bytesPerSecond = 288000,
        ),
        AudioFormatDescriptor(
            name = "hi-res-96k",
            sampleRateHz = 96000,
            channels = 2,
            bitDepth = 24,
            bytesPerSecond = 576000,
        ),
        AudioFormatDescriptor(
            name = "hi-res-192k",
            sampleRateHz = 192000,
            channels = 2,
            bitDepth = 24,
            bytesPerSecond = 1152000,
        ),
        AudioFormatDescriptor(
            name = "studio-88k",
            sampleRateHz = 88200,
            channels = 2,
            bitDepth = 24,
            bytesPerSecond = 529200,
        ),
        AudioFormatDescriptor(
            name = "surround-5.1",
            sampleRateHz = 48000,
            channels = 6,
            bitDepth = 24,
            bytesPerSecond = 864000,
        ),
        AudioFormatDescriptor(
            name = "surround-7.1",
            sampleRateHz = 48000,
            channels = 8,
            bitDepth = 24,
            bytesPerSecond = 1152000,
        ),
        AudioFormatDescriptor(
            name = "atmos-7.1.4",
            sampleRateHz = 48000,
            channels = 12,
            bitDepth = 24,
            bytesPerSecond = 1728000,
        ),
        AudioFormatDescriptor(
            name = "reel-audio",
            sampleRateHz = 44100,
            channels = 2,
            bitDepth = 16,
            bytesPerSecond = 176400,
        ),
        AudioFormatDescriptor(
            name = "shorts-audio",
            sampleRateHz = 44100,
            channels = 2,
            bitDepth = 16,
            bytesPerSecond = 176400,
        ),
        AudioFormatDescriptor(
            name = "tiktok-audio",
            sampleRateHz = 44100,
            channels = 2,
            bitDepth = 16,
            bytesPerSecond = 176400,
        ),
        AudioFormatDescriptor(
            name = "voice-note",
            sampleRateHz = 16000,
            channels = 1,
            bitDepth = 16,
            bytesPerSecond = 32000,
        ),
        AudioFormatDescriptor(
            name = "dictation",
            sampleRateHz = 16000,
            channels = 1,
            bitDepth = 16,
            bytesPerSecond = 32000,
        ),
        AudioFormatDescriptor(
            name = "hearing-aid",
            sampleRateHz = 32000,
            channels = 2,
            bitDepth = 16,
            bytesPerSecond = 128000,
        ),
        AudioFormatDescriptor(
            name = "game-audio",
            sampleRateHz = 48000,
            channels = 2,
            bitDepth = 16,
            bytesPerSecond = 192000,
        ),
        AudioFormatDescriptor(
            name = "film-48k",
            sampleRateHz = 48000,
            channels = 2,
            bitDepth = 24,
            bytesPerSecond = 288000,
        ),
        AudioFormatDescriptor(
            name = "archive-96k",
            sampleRateHz = 96000,
            channels = 2,
            bitDepth = 32,
            bytesPerSecond = 768000,
        ),
    )
}

/** Audio formats: full catalog aggregated from 1 chunk(s). */
public object AudioFormatCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<AudioFormatDescriptor> = AudioFormatChunkA.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Frame rates (chunk A, 14 entries). */
public object FrameRateChunkA {
    /** Entries in chunk A. */
    public val entries: List<FrameRateDescriptor> = listOf(
        FrameRateDescriptor(
            name = "12fps",
            framesPerSecond = 12,
            frameDurationMs = 83.33,
            useCase = "animation",
        ),
        FrameRateDescriptor(
            name = "15fps",
            framesPerSecond = 15,
            frameDurationMs = 66.67,
            useCase = "timelapse",
        ),
        FrameRateDescriptor(
            name = "18fps",
            framesPerSecond = 18,
            frameDurationMs = 55.56,
            useCase = "video",
        ),
        FrameRateDescriptor(
            name = "20fps",
            framesPerSecond = 20,
            frameDurationMs = 50.00,
            useCase = "video",
        ),
        FrameRateDescriptor(
            name = "24fps",
            framesPerSecond = 24,
            frameDurationMs = 41.67,
            useCase = "cinema",
        ),
        FrameRateDescriptor(
            name = "25fps",
            framesPerSecond = 25,
            frameDurationMs = 40.00,
            useCase = "pal-broadcast",
        ),
        FrameRateDescriptor(
            name = "30fps",
            framesPerSecond = 30,
            frameDurationMs = 33.33,
            useCase = "standard-video",
        ),
        FrameRateDescriptor(
            name = "48fps",
            framesPerSecond = 48,
            frameDurationMs = 20.83,
            useCase = "high-frame-rate-cinema",
        ),
        FrameRateDescriptor(
            name = "50fps",
            framesPerSecond = 50,
            frameDurationMs = 20.00,
            useCase = "pal-sport",
        ),
        FrameRateDescriptor(
            name = "60fps",
            framesPerSecond = 60,
            frameDurationMs = 16.67,
            useCase = "smooth-video",
        ),
        FrameRateDescriptor(
            name = "90fps",
            framesPerSecond = 90,
            frameDurationMs = 11.11,
            useCase = "vr",
        ),
        FrameRateDescriptor(
            name = "120fps",
            framesPerSecond = 120,
            frameDurationMs = 8.33,
            useCase = "slow-motion-source",
        ),
        FrameRateDescriptor(
            name = "144fps",
            framesPerSecond = 144,
            frameDurationMs = 6.94,
            useCase = "gaming",
        ),
        FrameRateDescriptor(
            name = "240fps",
            framesPerSecond = 240,
            frameDurationMs = 4.17,
            useCase = "slow-motion",
        ),
    )
}

/** Frame rates: full catalog aggregated from 1 chunk(s). */
public object FrameRateCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<FrameRateDescriptor> = FrameRateChunkA.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a render resolution. */
public data class RenderResolutionDescriptor(
    public val name: String,
    public val widthPx: Int,
    public val heightPx: Int,
    public val aspectRatio: Double,
    public val isVertical: Boolean,
    public val megapixels: Double,
) {
    init {
        require(widthPx > 0 && heightPx > 0) { "dimensions must be > 0" }
    }

    /** Render spec at this resolution. */
    public fun toRenderSpec(fps: Int = 30, durationMs: Long = 60000): RenderSpec =
        RenderSpec(widthPx = widthPx, heightPx = heightPx, fps = fps, durationMs = durationMs)
}

/** Descriptor of an audio format. */
public data class AudioFormatDescriptor(
    public val name: String,
    public val sampleRateHz: Int,
    public val channels: Int,
    public val bitDepth: Int,
    public val bytesPerSecond: Int,
) {
    init {
        require(sampleRateHz > 0) { "sampleRateHz must be > 0" }
        require(channels > 0) { "channels must be > 0" }
    }

    /** Uncompressed size for [durationMs]. */
    public fun uncompressedBytes(durationMs: Long): Long = bytesPerSecond * durationMs / 1000
}

/** Descriptor of a frame rate. */
public data class FrameRateDescriptor(
    public val name: String,
    public val framesPerSecond: Int,
    public val frameDurationMs: Double,
    public val useCase: String,
) {
    init {
        require(framesPerSecond > 0) { "framesPerSecond must be > 0" }
    }

    /** Frames in [durationMs]. */
    public fun framesIn(durationMs: Long): Long = durationMs * framesPerSecond / 1000
}

/** Lookups over artifact format catalogs. */
public object ArtifactFormats {
    /** Resolution by name, or null. */
    public fun resolution(name: String): RenderResolutionDescriptor? =
        RenderResolutionCatalog.entries.firstOrNull { descriptor -> descriptor.name == name }

    /** Vertical resolutions. */
    public fun verticalResolutions(): List<RenderResolutionDescriptor> =
        RenderResolutionCatalog.entries.filter { descriptor -> descriptor.isVertical }

    /** Audio format by name, or null. */
    public fun audioFormat(name: String): AudioFormatDescriptor? =
        AudioFormatCatalog.entries.firstOrNull { descriptor -> descriptor.name == name }

    /** Frame rate by fps, or null. */
    public fun frameRate(fps: Int): FrameRateDescriptor? =
        FrameRateCatalog.entries.firstOrNull { descriptor -> descriptor.framesPerSecond == fps }
}
