package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Build/package/publish task factories.
 */
/** Build/package/publish task factories (chunk A). */
public object BuildTaskFactoriesChunkA {
    /** Task factory: mergeResources (build/process). */
    public fun mergeResources(dependencies: List<String> = emptyList(), estimatedMs: Long = 4000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("mergeResources"),
            name = "mergeResources",
            domain = TaskDomain.BUILD,
            stage = TaskStage.PROCESS,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "res", kind = InputKind.DIRECTORY),
                TypedInput(name = "overlays", kind = InputKind.DIRECTORY),
            ),
            outputs = listOf(
                TypedOutput(name = "mergedRes", kind = OutputKind.DIRECTORY),
            ),
            resources = ResourceRequirement.STANDARD,
            estimatedMs = estimatedMs,
            actionId = "mergeResources",
        )

    /** Task factory: processResources (build/process). */
    public fun processResources(
        dependencies: List<String> = listOf("mergeResources"),
        estimatedMs: Long = 3000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("processResources"),
        name = "processResources",
        domain = TaskDomain.BUILD,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "mergedRes", kind = InputKind.ARTIFACT),
            TypedInput(name = "manifest", kind = InputKind.FILE),
        ),
        outputs = listOf(
            TypedOutput(name = "rJar", kind = OutputKind.FILE),
            TypedOutput(name = "resourcesApk", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "processResources",
    )

    /** Task factory: generateBuildConfig (build/generate). */
    public fun generateBuildConfig(dependencies: List<String> = emptyList(), estimatedMs: Long = 300): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("generateBuildConfig"),
            name = "generateBuildConfig",
            domain = TaskDomain.BUILD,
            stage = TaskStage.GENERATE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "variant", kind = InputKind.TEXT),
                TypedInput(name = "versionName", kind = InputKind.TEXT),
                TypedInput(name = "versionCode", kind = InputKind.NUMBER),
            ),
            outputs = listOf(
                TypedOutput(name = "buildConfig", kind = OutputKind.FILE),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "generateBuildConfig",
        )

    /** Task factory: kspGenerate (build/generate). */
    public fun kspGenerate(dependencies: List<String> = emptyList(), estimatedMs: Long = 8000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("kspGenerate"),
            name = "kspGenerate",
            domain = TaskDomain.BUILD,
            stage = TaskStage.GENERATE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
                TypedInput(name = "options", kind = InputKind.TEXT),
            ),
            outputs = listOf(
                TypedOutput(name = "generated", kind = OutputKind.DIRECTORY),
            ),
            resources = ResourceRequirement.STANDARD,
            estimatedMs = estimatedMs,
            actionId = "kspGenerate",
        )

    /** Task factory: kaptGenerate (build/generate). */
    public fun kaptGenerate(dependencies: List<String> = emptyList(), estimatedMs: Long = 9000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("kaptGenerate"),
            name = "kaptGenerate",
            domain = TaskDomain.BUILD,
            stage = TaskStage.GENERATE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
            ),
            outputs = listOf(
                TypedOutput(name = "stubs", kind = OutputKind.DIRECTORY),
                TypedOutput(name = "generated", kind = OutputKind.DIRECTORY),
            ),
            resources = ResourceRequirement.STANDARD,
            estimatedMs = estimatedMs,
            actionId = "kaptGenerate",
        )

    /** Task factory: compileKotlin (build/compile). */
    public fun compileKotlin(
        dependencies: List<String> = listOf("processResources", "generateBuildConfig"),
        estimatedMs: Long = 20000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("compileKotlin"),
        name = "compileKotlin",
        domain = TaskDomain.BUILD,
        stage = TaskStage.COMPILE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "sources", kind = InputKind.DIRECTORY),
            TypedInput(name = "classpath", kind = InputKind.DIRECTORY),
            TypedInput(name = "compilerFlags", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "classes", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.HEAVY,
        estimatedMs = estimatedMs,
        actionId = "compileKotlin",
    )

    /** Task factory: compileJava (build/compile). */
    public fun compileJava(
        dependencies: List<String> = listOf("compileKotlin"),
        estimatedMs: Long = 6000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("compileJava"),
        name = "compileJava",
        domain = TaskDomain.BUILD,
        stage = TaskStage.COMPILE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "sources", kind = InputKind.DIRECTORY),
            TypedInput(name = "classpath", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "classes", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "compileJava",
    )

    /** Task factory: compileNative (build/compile). */
    public fun compileNative(dependencies: List<String> = emptyList(), estimatedMs: Long = 25000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("compileNative"),
            name = "compileNative",
            domain = TaskDomain.BUILD,
            stage = TaskStage.COMPILE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
                TypedInput(name = "headers", kind = InputKind.DIRECTORY),
                TypedInput(name = "target", kind = InputKind.TEXT),
            ),
            outputs = listOf(
                TypedOutput(name = "sharedLib", kind = OutputKind.FILE),
            ),
            resources = ResourceRequirement.HEAVY,
            estimatedMs = estimatedMs,
            actionId = "compileNative",
        )

    /** Task factory: linkNative (build/process). */
    public fun linkNative(
        dependencies: List<String> = listOf("compileNative"),
        estimatedMs: Long = 8000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("linkNative"),
        name = "linkNative",
        domain = TaskDomain.BUILD,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "objects", kind = InputKind.DIRECTORY),
            TypedInput(name = "linkerFlags", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "executable", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "linkNative",
    )

    /** Task factory: dexClasses (build/process). */
    public fun dexClasses(
        dependencies: List<String> = listOf("compileJava"),
        estimatedMs: Long = 12000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("dexClasses"),
        name = "dexClasses",
        domain = TaskDomain.BUILD,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "classes", kind = InputKind.ARTIFACT),
            TypedInput(name = "minSdk", kind = InputKind.NUMBER),
        ),
        outputs = listOf(
            TypedOutput(name = "dex", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.HEAVY,
        estimatedMs = estimatedMs,
        actionId = "dexClasses",
    )

    /** Task factory: minifyR8 (build/process). */
    public fun minifyR8(dependencies: List<String> = listOf("compileJava"), estimatedMs: Long = 30000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("minifyR8"),
            name = "minifyR8",
            domain = TaskDomain.BUILD,
            stage = TaskStage.PROCESS,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "classes", kind = InputKind.ARTIFACT),
                TypedInput(name = "proguardRules", kind = InputKind.FILE),
            ),
            outputs = listOf(
                TypedOutput(name = "minifiedDex", kind = OutputKind.DIRECTORY),
                TypedOutput(name = "mapping", kind = OutputKind.FILE),
            ),
            resources = ResourceRequirement.HEAVY,
            estimatedMs = estimatedMs,
            actionId = "minifyR8",
        )

    /** Task factory: mergeNativeLibs (build/process). */
    public fun mergeNativeLibs(dependencies: List<String> = emptyList(), estimatedMs: Long = 2000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("mergeNativeLibs"),
            name = "mergeNativeLibs",
            domain = TaskDomain.BUILD,
            stage = TaskStage.PROCESS,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "jniLibs", kind = InputKind.DIRECTORY),
                TypedInput(name = "abis", kind = InputKind.TEXT),
            ),
            outputs = listOf(
                TypedOutput(name = "mergedJni", kind = OutputKind.DIRECTORY),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "mergeNativeLibs",
        )

    /** Task factory: stripSymbols (build/process). */
    public fun stripSymbols(
        dependencies: List<String> = listOf("mergeNativeLibs"),
        estimatedMs: Long = 3000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("stripSymbols"),
        name = "stripSymbols",
        domain = TaskDomain.BUILD,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "mergedJni", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "strippedJni", kind = OutputKind.DIRECTORY),
            TypedOutput(name = "symbols", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "stripSymbols",
    )

    /** Task factory: packageApk (package/package). */
    public fun packageApk(
        dependencies: List<String> = listOf("dexClasses", "mergeNativeLibs", "processResources"),
        estimatedMs: Long = 6000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("packageApk"),
        name = "packageApk",
        domain = TaskDomain.PACKAGE,
        stage = TaskStage.PACKAGE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "dex", kind = InputKind.ARTIFACT),
            TypedInput(name = "resources", kind = InputKind.ARTIFACT),
            TypedInput(name = "manifest", kind = InputKind.FILE),
        ),
        outputs = listOf(
            TypedOutput(name = "apk", kind = OutputKind.ARTIFACT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "packageApk",
    )
}

