package dev.rotalexdev.anything.preview.unified

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.RefKind
import dev.rotalexdev.anything.preview.unified.runtime.ArityException
import dev.rotalexdev.anything.preview.unified.runtime.Budget
import dev.rotalexdev.anything.preview.unified.runtime.BudgetExceededException
import dev.rotalexdev.anything.preview.unified.runtime.Environment
import dev.rotalexdev.anything.preview.unified.runtime.EvalException
import dev.rotalexdev.anything.preview.unified.runtime.Evaluator
import dev.rotalexdev.anything.preview.unified.runtime.ExprParser
import dev.rotalexdev.anything.preview.unified.runtime.ParseException
import dev.rotalexdev.anything.preview.unified.runtime.TypeMismatchException
import dev.rotalexdev.anything.preview.unified.runtime.UndefinedNameException
import dev.rotalexdev.anything.preview.unified.runtime.Value
import dev.rotalexdev.anything.preview.unified.runtime.bindings
import dev.rotalexdev.anything.preview.unified.runtime.display
import dev.rotalexdev.anything.preview.unified.runtime.irBindings
import dev.rotalexdev.anything.preview.unified.runtime.stdlibBindings
import dev.rotalexdev.anything.preview.unified.runtime.toKotlin
import dev.rotalexdev.anything.preview.unified.runtime.toPropValue
import dev.rotalexdev.anything.preview.unified.runtime.toValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Lane C runtime: evaluator semantics, budget, bindings DSL, IR bridge. */
class RuntimeRenderRuntimeTest {
    private fun eval(source: String, inputs: Map<String, Value> = emptyMap()): Value =
        Evaluator(stdlibBindings()).evaluate(source, inputs)

    private fun num(source: String, inputs: Map<String, Value> = emptyMap()): Double =
        (eval(source, inputs) as Value.Num).value

    @Test
    fun `arithmetic respects precedence and parentheses`() {
        assertEquals(14.0, num("2 + 3 * 4"))
        assertEquals(20.0, num("(2 + 3) * 4"))
        assertEquals(2.5, num("10 / 4"))
        assertEquals(1.0, num("10 % 3"))
        assertEquals(-5.0, num("-(2 + 3)"))
        assertEquals(1500.0, num("1.5e3"))
    }

    @Test
    fun `string concatenation and comparison`() {
        assertEquals(Value.Str("Hola, Jessica"), eval("\"Hola, \" + name", mapOf("name" to Value.Str("Jessica"))))
        assertEquals(Value.Str("n=3"), eval("\"n=\" + 3"))
        assertEquals(Value.Bool(true), eval("\"abc\" < \"abd\""))
        assertEquals(Value.Bool(true), eval("1 == 1.0"))
        assertEquals(Value.Bool(false), eval("1 == \"1\""))
    }

    @Test
    fun `if requires bool and picks a branch`() {
        assertEquals(Value.Str("big"), eval("if (10 > 5) \"big\" else \"small\""))
        assertThrows(TypeMismatchException::class.java) { eval("if (1) 2 else 3") }
    }

    @Test
    fun `logical operators short-circuit`() {
        assertEquals(Value.Bool(false), eval("false && undefinedName"))
        assertEquals(Value.Bool(true), eval("true || undefinedName"))
        assertThrows(TypeMismatchException::class.java) { eval("1 && true") }
    }

    @Test
    fun `let binds locally and letrec recurses within budget`() {
        assertEquals(9.0, num("let x = 4 in x + 5"))
        assertEquals(120.0, num("letrec fact = fn(n) => if (n <= 1) 1 else n * fact(n - 1) in fact(5)"))
        assertThrows(UndefinedNameException::class.java) { eval("let x = 1 in y") }
    }

    @Test
    fun `lambdas capture their lexical environment`() {
        assertEquals(
            15.0,
            num("let add = fn(a) => fn(b) => a + b in let add10 = add(10) in add10(5)"),
        )
    }

