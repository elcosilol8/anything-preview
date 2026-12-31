package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Pipeline templates: build, preview, render, analysis.
 */

/** Build variant a template targets. */
public enum class BuildVariant(public val label: String, public val debuggable: Boolean, public val minify: Boolean) {
    DEBUG("Debug", true, false),
    RELEASE("Release", false, true),
    PROFILE("Profile", false, false),
    BENCHMARK("Benchmark", false, true),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase()
}

/** Scheduling options for a template task. */
public data class TemplateTaskOptions(
    public val estimatedMs: Long = 1000,
    public val resources: ResourceRequirement = ResourceRequirement.LIGHT,
    public val priority: TaskPriority = TaskPriority.NORMAL,
)

/** Helper to declare a template task compactly. */
public object TemplateTasks {
    /** Declare one task with template defaults. */
    public fun task(
        id: String,
        name: String,
        domain: TaskDomain,
        stage: TaskStage,
        dependencies: List<String> = emptyList(),
        inputs: List<TypedInput> = emptyList(),
        outputs: List<TypedOutput> = emptyList(),
        options: TemplateTaskOptions = TemplateTaskOptions(),
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId(id),
        name = name,
        domain = domain,
        stage = stage,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = inputs,
        outputs = outputs,
        estimatedMs = options.estimatedMs,
        resources = options.resources,
        priority = options.priority,
        actionId = id,
    )
}

/**
 * Android/Kotlin build pipeline template: resources, codegen,
 * compile, dex, package, sign. Inputs are hashed by the host;
 * the template only declares structure.
 */
public object BuildPipelineTemplate {
    /** Build pipeline for [module] and [variant]. */
    public fun androidApp(module: String, variant: BuildVariant = BuildVariant.DEBUG): Pipeline {
        val suffix = variant.wireName
        val tasks = resourceTasks(module, suffix) + compileTasks(module, suffix, variant)
        return Pipeline(
            id = PipelineId("build-$module-$suffix"),
            name = "Build $module ($suffix)",
            tasks = tasks,
            description = "Android app build pipeline for module $module, variant $suffix",
        )
    }

    private fun resourceTasks(module: String, suffix: String): List<PipelineTask> = listOf(
        TemplateTasks.task(
            id = "mergeResources",
            name = "Merge resources ($module)",
            domain = TaskDomain.BUILD,
            stage = TaskStage.PROCESS,
            inputs = listOf(TypedInput("res", InputKind.DIRECTORY, path = "$module/src/main/res")),
            outputs = listOf(TypedOutput.directory("mergedRes", "$module/build/intermediates/merged_res/$suffix")),
            options = TemplateTaskOptions(
                estimatedMs = 4000,
                resources = ResourceRequirement.STANDARD,
            ),
        ),
        TemplateTasks.task(
            id = "processResources",
            name = "Process resources (aapt2)",
            domain = TaskDomain.BUILD,
            stage = TaskStage.PROCESS,
            dependencies = listOf("mergeResources"),
            outputs = listOf(
                TypedOutput.file("rJar", "$module/build/generated/r/$suffix/R.jar"),
                TypedOutput.file("resourcesApk", "$module/build/intermediates/res/$suffix/resources.ap_"),
            ),
            options = TemplateTaskOptions(
                estimatedMs = 3000,
                resources = ResourceRequirement.STANDARD,
            ),
        ),
        TemplateTasks.task(
            id = "generateSources",
            name = "Generate sources (BuildConfig, KSP)",
            domain = TaskDomain.BUILD,
            stage = TaskStage.GENERATE,
            inputs = listOf(TypedInput.text("variant", suffix)),
            outputs = listOf(TypedOutput.directory("generated", "$module/build/generated/source/$suffix")),
            options = TemplateTaskOptions(
                estimatedMs = 2000,
            ),
        ),
    )

