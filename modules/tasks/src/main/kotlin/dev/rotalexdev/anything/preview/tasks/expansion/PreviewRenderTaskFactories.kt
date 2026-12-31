package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Preview/render task factories.
 */
/** Preview/render task factories (chunk A). */
public object PreviewRenderTaskFactoriesChunkA {
    /** Task factory: indexSources (preview/prepare). */
    public fun indexSources(dependencies: List<String> = emptyList(), estimatedMs: Long = 3000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("indexSources"),
            name = "indexSources",
            domain = TaskDomain.PREVIEW,
            stage = TaskStage.PREPARE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
            ),
            outputs = listOf(
                TypedOutput(name = "index", kind = OutputKind.FILE),
            ),
            resources = ResourceRequirement.STANDARD,
            estimatedMs = estimatedMs,
            actionId = "indexSources",
        )

    /** Task factory: extractPreviews (preview/generate). */
    public fun extractPreviews(
        dependencies: List<String> = listOf("indexSources"),
        estimatedMs: Long = 1000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("extractPreviews"),
        name = "extractPreviews",
        domain = TaskDomain.PREVIEW,
        stage = TaskStage.GENERATE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "index", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "previews", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "extractPreviews",
    )

    /** Task factory: renderPreviewVariant (preview/render). */
    public fun renderPreviewVariant(
        dependencies: List<String> = listOf("extractPreviews"),
        estimatedMs: Long = 800,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("renderPreviewVariant"),
        name = "renderPreviewVariant",
        domain = TaskDomain.PREVIEW,
        stage = TaskStage.RENDER,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "composable", kind = InputKind.TEXT),
            TypedInput(name = "variant", kind = InputKind.TEXT),
            TypedInput(name = "theme", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "image", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "renderPreviewVariant",
    )

    /** Task factory: renderPreviewMatrix (preview/render). */
    public fun renderPreviewMatrix(
        dependencies: List<String> = listOf("extractPreviews"),
        estimatedMs: Long = 6000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("renderPreviewMatrix"),
        name = "renderPreviewMatrix",
        domain = TaskDomain.PREVIEW,
        stage = TaskStage.RENDER,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "composable", kind = InputKind.TEXT),
            TypedInput(name = "devices", kind = InputKind.TEXT),
            TypedInput(name = "themes", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "images", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "renderPreviewMatrix",
    )

    /** Task factory: diffPreviewGoldens (preview/analyze). */
    public fun diffPreviewGoldens(
        dependencies: List<String> = listOf("renderPreviewMatrix"),
        estimatedMs: Long = 2000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("diffPreviewGoldens"),
        name = "diffPreviewGoldens",
        domain = TaskDomain.PREVIEW,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "images", kind = InputKind.ARTIFACT),
            TypedInput(name = "goldens", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "diffReport", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "diffPreviewGoldens",
    )

    /** Task factory: recordPreviewGoldens (preview/process). */
    public fun recordPreviewGoldens(
        dependencies: List<String> = listOf("renderPreviewMatrix"),
        estimatedMs: Long = 1000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("recordPreviewGoldens"),
        name = "recordPreviewGoldens",
        domain = TaskDomain.PREVIEW,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "images", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "goldens", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "recordPreviewGoldens",
    )

    /** Task factory: extractLayoutTree (preview/generate). */
    public fun extractLayoutTree(
        dependencies: List<String> = listOf("indexSources"),
        estimatedMs: Long = 500,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("extractLayoutTree"),
        name = "extractLayoutTree",
        domain = TaskDomain.PREVIEW,
        stage = TaskStage.GENERATE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "layout", kind = InputKind.FILE),
        ),
        outputs = listOf(
            TypedOutput(name = "tree", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "extractLayoutTree",
    )

    /** Task factory: measureLayout (preview/process). */
    public fun measureLayout(
        dependencies: List<String> = listOf("extractLayoutTree"),
        estimatedMs: Long = 600,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("measureLayout"),
        name = "measureLayout",
        domain = TaskDomain.PREVIEW,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "tree", kind = InputKind.ARTIFACT),
            TypedInput(name = "widthDp", kind = InputKind.NUMBER),
            TypedInput(name = "heightDp", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "bounds", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "measureLayout",
    )

    /** Task factory: renderLayoutPreview (preview/render). */
    public fun renderLayoutPreview(
        dependencies: List<String> = listOf("measureLayout"),
        estimatedMs: Long = 900,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("renderLayoutPreview"),
        name = "renderLayoutPreview",
        domain = TaskDomain.PREVIEW,
        stage = TaskStage.RENDER,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "bounds", kind = InputKind.ARTIFACT),
            TypedInput(name = "theme", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "image", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "renderLayoutPreview",
    )

    /** Task factory: prepareAssets (render/prepare). */
    public fun prepareAssets(dependencies: List<String> = emptyList(), estimatedMs: Long = 2000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("prepareAssets"),
            name = "prepareAssets",
            domain = TaskDomain.RENDER,
            stage = TaskStage.PREPARE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "assets", kind = InputKind.DIRECTORY),
            ),
            outputs = listOf(
                TypedOutput(name = "prepared", kind = OutputKind.DIRECTORY),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "prepareAssets",
        )

    /** Task factory: synthesizeVoice (render/generate). */
    public fun synthesizeVoice(dependencies: List<String> = emptyList(), estimatedMs: Long = 15000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("synthesizeVoice"),
            name = "synthesizeVoice",
            domain = TaskDomain.RENDER,
            stage = TaskStage.GENERATE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "script", kind = InputKind.TEXT),
                TypedInput(name = "voice", kind = InputKind.TEXT),
            ),
            outputs = listOf(
                TypedOutput(name = "voiceWav", kind = OutputKind.FILE),
            ),
            resources = ResourceRequirement.STANDARD,
            estimatedMs = estimatedMs,
            actionId = "synthesizeVoice",
        )

    /** Task factory: mixMusic (render/process). */
    public fun mixMusic(
        dependencies: List<String> = listOf("synthesizeVoice"),
        estimatedMs: Long = 4000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("mixMusic"),
        name = "mixMusic",
        domain = TaskDomain.RENDER,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "voiceWav", kind = InputKind.ARTIFACT),
            TypedInput(name = "music", kind = InputKind.FILE),
            TypedInput(name = "duckDb", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "mixWav", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "mixMusic",
    )

    /** Task factory: normalizeLoudness (render/process). */
    public fun normalizeLoudness(
        dependencies: List<String> = listOf("mixMusic"),
        estimatedMs: Long = 3000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("normalizeLoudness"),
        name = "normalizeLoudness",
        domain = TaskDomain.RENDER,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "mixWav", kind = InputKind.ARTIFACT),
            TypedInput(name = "targetLufs", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "normalizedWav", kind = OutputKind.FILE),
            TypedOutput(name = "loudness", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "normalizeLoudness",
    )

    /** Task factory: renderSegment (render/render). */
    public fun renderSegment(
        dependencies: List<String> = listOf("prepareAssets"),
        estimatedMs: Long = 20000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("renderSegment"),
        name = "renderSegment",
        domain = TaskDomain.RENDER,
        stage = TaskStage.RENDER,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "segment", kind = InputKind.NUMBER),
            TypedInput(name = "frames", kind = InputKind.NUMBER),
            TypedInput(name = "size", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "segmentMp4", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.GPU_RENDER,
        estimatedMs = estimatedMs,
        actionId = "renderSegment",
    )
}

