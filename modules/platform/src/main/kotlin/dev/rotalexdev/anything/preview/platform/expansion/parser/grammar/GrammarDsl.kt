package dev.rotalexdev.anything.preview.platform.expansion.parser.grammar

/**
 * Context-free grammar model with a builder DSL, validation, and real
 * FIRST/FOLLOW set computation (fixed-point iteration). Catalog languages
 * ship a grammar sketch in this form; hosts can also build their own.
 */

@DslMarker
public annotation class GrammarDslMarker

public sealed interface GrammarSymbol {
    public data class Terminal(public val name: String) : GrammarSymbol
    public data class NonTerminal(public val name: String) : GrammarSymbol
    public data object Epsilon : GrammarSymbol
    public data object EndOfInput : GrammarSymbol
}

public data class Production(
    public val lhs: String,
    public val rhs: List<GrammarSymbol>,
    public val action: String = "",
) {
    public val isEpsilon: Boolean get() = rhs.isEmpty() || rhs == listOf(GrammarSymbol.Epsilon)

    public fun render(): String {
        val body = if (isEpsilon) {
            "epsilon"
        } else {
            rhs.joinToString(" ") { symbol ->
                when (symbol) {
                    is GrammarSymbol.Terminal -> "'${symbol.name}'"
                    is GrammarSymbol.NonTerminal -> symbol.name
                    GrammarSymbol.Epsilon -> "epsilon"
                    GrammarSymbol.EndOfInput -> "$"
                }
            }
        }
        return "$lhs ::= $body"
    }
}

public data class Grammar(
    public val name: String,
    public val startSymbol: String,
    public val productions: List<Production>,
) {
    public val nonTerminals: Set<String> get() = productions.map { it.lhs }.toSet()
    public val terminals: Set<String>
        get() = productions.flatMap { production ->
            production.rhs.filterIsInstance<GrammarSymbol.Terminal>().map { it.name }
        }.toSet()

    public fun productionsFor(lhs: String): List<Production> = productions.filter { it.lhs == lhs }

    public fun render(): String = productions.joinToString("\n") { it.render() }

    /** Undefined symbols, unreachable non-terminals and direct left recursion. */
    public fun validate(): List<String> {
        val problems = mutableListOf<String>()
        if (startSymbol !in nonTerminals) problems += "$name: start symbol $startSymbol has no productions"
        val referenced = productions.flatMap { production ->
            production.rhs.filterIsInstance<GrammarSymbol.NonTerminal>().map { it.name }
        }.toSet()
        for (missing in referenced - nonTerminals) {
            problems += "$name: non-terminal $missing is referenced but never defined"
        }
        val reachable = reachableFrom(startSymbol)
        for (unreachable in nonTerminals - reachable) {
            problems += "$name: non-terminal $unreachable is unreachable from $startSymbol"
        }
        for (production in productions) {
            val first = production.rhs.firstOrNull()
            if (first is GrammarSymbol.NonTerminal && first.name == production.lhs) {
                problems += "$name: direct left recursion in ${production.render()}"
            }
        }
        val duplicates = productions.groupBy { it.render() }.filterValues { it.size > 1 }.keys
        for (duplicate in duplicates) problems += "$name: duplicate production $duplicate"
        return problems
    }

    private fun reachableFrom(start: String): Set<String> {
        val seen = mutableSetOf(start)
        val queue = ArrayDeque(listOf(start))
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (production in productionsFor(current)) {
                for (symbol in production.rhs) {
                    if (symbol is GrammarSymbol.NonTerminal && seen.add(symbol.name)) {
                        queue.addLast(symbol.name)
                    }
                }
            }
        }
        return seen
    }

    /** Non-terminals that can derive the empty string. */
    public fun nullable(): Set<String> {
        val nullable = mutableSetOf<String>()
        var changed = true
        while (changed) {
            changed = false
            for (production in productions) {
                if (production.lhs in nullable) continue
                val derivesEmpty = production.isEpsilon ||
                    production.rhs.all { symbol ->
                        (
                            symbol is GrammarSymbol.NonTerminal &&
                                symbol.name in nullable
                            ) ||
                            symbol == GrammarSymbol.Epsilon
                    }
                if (derivesEmpty) {
                    nullable += production.lhs
                    changed = true
                }
            }
        }
        return nullable
    }

    /** FIRST set per non-terminal; epsilon is represented by "epsilon". */
    public fun firstSets(): Map<String, Set<String>> {
        val nullable = nullable()
        val first = nonTerminals.associateWith { mutableSetOf<String>() }.toMutableMap()
        var changed = true
        while (changed) {
            changed = false
            for (production in productions) {
                val target = first.getOrPut(production.lhs) { mutableSetOf() }
                val before = target.size
                target += firstOfSequence(production.rhs, first, nullable)
                if (target.size != before) changed = true
            }
        }
        return first.mapValues { it.value.toSet() }
    }

    private fun firstOfSequence(
        symbols: List<GrammarSymbol>,
        first: Map<String, Set<String>>,
        nullable: Set<String>,
    ): Set<String> {
        val result = mutableSetOf<String>()
        for (symbol in symbols) {
            when (symbol) {
                is GrammarSymbol.Terminal -> {
                    result += symbol.name
                    return result
                }
                is GrammarSymbol.NonTerminal -> {
                    result += (first[symbol.name] ?: emptySet()) - "epsilon"
                    if (symbol.name !in nullable) return result
                }
                GrammarSymbol.Epsilon -> result += "epsilon"
                GrammarSymbol.EndOfInput -> {
                    result += "$"
                    return result
                }
            }
        }
        result += "epsilon"
        return result
    }

    /** FOLLOW set per non-terminal; "$" marks end of input. */
    public fun followSets(): Map<String, Set<String>> {
        val nullable = nullable()
        val first = firstSets()
        val follow = nonTerminals.associateWith { mutableSetOf<String>() }.toMutableMap()
        follow.getOrPut(startSymbol) { mutableSetOf() } += "$"
        var changed = true
        while (changed) {
            changed = false
            for (production in productions) {
                changed = propagateFollow(production, first, nullable, follow) || changed
            }
        }
        return follow.mapValues { it.value.toSet() }
    }

    private fun propagateFollow(
        production: Production,
        first: Map<String, Set<String>>,
        nullable: Set<String>,
        follow: MutableMap<String, MutableSet<String>>,
    ): Boolean {
        var changed = false
        val rhs = production.rhs
        for (index in rhs.indices) {
            val symbol = rhs[index] as? GrammarSymbol.NonTerminal ?: continue
            val target = follow.getOrPut(symbol.name) { mutableSetOf() }
            val before = target.size
            val rest = rhs.subList(index + 1, rhs.size)
            val restFirst = firstOfSequence(rest, first.mapValues { it.value }, nullable)
            target += restFirst - "epsilon"
            if ("epsilon" in restFirst || rest.isEmpty()) {
                target += follow[production.lhs] ?: emptySet()
            }
            if (target.size != before) changed = true
        }
        return changed
    }

    /** True when no production choice needs more than one lookahead token. */
    public fun isLL1(): Boolean {
        val first = firstSets()
        val follow = followSets()
        val nullable = nullable()
        for ((lhs, group) in productions.groupBy { it.lhs }) {
            val seen = mutableSetOf<String>()
            for (production in group) {
                var predict = firstOfSequence(production.rhs, first, nullable) - "epsilon"
                if (production.isEpsilon || "epsilon" in firstOfSequence(production.rhs, first, nullable)) {
                    predict = predict + (follow[lhs] ?: emptySet())
                }
                if (predict.any { it in seen }) return false
                seen += predict
            }
        }
        return true
    }
}

