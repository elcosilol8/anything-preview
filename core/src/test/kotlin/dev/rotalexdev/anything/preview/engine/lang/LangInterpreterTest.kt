package dev.rotalexdev.anything.preview.engine.lang

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LangInterpreterTest {
    private fun run(source: String): Value {
        val interpreter = Interpreter()
        interpreter.load("Main.kt", source)
        return interpreter.callMain()
    }

    private fun runInt(source: String): Int = (run(source) as VInt).value

    private fun runString(source: String): String = (run(source) as VString).value

    @Test
    fun `arithmetic respects precedence and widths`() {
        assertEquals(14, runInt("fun main(): Int = 2 + 3 * 4"))
        assertEquals(3, runInt("fun main(): Int = 7 / 2"))
        assertEquals(1, runInt("fun main(): Int = 7 % 3"))
        val long = run("fun main() = 1L + 2")
        assertTrue(long is VLong)
        val double = run("fun main() = 1.0 + 2")
        assertTrue(double is VDouble)
    }

    @Test
    fun `string templates embed expressions`() {
        val result = runString(
            """
            fun main(): String {
                val name = "Ada"
                val count = 3
                return "Hola ${'$'}name, tienes ${'$'}{count * 2} mensajes"
            }
            """.trimIndent(),
        )
        assertEquals("Hola Ada, tienes 6 mensajes", result)
    }

    @Test
    fun `data class equality copy and destructuring`() {
        val result = runString(
            """
            data class Point(val x: Int, val y: Int)
            fun main(): String {
                val a = Point(1, 2)
                val b = a.copy(y = 5)
                val (x, y) = b
                return "${'$'}a ${'$'}{a == Point(1, 2)} ${'$'}x,${'$'}y"
            }
            """.trimIndent(),
        )
        assertEquals("Point(x=1, y=2) true 1,5", result)
    }

    @Test
    fun `class inheritance and override dispatch`() {
        val result = runString(
            """
            open class Animal(val name: String) {
                open fun sound(): String = "..."
                fun describe(): String = "${'$'}name dice ${'$'}{sound()}"
            }
            class Dog(name: String) : Animal(name) {
                override fun sound(): String = "guau"
            }
            fun main(): String = Dog("Rex").describe()
            """.trimIndent(),
        )
        assertEquals("Rex dice guau", result)
    }

    @Test
    fun `interface default methods and delegation`() {
        val result = runInt(
            """
            interface Greeter {
                fun greet(): String
                fun shout(): String = greet().uppercase()
            }
            class Friendly : Greeter {
                override fun greet(): String = "hola"
            }
            class Wrapper(private val inner: Greeter) : Greeter by inner
            fun main(): Int = Wrapper(Friendly()).shout().length
            """.trimIndent(),
        )
        assertEquals(4, result)
    }

    @Test
    fun `object singleton and companion`() {
        val result = runInt(
            """
            object Counter {
                var count = 0
                fun inc(): Int { count++; return count }
            }
            class Factory private constructor(val id: Int) {
                companion object {
                    fun create(): Factory = Factory(42)
                }
            }
            fun main(): Int {
                Counter.inc()
                Counter.inc()
                return Counter.count + Factory.create().id
            }
            """.trimIndent(),
        )
        assertEquals(44, result)
    }

    @Test
    fun `enum entries with constructor args`() {
        val result = runString(
            """
            enum class Planet(val distance: Int) {
                MERCURY(58), VENUS(108), EARTH(150)
            }
            fun main(): String {
                val earth = Planet.valueOf("EARTH")
                return "${'$'}{earth.name} ${'$'}{earth.ordinal} ${'$'}{earth.distance} ${'$'}{Planet.values().size}"
            }
            """.trimIndent(),
        )
        assertEquals("EARTH 2 150 3", result)
    }

    @Test
    fun `overload resolution by types and arity`() {
        val result = runString(
            """
            fun describe(value: Int): String = "int:${'$'}value"
            fun describe(value: String): String = "str:${'$'}value"
            fun describe(value: Int, suffix: String): String = "int:${'$'}value${'$'}suffix"
            fun describe(values: List<Int>): String = "list:${'$'}{values.size}"
            fun main(): String =
                describe(1) + " " + describe("a") + " " + describe(2, "!") + " " + describe(listOf(1, 2, 3))
            """.trimIndent(),
        )
        assertEquals("int:1 str:a int:2! list:3", result)
    }

    @Test
    fun `default and named arguments and vararg`() {
        val result = runInt(
            """
            fun sum(vararg values: Int, start: Int = 0): Int {
                var total = start
                for (v in values) total += v
                return total
            }
            fun main(): Int = sum(1, 2, 3, start = 10) + sum(*intArrayOf(4, 5))
            """.trimIndent(),
        )
        assertEquals(25, result)
    }

    @Test
    fun `null safety operators`() {
        val result = runString(
            """
            data class User(val name: String?)
            fun main(): String {
                val a: User? = User(null)
                val b: User? = null
                val first = a?.name ?: "anon"
                val second = b?.name?.uppercase() ?: "none"
                val third = User("Luz").name!!.uppercase()
                return "${'$'}first ${'$'}second ${'$'}third"
            }
            """.trimIndent(),
        )
        assertEquals("anon none LUZ", result)
    }

    @Test
    fun `when with subject ranges and is checks`() {
        val result = runString(
            """
            fun classify(value: Any): String = when (value) {
                is String -> "text:${'$'}{value.length}"
                is Int -> when {
                    value < 0 -> "negative"
                    value in 0..9 -> "digit"
                    else -> "big"
                }
                null -> "null"
                else -> "other"
            }
            fun main(): String =
                classify("hola") + " " + classify(7) + " " + classify(-1) + " " + classify(42)
            """.trimIndent(),
        )
        assertEquals("text:4 digit negative big", result)
    }

    @Test
    fun `try catch finally`() {
        val result = runString(
            """
            fun risky(fail: Boolean): String {
                var log = ""
                try {
                    if (fail) throw IllegalStateException("boom")
                    log += "ok"
                } catch (e: IllegalStateException) {
                    log += "caught:${'$'}{e.message}"
                } finally {
                    log += "!"
                }
                return log
            }
            fun main(): String = risky(true) + " " + risky(false)
            """.trimIndent(),
        )
        assertEquals("caught:boom! ok!", result)
    }

    @Test
    fun `collections and stdlib pipelines`() {
        val result = runInt(
            """
            fun main(): Int {
                val numbers = (1..10).toList()
                val evens = numbers.filter { it % 2 == 0 }.map { it * it }
                val grouped = numbers.groupBy { it % 3 }
                return evens.sum() + grouped.size + numbers.count { it > 5 }
            }
            """.trimIndent(),
        )
        assertEquals(220 + 3 + 5, result)
    }

    @Test
    fun `maps sets and destructuring iteration`() {
        val result = runString(
            """
            fun main(): String {
                val scores = mutableMapOf("a" to 1, "b" to 2)
                scores["c"] = 3
                var total = 0
                for ((key, value) in scores) total += value
                val unique = setOf(1, 1, 2, 3).size
                return "${'$'}total ${'$'}unique ${'$'}{scores.getOrDefault("z", 9)}"
            }
            """.trimIndent(),
        )
        assertEquals("6 3 9", result)
    }

    @Test
    fun `user extension functions and properties`() {
        val result = runString(
            """
            fun String.shout(): String = uppercase() + "!"
            val String.wordCount: Int get() = split(" ").size
            fun Int.isEven(): Boolean = this % 2 == 0
            fun main(): String {
                val text = "hola mundo cruel"
                return "${'$'}{text.shout()} ${'$'}{text.wordCount} ${'$'}{4.isEven()}"
            }
            """.trimIndent(),
        )
        assertEquals("HOLA MUNDO CRUEL! 3 true", result)
    }

    @Test
    fun `lambda with receiver and scope functions`() {
        val result = runString(
            """
            class Builder {
                val parts = mutableListOf<String>()
                fun add(part: String) { parts.add(part) }
                fun build(): String = parts.joinToString("-")
            }
            fun build(block: Builder.() -> Unit): String {
                val builder = Builder()
                builder.block()
                return builder.build()
            }
            fun main(): String {
                val built = build {
                    add("a")
                    add("b")
                }
                val scoped = " x ".trim().let { it.uppercase() }
                return "${'$'}built ${'$'}scoped"
            }
            """.trimIndent(),
        )
        assertEquals("a-b X", result)
    }

    @Test
    fun `delegates lazy observable and map`() {
        val result = runString(
            """
            class Holder {
                var evaluations = 0
                val expensive: Int by lazy {
                    evaluations++
                    42
                }
                var observed: Int by observable(0) { _, old, new ->
                    evaluations += new - old
                }
            }
            fun main(): String {
                val holder = Holder()
                val first = holder.expensive
                val second = holder.expensive
                holder.observed = 5
                val map = mapOf("name" to "Luz")
                val name: String by map
                return "${'$'}first ${'$'}second ${'$'}{holder.evaluations} ${'$'}name"
            }
            """.trimIndent(),
        )
        assertEquals("42 42 6 Luz", result)
    }

    @Test
    fun `custom delegate operators`() {
        val result = runInt(
            """
            class Clamped(private var current: Int, private val max: Int) {
                operator fun getValue(thisRef: Any?, property: Any?): Int = current
                operator fun setValue(thisRef: Any?, property: Any?, value: Int) {
                    current = if (value > max) max else value
                }
            }
            class Volume {
                var level: Int by Clamped(0, 10)
            }
            fun main(): Int {
                val volume = Volume()
                volume.level = 99
                return volume.level
            }
            """.trimIndent(),
        )
        assertEquals(10, result)
    }

    @Test
    fun `generics with type parameters`() {
        val result = runString(
            """
            class Box<T>(val value: T) {
                fun <R> map(transform: (T) -> R): Box<R> = Box(transform(value))
            }
            fun <T> firstOf(values: List<T>): T = values.first()
            fun main(): String {
                val box = Box(21).map { it * 2 }
                return "${'$'}{box.value} ${'$'}{firstOf(listOf("a", "b"))}"
            }
            """.trimIndent(),
        )
        assertEquals("42 a", result)
    }

    @Test
    fun `operator overloading`() {
        val result = runString(
            """
            data class Vec(val x: Int, val y: Int) {
                operator fun plus(other: Vec): Vec = Vec(x + other.x, y + other.y)
                operator fun times(factor: Int): Vec = Vec(x * factor, y * factor)
                operator fun get(index: Int): Int = if (index == 0) x else y
                operator fun contains(value: Int): Boolean = value == x || value == y
            }
            fun main(): String {
                val v = Vec(1, 2) + Vec(3, 4) * 2
                return "${'$'}v ${'$'}{v[1]} ${'$'}{7 in v}"
            }
            """.trimIndent(),
        )
        assertEquals("Vec(x=7, y=10) 10 true", result)
    }

    @Test
    fun `loops labels break and continue`() {
        val result = runInt(
            """
            fun main(): Int {
                var total = 0
                outer@ for (i in 1..5) {
                    for (j in 1..5) {
                        if (j == 3) continue
                        if (i == 4) break@outer
                        total += i * j
                    }
                }
                var countdown = 3
                while (countdown > 0) countdown--
                return total + countdown
            }
            """.trimIndent(),
        )
        // i=1..3, j in {1,2,4,5}: (1+2+3)*(1+2+4+5) = 72
        assertEquals(72, result)
    }

    @Test
    fun `multiple files with packages and imports`() {
        val interpreter = Interpreter()
        interpreter.load(
            "Model.kt",
            """
            package app.model
            data class Task(val title: String, val done: Boolean = false)
            fun sampleTasks(): List<Task> = listOf(Task("a", true), Task("b"))
            """.trimIndent(),
        )
        interpreter.load(
            "Main.kt",
            """
            package app
            import app.model.Task
            import app.model.sampleTasks
            fun main(): Int = sampleTasks().count { it.done } + Task("c").title.length
            """.trimIndent(),
        )
        assertEquals(2, (interpreter.callMain() as VInt).value)
    }

    @Test
    fun `closures capture and mutate`() {
        val result = runInt(
            """
            fun counter(): () -> Int {
                var count = 0
                return { ++count }
            }
            fun main(): Int {
                val next = counter()
                next()
                next()
                return next()
            }
            """.trimIndent(),
        )
        assertEquals(3, result)
    }

    @Test
    fun `local functions and recursion`() {
        val result = runInt(
            """
            fun main(): Int {
                fun fib(n: Int): Int = if (n < 2) n else fib(n - 1) + fib(n - 2)
                return fib(15)
            }
            """.trimIndent(),
        )
        assertEquals(610, result)
    }

    @Test
    fun `init blocks and secondary constructors`() {
        val result = runString(
            """
            class Person(val name: String, var age: Int) {
                var label: String = ""
                init {
                    label = "${'$'}name:${'$'}age"
                }
                constructor(name: String) : this(name, 0) {
                    label += " (new)"
                }
            }
            fun main(): String = Person("Ada", 36).label + " " + Person("Bo").label
            """.trimIndent(),
        )
        assertEquals("Ada:36 Bo:0 (new)", result)
    }

    @Test
    fun `custom getter setter and lateinit`() {
        val result = runString(
            """
            class Temperature {
                var celsius: Double = 0.0
                var fahrenheit: Double
                    get() = celsius * 9.0 / 5.0 + 32.0
                    set(value) { celsius = (value - 32.0) * 5.0 / 9.0 }
                lateinit var station: String
            }
            fun main(): String {
                val temp = Temperature()
                temp.fahrenheit = 212.0
                temp.station = "base"
                return "${'$'}{temp.celsius} ${'$'}{temp.station}"
            }
            """.trimIndent(),
        )
        assertEquals("100.0 base", result)
    }

    @Test
    fun `is as and safe cast`() {
        val result = runString(
            """
            fun describe(value: Any?): String {
                val text = value as? String
                return when {
                    text != null -> "str:${'$'}text"
                    value is Int -> "int:${'$'}value"
                    else -> "other"
                }
            }
            fun main(): String = describe("x") + " " + describe(3) + " " + describe(1.5)
            """.trimIndent(),
        )
        assertEquals("str:x int:3 other", result)
    }

    @Test
    fun `infix functions and ranges`() {
        val result = runString(
            """
            infix fun Int.times2(other: Int): Int = this * other * 2
            fun main(): String {
                val down = (5 downTo 1 step 2).toList()
                val until = (1 until 4).toList()
                return "${'$'}{3 times2 4} ${'$'}down ${'$'}until"
            }
            """.trimIndent(),
        )
        assertEquals("24 [5, 3, 1] [1, 2, 3]", result)
    }

    @Test
    fun `string stdlib surface`() {
        val result = runString(
            """
            fun main(): String {
                val parts = "a,b,c".split(",")
                val joined = parts.joinToString(separator = "|") { it.uppercase() }
                return "${'$'}joined ${'$'}{" hello ".trim().length} ${'$'}{"42".toInt() + 1}"
            }
            """.trimIndent(),
        )
        assertEquals("A|B|C 5 43", result)
    }

    @Test
    fun `anonymous object implementing interface`() {
        val result = runString(
            """
            interface Speaker { fun speak(): String }
            fun main(): String {
                val speaker = object : Speaker {
                    override fun speak(): String = "hola"
                }
                return speaker.speak()
            }
            """.trimIndent(),
        )
        assertEquals("hola", result)
    }

    @Test
    fun `require and check throw`() {
        val result = runString(
            """
            fun main(): String {
                var log = ""
                try {
                    require(1 > 2) { "too small" }
                } catch (e: IllegalArgumentException) {
                    log += e.message
                }
                return log
            }
            """.trimIndent(),
        )
        assertEquals("too small", result)
    }

    @Test
    fun `unresolved reference is a spanned error`() {
        val interpreter = Interpreter()
        interpreter.load("Main.kt", "fun main(): Int = missing + 1")
        val error = assertThrows(LangRuntimeException::class.java) { interpreter.callMain() }
        assertTrue(error.message!!.contains("missing"))
    }

    @Test
    fun `parse error carries span`() {
        val interpreter = Interpreter()
        val error = assertThrows(LangParseException::class.java) {
            interpreter.load("Bad.kt", "fun main(: Int = 1")
        }
        assertTrue(error.message!!.contains("Bad.kt"))
    }

    @Test
    fun `compose-like snippet with state holders`() {
        val result = runString(
            """
            class MutableState<T>(var value: T)
            fun <T> mutableStateOf(value: T): MutableState<T> = MutableState(value)
            class CounterViewModel {
                val count = mutableStateOf(0)
                fun increment() { count.value++ }
            }
            fun render(vm: CounterViewModel): String = "Count: ${'$'}{vm.count.value}"
            fun main(): String {
                val vm = CounterViewModel()
                vm.increment()
                vm.increment()
                return render(vm)
            }
            """.trimIndent(),
        )
        assertEquals("Count: 2", result)
    }
}
