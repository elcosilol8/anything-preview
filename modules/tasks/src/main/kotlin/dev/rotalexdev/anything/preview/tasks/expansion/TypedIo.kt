package dev.rotalexdev.anything.preview.tasks.expansion

import dev.rotalexdev.anything.preview.tasks.ContentHash

/*
 * Typed inputs/outputs, artifacts, fingerprints, schemas.
 */

/** Kind of a typed task input. */
public enum class InputKind(public val label: String) {
    FILE("File"),
    DIRECTORY("Directory"),
    TEXT("Text"),
    BYTES("Bytes"),
    NUMBER("Number"),
    BOOLEAN("Boolean"),
    ARTIFACT("Artifact from another task"),
    ENVIRONMENT("Environment variable"),
    SECRET_REF("Secret reference"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/** Kind of a typed task output. */
public enum class OutputKind(public val label: String) {
    FILE("File"),
    DIRECTORY("Directory"),
    TEXT("Text"),
    BYTES("Bytes"),
    REPORT("Report"),
    ARTIFACT("Publishable artifact"),
    METRIC("Metric"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/**
 * One typed input. [contentHash] is supplied by the host at plan
 * time (file bytes, config value, upstream artifact hash); the
 * fingerprint only ever sees hashes, never raw secrets.
 */
public data class TypedInput(
    public val name: String,
    public val kind: InputKind,
    public val contentHash: String = "",
    public val path: String? = null,
    public val optional: Boolean = false,
    public val description: String = "",
) {
    init {
        require(name.isNotBlank()) { "TypedInput.name must not be blank" }
    }

    /** True when a content hash is present. */
    public val hasHash: Boolean get() = contentHash.isNotEmpty()

    /** Companion factories. */
    public companion object {
        /** File input hashed from its bytes. */
        public fun file(name: String, path: String, bytes: ByteArray?): TypedInput = TypedInput(
            name = name,
            kind = InputKind.FILE,
            contentHash = if (bytes == null) "missing:$path" else ContentHash.of(bytes).hex,
            path = path,
            optional = bytes == null,
        )

        /** Text/config input hashed from its value. */
        public fun text(name: String, value: String): TypedInput = TypedInput(
            name = name,
            kind = InputKind.TEXT,
            contentHash = ContentHash.of(value).hex,
        )

        /** Numeric input. */
        public fun number(name: String, value: Long): TypedInput = TypedInput(
            name = name,
            kind = InputKind.NUMBER,
            contentHash = ContentHash.of(value.toString()).hex,
        )

        /** Boolean flag input. */
        public fun flag(name: String, value: Boolean): TypedInput = TypedInput(
            name = name,
            kind = InputKind.BOOLEAN,
            contentHash = ContentHash.of(value.toString()).hex,
        )

        /** Artifact produced by another task, by output hash. */
        public fun artifact(name: String, outputHash: String): TypedInput = TypedInput(
            name = name,
            kind = InputKind.ARTIFACT,
            contentHash = outputHash,
        )
    }
}

/** One typed output a task declares it will produce. */
public data class TypedOutput(
    public val name: String,
    public val kind: OutputKind,
    public val path: String? = null,
    public val optional: Boolean = false,
    public val description: String = "",
) {
    init {
        require(name.isNotBlank()) { "TypedOutput.name must not be blank" }
    }

    /** Companion factories. */
    public companion object {
        /** File output at [path]. */
        public fun file(name: String, path: String): TypedOutput = TypedOutput(name, OutputKind.FILE, path)

        /** Directory output at [path]. */
        public fun directory(name: String, path: String): TypedOutput = TypedOutput(name, OutputKind.DIRECTORY, path)

        /** Text output kept in memory. */
        public fun text(name: String): TypedOutput = TypedOutput(name, OutputKind.TEXT)

        /** Publishable artifact output. */
        public fun artifact(name: String, path: String): TypedOutput = TypedOutput(name, OutputKind.ARTIFACT, path)
    }
}

/** Bytes/text produced by a task, keyed by output name. */
public class TaskArtifacts(public val files: Map<String, ByteArray>) {
    /** Bytes of one output, or null. */
    public operator fun get(name: String): ByteArray? = files[name]

    /** Text of one output, or null. */
    public fun text(name: String): String? = files[name]?.decodeToString()

    /** Bytes of one output; throws when absent. */
    public fun require(name: String): ByteArray =
        files[name] ?: error("task output '$name' not present; have ${files.keys.sorted()}")

    /** Output names, sorted. */
    public fun names(): List<String> = files.keys.sorted()

    /** Total bytes across outputs. */
    public val totalBytes: Int get() = files.values.sumOf { bytes -> bytes.size }

    /** Content hash over sorted names and bytes; the cutoff key. */
    public fun contentHash(): String {
        val parts = mutableListOf<ByteArray>()
        parts += "artifacts".encodeToByteArray()
        for ((name, bytes) in files.entries.sortedBy { entry -> entry.key }) {
            parts += name.encodeToByteArray()
            parts += bytes
        }
        return ContentHash.ofParts(parts).hex
    }

    /** True when every declared non-optional output is present. */
    public fun satisfies(outputs: List<TypedOutput>): Boolean =
        outputs.all { output -> output.optional || output.name in files }

    /** Declared outputs missing from this artifact set. */
    public fun missing(outputs: List<TypedOutput>): List<TypedOutput> =
        outputs.filter { output -> !output.optional && output.name !in files }

    override fun equals(other: Any?): Boolean {
        if (other !is TaskArtifacts || files.keys != other.files.keys) return false
        return files.all { (name, bytes) -> bytes.contentEquals(other.files.getValue(name)) }
    }

    override fun hashCode(): Int =
        files.entries.fold(0) { acc, (name, bytes) -> acc + 31 * name.hashCode() + bytes.contentHashCode() }

    override fun toString(): String = "TaskArtifacts(${names()})"

    /** Companion factories. */
    public companion object {
        /** Empty artifact set. */
        public val EMPTY: TaskArtifacts = TaskArtifacts(emptyMap())

        /** Artifacts from text outputs. */
        public fun ofText(vararg files: Pair<String, String>): TaskArtifacts =
            TaskArtifacts(files.associate { (name, text) -> name to text.encodeToByteArray() })

        /** Artifacts from byte outputs. */
        public fun ofBytes(vararg files: Pair<String, ByteArray>): TaskArtifacts = TaskArtifacts(files.toMap())
    }
}

/**
 * Task fingerprint: id, version, action, sorted input hashes, and
 * dependency output hashes. Equal fingerprints mean the task can be
 * served from cache; a dependency re-running with identical output
 * keeps dependent fingerprints unchanged (early cutoff).
 */
public object TaskFingerprint {
    /** Fingerprint of [task] given dependency output hashes. */
    public fun of(task: PipelineTask, dependencyOutputHashes: Map<PipelineTaskId, String>): String {
        val parts = mutableListOf<String>()
        parts += "task:${task.id.value}"
        parts += "version:${task.version}"
        parts += "action:${task.actionId}"
        parts += "domain:${task.domain.wireName}"
        for (input in task.inputs.sortedBy { item -> item.name }) {
            parts += "input:${input.name}:${input.kind.wireName}:${input.contentHash}"
        }
        for (dependency in task.dependencies.sortedBy { item -> item.value }) {
            parts += "dep:${dependency.value}:${dependencyOutputHashes[dependency] ?: "unknown"}"
        }
        return ContentHash.ofParts(parts.map { part -> part.encodeToByteArray() }).hex
    }

    /** Short fingerprint for logs. */
    public fun short(fingerprint: String, length: Int = 12): String =
        fingerprint.take(length.coerceIn(1, fingerprint.length.coerceAtLeast(1)))
}

/** Schema of a task type: declared inputs/outputs with kinds. */
public data class TaskSchema(
    public val actionId: String,
    public val inputs: List<TypedInput> = emptyList(),
    public val outputs: List<TypedOutput> = emptyList(),
    public val description: String = "",
) {
    init {
        require(actionId.isNotBlank()) { "TaskSchema.actionId must not be blank" }
    }

    /** Problems when [task] does not match this schema. */
    public fun validate(task: PipelineTask): List<String> {
        val problems = mutableListOf<String>()
        val taskInputs = task.inputs.associateBy { input -> input.name }
        for (declared in inputs) {
            val actual = taskInputs[declared.name]
            when {
                actual == null && !declared.optional ->
                    problems += "missing input '${declared.name}'"
                actual != null && actual.kind != declared.kind ->
                    problems += "input '${declared.name}' kind ${actual.kind.wireName} != ${declared.kind.wireName}"
            }
        }
        val taskOutputs = task.outputs.map { output -> output.name }.toSet()
        for (declared in outputs) {
            if (!declared.optional && declared.name !in taskOutputs) {
                problems += "missing output '${declared.name}'"
            }
        }
        return problems
    }
}

/** Registry of task schemas by action id. */
public class TaskSchemaRegistry {
    private val schemas = mutableMapOf<String, TaskSchema>()

    /** Register a schema; replaces any previous one for the action. */
    public fun register(schema: TaskSchema): TaskSchema {
        schemas[schema.actionId] = schema
        return schema
    }

    /** Schema for [actionId], or null. */
    public fun find(actionId: String): TaskSchema? = schemas[actionId]

    /** Registered action ids, sorted. */
    public fun actionIds(): List<String> = schemas.keys.sorted()

    /** Validate every task of [pipeline] against known schemas. */
    public fun validate(pipeline: Pipeline): Map<PipelineTaskId, List<String>> = pipeline.tasks.mapNotNull { task ->
        val schema = schemas[task.actionId] ?: return@mapNotNull null
        val problems = schema.validate(task)
        if (problems.isEmpty()) null else task.id to problems
    }.toMap()
}
