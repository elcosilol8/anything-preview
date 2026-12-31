package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Pipeline preset catalog.
 */
/** Pipeline presets (chunk A, 30 entries). */
public object PipelinePresetChunkA {
    /** Entries in chunk A. */
    public val entries: List<PipelinePresetDescriptor> = listOf(
        PipelinePresetDescriptor(
            name = "android-debug-build",
            domain = TaskDomain.BUILD,
            taskIds = listOf(
                "mergeResources",
                "processResources",
                "compileKotlin",
                "compileJava",
                "dexClasses",
                "packageApk",
            ),
            workers = 4,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "android-release-build",
            domain = TaskDomain.BUILD,
            taskIds = listOf(
                "mergeResources",
                "processResources",
                "compileKotlin",
                "minifyR8",
                "packageApk",
                "signApk",
            ),
            workers = 4,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "android-bundle",
            domain = TaskDomain.PACKAGE,
            taskIds = listOf("compileKotlin", "dexClasses", "bundleAab", "signApk"),
            workers = 4,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "library-publish",
            domain = TaskDomain.PUBLISH,
            taskIds = listOf(
                "compileKotlin",
                "packageAar",
                "sourcesJar",
                "generatePom",
                "signArtifacts",
                "publishMaven",
            ),
            workers = 2,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "jvm-library",
            domain = TaskDomain.BUILD,
            taskIds = listOf("compileKotlin", "packageJar", "unitTests"),
            workers = 4,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "preview-all",
            domain = TaskDomain.PREVIEW,
            taskIds = listOf("indexSources", "extractPreviews", "renderPreviewMatrix", "diffPreviewGoldens"),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "preview-quick",
            domain = TaskDomain.PREVIEW,
            taskIds = listOf("indexSources", "extractPreviews", "renderPreviewVariant"),
            workers = 4,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "screenshot-verify",
            domain = TaskDomain.TEST,
            taskIds = listOf("renderPreviewMatrix", "screenshotTests"),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "screenshot-record",
            domain = TaskDomain.TEST,
            taskIds = listOf("renderPreviewMatrix", "recordPreviewGoldens"),
            workers = 8,
            cacheEnabled = false,
        ),
        PipelinePresetDescriptor(
            name = "reel-render",
            domain = TaskDomain.RENDER,
            taskIds = listOf(
                "prepareAssets",
                "synthesizeVoice",
                "mixMusic",
                "renderSegment",
                "concatSegments",
                "muxAudioVideo",
                "extractCover",
            ),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "reel-render-fast",
            domain = TaskDomain.RENDER,
            taskIds = listOf("prepareAssets", "renderSegment", "concatSegments", "muxAudioVideo"),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "longform-render",
            domain = TaskDomain.RENDER,
            taskIds = listOf(
                "prepareAssets",
                "renderFrames",
                "encodeFrames",
                "muxAudioVideo",
                "transcodeVariant",
                "createHlsPlaylist",
            ),
            workers = 16,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "podcast-episode",
            domain = TaskDomain.RENDER,
            taskIds = listOf("synthesizeVoice", "mixMusic", "normalizeLoudness", "loudnessCheck"),
            workers = 2,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "analysis-full",
            domain = TaskDomain.ANALYSIS,
            taskIds = listOf(
                "ktlintCheck",
                "detektCheck",
                "androidLint",
                "unitTests",
                "coverageReport",
                "aggregateAnalysis",
            ),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "analysis-fast",
            domain = TaskDomain.ANALYSIS,
            taskIds = listOf("ktlintCheck", "detektCheck"),
            workers = 4,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "prepush",
            domain = TaskDomain.ANALYSIS,
            taskIds = listOf("ktlintCheck", "detektCheck", "unitTests", "prepushGate"),
            workers = 4,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "ci-pr",
            domain = TaskDomain.TEST,
            taskIds = listOf("compileKotlin", "unitTests", "ktlintCheck", "detektCheck", "androidLint"),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "ci-main",
            domain = TaskDomain.TEST,
            taskIds = listOf("compileKotlin", "unitTests", "instrumentationTests", "coverageReport", "packageApk"),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "ci-release",
            domain = TaskDomain.PUBLISH,
            taskIds = listOf("compileKotlin", "minifyR8", "bundleAab", "signApk", "publishPlayStore", "uploadMapping"),
            workers = 4,
            cacheEnabled = false,
        ),
        PipelinePresetDescriptor(
            name = "benchmark-suite",
            domain = TaskDomain.TEST,
            taskIds = listOf("packageApk", "benchmarkTests", "macrobenchmark", "performanceAudit"),
            workers = 2,
            cacheEnabled = false,
        ),
        PipelinePresetDescriptor(
            name = "startup-optimization",
            domain = TaskDomain.BUILD,
            taskIds = listOf("packageApk", "baselineProfile", "startupProfile", "startupTimeCheck"),
            workers = 2,
            cacheEnabled = false,
        ),
        PipelinePresetDescriptor(
            name = "size-optimization",
            domain = TaskDomain.ANALYSIS,
            taskIds = listOf("minifyR8", "packageApk", "apkSizeCheck", "dexMethodCount", "resourceShrinkCheck"),
            workers = 4,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "security-audit",
            domain = TaskDomain.ANALYSIS,
            taskIds = listOf("secretScan", "vulnerabilityScan", "licenseCheck", "dependencyGuard"),
            workers = 4,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "accessibility-audit",
            domain = TaskDomain.ANALYSIS,
            taskIds = listOf("renderPreviewMatrix", "accessibilityAudit"),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "docs-site",
            domain = TaskDomain.PUBLISH,
            taskIds = listOf("dokkaHtml", "generatePom"),
            workers = 2,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "native-build",
            domain = TaskDomain.BUILD,
            taskIds = listOf("compileNative", "linkNative", "mergeNativeLibs", "stripSymbols"),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "multiplatform-build",
            domain = TaskDomain.BUILD,
            taskIds = listOf("compileKotlin", "packageJar", "unitTests"),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "shader-render",
            domain = TaskDomain.RENDER,
            taskIds = listOf("prepareAssets", "renderShaderFrames", "encodeFrames", "muxAudioVideo"),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "motion-graphics",
            domain = TaskDomain.RENDER,
            taskIds = listOf("prepareAssets", "renderMotionGraphics", "muxAudioVideo", "extractCover"),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "physics-video",
            domain = TaskDomain.RENDER,
            taskIds = listOf("prepareAssets", "renderPhysicsScene", "muxAudioVideo"),
            workers = 8,
            cacheEnabled = true,
        ),
    )
}