    @Test
    fun `lists maps indexing member access and in`() {
        assertEquals(20.0, num("[10, 20, 30][1]"))
        assertEquals(Value.Str("b"), eval("\"abc\"[1]"))
        assertEquals(7.0, num("{width: 7, height: 3}.width"))
        assertEquals(Value.Null, eval("{width: 7}.missing"))
        assertEquals(Value.Null, eval("{width: 7}[\"missing\"]"))
        assertEquals(Value.Bool(true), eval("2 in [1, 2, 3]"))
        assertEquals(Value.Bool(true), eval("\"width\" in {width: 7}"))
        assertEquals(Value.Bool(true), eval("\"ell\" in \"hello\""))
        assertEquals(
            Value.ListVal(listOf(Value.Num(1.0), Value.Num(2.0), Value.Num(3.0))),
            eval("[1, 2] + [3]"),
        )
        assertThrows(EvalException::class.java) { eval("[1][5]") }
        assertThrows(EvalException::class.java) { eval("[1][-1]") }
    }

    @Test
    fun `stdlib transforms charge and compute`() {
        assertEquals(
            Value.ListVal(listOf(Value.Num(2.0), Value.Num(4.0), Value.Num(6.0))),
            eval("map([1, 2, 3], fn(x) => x * 2)"),
        )
        assertEquals(
            Value.ListVal(listOf(Value.Num(2.0), Value.Num(4.0))),
            eval("filter(range(1, 6), fn(x) => x % 2 == 0)"),
        )
        assertEquals(10.0, num("fold([1, 2, 3, 4], 0, fn(acc, x) => acc + x)"))
        assertEquals(Value.Str("a-b-c"), eval("join([\"a\", \"b\", \"c\"], \"-\")"))
        assertEquals(3.0, num("len(\"abc\")"))
        assertEquals(5.0, num("clamp(9, 0, 5)"))
        assertEquals(Value.Str("Num"), eval("typeOf(1)"))
    }

    @Test
    fun `budget is deterministic and bounds recursion and ranges`() {
        val first = Evaluator(stdlibBindings(), Budget(10_000))
        first.evaluate("fold(range(0, 100), 0, fn(acc, x) => acc + x)")
        val second = Evaluator(stdlibBindings(), Budget(10_000))
        second.evaluate("fold(range(0, 100), 0, fn(acc, x) => acc + x)")
        assertEquals(first.budget.usedSteps, second.budget.usedSteps)

        assertThrows(BudgetExceededException::class.java) {
            Evaluator(stdlibBindings(), Budget(500)).evaluate("range(0, 1000000)")
        }
        assertThrows(BudgetExceededException::class.java) {
            Evaluator(stdlibBindings(), Budget(200))
                .evaluate("letrec loop = fn(n) => loop(n + 1) in loop(0)")
        }
    }

    @Test
    fun `errors are typed and carry positions`() {
        val division = assertThrows(EvalException::class.java) { eval("1 / 0") }
        assertTrue(division.message!!.contains("Division by zero"))
        assertThrows(ArityException::class.java) { eval("clamp(1, 2)") }
        assertThrows(ArityException::class.java) { eval("let x = 1 in x(2)") }
        assertThrows(TypeMismatchException::class.java) { eval("\"a\" - 1") }
        val undefined = assertThrows(UndefinedNameException::class.java) { eval("nope + 1") }
        assertEquals("nope", undefined.name)
        assertTrue(undefined.message!!.contains("1:1"))
    }

    @Test
    fun `parser handles comments escapes and rejects garbage`() {
        assertEquals(Value.Str("a\nb"), eval("\"a\\nb\" // trailing comment"))
        assertEquals(3.0, num("1 + // comment\n 2"))
        assertThrows(ParseException::class.java) { ExprParser.parse("1 +") }
        assertThrows(ParseException::class.java) { ExprParser.parse("(1") }
        assertThrows(ParseException::class.java) { ExprParser.parse("\"unterminated") }
        assertThrows(ParseException::class.java) { ExprParser.parse("if (true) 1") }
        assertThrows(ParseException::class.java) { ExprParser.parse("fn(x, x) => x") }
    }