/** Preview/render task factories (chunk B). */
public object PreviewRenderTaskFactoriesChunkB {
    /** Task factory: renderFrames (render/render). */
    public fun renderFrames(
        dependencies: List<String> = listOf("prepareAssets"),
        estimatedMs: Long = 30000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("renderFrames"),
        name = "renderFrames",
        domain = TaskDomain.RENDER,
        stage = TaskStage.RENDER,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "scene", kind = InputKind.TEXT),
            TypedInput(name = "frames", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "framesDir", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.GPU_RENDER,
        estimatedMs = estimatedMs,
        actionId = "renderFrames",
    )

    /** Task factory: encodeFrames (render/process). */
    public fun encodeFrames(
        dependencies: List<String> = listOf("renderFrames"),
        estimatedMs: Long = 12000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("encodeFrames"),
        name = "encodeFrames",
        domain = TaskDomain.RENDER,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "framesDir", kind = InputKind.ARTIFACT),
            TypedInput(name = "codec", kind = InputKind.TEXT),
            TypedInput(name = "bitrate", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "videoMp4", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.HEAVY,
        estimatedMs = estimatedMs,
        actionId = "encodeFrames",
    )

    /** Task factory: concatSegments (render/process). */
    public fun concatSegments(
        dependencies: List<String> = listOf("renderSegment"),
        estimatedMs: Long = 3000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("concatSegments"),
        name = "concatSegments",
        domain = TaskDomain.RENDER,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "segments", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "videoMp4", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "concatSegments",
    )