/** Build/package/publish task factories (chunk B). */
public object BuildTaskFactoriesChunkB {
    /** Task factory: signApk (package/package). */
    public fun signApk(dependencies: List<String> = listOf("packageApk"), estimatedMs: Long = 3000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("signApk"),
            name = "signApk",
            domain = TaskDomain.PACKAGE,
            stage = TaskStage.PACKAGE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "apk", kind = InputKind.ARTIFACT),
                TypedInput(name = "keystore", kind = InputKind.SECRET_REF),
            ),
            outputs = listOf(
                TypedOutput(name = "signedApk", kind = OutputKind.ARTIFACT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "signApk",
        )

    /** Task factory: zipalignApk (package/package). */
    public fun zipalignApk(dependencies: List<String> = listOf("signApk"), estimatedMs: Long = 1000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("zipalignApk"),
            name = "zipalignApk",
            domain = TaskDomain.PACKAGE,
            stage = TaskStage.PACKAGE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "signedApk", kind = InputKind.ARTIFACT),
            ),
            outputs = listOf(
                TypedOutput(name = "alignedApk", kind = OutputKind.ARTIFACT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "zipalignApk",
        )

    /** Task factory: bundleAab (package/package). */
    public fun bundleAab(
        dependencies: List<String> = listOf("dexClasses", "processResources"),
        estimatedMs: Long = 8000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("bundleAab"),
        name = "bundleAab",
        domain = TaskDomain.PACKAGE,
        stage = TaskStage.PACKAGE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "dex", kind = InputKind.ARTIFACT),
            TypedInput(name = "resources", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "aab", kind = OutputKind.ARTIFACT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "bundleAab",
    )

    /** Task factory: packageAar (package/package). */
    public fun packageAar(
        dependencies: List<String> = listOf("compileJava", "processResources"),
        estimatedMs: Long = 4000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("packageAar"),
        name = "packageAar",
        domain = TaskDomain.PACKAGE,
        stage = TaskStage.PACKAGE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "classes", kind = InputKind.ARTIFACT),
            TypedInput(name = "resources", kind = InputKind.ARTIFACT),
            TypedInput(name = "manifest", kind = InputKind.FILE),
        ),
        outputs = listOf(
            TypedOutput(name = "aar", kind = OutputKind.ARTIFACT),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "packageAar",
    )

    /** Task factory: packageJar (package/package). */
    public fun packageJar(
        dependencies: List<String> = listOf("compileKotlin"),
        estimatedMs: Long = 1500,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("packageJar"),
        name = "packageJar",
        domain = TaskDomain.PACKAGE,
        stage = TaskStage.PACKAGE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "classes", kind = InputKind.ARTIFACT),
            TypedInput(name = "resources", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "jar", kind = OutputKind.ARTIFACT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "packageJar",
    )

    /** Task factory: sourcesJar (package/package). */
    public fun sourcesJar(dependencies: List<String> = emptyList(), estimatedMs: Long = 800): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("sourcesJar"),
            name = "sourcesJar",
            domain = TaskDomain.PACKAGE,
            stage = TaskStage.PACKAGE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "sources", kind = InputKind.DIRECTORY),
            ),
            outputs = listOf(
                TypedOutput(name = "sourcesJar", kind = OutputKind.ARTIFACT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "sourcesJar",
        )

    /** Task factory: javadocJar (package/package). */
    public fun javadocJar(dependencies: List<String> = listOf("dokkaHtml"), estimatedMs: Long = 800): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("javadocJar"),
            name = "javadocJar",
            domain = TaskDomain.PACKAGE,
            stage = TaskStage.PACKAGE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "docs", kind = InputKind.ARTIFACT),
            ),
            outputs = listOf(
                TypedOutput(name = "javadocJar", kind = OutputKind.ARTIFACT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "javadocJar",
        )

    /** Task factory: dokkaHtml (analysis/generate). */
    public fun dokkaHtml(
        dependencies: List<String> = listOf("compileKotlin"),
        estimatedMs: Long = 12000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("dokkaHtml"),
        name = "dokkaHtml",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.GENERATE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "sources", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "docs", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "dokkaHtml",
    )

    /** Task factory: baselineProfile (build/generate). */
    public fun baselineProfile(
        dependencies: List<String> = listOf("packageApk"),
        estimatedMs: Long = 60000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("baselineProfile"),
        name = "baselineProfile",
        domain = TaskDomain.BUILD,
        stage = TaskStage.GENERATE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "apk", kind = InputKind.ARTIFACT),
            TypedInput(name = "device", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "baselineProfile", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.STANDARD,
        estimatedMs = estimatedMs,
        actionId = "baselineProfile",
    )

    /** Task factory: startupProfile (build/generate). */
    public fun startupProfile(
        dependencies: List<String> = listOf("baselineProfile"),
        estimatedMs: Long = 5000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("startupProfile"),
        name = "startupProfile",
        domain = TaskDomain.BUILD,
        stage = TaskStage.GENERATE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "baselineProfile", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "startupProfile", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "startupProfile",
    )

    /** Task factory: verifyResources (analysis/analyze). */
    public fun verifyResources(
        dependencies: List<String> = listOf("processResources"),
        estimatedMs: Long = 2000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("verifyResources"),
        name = "verifyResources",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "resourcesApk", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "verifyResources",
    )

    /** Task factory: checkDuplicateClasses (analysis/analyze). */
    public fun checkDuplicateClasses(
        dependencies: List<String> = listOf("compileJava"),
        estimatedMs: Long = 3000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("checkDuplicateClasses"),
        name = "checkDuplicateClasses",
        domain = TaskDomain.ANALYSIS,
        stage = TaskStage.ANALYZE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "classes", kind = InputKind.ARTIFACT),
            TypedInput(name = "classpath", kind = InputKind.DIRECTORY),
        ),
        outputs = listOf(
            TypedOutput(name = "report", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "checkDuplicateClasses",
    )

    /** Task factory: desugar (build/process). */
    public fun desugar(dependencies: List<String> = listOf("compileJava"), estimatedMs: Long = 5000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("desugar"),
            name = "desugar",
            domain = TaskDomain.BUILD,
            stage = TaskStage.PROCESS,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "classes", kind = InputKind.ARTIFACT),
                TypedInput(name = "minSdk", kind = InputKind.NUMBER),
            ),
            outputs = listOf(
                TypedOutput(name = "desugared", kind = OutputKind.DIRECTORY),
            ),
            resources = ResourceRequirement.STANDARD,
            estimatedMs = estimatedMs,
            actionId = "desugar",
        )

    /** Task factory: mergeJavaResources (build/process). */
    public fun mergeJavaResources(dependencies: List<String> = emptyList(), estimatedMs: Long = 1000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("mergeJavaResources"),
            name = "mergeJavaResources",
            domain = TaskDomain.BUILD,
            stage = TaskStage.PROCESS,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "resources", kind = InputKind.DIRECTORY),
            ),
            outputs = listOf(
                TypedOutput(name = "mergedResources", kind = OutputKind.DIRECTORY),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "mergeJavaResources",
        )
}

