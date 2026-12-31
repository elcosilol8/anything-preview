package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Pipeline DSL builders.
 */

/** DSL marker for pipeline builders. */
@DslMarker
public annotation class PipelineDslMarker

/** Builder for one [PipelineTask]. */
@PipelineDslMarker
public class PipelineTaskBuilder(public val id: String) {
    /** Display name; defaults to the id. */
    public var name: String = id

    /** Task domain. */
    public var domain: TaskDomain = TaskDomain.BUILD

    /** Task stage. */
    public var stage: TaskStage = TaskStage.PROCESS

    /** Task version, bumped when the action changes. */
    public var version: Int = 1

    /** Estimated duration in ms. */
    public var estimatedMs: Long = 1000

    /** Timeout in ms; 0 means none. */
    public var timeoutMs: Long = 0

    /** Scheduling priority. */
    public var priority: TaskPriority = TaskPriority.NORMAL

    /** Resource requirements. */
    public var resources: ResourceRequirement = ResourceRequirement.LIGHT

    /** Retry policy. */
    public var retry: RetryPolicy = RetryPolicy.NONE

    /** Cache policy. */
    public var cachePolicy: CachePolicyKind = CachePolicyKind.INPUT_HASH

    private val dependencies = mutableSetOf<PipelineTaskId>()
    private val inputs = mutableListOf<TypedInput>()
    private val outputs = mutableListOf<TypedOutput>()
    private val tags = mutableSetOf<String>()

    /** Depend on another task by id. */
    public fun dependsOn(vararg ids: String) {
        ids.forEach { dependency -> dependencies += PipelineTaskId(dependency) }
    }

    /** Declare a text/config input. */
    public fun inputText(name: String, value: String) {
        inputs += TypedInput.text(name, value)
    }

    /** Declare a file input with a precomputed hash. */
    public fun inputFile(name: String, path: String, contentHash: String = "") {
        inputs += TypedInput(name, InputKind.FILE, contentHash, path)
    }

    /** Declare a numeric input. */
    public fun inputNumber(name: String, value: Long) {
        inputs += TypedInput.number(name, value)
    }

    /** Declare a flag input. */
    public fun inputFlag(name: String, value: Boolean) {
        inputs += TypedInput.flag(name, value)
    }

    /** Declare a file output. */
    public fun outputFile(name: String, path: String) {
        outputs += TypedOutput.file(name, path)
    }

    /** Declare a directory output. */
    public fun outputDirectory(name: String, path: String) {
        outputs += TypedOutput.directory(name, path)
    }

    /** Declare a text output. */
    public fun outputText(name: String) {
        outputs += TypedOutput.text(name)
    }

    /** Add a tag. */
    public fun tag(tag: String) {
        tags += tag
    }

    /** Build the task. */
    public fun build(): PipelineTask = PipelineTask(
        id = PipelineTaskId(id),
        name = name,
        domain = domain,
        stage = stage,
        version = version,
        dependencies = dependencies.toSet(),
        inputs = inputs.toList(),
        outputs = outputs.toList(),
        resources = resources,
        retry = retry,
        timeoutMs = timeoutMs,
        priority = priority,
        estimatedMs = estimatedMs,
        cachePolicy = cachePolicy,
        tags = tags.toSet(),
        actionId = id,
    )
}

/** Builder for a [Pipeline]. */
@PipelineDslMarker
public class PipelineBuilder(public val id: String) {
    /** Pipeline display name; defaults to the id. */
    public var name: String = id

    /** Pipeline description. */
    public var description: String = ""

    private val tasks = mutableListOf<PipelineTask>()

    /** Add a task with the task DSL. */
    public fun task(id: String, block: PipelineTaskBuilder.() -> Unit) {
        tasks += PipelineTaskBuilder(id).apply(block).build()
    }

    /** Add a pre-built task. */
    public fun task(task: PipelineTask) {
        tasks += task
    }

    /** Add every task of another pipeline (composition). */
    public fun include(pipeline: Pipeline) {
        tasks += pipeline.tasks
    }

    /** Build and validate the pipeline graph. */
    public fun build(): Pipeline {
        val pipeline = Pipeline(PipelineId(id), name, tasks.toList(), description = description)
        val graph = PipelineGraph(pipeline)
        require(graph.isValid) {
            "invalid pipeline '$id': " + graph.problems().joinToString("; ") { it.render() }
        }
        return pipeline
    }
}

/** Build a pipeline with the DSL. */
public fun pipeline(id: String, block: PipelineBuilder.() -> Unit): Pipeline = PipelineBuilder(id).apply(block).build()