    /** Task factory: muxAudioVideo (render/package). */
    public fun muxAudioVideo(
        dependencies: List<String> = listOf("concatSegments", "normalizeLoudness"),
        estimatedMs: Long = 4000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("muxAudioVideo"),
        name = "muxAudioVideo",
        domain = TaskDomain.RENDER,
        stage = TaskStage.PACKAGE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "videoMp4", kind = InputKind.ARTIFACT),
            TypedInput(name = "audioWav", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "finalMp4", kind = OutputKind.ARTIFACT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "muxAudioVideo",
    )

    /** Task factory: burnSubtitles (render/process). */
    public fun burnSubtitles(
        dependencies: List<String> = listOf("muxAudioVideo"),
        estimatedMs: Long = 15000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("burnSubtitles"),
        name = "burnSubtitles",
        domain = TaskDomain.RENDER,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "finalMp4", kind = InputKind.ARTIFACT),
            TypedInput(name = "subtitles", kind = InputKind.FILE),
        ),
        outputs = listOf(
            TypedOutput(name = "subtitledMp4", kind = OutputKind.ARTIFACT),
        ),
        resources = ResourceRequirement.HEAVY,
        estimatedMs = estimatedMs,
        actionId = "burnSubtitles",
    )

    /** Task factory: extractCover (render/process). */
    public fun extractCover(
        dependencies: List<String> = listOf("muxAudioVideo"),
        estimatedMs: Long = 500,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("extractCover"),
        name = "extractCover",
        domain = TaskDomain.RENDER,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "finalMp4", kind = InputKind.ARTIFACT),
            TypedInput(name = "atMs", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "coverJpg", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "extractCover",
    )

    /** Task factory: generateThumbnail (render/process). */
    public fun generateThumbnail(
        dependencies: List<String> = listOf("muxAudioVideo"),
        estimatedMs: Long = 600,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("generateThumbnail"),
        name = "generateThumbnail",
        domain = TaskDomain.RENDER,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "finalMp4", kind = InputKind.ARTIFACT),
            TypedInput(name = "widthPx", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "thumbnailJpg", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "generateThumbnail",
    )

    /** Task factory: transcodeVariant (render/process). */
    public fun transcodeVariant(
        dependencies: List<String> = listOf("muxAudioVideo"),
        estimatedMs: Long = 18000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("transcodeVariant"),
        name = "transcodeVariant",
        domain = TaskDomain.RENDER,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "finalMp4", kind = InputKind.ARTIFACT),
            TypedInput(name = "resolution", kind = InputKind.TEXT),
            TypedInput(name = "bitrate", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "variantMp4", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.HEAVY,
        estimatedMs = estimatedMs,
        actionId = "transcodeVariant",
    )

    /** Task factory: createHlsPlaylist (render/package). */
    public fun createHlsPlaylist(
        dependencies: List<String> = listOf("transcodeVariant"),
        estimatedMs: Long = 5000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("createHlsPlaylist"),
        name = "createHlsPlaylist",
        domain = TaskDomain.RENDER,
        stage = TaskStage.PACKAGE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "variants", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "playlist", kind = OutputKind.FILE),
            TypedOutput(name = "segments", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "createHlsPlaylist",
    )

    /** Task factory: createDashManifest (render/package). */
    public fun createDashManifest(
        dependencies: List<String> = listOf("transcodeVariant"),
        estimatedMs: Long = 5000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("createDashManifest"),
        name = "createDashManifest",
        domain = TaskDomain.RENDER,
        stage = TaskStage.PACKAGE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "variants", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "manifest", kind = OutputKind.FILE),
            TypedOutput(name = "segments", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "createDashManifest",
    )

    /** Task factory: loudnessCheck (analysis/analyze). */
    public fun loudnessCheck(
        dependencies: List<String> = listOf("muxAudioVideo"),
        estimatedMs: Long = 1500,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("loudnessCheck"),
        name = "loudnessCheck",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "finalMp4", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "loudness", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "loudnessCheck",
    )

    /** Task factory: freezeFrameCheck (analysis/analyze). */
    public fun freezeFrameCheck(
        dependencies: List<String> = listOf("muxAudioVideo"),
        estimatedMs: Long = 2500,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("freezeFrameCheck"),
        name = "freezeFrameCheck",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "finalMp4", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "freezeFrameCheck",
    )

    /** Task factory: captionTimingCheck (analysis/analyze). */
    public fun captionTimingCheck(dependencies: List<String> = emptyList(), estimatedMs: Long = 400): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("captionTimingCheck"),
            name = "captionTimingCheck",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.ANALYZE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "subtitles", kind = InputKind.FILE),
                TypedInput(name = "durationMs", kind = InputKind.NUMBER),
            ),
            outputs = listOf(
                TypedOutput(name = "report", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "captionTimingCheck",
        )

    /** Task factory: safeZoneCheck (analysis/analyze). */
    public fun safeZoneCheck(
        dependencies: List<String> = listOf("renderPreviewVariant"),
        estimatedMs: Long = 600,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("safeZoneCheck"),
        name = "safeZoneCheck",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "image", kind = InputKind.ARTIFACT),
            TypedInput(name = "platform", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "safeZoneCheck",
    )
}