/** Build/package/publish task factories (chunk C). */
public object BuildTaskFactoriesChunkC {
    /** Task factory: extractNativeSymbols (build/process). */
    public fun extractNativeSymbols(
        dependencies: List<String> = listOf("mergeNativeLibs"),
        estimatedMs: Long = 2000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("extractNativeSymbols"),
        name = "extractNativeSymbols",
        domain = TaskDomain.BUILD,
        stage = TaskStage.PROCESS,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "mergedJni", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "symbols", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "extractNativeSymbols",
    )

    /** Task factory: generatePom (publish/generate). */
    public fun generatePom(dependencies: List<String> = emptyList(), estimatedMs: Long = 300): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("generatePom"),
            name = "generatePom",
            domain = TaskDomain.PUBLISH,
            stage = TaskStage.GENERATE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "coordinates", kind = InputKind.TEXT),
                TypedInput(name = "dependencies", kind = InputKind.TEXT),
            ),
            outputs = listOf(
                TypedOutput(name = "pom", kind = OutputKind.FILE),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "generatePom",
        )

    /** Task factory: generateModuleMetadata (publish/generate). */
    public fun generateModuleMetadata(
        dependencies: List<String> = emptyList(),
        estimatedMs: Long = 300,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("generateModuleMetadata"),
        name = "generateModuleMetadata",
        domain = TaskDomain.PUBLISH,
        stage = TaskStage.GENERATE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "coordinates", kind = InputKind.TEXT),
            TypedInput(name = "variants", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "module", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "generateModuleMetadata",
    )

    /** Task factory: signArtifacts (publish/package). */
    public fun signArtifacts(
        dependencies: List<String> = listOf("packageJar", "sourcesJar"),
        estimatedMs: Long = 2000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("signArtifacts"),
        name = "signArtifacts",
        domain = TaskDomain.PUBLISH,
        stage = TaskStage.PACKAGE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "artifacts", kind = InputKind.DIRECTORY),
            TypedInput(name = "key", kind = InputKind.SECRET_REF),
        ),
        outputs = listOf(
            TypedOutput(name = "signatures", kind = OutputKind.DIRECTORY),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "signArtifacts",
    )

    /** Task factory: publishMaven (publish/publish). */
    public fun publishMaven(
        dependencies: List<String> = listOf("signArtifacts", "generatePom"),
        estimatedMs: Long = 10000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("publishMaven"),
        name = "publishMaven",
        domain = TaskDomain.PUBLISH,
        stage = TaskStage.PUBLISH,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "artifacts", kind = InputKind.DIRECTORY),
            TypedInput(name = "repository", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "receipt", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "publishMaven",
    )

    /** Task factory: publishPlayStore (publish/publish). */
    public fun publishPlayStore(
        dependencies: List<String> = listOf("bundleAab"),
        estimatedMs: Long = 30000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("publishPlayStore"),
        name = "publishPlayStore",
        domain = TaskDomain.PUBLISH,
        stage = TaskStage.PUBLISH,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "aab", kind = InputKind.ARTIFACT),
            TypedInput(name = "track", kind = InputKind.TEXT),
            TypedInput(name = "credentials", kind = InputKind.SECRET_REF),
        ),
        outputs = listOf(
            TypedOutput(name = "receipt", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "publishPlayStore",
    )

    /** Task factory: uploadSymbols (publish/publish). */
    public fun uploadSymbols(
        dependencies: List<String> = listOf("extractNativeSymbols"),
        estimatedMs: Long = 8000,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("uploadSymbols"),
        name = "uploadSymbols",
        domain = TaskDomain.PUBLISH,
        stage = TaskStage.PUBLISH,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "symbols", kind = InputKind.ARTIFACT),
        ),
        outputs = listOf(
            TypedOutput(name = "receipt", kind = OutputKind.REPORT),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "uploadSymbols",
    )

    /** Task factory: uploadMapping (publish/publish). */
    public fun uploadMapping(dependencies: List<String> = listOf("minifyR8"), estimatedMs: Long = 5000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("uploadMapping"),
            name = "uploadMapping",
            domain = TaskDomain.PUBLISH,
            stage = TaskStage.PUBLISH,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "mapping", kind = InputKind.ARTIFACT),
            ),
            outputs = listOf(
                TypedOutput(name = "receipt", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "uploadMapping",
        )

    /** Task factory: cleanBuild (build/cleanup). */
    public fun cleanBuild(dependencies: List<String> = emptyList(), estimatedMs: Long = 1000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("cleanBuild"),
            name = "cleanBuild",
            domain = TaskDomain.BUILD,
            stage = TaskStage.CLEANUP,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "buildDir", kind = InputKind.DIRECTORY),
            ),
            outputs = listOf(
                TypedOutput(name = "report", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.LIGHT,
            estimatedMs = estimatedMs,
            actionId = "cleanBuild",
        )

    /** Task factory: generateVersionCatalog (build/generate). */
    public fun generateVersionCatalog(
        dependencies: List<String> = emptyList(),
        estimatedMs: Long = 500,
    ): PipelineTask = PipelineTask(
        id = PipelineTaskId("generateVersionCatalog"),
        name = "generateVersionCatalog",
        domain = TaskDomain.BUILD,
        stage = TaskStage.GENERATE,
        dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
        inputs = listOf(
            TypedInput(name = "dependencies", kind = InputKind.TEXT),
        ),
        outputs = listOf(
            TypedOutput(name = "catalog", kind = OutputKind.FILE),
        ),
        resources = ResourceRequirement.LIGHT,
        estimatedMs = estimatedMs,
        actionId = "generateVersionCatalog",
    )

    /** Task factory: resolveDependencies (build/prepare). */
    public fun resolveDependencies(dependencies: List<String> = emptyList(), estimatedMs: Long = 15000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("resolveDependencies"),
            name = "resolveDependencies",
            domain = TaskDomain.BUILD,
            stage = TaskStage.PREPARE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "catalog", kind = InputKind.FILE),
                TypedInput(name = "repositories", kind = InputKind.TEXT),
            ),
            outputs = listOf(
                TypedOutput(name = "resolved", kind = OutputKind.REPORT),
            ),
            resources = ResourceRequirement.STANDARD,
            estimatedMs = estimatedMs,
            actionId = "resolveDependencies",
        )

    /** Task factory: downloadToolchain (build/prepare). */
    public fun downloadToolchain(dependencies: List<String> = emptyList(), estimatedMs: Long = 60000): PipelineTask =
        PipelineTask(
            id = PipelineTaskId("downloadToolchain"),
            name = "downloadToolchain",
            domain = TaskDomain.BUILD,
            stage = TaskStage.PREPARE,
            dependencies = dependencies.map { dependency -> PipelineTaskId(dependency) }.toSet(),
            inputs = listOf(
                TypedInput(name = "toolchain", kind = InputKind.TEXT),
            ),
            outputs = listOf(
                TypedOutput(name = "toolchainDir", kind = OutputKind.DIRECTORY),
            ),
            resources = ResourceRequirement.STANDARD,
            estimatedMs = estimatedMs,
            actionId = "downloadToolchain",
        )
}

