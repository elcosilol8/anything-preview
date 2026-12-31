package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Render filter catalog (FFmpeg).
 */
/** FFmpeg filters by category (chunk A, 56 entries). */
public object RenderFilterChunkA {
    /** Entries in chunk A. */
    public val entries: List<RenderFilterDescriptor> = listOf(
        RenderFilterDescriptor(
            name = "scale",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "crop",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "pad",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "fps",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "format",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "setsar",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "setdar",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "transpose",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "hflip",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "vflip",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "rotate",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "zoompan",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "overlay",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "drawtext",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "drawbox",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "drawgrid",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "subtitles",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "ass",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "fade",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "xfade",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "blend",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "tblend",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "geq",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "lut",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "lutrgb",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "lutyuv",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "curves",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "eq",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "hue",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "colorbalance",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "colorchannelmixer",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "colorkey",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "chromakey",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "despill",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "unsharp",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "boxblur",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "gblur",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "avgblur",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "bilateral",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "nlmeans",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "hqdn3d",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "atadenoise",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "bm3d",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "deband",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "gradfun",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "vaguedenoiser",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "owdenoise",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "smartblur",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "sab",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "dctdnoiz",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "fftnoiz",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "removegrain",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "edgedetect",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "sobel",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "prewitt",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "roberts",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
    )
}

/** FFmpeg filters by category (chunk B, 56 entries). */
public object RenderFilterChunkB {
    /** Entries in chunk B. */
    public val entries: List<RenderFilterDescriptor> = listOf(
        RenderFilterDescriptor(
            name = "kirsch",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "scharr",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "negate",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "histeq",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "histogram",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "waveform",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "vectorscope",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "showinfo",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "metadata",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "select",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "trim",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "setpts",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "reverse",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "minterpolate",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "framerate",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "decimate",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "mpdecimate",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "thumbnail",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "tile",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "mosaic",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "xstack",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "hstack",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "vstack",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "split",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "asplit",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "concat",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "interleave",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "shuffleframes",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "shuffleplanes",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "extractplanes",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "mergeplanes",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "alphamerge",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "alphaextract",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "premultiply",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "unpremultiply",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "colormatrix",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "colorspace",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "zscale",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "tonemap",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "vibrance",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "vignette",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "lenscorrection",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "perspective",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "shear",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "displace",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "lagfun",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "scroll",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "stereo3d",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "swaprect",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "swapuv",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "blackdetect",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "blackframe",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "cropdetect",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "freezedetect",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "scdet",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "idet",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
    )
}

/** FFmpeg filters by category (chunk C, 56 entries). */
public object RenderFilterChunkC {
    /** Entries in chunk C. */
    public val entries: List<RenderFilterDescriptor> = listOf(
        RenderFilterDescriptor(
            name = "field",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "fieldorder",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "yadif",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "bwdif",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "w3fdif",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "nnedi",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "kerndeint",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "pullup",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "fieldmatch",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "detelecine",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "phase",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "tinterlace",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "il",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "loop",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "readeia608",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "showpalette",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "palettegen",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "paletteuse",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "haldclut",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "frei0r",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "sendcmd",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "zmq",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "movie",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "amovie",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "buffer",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "buffersink",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "null",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "anull",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "realtime",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "showcqt",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "showfreqs",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "showspectrum",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "showwaves",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "showspatial",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "spectrumsynth",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "sine",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "color",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "haldclutsrc",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "nullsrc",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "rgbtestsrc",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "smptebars",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "smptehdbars",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "testsrc",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "testsrc2",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "yuvtestsrc",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "allrgb",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "allyuv",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "cellauto",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "life",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "mandelbrot",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "gradients",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "sierpinski",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "colorchart",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "colorspectrum",
            category = "video-filter",
            mediaType = "video",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "volume",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "loudnorm",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
    )
}

/** FFmpeg filters by category (chunk D, 56 entries). */
public object RenderFilterChunkD {
    /** Entries in chunk D. */
    public val entries: List<RenderFilterDescriptor> = listOf(
        RenderFilterDescriptor(
            name = "dynaudnorm",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "acompressor",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "alimiter",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "agate",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "equalizer",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "bass",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "treble",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "highpass",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "lowpass",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "bandpass",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "bandreject",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "allpass",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "biquad",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "anequalizer",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "firequalizer",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "superequalizer",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "afftdn",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "arnndn",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "anlmdn",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "adeclick",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "adeclip",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "aderivative",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "aintegral",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "aphaser",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "aflanger",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "achorus",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "aecho",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "adelay",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "apad",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "atrim",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "asetpts",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "aresample",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "aformat",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "channelmap",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "channelsplit",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "join",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "amerge",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "amix",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "acrossfade",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "afade",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "silenceremove",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "silencedetect",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "astats",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "astreamselect",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "aselect",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "sidechaincompress",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "sidechaingate",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "speechnorm",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "ebur128",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "aphaseshift",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "apulsator",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "areverse",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "atempo",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "rubberband",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "asetrate",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "afir",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
    )
}

/** FFmpeg filters by category (chunk E, 20 entries). */
public object RenderFilterChunkE {
    /** Entries in chunk E. */
    public val entries: List<RenderFilterDescriptor> = listOf(
        RenderFilterDescriptor(
            name = "amultiply",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "anlms",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "headphone",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "stereotools",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "stereowiden",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "surround",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "pan",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "earwax",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "bs2b",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "volumedetect",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "showvolume",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "showwavespic",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "showspectrumpic",
            category = "audio-filter",
            mediaType = "audio",
            isSource = false,
        ),
        RenderFilterDescriptor(
            name = "anoisesrc",
            category = "source-filter",
            mediaType = "video",
            isSource = true,
        ),
        RenderFilterDescriptor(
            name = "aevalsrc",
            category = "source-filter",
            mediaType = "video",
            isSource = true,
        ),
        RenderFilterDescriptor(
            name = "hilbert",
            category = "source-filter",
            mediaType = "video",
            isSource = true,
        ),
        RenderFilterDescriptor(
            name = "sinc",
            category = "source-filter",
            mediaType = "video",
            isSource = true,
        ),
        RenderFilterDescriptor(
            name = "aphasemeter",
            category = "source-filter",
            mediaType = "video",
            isSource = true,
        ),
        RenderFilterDescriptor(
            name = "avectorscope",
            category = "source-filter",
            mediaType = "video",
            isSource = true,
        ),
        RenderFilterDescriptor(
            name = "abuffer",
            category = "source-filter",
            mediaType = "video",
            isSource = true,
        ),
    )
}

/** FFmpeg filters by category: full catalog aggregated from 5 chunk(s). */
public object RenderFilterCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<RenderFilterDescriptor> =
        RenderFilterChunkA.entries + RenderFilterChunkB.entries + RenderFilterChunkC.entries +
            RenderFilterChunkD.entries +
            RenderFilterChunkE.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of an FFmpeg filter. */
public data class RenderFilterDescriptor(
    public val name: String,
    public val category: String,
    public val mediaType: String,
    public val isSource: Boolean,
) {
    init {
        require(name.isNotBlank()) { "RenderFilterDescriptor.name must not be blank" }
    }
}

/** Lookups over the render filter catalog. */
public object RenderFilters {
    /** Descriptor by name, or null. */
    public fun byName(name: String): RenderFilterDescriptor? =
        RenderFilterCatalog.entries.firstOrNull { descriptor -> descriptor.name == name }

    /** Filters of one category. */
    public fun ofCategory(category: String): List<RenderFilterDescriptor> =
        RenderFilterCatalog.entries.filter { descriptor -> descriptor.category == category }

    /** Video filters. */
    public fun videoFilters(): List<RenderFilterDescriptor> =
        RenderFilterCatalog.entries.filter { descriptor -> descriptor.mediaType == "video" }

    /** Audio filters. */
    public fun audioFilters(): List<RenderFilterDescriptor> =
        RenderFilterCatalog.entries.filter { descriptor -> descriptor.mediaType == "audio" }

    /** Validate a filter chain, returning unknown filter names. */
    public fun unknownInChain(chain: List<String>): List<String> =
        chain.map { part -> part.substringBefore('=').substringBefore(':') }
            .filter { name -> byName(name) == null }
            .distinct()

    /** True when [name] is known. */
    public fun isKnown(name: String): Boolean = byName(name) != null
}