/** Preview/render task factories (chunk C). */
public object PreviewRenderTaskFactoriesChunkC {
    /** Task factory: colorPaletteCheck (analysis/analyze). */
    public fun colorPaletteCheck(
        dependencies: List<String> = listOf("renderPreviewVariant"),
        estimatedMs: Long = 600,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("colorPaletteCheck"),
        name = "colorPaletteCheck",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "image", kind = InputKind.ARTIFACT),
            TypedInput(name = "palette", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "colorPaletteCheck",
    )

    /** Task factory: publishReel (publish/publish). */
    public fun publishReel(
        dependencies: List<String> = listOf("muxAudioVideo", "extractCover"),
        estimatedMs: Long = 20000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("publishReel"),
        name = "publishReel",
        domain = TaskDomain.PUBLISH,
        stage = TaskStage.PUBLISH,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "finalMp4", kind = InputKind.ARTIFACT),
            TypedInput(name = "coverJpg", kind = InputKind.ARTIFACT),
            TypedInput(name = "caption", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "receipt", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "publishReel",
    )

    /** Task factory: publishThreadsPost (publish/publish). */
    public fun publishThreadsPost(
        dependencies: List<String> = listOf("publishReel"),
        estimatedMs: Long = 10000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("publishThreadsPost"),
        name = "publishThreadsPost",
        domain = TaskDomain.PUBLISH,
        stage = TaskStage.PUBLISH,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "finalMp4", kind = InputKind.ARTIFACT),
            TypedInput(name = "text", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "receipt", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "publishThreadsPost",
    )

    /** Task factory: schedulePost (publish/prepare). */
    public fun schedulePost(
        dependencies: List<String> = listOf("muxAudioVideo"),
        estimatedMs: Long = 1000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("schedulePost"),
        name = "schedulePost",
        domain = TaskDomain.PUBLISH,
        stage = TaskStage.PREPARE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "finalMp4", kind = InputKind.ARTIFACT),
            TypedInput(name = "atEpochMs", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "schedule", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "schedulePost",
    )