    private fun compileTasks(module: String, suffix: String, variant: BuildVariant): List<PipelineTask> = listOf(
        TemplateTasks.task(
            id = "compileKotlin",
            name = "Compile Kotlin",
            domain = TaskDomain.BUILD,
            stage = TaskStage.COMPILE,
            dependencies = listOf("processResources", "generateSources"),
            inputs = listOf(TypedInput("sources", InputKind.DIRECTORY, path = "$module/src/main/java")),
            outputs = listOf(TypedOutput.directory("classes", "$module/build/classes/kotlin/$suffix")),
            options = TemplateTaskOptions(
                estimatedMs = 20000,
                resources = ResourceRequirement.HEAVY,
                priority = TaskPriority.HIGH,
            ),
        ),
        TemplateTasks.task(
            id = "compileJava",
            name = "Compile Java",
            domain = TaskDomain.BUILD,
            stage = TaskStage.COMPILE,
            dependencies = listOf("compileKotlin"),
            outputs = listOf(TypedOutput.directory("javaClasses", "$module/build/classes/java/$suffix")),
            options = TemplateTaskOptions(
                estimatedMs = 5000,
                resources = ResourceRequirement.STANDARD,
            ),
        ),
        TemplateTasks.task(
            id = "dex",
            name = "Dex (D8)",
            domain = TaskDomain.BUILD,
            stage = TaskStage.PROCESS,
            dependencies = listOf("compileJava"),
            outputs = listOf(TypedOutput.directory("dex", "$module/build/intermediates/dex/$suffix")),
            options = TemplateTaskOptions(
                estimatedMs = if (variant.minify) 30000 else 12000,
                resources = ResourceRequirement.HEAVY,
            ),
        ),
        TemplateTasks.task(
            id = "mergeNativeLibs",
            name = "Merge native libraries",
            domain = TaskDomain.BUILD,
            stage = TaskStage.PROCESS,
            outputs = listOf(TypedOutput.directory("jniLibs", "$module/build/intermediates/jni/$suffix")),
            options = TemplateTaskOptions(
                estimatedMs = 2000,
            ),
        ),
        TemplateTasks.task(
            id = "packageApk",
            name = "Package APK",
            domain = TaskDomain.PACKAGE,
            stage = TaskStage.PACKAGE,
            dependencies = listOf("dex", "mergeNativeLibs", "processResources"),
            outputs = listOf(TypedOutput.artifact("apk", "$module/build/outputs/apk/$suffix/app-$suffix.apk")),
            options = TemplateTaskOptions(
                estimatedMs = 6000,
                resources = ResourceRequirement.STANDARD,
            ),
        ),
        TemplateTasks.task(
            id = "signApk",
            name = "Sign APK",
            domain = TaskDomain.PACKAGE,
            stage = TaskStage.PACKAGE,
            dependencies = listOf("packageApk"),
            inputs = listOf(TypedInput("keystore", InputKind.SECRET_REF)),
            outputs = listOf(
                TypedOutput.artifact("signedApk", "$module/build/outputs/apk/$suffix/app-$suffix-signed.apk"),
            ),
            options = TemplateTaskOptions(
                estimatedMs = 3000,
            ),
        ),
    )

    /** Library build pipeline (AAR). */
    public fun androidLibrary(module: String, variant: BuildVariant = BuildVariant.RELEASE): Pipeline {
        val app = androidApp(module, variant)
        val kept = app.tasks.filter { task -> task.id.value !in setOf("dex", "signApk") }
            .map { task ->
                if (task.id.value == "packageApk") {
                    task.copy(
                        id = PipelineTaskId("packageAar"),
                        name = "Package AAR",
                        dependencies = setOf(
                            PipelineTaskId("compileJava"),
                            PipelineTaskId("mergeNativeLibs"),
                            PipelineTaskId("processResources"),
                        ),
                        outputs = listOf(
                            TypedOutput.artifact("aar", "$module/build/outputs/aar/$module-${variant.wireName}.aar"),
                        ),
                        actionId = "packageAar",
                    )
                } else {
                    task
                }
            }
        return app.copy(
            id = PipelineId("build-lib-$module-${variant.wireName}"),
            name = "Build library $module (${variant.wireName})",
            tasks = kept,
        )
    }

    /** Kotlin/JVM library pipeline. */
    public fun kotlinJvm(module: String): Pipeline {
        val tasks = listOf(
            TemplateTasks.task(
                id = "compileKotlin",
                name = "Compile Kotlin/JVM",
                domain = TaskDomain.BUILD,
                stage = TaskStage.COMPILE,
                inputs = listOf(TypedInput("sources", InputKind.DIRECTORY, path = "$module/src/main/kotlin")),
                outputs = listOf(TypedOutput.directory("classes", "$module/build/classes/kotlin/main")),
                options = TemplateTaskOptions(
                    estimatedMs = 15000,
                    resources = ResourceRequirement.HEAVY,
                    priority = TaskPriority.HIGH,
                ),
            ),
            TemplateTasks.task(
                id = "processResources",
                name = "Process resources",
                domain = TaskDomain.BUILD,
                stage = TaskStage.PROCESS,
                outputs = listOf(TypedOutput.directory("resources", "$module/build/resources/main")),
                options = TemplateTaskOptions(
                    estimatedMs = 500,
                ),
            ),
            TemplateTasks.task(
                id = "jar",
                name = "Package JAR",
                domain = TaskDomain.PACKAGE,
                stage = TaskStage.PACKAGE,
                dependencies = listOf("compileKotlin", "processResources"),
                outputs = listOf(TypedOutput.artifact("jar", "$module/build/libs/$module.jar")),
                options = TemplateTaskOptions(
                    estimatedMs = 1000,
                ),
            ),
            TemplateTasks.task(
                id = "test",
                name = "Run tests",
                domain = TaskDomain.TEST,
                stage = TaskStage.TEST,
                dependencies = listOf("jar"),
                outputs = listOf(TypedOutput("report", OutputKind.REPORT, "$module/build/reports/tests")),
                options = TemplateTaskOptions(
                    estimatedMs = 20000,
                    resources = ResourceRequirement.STANDARD,
                ),
            ),
        )
        return Pipeline(PipelineId("build-jvm-$module"), "Build JVM $module", tasks)
    }
}

