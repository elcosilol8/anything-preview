package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Analysis/test task factories.
 */
/** Analysis/test task factories (chunk A). */
public object AnalysisTestTaskFactoriesChunkA {
    /** Task factory: ktlintCheck (analysis/analyze). */
    public fun ktlintCheck(dependencies: List<String> = emptyList(), estimatedMs: Long = 8000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("ktlintCheck"),
            name = "ktlintCheck",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.ANALYZE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
                TypedInput(name = "editorconfig", kind = InputKind.FILE),
            ),
            outputs = listOf(
                TypedOutput(name = "report", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "ktlintCheck",
        )

    /** Task factory: ktlintFormat (analysis/process). */
    public fun ktlintFormat(dependencies: List<String> = emptyList(), estimatedMs: Long = 8000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("ktlintFormat"),
            name = "ktlintFormat",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.PROCESS,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
                TypedInput(name = "editorconfig", kind = InputKind.FILE),
            ),
            outputs = listOf(
                TypedOutput(name = "report", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "ktlintFormat",
        )

    /** Task factory: detektCheck (analysis/analyze). */
    public fun detektCheck(dependencies: List<String> = emptyList(), estimatedMs: Long = 15000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("detektCheck"),
            name = "detektCheck",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.ANALYZE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
                TypedInput(name = "config", kind = InputKind.FILE),
            ),
            outputs = listOf(
                TypedOutput(name = "report", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.STANDARD,
            estimatedMs = estimatedMs,
            actionId = "detektCheck",
        )

    /** Task factory: androidLint (analysis/analyze). */
    public fun androidLint(
        dependencies: List<String> = listOf("processResources"),
        estimatedMs: Long = 30000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("androidLint"),
        name = "androidLint",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "sources", kind = InputKind.DIRECTORY),
            TypedInput(name = "resources", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.HEAVY,
        estimatedMs = estimatedMs,
        actionId = "androidLint",
    )

    /** Task factory: spotlessCheck (analysis/analyze). */
    public fun spotlessCheck(dependencies: List<String> = emptyList(), estimatedMs: Long = 6000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("spotlessCheck"),
            name = "spotlessCheck",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.ANALYZE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
            ),
            outputs = listOf(
                TypedOutput(name = "report", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "spotlessCheck",
        )

    /** Task factory: dependencyGuard (analysis/analyze). */
    public fun dependencyGuard(
        dependencies: List<String> = listOf("resolveDependencies"),
        estimatedMs: Long = 3000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("dependencyGuard"),
        name = "dependencyGuard",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "resolved", kind = InputKind.ARTIFACT),
            TypedInput(name = "baseline", kind = InputKind.FILE),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "dependencyGuard",
    )

    /** Task factory: apiCheck (analysis/analyze). */
    public fun apiCheck(dependencies: List<String> = listOf("compileKotlin"), estimatedMs: Long = 4000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("apiCheck"),
            name = "apiCheck",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.ANALYZE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "classes", kind = InputKind.ARTIFACT),
                TypedInput(name = "apiDump", kind = InputKind.FILE),
            ),
            outputs = listOf(
                TypedOutput(name = "report", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "apiCheck",
        )

    /** Task factory: apiDump (analysis/generate). */
    public fun apiDump(dependencies: List<String> = listOf("compileKotlin"), estimatedMs: Long = 4000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("apiDump"),
            name = "apiDump",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.GENERATE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "classes", kind = InputKind.ARTIFACT),
            ),
            outputs = listOf(
                TypedOutput(name = "apiDump", kind = OutputKind.FILE),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "apiDump",
        )

    /** Task factory: unitTests (test/test). */
    public fun unitTests(
        dependencies: List<String> = listOf("compileTestKotlin"),
        estimatedMs: Long = 45000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("unitTests"),
        name = "unitTests",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "classes", kind = InputKind.ARTIFACT),
            TypedInput(name = "testClasses", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "unitTests",
    )

    /** Task factory: compileTestKotlin (build/compile). */
    public fun compileTestKotlin(
        dependencies: List<String> = listOf("compileKotlin"),
        estimatedMs: Long = 12000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("compileTestKotlin"),
        name = "compileTestKotlin",
        domain = TaskDomain.BUILD,
        stage = TaskStage.COMPILE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "testSources", kind = InputKind.DIRECTORY),
            TypedInput(name = "classpath", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "testClasses", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "compileTestKotlin",
    )

    /** Task factory: instrumentationTests (test/test). */
    public fun instrumentationTests(
        dependencies: List<String> = listOf("packageApk"),
        estimatedMs: Long = 180000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("instrumentationTests"),
        name = "instrumentationTests",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "apk", kind = InputKind.ARTIFACT),
            TypedInput(name = "device", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "instrumentationTests",
    )

    /** Task factory: composeUiTests (test/test). */
    public fun composeUiTests(
        dependencies: List<String> = listOf("packageApk"),
        estimatedMs: Long = 120000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("composeUiTests"),
        name = "composeUiTests",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "apk", kind = InputKind.ARTIFACT),
            TypedInput(name = "device", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "composeUiTests",
    )

    /** Task factory: screenshotTests (test/test). */
    public fun screenshotTests(
        dependencies: List<String> = listOf("renderPreviewMatrix"),
        estimatedMs: Long = 20000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("screenshotTests"),
        name = "screenshotTests",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "images", kind = InputKind.ARTIFACT),
            TypedInput(name = "goldens", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "screenshotTests",
    )

    /** Task factory: roborazziVerify (test/test). */
    public fun roborazziVerify(
        dependencies: List<String> = listOf("unitTests"),
        estimatedMs: Long = 15000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("roborazziVerify"),
        name = "roborazziVerify",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "images", kind = InputKind.DIRECTORY),
            TypedInput(name = "goldens", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "roborazziVerify",
    )
}

/** Analysis/test task factories (chunk B). */
public object AnalysisTestTaskFactoriesChunkB {
    /** Task factory: paparazziVerify (test/test). */
    public fun paparazziVerify(
        dependencies: List<String> = listOf("unitTests"),
        estimatedMs: Long = 15000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("paparazziVerify"),
        name = "paparazziVerify",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "images", kind = InputKind.DIRECTORY),
            TypedInput(name = "goldens", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "paparazziVerify",
    )

    /** Task factory: maestroFlows (test/test). */
    public fun maestroFlows(
        dependencies: List<String> = listOf("packageApk"),
        estimatedMs: Long = 90000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("maestroFlows"),
        name = "maestroFlows",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "apk", kind = InputKind.ARTIFACT),
            TypedInput(name = "flows", kind = InputKind.DIRECTORY),
            TypedInput(name = "device", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "maestroFlows",
    )

    /** Task factory: benchmarkTests (test/test). */
    public fun benchmarkTests(
        dependencies: List<String> = listOf("packageApk"),
        estimatedMs: Long = 240000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("benchmarkTests"),
        name = "benchmarkTests",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "apk", kind = InputKind.ARTIFACT),
            TypedInput(name = "device", kind = InputKind.TEXT),
            TypedInput(name = "iterations", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "benchmarkTests",
    )

    /** Task factory: macrobenchmark (test/test). */
    public fun macrobenchmark(
        dependencies: List<String> = listOf("packageApk"),
        estimatedMs: Long = 300000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("macrobenchmark"),
        name = "macrobenchmark",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "apk", kind = InputKind.ARTIFACT),
            TypedInput(name = "device", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
            TypedOutput(name = "traces", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "macrobenchmark",
    )

    /** Task factory: coverageReport (analysis/analyze). */
    public fun coverageReport(
        dependencies: List<String> = listOf("unitTests"),
        estimatedMs: Long = 10000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("coverageReport"),
        name = "coverageReport",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "execData", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "coverageReport",
    )

    /** Task factory: coverageVerify (analysis/analyze). */
    public fun coverageVerify(
        dependencies: List<String> = listOf("coverageReport"),
        estimatedMs: Long = 1000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("coverageVerify"),
        name = "coverageVerify",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "report", kind = InputKind.ARTIFACT),
            TypedInput(name = "minPercent", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "verdict", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "coverageVerify",
    )

    /** Task factory: mutationTests (test/test). */
    public fun mutationTests(
        dependencies: List<String> = listOf("unitTests"),
        estimatedMs: Long = 300000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("mutationTests"),
        name = "mutationTests",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "classes", kind = InputKind.DIRECTORY),
            TypedInput(name = "tests", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.HEAVY,
        estimatedMs = estimatedMs,
        actionId = "mutationTests",
    )

    /** Task factory: fuzzTests (test/test). */
    public fun fuzzTests(
        dependencies: List<String> = listOf("compileKotlin"),
        estimatedMs: Long = 120000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("fuzzTests"),
        name = "fuzzTests",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "classes", kind = InputKind.ARTIFACT),
            TypedInput(name = "seed", kind = InputKind.NUMBER),
            TypedInput(name = "durationMs", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
            TypedOutput(name = "corpus", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "fuzzTests",
    )

    /** Task factory: propertyTests (test/test). */
    public fun propertyTests(
        dependencies: List<String> = listOf("compileTestKotlin"),
        estimatedMs: Long = 60000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("propertyTests"),
        name = "propertyTests",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "testClasses", kind = InputKind.ARTIFACT),
            TypedInput(name = "seed", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "propertyTests",
    )

    /** Task factory: goldenPaletteCheck (analysis/analyze). */
    public fun goldenPaletteCheck(
        dependencies: List<String> = listOf("renderPreviewVariant"),
        estimatedMs: Long = 800,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("goldenPaletteCheck"),
        name = "goldenPaletteCheck",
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
        actionId = "goldenPaletteCheck",
    )

    /** Task factory: noNewDeferralsCheck (analysis/analyze). */
    public fun noNewDeferralsCheck(dependencies: List<String> = emptyList(), estimatedMs: Long = 1000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("noNewDeferralsCheck"),
            name = "noNewDeferralsCheck",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.ANALYZE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
                TypedInput(name = "baseline", kind = InputKind.FILE),
            ),
            outputs = listOf(
                TypedOutput(name = "report", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "noNewDeferralsCheck",
        )

    /** Task factory: prepushGate (analysis/analyze). */
    public fun prepushGate(
        dependencies: List<String> = listOf("ktlintCheck", "detektCheck", "unitTests"),
        estimatedMs: Long = 2000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("prepushGate"),
        name = "prepushGate",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "reports", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "verdict", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "prepushGate",
    )

    /** Task factory: licenseCheck (analysis/analyze). */
    public fun licenseCheck(
        dependencies: List<String> = listOf("resolveDependencies"),
        estimatedMs: Long = 3000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("licenseCheck"),
        name = "licenseCheck",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "resolved", kind = InputKind.ARTIFACT),
            TypedInput(name = "allowlist", kind = InputKind.FILE),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "licenseCheck",
    )

    /** Task factory: vulnerabilityScan (analysis/analyze). */
    public fun vulnerabilityScan(
        dependencies: List<String> = listOf("resolveDependencies"),
        estimatedMs: Long = 20000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("vulnerabilityScan"),
        name = "vulnerabilityScan",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "resolved", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "vulnerabilityScan",
    )
}

/** Analysis/test task factories (chunk C). */
public object AnalysisTestTaskFactoriesChunkC {
    /** Task factory: secretScan (analysis/analyze). */
    public fun secretScan(dependencies: List<String> = emptyList(), estimatedMs: Long = 5000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("secretScan"),
            name = "secretScan",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.ANALYZE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
            ),
            outputs = listOf(
                TypedOutput(name = "report", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "secretScan",
        )

    /** Task factory: deadCodeCheck (analysis/analyze). */
    public fun deadCodeCheck(
        dependencies: List<String> = listOf("indexSources"),
        estimatedMs: Long = 6000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("deadCodeCheck"),
        name = "deadCodeCheck",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "index", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "deadCodeCheck",
    )

    /** Task factory: duplicateCodeCheck (analysis/analyze). */
    public fun duplicateCodeCheck(dependencies: List<String> = emptyList(), estimatedMs: Long = 8000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("duplicateCodeCheck"),
            name = "duplicateCodeCheck",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.ANALYZE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
            ),
            outputs = listOf(
                TypedOutput(name = "report", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "duplicateCodeCheck",
        )

    /** Task factory: complexityReport (analysis/analyze). */
    public fun complexityReport(dependencies: List<String> = emptyList(), estimatedMs: Long = 6000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("complexityReport"),
            name = "complexityReport",
            domain = TaskDomain.ANALYSIS,
            stage = TaskStage.ANALYZE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
            ),
            outputs = listOf(
                TypedOutput(name = "report", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "complexityReport",
        )

    /** Task factory: accessibilityAudit (analysis/analyze). */
    public fun accessibilityAudit(
        dependencies: List<String> = listOf("renderPreviewMatrix"),
        estimatedMs: Long = 5000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("accessibilityAudit"),
        name = "accessibilityAudit",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "images", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "accessibilityAudit",
    )

    /** Task factory: performanceAudit (analysis/analyze). */
    public fun performanceAudit(
        dependencies: List<String> = listOf("macrobenchmark"),
        estimatedMs: Long = 8000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("performanceAudit"),
        name = "performanceAudit",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "traces", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "performanceAudit",
    )

    /** Task factory: memoryProfile (analysis/analyze). */
    public fun memoryProfile(
        dependencies: List<String> = listOf("packageApk"),
        estimatedMs: Long = 60000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("memoryProfile"),
        name = "memoryProfile",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "apk", kind = InputKind.ARTIFACT),
            TypedInput(name = "device", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
            TypedOutput(name = "heapDump", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "memoryProfile",
    )

    /** Task factory: startupTimeCheck (test/test). */
    public fun startupTimeCheck(
        dependencies: List<String> = listOf("packageApk"),
        estimatedMs: Long = 90000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("startupTimeCheck"),
        name = "startupTimeCheck",
        domain = TaskDomain.TEST,
        stage = TaskStage.TEST,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "apk", kind = InputKind.ARTIFACT),
            TypedInput(name = "device", kind = InputKind.TEXT),
            TypedInput(name = "iterations", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "startupTimeCheck",
    )

    /** Task factory: apkSizeCheck (analysis/analyze). */
    public fun apkSizeCheck(
        dependencies: List<String> = listOf("packageApk"),
        estimatedMs: Long = 1000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("apkSizeCheck"),
        name = "apkSizeCheck",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "apk", kind = InputKind.ARTIFACT),
            TypedInput(name = "maxBytes", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "apkSizeCheck",
    )

    /** Task factory: dexMethodCount (analysis/analyze). */
    public fun dexMethodCount(
        dependencies: List<String> = listOf("dexClasses"),
        estimatedMs: Long = 2000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("dexMethodCount"),
        name = "dexMethodCount",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "dex", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "dexMethodCount",
    )

    /** Task factory: resourceShrinkCheck (analysis/analyze). */
    public fun resourceShrinkCheck(
        dependencies: List<String> = listOf("packageApk"),
        estimatedMs: Long = 3000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("resourceShrinkCheck"),
        name = "resourceShrinkCheck",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "apk", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "resourceShrinkCheck",
    )

    /** Task factory: aggregateAnalysis (analysis/cleanup). */
    public fun aggregateAnalysis(
        dependencies: List<String> = listOf("ktlintCheck", "detektCheck", "androidLint", "coverageReport"),
        estimatedMs: Long = 1000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("aggregateAnalysis"),
        name = "aggregateAnalysis",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.CLEANUP,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "reports", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "aggregateAnalysis",
    )
}

/** Analysis/test task factories: every factory, for pipeline assembly. */
public object AnalysisTestTaskFactories {
    /** All factory task ids. */
    public val taskIds: List<String> = listOf(
        "ktlintCheck",
        "ktlintFormat",
        "detektCheck",
        "androidLint",
        "spotlessCheck",
        "dependencyGuard",
        "apiCheck",
        "apiDump",
        "unitTests",
        "compileTestKotlin",
        "instrumentationTests",
        "composeUiTests",
        "screenshotTests",
        "roborazziVerify",
        "paparazziVerify",
        "maestroFlows",
        "benchmarkTests",
        "macrobenchmark",
        "coverageReport",
        "coverageVerify",
        "mutationTests",
        "fuzzTests",
        "propertyTests",
        "goldenPaletteCheck",
        "noNewDeferralsCheck",
        "prepushGate",
        "licenseCheck",
        "vulnerabilityScan",
        "secretScan",
        "deadCodeCheck",
        "duplicateCodeCheck",
        "complexityReport",
        "accessibilityAudit",
        "performanceAudit",
        "memoryProfile",
        "startupTimeCheck",
        "apkSizeCheck",
        "dexMethodCount",
        "resourceShrinkCheck",
        "aggregateAnalysis",
    )

    /** Instantiate every task with default dependencies. */
    public fun all(): List<PipelineTask> = listOf(
        AnalysisTestTaskFactoriesChunkA.ktlintCheck(),
        AnalysisTestTaskFactoriesChunkA.ktlintFormat(),
        AnalysisTestTaskFactoriesChunkA.detektCheck(),
        AnalysisTestTaskFactoriesChunkA.androidLint(),
        AnalysisTestTaskFactoriesChunkA.spotlessCheck(),
        AnalysisTestTaskFactoriesChunkA.dependencyGuard(),
        AnalysisTestTaskFactoriesChunkA.apiCheck(),
        AnalysisTestTaskFactoriesChunkA.apiDump(),
        AnalysisTestTaskFactoriesChunkA.unitTests(),
        AnalysisTestTaskFactoriesChunkA.compileTestKotlin(),
        AnalysisTestTaskFactoriesChunkA.instrumentationTests(),
        AnalysisTestTaskFactoriesChunkA.composeUiTests(),
        AnalysisTestTaskFactoriesChunkA.screenshotTests(),
        AnalysisTestTaskFactoriesChunkA.roborazziVerify(),
        AnalysisTestTaskFactoriesChunkB.paparazziVerify(),
        AnalysisTestTaskFactoriesChunkB.maestroFlows(),
        AnalysisTestTaskFactoriesChunkB.benchmarkTests(),
        AnalysisTestTaskFactoriesChunkB.macrobenchmark(),
        AnalysisTestTaskFactoriesChunkB.coverageReport(),
        AnalysisTestTaskFactoriesChunkB.coverageVerify(),
        AnalysisTestTaskFactoriesChunkB.mutationTests(),
        AnalysisTestTaskFactoriesChunkB.fuzzTests(),
        AnalysisTestTaskFactoriesChunkB.propertyTests(),
        AnalysisTestTaskFactoriesChunkB.goldenPaletteCheck(),
        AnalysisTestTaskFactoriesChunkB.noNewDeferralsCheck(),
        AnalysisTestTaskFactoriesChunkB.prepushGate(),
        AnalysisTestTaskFactoriesChunkB.licenseCheck(),
        AnalysisTestTaskFactoriesChunkB.vulnerabilityScan(),
        AnalysisTestTaskFactoriesChunkC.secretScan(),
        AnalysisTestTaskFactoriesChunkC.deadCodeCheck(),
        AnalysisTestTaskFactoriesChunkC.duplicateCodeCheck(),
        AnalysisTestTaskFactoriesChunkC.complexityReport(),
        AnalysisTestTaskFactoriesChunkC.accessibilityAudit(),
        AnalysisTestTaskFactoriesChunkC.performanceAudit(),
        AnalysisTestTaskFactoriesChunkC.memoryProfile(),
        AnalysisTestTaskFactoriesChunkC.startupTimeCheck(),
        AnalysisTestTaskFactoriesChunkC.apkSizeCheck(),
        AnalysisTestTaskFactoriesChunkC.dexMethodCount(),
        AnalysisTestTaskFactoriesChunkC.resourceShrinkCheck(),
        AnalysisTestTaskFactoriesChunkC.aggregateAnalysis(),
    )
}