    /** Task factory: generateCaption (render/generate). */
    public fun generateCaption(dependencies: List<String> = emptyList(), estimatedMs: Long = 300): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("generateCaption"),
            name = "generateCaption",
            domain = TaskDomain.RENDER,
            stage = TaskStage.GENERATE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "script", kind = InputKind.TEXT),
                TypedInput(name = "hashtags", kind = InputKind.TEXT),
            ),
            outputs = listOf(
                TypedOutput(name = "caption", kind = OutputKind.TEXT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "generateCaption",
        )

    /** Task factory: generateHashtags (render/generate). */
    public fun generateHashtags(dependencies: List<String> = emptyList(), estimatedMs: Long = 200): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("generateHashtags"),
            name = "generateHashtags",
            domain = TaskDomain.RENDER,
            stage = TaskStage.GENERATE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "topic", kind = InputKind.TEXT),
                TypedInput(name = "locale", kind = InputKind.TEXT),
            ),
            outputs = listOf(
                TypedOutput(name = "hashtags", kind = OutputKind.TEXT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "generateHashtags",
        )

    /** Task factory: renderShaderFrames (render/render). */
    public fun renderShaderFrames(
        dependencies: List<String> = listOf("prepareAssets"),
        estimatedMs: Long = 45000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("renderShaderFrames"),
        name = "renderShaderFrames",
        domain = TaskDomain.RENDER,
        stage = TaskStage.RENDER,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "shader", kind = InputKind.FILE),
            TypedInput(name = "frames", kind = InputKind.NUMBER),
            TypedInput(name = "resolution", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "framesDir", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.GPU_RENDER,
        estimatedMs = estimatedMs,
        actionId = "renderShaderFrames",
    )

    /** Task factory: renderMotionGraphics (render/render). */
    public fun renderMotionGraphics(
        dependencies: List<String> = listOf("prepareAssets"),
        estimatedMs: Long = 25000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("renderMotionGraphics"),
        name = "renderMotionGraphics",
        domain = TaskDomain.RENDER,
        stage = TaskStage.RENDER,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "scene", kind = InputKind.FILE),
            TypedInput(name = "durationMs", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "videoMp4", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.GPU_RENDER,
        estimatedMs = estimatedMs,
        actionId = "renderMotionGraphics",
    )

    /** Task factory: renderPhysicsScene (render/render). */
    public fun renderPhysicsScene(
        dependencies: List<String> = listOf("prepareAssets"),
        estimatedMs: Long = 25000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("renderPhysicsScene"),
        name = "renderPhysicsScene",
        domain = TaskDomain.RENDER,
        stage = TaskStage.RENDER,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "scene", kind = InputKind.FILE),
            TypedInput(name = "seed", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "videoMp4", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.GPU_RENDER,
        estimatedMs = estimatedMs,
        actionId = "renderPhysicsScene",
    )

    /** Task factory: renderThreeDScene (render/render). */
    public fun renderThreeDScene(
        dependencies: List<String> = listOf("prepareAssets"),
        estimatedMs: Long = 40000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("renderThreeDScene"),
        name = "renderThreeDScene",
        domain = TaskDomain.RENDER,
        stage = TaskStage.RENDER,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "scene", kind = InputKind.FILE),
            TypedInput(name = "camera", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "videoMp4", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.GPU_RENDER,
        estimatedMs = estimatedMs,
        actionId = "renderThreeDScene",
    )

    /** Task factory: composeFastPreview (preview/render). */
    public fun composeFastPreview(
        dependencies: List<String> = listOf("extractPreviews"),
        estimatedMs: Long = 700,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("composeFastPreview"),
        name = "composeFastPreview",
        domain = TaskDomain.PREVIEW,
        stage = TaskStage.RENDER,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "composable", kind = InputKind.TEXT),
            TypedInput(name = "progress", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "image", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "composeFastPreview",
    )

    /** Task factory: hyperframesRender (render/render). */
    public fun hyperframesRender(
        dependencies: List<String> = listOf("prepareAssets"),
        estimatedMs: Long = 35000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("hyperframesRender"),
        name = "hyperframesRender",
        domain = TaskDomain.RENDER,
        stage = TaskStage.RENDER,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "composition", kind = InputKind.FILE),
            TypedInput(name = "fps", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "videoMp4", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.HEAVY,
        estimatedMs = estimatedMs,
        actionId = "hyperframesRender",
    )
}