@GrammarDslMarker
public class ProductionBuilder(private val lhs: String) {
    private val alternatives = mutableListOf<Production>()

    /** Adds one alternative; uppercase words are non-terminals, quoted are terminals. */
    public fun alt(vararg symbols: String, action: String = "") {
        val rhs = symbols.map { raw ->
            when {
                raw == "epsilon" -> GrammarSymbol.Epsilon
                raw.length >= 2 && raw.first() == '\'' && raw.last() == '\'' ->
                    GrammarSymbol.Terminal(raw.substring(1, raw.length - 1))
                raw.first().isUpperCase() -> GrammarSymbol.NonTerminal(raw)
                else -> GrammarSymbol.Terminal(raw)
            }
        }
        alternatives += Production(lhs, rhs, action)
    }

    public fun epsilon(action: String = "") {
        alternatives += Production(lhs, listOf(GrammarSymbol.Epsilon), action)
    }

    internal fun build(): List<Production> = alternatives.toList()
}

@GrammarDslMarker
public class GrammarBuilder(private val name: String, private val startSymbol: String) {
    private val productions = mutableListOf<Production>()

    public fun rule(lhs: String, block: ProductionBuilder.() -> Unit) {
        productions += ProductionBuilder(lhs).apply(block).build()
    }

    internal fun build(): Grammar = Grammar(name, startSymbol, productions.toList())
}

public fun grammar(name: String, startSymbol: String, block: GrammarBuilder.() -> Unit): Grammar =
    GrammarBuilder(name, startSymbol).apply(block).build()

/** Parses the compact textual form `Name ::= 'a' Other | epsilon`. */
public object GrammarText {
    public fun parse(name: String, text: String): Grammar {
        val productions = mutableListOf<Production>()
        var start: String? = null
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split("::=", limit = 2)
            require(parts.size == 2) { "grammar line missing '::=': $line" }
            val lhs = parts[0].trim()
            if (start == null) start = lhs
            for (alternative in parts[1].split("|")) {
                val symbols = alternative.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                val rhs = symbols.map { raw ->
                    when {
                        raw == "epsilon" -> GrammarSymbol.Epsilon
                        raw.length >= 2 && raw.first() == '\'' && raw.last() == '\'' ->
                            GrammarSymbol.Terminal(raw.substring(1, raw.length - 1))
                        raw.first().isUpperCase() -> GrammarSymbol.NonTerminal(raw)
                        else -> GrammarSymbol.Terminal(raw)
                    }
                }
                productions += Production(lhs, rhs)
            }
        }
        val startSymbol = start ?: error("empty grammar text for $name")
        return Grammar(name, startSymbol, productions)
    }
}
