package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Semantic pipeline validation.
 */

/** Severity of a pipeline validation finding. */
public enum class PipelineFindingSeverity(public val label: String, public val rank: Int) {
    INFO("Info", 0),
    WARNING("Warning", 1),
    ERROR("Error", 2),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase()
}

/** One pipeline validation finding. */
public data class PipelineFinding(
    public val code: String,
    public val severity: PipelineFindingSeverity,
    public val message: String,
    public val taskId: PipelineTaskId? = null,
) {
    /** One-line rendering. */
    public fun render(): String = "[${severity.wireName}] $code: $message"
}

/** Pipeline validation report. */
public data class PipelineValidationReport(public val findings: List<PipelineFinding>) {
    /** True when no errors. */
    public val isValid: Boolean
        get() = findings.none { finding -> finding.severity == PipelineFindingSeverity.ERROR }

    /** Multi-line rendering. */
    public fun render(): String = buildString {
        appendLine("findings=${findings.size} valid=$isValid")
        findings.sortedWith(
            compareByDescending<PipelineFinding> { finding -> finding.severity.rank }
                .thenBy { finding -> finding.code },
        )
            .forEach { finding -> appendLine("  " + finding.render()) }
    }.trimEnd()
}

/**
 * Semantic pipeline validation beyond graph structure: output
 * collisions, undeclared artifact flow, cacheability mistakes,
 * resource/timeout sanity, and stage ordering.
 */
public object PipelineValidator {
    /** Validate [pipeline] semantically. */
    public fun validate(pipeline: Pipeline): PipelineValidationReport {
        val findings = mutableListOf<PipelineFinding>()
        findings += outputCollisions(pipeline)
        findings += cacheability(pipeline)
        findings += resourceSanity(pipeline)
        findings += stageOrdering(pipeline)
        findings += inputHashes(pipeline)
        return PipelineValidationReport(findings)
    }

    /** Two tasks writing the same output path. */
    public fun outputCollisions(pipeline: Pipeline): List<PipelineFinding> {
        val byPath = mutableMapOf<String, MutableList<PipelineTaskId>>()
        for (task in pipeline.tasks) {
            for (output in task.outputs) {
                val path = output.path ?: continue
                byPath.getOrPut(path) { mutableListOf() } += task.id
            }
        }
        return byPath.entries
            .filter { entry -> entry.value.distinct().size > 1 }
            .map { entry ->
                PipelineFinding(
                    code = "output-collision",
                    severity = PipelineFindingSeverity.ERROR,
                    message = "output path ${entry.key} written by ${entry.value.distinct().joinToString(",")}",
                )
            }
    }

    /** Non-deterministic tasks must not be cached; network tasks warn. */
    public fun cacheability(pipeline: Pipeline): List<PipelineFinding> = pipeline.tasks.mapNotNull { task ->
        when {
            !task.deterministic && task.cachePolicy != CachePolicyKind.NEVER -> PipelineFinding(
                code = "nondeterministic-cached",
                severity = PipelineFindingSeverity.ERROR,
                message = "task ${task.id} is non-deterministic but cacheable",
                taskId = task.id,
            )
            task.resources.needsNetwork && task.cacheable -> PipelineFinding(
                code = "network-cached",
                severity = PipelineFindingSeverity.WARNING,
                message = "task ${task.id} needs network and is cached; inputs must capture remote state",
                taskId = task.id,
            )
            else -> null
        }
    }

    /** Resource and timeout sanity. */
    public fun resourceSanity(pipeline: Pipeline): List<PipelineFinding> {
        val findings = mutableListOf<PipelineFinding>()
        for (task in pipeline.tasks) {
            if (task.resources.memoryMb > 32768) {
                findings += PipelineFinding(
                    code = "huge-memory",
                    severity = PipelineFindingSeverity.WARNING,
                    message = "task ${task.id} requests ${task.resources.memoryMb}MB",
                    taskId = task.id,
                )
            }
            if (task.timeoutMs in 1 until task.estimatedMs) {
                findings += PipelineFinding(
                    code = "timeout-below-estimate",
                    severity = PipelineFindingSeverity.WARNING,
                    message = "task ${task.id} timeout ${task.timeoutMs}ms < estimate ${task.estimatedMs}ms",
                    taskId = task.id,
                )
            }
            if (task.retry.maxAttempts > 1 && task.domain == TaskDomain.BUILD && !task.deterministic) {
                findings += PipelineFinding(
                    code = "retry-nondeterministic",
                    severity = PipelineFindingSeverity.INFO,
                    message = "task ${task.id} retries a non-deterministic build step",
                    taskId = task.id,
                )
            }
        }
        return findings
    }

    /** A task should not depend on a later stage. */
    public fun stageOrdering(pipeline: Pipeline): List<PipelineFinding> {
        val byId = pipeline.tasks.associateBy { task -> task.id }
        val findings = mutableListOf<PipelineFinding>()
        for (task in pipeline.tasks) {
            for (dependencyId in task.dependencies) {
                val dependency = byId[dependencyId] ?: continue
                if (dependency.stage.order > task.stage.order) {
                    findings += PipelineFinding(
                        code = "stage-order",
                        severity = PipelineFindingSeverity.WARNING,
                        message = "task ${task.id} (${task.stage.wireName}) depends on later stage " +
                            "${dependency.id} (${dependency.stage.wireName})",
                        taskId = task.id,
                    )
                }
            }
        }
        return findings
    }

    /** Cacheable tasks need hashed inputs to fingerprint correctly. */
    public fun inputHashes(pipeline: Pipeline): List<PipelineFinding> = pipeline.tasks.filter { task -> task.cacheable }
        .flatMap { task ->
            task.inputs.filter { input -> !input.hasHash && !input.optional }
                .map { input ->
                    PipelineFinding(
                        code = "unhashed-input",
                        severity = PipelineFindingSeverity.WARNING,
                        message = "task ${task.id} input '${input.name}' has no content hash",
                        taskId = task.id,
                    )
                }
        }
}