    @Test
    fun `bindings DSL registers values functions namespaces and typed helpers`() {
        val host = bindings {
            value("density", 2.0)
            fnNum2("dp") { value, density -> value * density }
            fnStr("shout") { it.uppercase() + "!" }
            namespace("theme") {
                value("name", "light")
                fn1("resolve") { _, arg -> Value.Str("color:${(arg as Value.Str).value}") }
            }
        }
        val evaluator = Evaluator(host)
        assertEquals(Value.Num(32.0), evaluator.evaluate("dp(16, density)"))
        assertEquals(Value.Str("HOLA!"), evaluator.evaluate("shout(\"hola\")"))
        assertEquals(Value.Str("light"), evaluator.evaluate("theme.name"))
        assertEquals(Value.Str("color:primary"), evaluator.evaluate("theme.resolve(\"primary\")"))

        assertThrows(IllegalArgumentException::class.java) {
            bindings {
                value("x", 1)
                value("x", 2)
            }
        }
        val merged = host.plus(bindings { value("extra", true) })
        assertTrue("extra" in merged)
        assertThrows(IllegalArgumentException::class.java) {
            host.plus(bindings { value("density", 3.0) })
        }
        assertEquals(
            Value.Num(3.0),
            Evaluator(host.plus(bindings { value("density", 3.0) }, replace = true))
                .evaluate("density"),
        )
    }

    @Test
    fun `typed helper errors name the function and argument`() {
        val error = assertThrows(TypeMismatchException::class.java) { eval("abs(\"x\")") }
        assertTrue(error.message!!.contains("abs"))
        assertTrue(error.message!!.contains("argument 1"))
    }

    @Test
    fun `environment scopes shadow and respect mutability`() {
        val root = Environment.of(mapOf("x" to Value.Num(1.0)))
        val child = root.child().define("x", Value.Num(2.0))
        assertEquals(Value.Num(2.0), child.lookup("x"))
        assertEquals(Value.Num(1.0), root.lookup("x"))
        assertTrue(child.contains("x"))
        assertEquals(setOf("x"), child.visibleNames())

        val mutableRoot = Environment().define("count", Value.Num(0.0), mutable = true)
        mutableRoot.child().assign("count", Value.Num(5.0))
        assertEquals(Value.Num(5.0), mutableRoot.lookup("count"))
        assertThrows(EvalException::class.java) { root.assign("x", Value.Num(9.0)) }
        assertThrows(UndefinedNameException::class.java) { root.assign("ghost", Value.Null) }
    }

    @Test
    fun `value conversions and display are deterministic`() {
        val value = Value.of(mapOf("items" to listOf(1, "two", true, null)))
        assertEquals("{items: [1, \"two\", true, null]}", value.display())
        assertEquals(mapOf("items" to listOf(1.0, "two", true, null)), value.toKotlin())
        assertEquals("3", Value.Num(3.0).display())
        assertEquals("3.5", Value.Num(3.5).display())
        assertFalse(Value.Num(3.5).isIntegral)
        assertThrows(IllegalArgumentException::class.java) { Value.of(Any()) }
    }

    @Test
    fun `prop value bridge round-trips and exposes host members`() {
        val color = PropValue.Color.ofArgb(255, 0x67, 0x50, 0xA4)
        val colorValue = color.toValue()
        assertEquals(color, colorValue.toPropValue())
        val evaluator = Evaluator(
            bindings { value("primary", colorValue) }.plus(irBindings()),
        )
        assertEquals(Value.Num(0x67.toDouble()), evaluator.evaluate("primary.red"))
        assertEquals(Value.Str("#FF6750A4"), evaluator.evaluate("primary.hex"))
        assertEquals(
            PropValue.Color.ofArgb(255, 1, 2, 3),
            evaluator.evaluate("color(255, 1, 2, 3)").toPropValue(),
        )
        assertEquals(
            PropValue.Color.parseOrNull("#6750A4"),
            evaluator.evaluate("colorHex(\"#6750A4\")").toPropValue(),
        )

        val dim = PropValue.Dim(16.0, DimUnit.DP)
        assertEquals(dim, dim.toValue().toPropValue())
        assertEquals(
            Value.Num(16.0),
            Evaluator(bindings { value("pad", dim.toValue()) }).evaluate("pad.dp"),
        )
        assertEquals(
            PropValue.Ref(RefKind("color"), "primary"),
            evaluator.evaluate("ref(\"color\", \"primary\")").toPropValue(),
        )
        assertEquals(Value.Str("Center"), PropValue.EnumVal("Alignment", "Center").toValue())
        assertEquals(
            PropValue.ListVal(listOf(PropValue.Num(1.0), PropValue.Str("a"))),
            Value.ListVal(listOf(Value.Num(1.0), Value.Str("a"))).toPropValue(),
        )
        assertThrows(EvalException::class.java) {
            Evaluator(stdlibBindings()).evaluate("fn(x) => x").toPropValue()
        }
    }
}