/** Preview pipeline template: index, extract, render variants, diff. */
public object PreviewPipelineTemplate {
    /** Preview pipeline for [composables] across [variantCount] variants. */
    public fun previews(module: String, composables: List<String>, variantCount: Int = 4): Pipeline {
        require(variantCount > 0) { "variantCount must be > 0" }
        val tasks = mutableListOf<PipelineTask>()
        tasks += TemplateTasks.task(
            id = "indexSources",
            name = "Index sources",
            domain = TaskDomain.PREVIEW,
            stage = TaskStage.PREPARE,
            inputs = listOf(TypedInput("sources", InputKind.DIRECTORY, path = "$module/src/main")),
            outputs = listOf(TypedOutput.file("index", "$module/build/preview/index.snapshot")),
            options = TemplateTaskOptions(
                estimatedMs = 3000,
                resources = ResourceRequirement.STANDARD,
            ),
        )
        tasks += TemplateTasks.task(
            id = "extractPreviews",
            name = "Extract previews",
            domain = TaskDomain.PREVIEW,
            stage = TaskStage.GENERATE,
            dependencies = listOf("indexSources"),
            outputs = listOf(TypedOutput.file("previews", "$module/build/preview/previews.json")),
            options = TemplateTaskOptions(
                estimatedMs = 1000,
            ),
        )
        for (composable in composables) {
            val slug = composable.substringAfterLast('.').lowercase()
            tasks += TemplateTasks.task(
                id = "render-$slug",
                name = "Render $composable x$variantCount",
                domain = TaskDomain.PREVIEW,
                stage = TaskStage.RENDER,
                dependencies = listOf("extractPreviews"),
                inputs = listOf(
                    TypedInput.text("composable", composable),
                    TypedInput.number("variants", variantCount.toLong()),
                ),
                outputs = listOf(TypedOutput.directory("images", "$module/build/preview/$slug")),
                options = TemplateTaskOptions(
                    estimatedMs = 800L * variantCount,
                    resources = ResourceRequirement.STANDARD,
                ),
            )
        }
        val renderIds = composables.map { composable ->
            "render-" + composable.substringAfterLast('.').lowercase()
        }
        tasks += TemplateTasks.task(
            id = "diffPreviews",
            name = "Diff against goldens",
            domain = TaskDomain.PREVIEW,
            stage = TaskStage.ANALYZE,
            dependencies = renderIds,
            outputs = listOf(TypedOutput("diffReport", OutputKind.REPORT, "$module/build/preview/diff.html")),
            options = TemplateTaskOptions(
                estimatedMs = 2000,
            ),
        )
        return Pipeline(
            id = PipelineId("preview-$module"),
            name = "Previews $module",
            tasks = tasks,
            description = "Render ${composables.size} composables in $variantCount variants",
        )
    }

    /** Screenshot-test pipeline with golden recording option. */
    public fun screenshotTests(module: String, recordGoldens: Boolean = false): Pipeline {
        val base = previews(module, listOf("ScreenshotSuite"), variantCount = 6)
        val extra = TemplateTasks.task(
            id = if (recordGoldens) "recordGoldens" else "verifyGoldens",
            name = if (recordGoldens) "Record goldens" else "Verify goldens",
            domain = TaskDomain.TEST,
            stage = TaskStage.TEST,
            dependencies = listOf("diffPreviews"),
            outputs = listOf(TypedOutput("report", OutputKind.REPORT, "$module/build/screenshots/report.html")),
            options = TemplateTaskOptions(
                estimatedMs = 3000,
            ),
        )
        return base.copy(
            id = PipelineId("screenshots-$module"),
            name = "Screenshot tests $module",
            tasks = base.tasks + extra,
        )
    }
}