/** Preview/render task factories: every factory, for pipeline assembly. */
public object PreviewRenderTaskFactories {
    /** All factory task ids. */
    public val taskIds: List<String> = listOf(
        "indexSources",
        "extractPreviews",
        "renderPreviewVariant",
        "renderPreviewMatrix",
        "diffPreviewGoldens",
        "recordPreviewGoldens",
        "extractLayoutTree",
        "measureLayout",
        "renderLayoutPreview",
        "prepareAssets",
        "synthesizeVoice",
        "mixMusic",
        "normalizeLoudness",
        "renderSegment",
        "renderFrames",
        "encodeFrames",
        "concatSegments",
        "muxAudioVideo",
        "burnSubtitles",
        "extractCover",
        "generateThumbnail",
        "transcodeVariant",
        "createHlsPlaylist",
        "createDashManifest",
        "loudnessCheck",
        "freezeFrameCheck",
        "captionTimingCheck",
        "safeZoneCheck",
        "colorPaletteCheck",
        "publishReel",
        "publishThreadsPost",
        "schedulePost",
        "generateCaption",
        "generateHashtags",
        "renderShaderFrames",
        "renderMotionGraphics",
        "renderPhysicsScene",
        "renderThreeDScene",
        "composeFastPreview",
        "hyperframesRender",
    )

    /** Instantiate every task with default dependencies. */
    public fun all(): List<PipelineTask> = listOf(
        PreviewRenderTaskFactoriesChunkA.indexSources(),
        PreviewRenderTaskFactoriesChunkA.extractPreviews(),
        PreviewRenderTaskFactoriesChunkA.renderPreviewVariant(),
        PreviewRenderTaskFactoriesChunkA.renderPreviewMatrix(),
        PreviewRenderTaskFactoriesChunkA.diffPreviewGoldens(),
        PreviewRenderTaskFactoriesChunkA.recordPreviewGoldens(),
        PreviewRenderTaskFactoriesChunkA.extractLayoutTree(),
        PreviewRenderTaskFactoriesChunkA.measureLayout(),
        PreviewRenderTaskFactoriesChunkA.renderLayoutPreview(),
        PreviewRenderTaskFactoriesChunkA.prepareAssets(),
        PreviewRenderTaskFactoriesChunkA.synthesizeVoice(),
        PreviewRenderTaskFactoriesChunkA.mixMusic(),
        PreviewRenderTaskFactoriesChunkA.normalizeLoudness(),
        PreviewRenderTaskFactoriesChunkA.renderSegment(),
        PreviewRenderTaskFactoriesChunkB.renderFrames(),
        PreviewRenderTaskFactoriesChunkB.encodeFrames(),
        PreviewRenderTaskFactoriesChunkB.concatSegments(),
        PreviewRenderTaskFactoriesChunkB.muxAudioVideo(),
        PreviewRenderTaskFactoriesChunkB.burnSubtitles(),
        PreviewRenderTaskFactoriesChunkB.extractCover(),
        PreviewRenderTaskFactoriesChunkB.generateThumbnail(),
        PreviewRenderTaskFactoriesChunkB.transcodeVariant(),
        PreviewRenderTaskFactoriesChunkB.createHlsPlaylist(),
        PreviewRenderTaskFactoriesChunkB.createDashManifest(),
        PreviewRenderTaskFactoriesChunkB.loudnessCheck(),
        PreviewRenderTaskFactoriesChunkB.freezeFrameCheck(),
        PreviewRenderTaskFactoriesChunkB.captionTimingCheck(),
        PreviewRenderTaskFactoriesChunkB.safeZoneCheck(),
        PreviewRenderTaskFactoriesChunkC.colorPaletteCheck(),
        PreviewRenderTaskFactoriesChunkC.publishReel(),
        PreviewRenderTaskFactoriesChunkC.publishThreadsPost(),
        PreviewRenderTaskFactoriesChunkC.schedulePost(),
        PreviewRenderTaskFactoriesChunkC.generateCaption(),
        PreviewRenderTaskFactoriesChunkC.generateHashtags(),
        PreviewRenderTaskFactoriesChunkC.renderShaderFrames(),
        PreviewRenderTaskFactoriesChunkC.renderMotionGraphics(),
        PreviewRenderTaskFactoriesChunkC.renderPhysicsScene(),
        PreviewRenderTaskFactoriesChunkC.renderThreeDScene(),
        PreviewRenderTaskFactoriesChunkC.composeFastPreview(),
        PreviewRenderTaskFactoriesChunkC.hyperframesRender(),
    )
}
