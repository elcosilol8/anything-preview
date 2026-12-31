package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Social platform media specification catalog.
 */
/** Social platform media specifications (chunk A, 26 entries). */
public object SocialPlatformChunkA {
    /** Entries in chunk A. */
    public val entries: List<SocialPlatformDescriptor> = listOf(
        SocialPlatformDescriptor(
            name = "instagram-reel",
            widthPx = 1080,
            heightPx = 1920,
            maxDurationSec = 90,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "instagram-post",
            widthPx = 1080,
            heightPx = 1350,
            maxDurationSec = 60,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "instagram-story",
            widthPx = 1080,
            heightPx = 1920,
            maxDurationSec = 60,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "instagram-square",
            widthPx = 1080,
            heightPx = 1080,
            maxDurationSec = 60,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "tiktok",
            widthPx = 1080,
            heightPx = 1920,
            maxDurationSec = 600,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "youtube-shorts",
            widthPx = 1080,
            heightPx = 1920,
            maxDurationSec = 60,
            fps = 30,
            videoBitrateKbps = 12000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "youtube-1080p",
            widthPx = 1920,
            heightPx = 1080,
            maxDurationSec = 43200,
            fps = 30,
            videoBitrateKbps = 12000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "youtube-4k",
            widthPx = 3840,
            heightPx = 2160,
            maxDurationSec = 43200,
            fps = 30,
            videoBitrateKbps = 45000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "threads-video",
            widthPx = 1080,
            heightPx = 1920,
            maxDurationSec = 300,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "x-video",
            widthPx = 1920,
            heightPx = 1080,
            maxDurationSec = 140,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "facebook-reel",
            widthPx = 1080,
            heightPx = 1920,
            maxDurationSec = 90,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "facebook-video",
            widthPx = 1920,
            heightPx = 1080,
            maxDurationSec = 14400,
            fps = 30,
            videoBitrateKbps = 12000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "linkedin-video",
            widthPx = 1920,
            heightPx = 1080,
            maxDurationSec = 600,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "pinterest-pin",
            widthPx = 1000,
            heightPx = 1500,
            maxDurationSec = 60,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "snapchat-spotlight",
            widthPx = 1080,
            heightPx = 1920,
            maxDurationSec = 60,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "twitch-stream",
            widthPx = 1920,
            heightPx = 1080,
            maxDurationSec = 86400,
            fps = 60,
            videoBitrateKbps = 6000,
            mediaKind = "stream",
        ),
        SocialPlatformDescriptor(
            name = "kick-stream",
            widthPx = 1920,
            heightPx = 1080,
            maxDurationSec = 86400,
            fps = 60,
            videoBitrateKbps = 8000,
            mediaKind = "stream",
        ),
        SocialPlatformDescriptor(
            name = "podcast-video",
            widthPx = 1920,
            heightPx = 1080,
            maxDurationSec = 7200,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "podcast-audio",
            widthPx = 0,
            heightPx = 0,
            maxDurationSec = 7200,
            fps = 0,
            videoBitrateKbps = 192,
            mediaKind = "audio",
        ),
        SocialPlatformDescriptor(
            name = "spotify-canvas",
            widthPx = 720,
            heightPx = 1280,
            maxDurationSec = 8,
            fps = 30,
            videoBitrateKbps = 4000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "whatsapp-status",
            widthPx = 1080,
            heightPx = 1920,
            maxDurationSec = 30,
            fps = 30,
            videoBitrateKbps = 4000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "telegram-video",
            widthPx = 1080,
            heightPx = 1920,
            maxDurationSec = 3600,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "discord-video",
            widthPx = 1920,
            heightPx = 1080,
            maxDurationSec = 600,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "vimeo-1080p",
            widthPx = 1920,
            heightPx = 1080,
            maxDurationSec = 7200,
            fps = 30,
            videoBitrateKbps = 12000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "rumble-video",
            widthPx = 1920,
            heightPx = 1080,
            maxDurationSec = 7200,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
        SocialPlatformDescriptor(
            name = "odysee-video",
            widthPx = 1920,
            heightPx = 1080,
            maxDurationSec = 7200,
            fps = 30,
            videoBitrateKbps = 8000,
            mediaKind = "video",
        ),
    )
}

/** Social platform media specifications: full catalog aggregated from 1 chunk(s). */
public object SocialPlatformCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<SocialPlatformDescriptor> = SocialPlatformChunkA.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a social platform media specification. */
public data class SocialPlatformDescriptor(
    public val name: String,
    public val widthPx: Int,
    public val heightPx: Int,
    public val maxDurationSec: Int,
    public val fps: Int,
    public val videoBitrateKbps: Int,
    public val mediaKind: String,
) {
    init {
        require(name.isNotBlank()) { "SocialPlatformDescriptor.name must not be blank" }
        require(maxDurationSec > 0) { "maxDurationSec must be > 0" }
    }

    /** True for vertical video. */
    public val isVertical: Boolean get() = heightPx > widthPx

    /** Render spec for a clip of [durationMs] on this platform. */
    public fun toRenderSpec(durationMs: Long): RenderSpec {
        require(durationMs <= maxDurationSec * 1000L) {
            "duration ${durationMs}ms exceeds $name limit ${maxDurationSec}s"
        }
        return RenderSpec(
            widthPx = widthPx.coerceAtLeast(2),
            heightPx = heightPx.coerceAtLeast(2),
            fps = fps.coerceAtLeast(1),
            durationMs = durationMs,
            videoBitrateKbps = videoBitrateKbps,
        )
    }
}

/** Lookups over social platform specs. */
public object SocialPlatforms {
    /** Platform by name, or null. */
    public fun byName(name: String): SocialPlatformDescriptor? =
        SocialPlatformCatalog.entries.firstOrNull { descriptor -> descriptor.name == name }

    /** Vertical-video platforms. */
    public fun vertical(): List<SocialPlatformDescriptor> =
        SocialPlatformCatalog.entries.filter { descriptor -> descriptor.isVertical }

    /** Platforms accepting at least [durationSec]. */
    public fun accepting(durationSec: Int): List<SocialPlatformDescriptor> =
        SocialPlatformCatalog.entries.filter { descriptor -> descriptor.maxDurationSec >= durationSec }
}