/** Video render parameters for render pipeline templates. */
public data class RenderSpec(
    public val widthPx: Int = 1080,
    public val heightPx: Int = 1920,
    public val fps: Int = 30,
    public val durationMs: Long = 60000,
    public val videoBitrateKbps: Int = 8000,
    public val audioBitrateKbps: Int = 128,
    public val segmentMs: Long = 5000,
) {
    init {
        require(widthPx > 0 && heightPx > 0) { "dimensions must be > 0" }
        require(fps > 0) { "fps must be > 0" }
        require(durationMs > 0) { "durationMs must be > 0" }
        require(segmentMs > 0) { "segmentMs must be > 0" }
    }

    /** Total frames. */
    public val frameCount: Long get() = durationMs * fps / 1000

    /** Number of render segments. */
    public val segmentCount: Int get() = ((durationMs + segmentMs - 1) / segmentMs).toInt()

    /** Estimated output size in bytes. */
    public val estimatedBytes: Long
        get() = (videoBitrateKbps + audioBitrateKbps).toLong() * 1000 / 8 * durationMs / 1000

    /** True for vertical (portrait) video. */
    public val isVertical: Boolean get() = heightPx > widthPx

    /** Frames in segment [index]. */
    public fun framesInSegment(index: Int): Long {
        require(index in 0 until segmentCount) { "segment index out of range: $index" }
        val startMs = index * segmentMs
        val endMs = minOf(durationMs, startMs + segmentMs)
        return (endMs - startMs) * fps / 1000
    }
}

/** Render pipeline template: segments in parallel, then mux/encode. */
public object RenderPipelineTemplate {
    /** Segmented render pipeline for [spec]. */
    public fun segmentedRender(name: String, spec: RenderSpec = RenderSpec()): Pipeline {
        val tasks = mutableListOf<PipelineTask>()
        tasks += TemplateTasks.task(
            id = "prepareAssets",
            name = "Prepare assets",
            domain = TaskDomain.RENDER,
            stage = TaskStage.PREPARE,
            outputs = listOf(TypedOutput.directory("assets", "build/render/$name/assets")),
            options = TemplateTaskOptions(
                estimatedMs = 2000,
            ),
        )
        tasks += TemplateTasks.task(
            id = "renderAudio",
            name = "Render audio mix",
            domain = TaskDomain.RENDER,
            stage = TaskStage.RENDER,
            dependencies = listOf("prepareAssets"),
            inputs = listOf(TypedInput.number("durationMs", spec.durationMs)),
            outputs = listOf(TypedOutput.file("audio", "build/render/$name/audio.wav")),
            options = TemplateTaskOptions(
                estimatedMs = spec.durationMs / 10,
                resources = ResourceRequirement.STANDARD,
            ),
        )
        val segmentIds = mutableListOf<String>()
        for (segment in 0 until spec.segmentCount) {
            val id = "renderSegment$segment"
            segmentIds += id
            tasks += TemplateTasks.task(
                id = id,
                name = "Render segment $segment (${spec.framesInSegment(segment)} frames)",
                domain = TaskDomain.RENDER,
                stage = TaskStage.RENDER,
                dependencies = listOf("prepareAssets"),
                inputs = listOf(
                    TypedInput.number("segment", segment.toLong()),
                    TypedInput.number("frames", spec.framesInSegment(segment)),
                    TypedInput.text("size", "${spec.widthPx}x${spec.heightPx}@${spec.fps}"),
                ),
                outputs = listOf(TypedOutput.file("segment", "build/render/$name/segment-$segment.mp4")),
                options = TemplateTaskOptions(
                    estimatedMs = spec.framesInSegment(segment) * 40,
                    resources = ResourceRequirement.GPU_RENDER,
                    priority = TaskPriority.HIGH,
                ),
            )
        }
        tasks += finishTasks(name, segmentIds)
        return Pipeline(
            id = PipelineId("render-$name"),
            name = "Render $name",
            tasks = tasks,
            description = "${spec.widthPx}x${spec.heightPx}@${spec.fps} ${spec.durationMs}ms " +
                "in ${spec.segmentCount} segments",
        )
    }

