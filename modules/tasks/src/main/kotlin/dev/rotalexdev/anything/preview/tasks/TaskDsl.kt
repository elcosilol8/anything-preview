package dev.rotalexdev.anything.preview.tasks

/**
 * Kotlin DSL for [TaskGraph]:
 *
 * ```
 * val graph = taskGraph {
 *     task("parse") {
 *         version = 2
 *         inputs {
 *             file("ui/main.xml") { path -> vfs.read(path) }
 *             value("strict", "true")
 *         }
 *         action { ctx -> TaskOutputs.of("model" to ctx.fileBytes("ui/main.xml")!!.decodeToString()) }
 *     }
 *     task("render") {
 *         dependsOn("parse")
 *         action { ctx -> TaskOutputs.of("html" to ctx.dependency("parse").text("model")!!) }
 *     }
 * }
 * ```
 */
@DslMarker
public annotation class TaskGraphDsl

@TaskGraphDsl
public class TaskInputsBuilder internal constructor() {
    internal val inputs: MutableList<TaskInput> = ArrayList()

    public fun value(name: String, text: String) {
        inputs.add(TaskInput.Value(name, text))
    }

    public fun value(name: String, bytes: ByteArray) {
        inputs.add(TaskInput.Value(name, bytes))
    }

    public fun value(name: String, number: Number) {
        value(name, number.toString())
    }

    public fun value(name: String, flag: Boolean) {
        value(name, flag.toString())
    }

    public fun file(path: String, readBytes: (String) -> ByteArray?) {
        inputs.add(TaskInput.File(path, readBytes))
    }

    public fun hashed(name: String, hash: () -> ContentHash) {
        inputs.add(TaskInput.Hashed(name, hash))
    }

    public fun input(input: TaskInput) {
        inputs.add(input)
    }
}

@TaskGraphDsl
public class TaskBuilder internal constructor(private val id: TaskId) {
    public var version: Int = 1
    private val inputsBuilder = TaskInputsBuilder()
    private val dependencies = LinkedHashSet<TaskId>()
    private var action: ((TaskContext) -> TaskOutputs)? = null

    public fun inputs(block: TaskInputsBuilder.() -> Unit) {
        inputsBuilder.block()
    }

    public fun dependsOn(vararg ids: String) {
        ids.forEach { dependencies.add(TaskId(it)) }
    }

    public fun dependsOn(ids: Collection<TaskId>) {
        dependencies.addAll(ids)
    }

    public fun action(block: (TaskContext) -> TaskOutputs) {
        check(action == null) { "Task $id already has an action" }
        action = block
    }

    internal fun build(): TaskDefinition = TaskDefinition(
        id = id,
        version = version,
        inputs = inputsBuilder.inputs.toList(),
        dependencies = dependencies.toSet(),
        action = action ?: error("Task $id has no action; call action { ... }"),
    )
}

@TaskGraphDsl
public class TaskGraphBuilder internal constructor() {
    private val definitions = ArrayList<TaskDefinition>()

    public fun task(id: String, block: TaskBuilder.() -> Unit) {
        val builder = TaskBuilder(TaskId(id))
        builder.block()
        definitions.add(builder.build())
    }

    public fun task(definition: TaskDefinition) {
        definitions.add(definition)
    }

    internal fun build(): TaskGraph = TaskGraph(definitions)
}

public fun taskGraph(block: TaskGraphBuilder.() -> Unit): TaskGraph {
    val builder = TaskGraphBuilder()
    builder.block()
    return builder.build()
}
