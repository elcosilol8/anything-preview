package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Artifact provenance and lineage queries.
 */

/** Provenance of one produced artifact. */
public data class ArtifactProvenance(
    public val artifactName: String,
    public val taskId: PipelineTaskId,
    public val fingerprint: String,
    public val outputHash: String,
    public val inputHashes: Map<String, String> = emptyMap(),
    public val dependencyHashes: Map<PipelineTaskId, String> = emptyMap(),
    public val producedAtTick: Long = 0,
    public val sizeBytes: Int = 0,
) {
    init {
        require(artifactName.isNotBlank()) { "artifactName must not be blank" }
        require(sizeBytes >= 0) { "sizeBytes must be >= 0" }
    }

    /** One-line rendering. */
    public fun render(): String = "$artifactName from ${taskId.value} hash=${outputHash.take(12)} size=$sizeBytes"
}

/**
 * Artifact lineage registry: who produced what, from which inputs
 * and dependency outputs, so any artifact can be traced back to
 * its source inputs and impacted artifacts found downstream.
 */
public class ArtifactLineage {
    private val byName = mutableMapOf<String, ArtifactProvenance>()
    private val byTask = mutableMapOf<PipelineTaskId, MutableList<String>>()

    /** Number of tracked artifacts. */
    public val size: Int get() = byName.size

    /** Record provenance of one artifact. */
    public fun record(provenance: ArtifactProvenance) {
        byName[provenance.artifactName] = provenance
        val names = byTask.getOrPut(provenance.taskId) { mutableListOf() }
        if (provenance.artifactName !in names) names += provenance.artifactName
    }

    /** Record every output of a task run. */
    public fun recordRun(
        task: PipelineTask,
        fingerprint: String,
        artifacts: TaskArtifacts,
        dependencyHashes: Map<PipelineTaskId, String>,
        tick: Long,
    ) {
        for ((name, bytes) in artifacts.files) {
            record(
                ArtifactProvenance(
                    artifactName = "${task.id.value}/$name",
                    taskId = task.id,
                    fingerprint = fingerprint,
                    outputHash = artifacts.contentHash(),
                    inputHashes = task.inputs.associate { input -> input.name to input.contentHash },
                    dependencyHashes = dependencyHashes,
                    producedAtTick = tick,
                    sizeBytes = bytes.size,
                ),
            )
        }
    }

    /** Provenance by artifact name, or null. */
    public fun provenance(artifactName: String): ArtifactProvenance? = byName[artifactName]

    /** Artifacts produced by one task. */
    public fun artifactsOf(taskId: PipelineTaskId): List<ArtifactProvenance> =
        (byTask[taskId] ?: emptyList()).mapNotNull { name -> byName[name] }
            .sortedBy { provenance -> provenance.artifactName }

    /** Tasks that directly consumed artifacts of [taskId]. */
    public fun consumersOf(taskId: PipelineTaskId): List<PipelineTaskId> = byName.values
        .filter { provenance -> taskId in provenance.dependencyHashes }
        .map { provenance -> provenance.taskId }
        .distinct()
        .sortedBy { id -> id.value }

    /** All artifacts downstream of [taskId], breadth-first. */
    public fun downstreamArtifacts(taskId: PipelineTaskId): List<ArtifactProvenance> {
        val result = mutableListOf<ArtifactProvenance>()
        val seenTasks = mutableSetOf(taskId)
        val queue = ArrayDeque<PipelineTaskId>()
        queue.add(taskId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (consumer in consumersOf(current)) {
                if (seenTasks.add(consumer)) {
                    result += artifactsOf(consumer)
                    queue.add(consumer)
                }
            }
        }
        return result
    }

    /** Source input hashes an artifact ultimately depends on. */
    public fun sourceInputs(artifactName: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val seen = mutableSetOf<String>()
        fun visit(name: String) {
            if (!seen.add(name)) return
            val provenance = byName[name] ?: return
            result.putAll(provenance.inputHashes)
            for (dependencyTask in provenance.dependencyHashes.keys) {
                artifactsOf(dependencyTask).forEach { artifact -> visit(artifact.artifactName) }
            }
        }
        visit(artifactName)
        return result
    }

    /** Total tracked bytes. */
    public fun totalBytes(): Int = byName.values.sumOf { provenance -> provenance.sizeBytes }

    /** Largest artifacts, descending. */
    public fun largest(limit: Int = 10): List<ArtifactProvenance> {
        require(limit > 0) { "limit must be > 0" }
        return byName.values.sortedByDescending { provenance -> provenance.sizeBytes }.take(limit)
    }
}