    private fun finishTasks(name: String, segmentIds: List<String>): List<PipelineTask> {
        val tasks = mutableListOf<PipelineTask>()
        tasks += TemplateTasks.task(
            id = "concatSegments",
            name = "Concatenate segments",
            domain = TaskDomain.RENDER,
            stage = TaskStage.PROCESS,
            dependencies = segmentIds,
            outputs = listOf(TypedOutput.file("video", "build/render/$name/video.mp4")),
            options = TemplateTaskOptions(
                estimatedMs = 3000,
                resources = ResourceRequirement.STANDARD,
            ),
        )
        tasks += TemplateTasks.task(
            id = "muxAudio",
            name = "Mux audio and video",
            domain = TaskDomain.RENDER,
            stage = TaskStage.PACKAGE,
            dependencies = listOf("concatSegments", "renderAudio"),
            outputs = listOf(TypedOutput.artifact("final", "build/render/$name/final.mp4")),
            options = TemplateTaskOptions(
                estimatedMs = 4000,
                resources = ResourceRequirement.STANDARD,
            ),
        )
        tasks += TemplateTasks.task(
            id = "extractCover",
            name = "Extract cover frame",
            domain = TaskDomain.RENDER,
            stage = TaskStage.PROCESS,
            dependencies = listOf("muxAudio"),
            outputs = listOf(TypedOutput.file("cover", "build/render/$name/cover.jpg")),
            options = TemplateTaskOptions(
                estimatedMs = 500,
            ),
        )
        tasks += TemplateTasks.task(
            id = "loudnessCheck",
            name = "Loudness check (-14 LUFS)",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.ANALYZE,
            dependencies = listOf("muxAudio"),
            outputs = listOf(TypedOutput("loudness", OutputKind.REPORT, "build/render/$name/loudness.json")),
            options = TemplateTaskOptions(
                estimatedMs = 1500,
            ),
        )
        return tasks
    }
}

/** Analysis pipeline template: lint, detekt, ktlint, tests, coverage. */
public object AnalysisPipelineTemplate {
    /** Full analysis pipeline for [module]. */
    public fun fullAnalysis(module: String): Pipeline {
        val tasks = listOf(
            TemplateTasks.task(
                id = "ktlint",
                name = "ktlint",
                domain = TaskDomain.ANALYSIS,
                stage = TaskStage.ANALYZE,
                inputs = listOf(TypedInput("sources", InputKind.DIRECTORY, path = "$module/src")),
                outputs = listOf(TypedOutput("report", OutputKind.REPORT, "$module/build/reports/ktlint.txt")),
                options = TemplateTaskOptions(
                    estimatedMs = 8000,
                ),
            ),
            TemplateTasks.task(
                id = "detekt",
                name = "detekt",
                domain = TaskDomain.ANALYSIS,
                stage = TaskStage.ANALYZE,
                inputs = listOf(TypedInput("sources", InputKind.DIRECTORY, path = "$module/src")),
                outputs = listOf(TypedOutput("report", OutputKind.REPORT, "$module/build/reports/detekt.txt")),
                options = TemplateTaskOptions(
                    estimatedMs = 15000,
                    resources = ResourceRequirement.STANDARD,
                ),
            ),
            TemplateTasks.task(
                id = "androidLint",
                name = "Android lint",
                domain = TaskDomain.ANALYSIS,
                stage = TaskStage.ANALYZE,
                outputs = listOf(TypedOutput("report", OutputKind.REPORT, "$module/build/reports/lint.html")),
                options = TemplateTaskOptions(
                    estimatedMs = 30000,
                    resources = ResourceRequirement.HEAVY,
                ),
            ),
            TemplateTasks.task(
                id = "unitTests",
                name = "Unit tests",
                domain = TaskDomain.TEST,
                stage = TaskStage.TEST,
                outputs = listOf(TypedOutput("report", OutputKind.REPORT, "$module/build/reports/tests")),
                options = TemplateTaskOptions(
                    estimatedMs = 45000,
                    resources = ResourceRequirement.STANDARD,
                    priority = TaskPriority.HIGH,
                ),
            ),
            TemplateTasks.task(
                id = "coverage",
                name = "Coverage (Kover)",
                domain = TaskDomain.ANALYSIS,
                stage = TaskStage.ANALYZE,
                dependencies = listOf("unitTests"),
                outputs = listOf(TypedOutput("report", OutputKind.REPORT, "$module/build/reports/kover")),
                options = TemplateTaskOptions(
                    estimatedMs = 10000,
                ),
            ),
            TemplateTasks.task(
                id = "aggregateReport",
                name = "Aggregate analysis report",
                domain = TaskDomain.ANALYSIS,
                stage = TaskStage.CLEANUP,
                dependencies = listOf("ktlint", "detekt", "androidLint", "coverage"),
                outputs = listOf(TypedOutput("report", OutputKind.REPORT, "$module/build/reports/analysis.html")),
                options = TemplateTaskOptions(
                    estimatedMs = 1000,
                ),
            ),
        )
        return Pipeline(PipelineId("analysis-$module"), "Analysis $module", tasks)
    }
}