/** Build/package/publish task factories: every factory, for pipeline assembly. */
public object BuildTaskFactories {
    /** All factory task ids. */
    public val taskIds: List<String> = listOf(
        "mergeResources",
        "processResources",
        "generateBuildConfig",
        "kspGenerate",
        "kaptGenerate",
        "compileKotlin",
        "compileJava",
        "compileNative",
        "linkNative",
        "dexClasses",
        "minifyR8",
        "mergeNativeLibs",
        "stripSymbols",
        "packageApk",
        "signApk",
        "zipalignApk",
        "bundleAab",
        "packageAar",
        "packageJar",
        "sourcesJar",
        "javadocJar",
        "dokkaHtml",
        "baselineProfile",
        "startupProfile",
        "verifyResources",
        "checkDuplicateClasses",
        "desugar",
        "mergeJavaResources",
        "extractNativeSymbols",
        "generatePom",
        "generateModuleMetadata",
        "signArtifacts",
        "publishMaven",
        "publishPlayStore",
        "uploadSymbols",
        "uploadMapping",
        "cleanBuild",
        "generateVersionCatalog",
        "resolveDependencies",
        "downloadToolchain",
    )

    /** Instantiate every task with default dependencies. */
    public fun all(): List<PipelineTask> = listOf(
        BuildTaskFactoriesChunkA.mergeResources(),
        BuildTaskFactoriesChunkA.processResources(),
        BuildTaskFactoriesChunkA.generateBuildConfig(),
        BuildTaskFactoriesChunkA.kspGenerate(),
        BuildTaskFactoriesChunkA.kaptGenerate(),
        BuildTaskFactoriesChunkA.compileKotlin(),
        BuildTaskFactoriesChunkA.compileJava(),
        BuildTaskFactoriesChunkA.compileNative(),
        BuildTaskFactoriesChunkA.linkNative(),
        BuildTaskFactoriesChunkA.dexClasses(),
        BuildTaskFactoriesChunkA.minifyR8(),
        BuildTaskFactoriesChunkA.mergeNativeLibs(),
        BuildTaskFactoriesChunkA.stripSymbols(),
        BuildTaskFactoriesChunkA.packageApk(),
        BuildTaskFactoriesChunkB.signApk(),
        BuildTaskFactoriesChunkB.zipalignApk(),
        BuildTaskFactoriesChunkB.bundleAab(),
        BuildTaskFactoriesChunkB.packageAar(),
        BuildTaskFactoriesChunkB.packageJar(),
        BuildTaskFactoriesChunkB.sourcesJar(),
        BuildTaskFactoriesChunkB.javadocJar(),
        BuildTaskFactoriesChunkB.dokkaHtml(),
        BuildTaskFactoriesChunkB.baselineProfile(),
        BuildTaskFactoriesChunkB.startupProfile(),
        BuildTaskFactoriesChunkB.verifyResources(),
        BuildTaskFactoriesChunkB.checkDuplicateClasses(),
        BuildTaskFactoriesChunkB.desugar(),
        BuildTaskFactoriesChunkB.mergeJavaResources(),
        BuildTaskFactoriesChunkC.extractNativeSymbols(),
        BuildTaskFactoriesChunkC.generatePom(),
        BuildTaskFactoriesChunkC.generateModuleMetadata(),
        BuildTaskFactoriesChunkC.signArtifacts(),
        BuildTaskFactoriesChunkC.publishMaven(),
        BuildTaskFactoriesChunkC.publishPlayStore(),
        BuildTaskFactoriesChunkC.uploadSymbols(),
        BuildTaskFactoriesChunkC.uploadMapping(),
        BuildTaskFactoriesChunkC.cleanBuild(),
        BuildTaskFactoriesChunkC.generateVersionCatalog(),
        BuildTaskFactoriesChunkC.resolveDependencies(),
        BuildTaskFactoriesChunkC.downloadToolchain(),
    )
}