/** Pipeline presets (chunk B, 6 entries). */
public object PipelinePresetChunkB {
    /** Entries in chunk B. */
    public val entries: List<PipelinePresetDescriptor> = listOf(
        PipelinePresetDescriptor(
            name = "three-d-video",
            domain = TaskDomain.RENDER,
            taskIds = listOf("prepareAssets", "renderThreeDScene", "muxAudioVideo"),
            workers = 8,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "social-publish",
            domain = TaskDomain.PUBLISH,
            taskIds = listOf("muxAudioVideo", "extractCover", "generateCaption", "publishReel", "publishThreadsPost"),
            workers = 2,
            cacheEnabled = false,
        ),
        PipelinePresetDescriptor(
            name = "golden-update",
            domain = TaskDomain.TEST,
            taskIds = listOf("renderPreviewMatrix", "recordPreviewGoldens", "apiDump"),
            workers = 8,
            cacheEnabled = false,
        ),
        PipelinePresetDescriptor(
            name = "api-compatibility",
            domain = TaskDomain.ANALYSIS,
            taskIds = listOf("compileKotlin", "apiCheck"),
            workers = 4,
            cacheEnabled = true,
        ),
        PipelinePresetDescriptor(
            name = "mutation-testing",
            domain = TaskDomain.TEST,
            taskIds = listOf("unitTests", "mutationTests"),
            workers = 16,
            cacheEnabled = false,
        ),
        PipelinePresetDescriptor(
            name = "fuzz-nightly",
            domain = TaskDomain.TEST,
            taskIds = listOf("compileKotlin", "fuzzTests"),
            workers = 16,
            cacheEnabled = false,
        ),
    )
}

/** Pipeline presets: full catalog aggregated from 2 chunk(s). */
public object PipelinePresetCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<PipelinePresetDescriptor> = PipelinePresetChunkA.entries + PipelinePresetChunkB.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a pipeline preset: task ids, workers, cache use. */
public data class PipelinePresetDescriptor(
    public val name: String,
    public val domain: TaskDomain,
    public val taskIds: List<String>,
    public val workers: Int,
    public val cacheEnabled: Boolean,
) {
    init {
        require(name.isNotBlank()) { "PipelinePresetDescriptor.name must not be blank" }
        require(workers > 0) { "workers must be > 0" }
        require(taskIds.isNotEmpty()) { "taskIds must not be empty" }
    }

    /** Number of tasks in the preset. */
    public val taskCount: Int get() = taskIds.size
}

/** Lookups over pipeline presets. */
public object PipelinePresets {
    /** Preset by name, or null. */
    public fun byName(name: String): PipelinePresetDescriptor? =
        PipelinePresetCatalog.entries.firstOrNull { descriptor -> descriptor.name == name }

    /** Presets of one domain. */
    public fun ofDomain(domain: TaskDomain): List<PipelinePresetDescriptor> =
        PipelinePresetCatalog.entries.filter { descriptor -> descriptor.domain == domain }

    /** Presets containing a task id. */
    public fun containing(taskId: String): List<PipelinePresetDescriptor> =
        PipelinePresetCatalog.entries.filter { descriptor -> taskId in descriptor.taskIds }
}
