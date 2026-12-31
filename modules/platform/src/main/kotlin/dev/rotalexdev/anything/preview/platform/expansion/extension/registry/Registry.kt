package dev.rotalexdev.anything.preview.platform.expansion.extension.registry

/*
 * Registry of declared extension points and their implementations.
 *
 * The registry indexes specs by domain, phase, capability and tier so hosts
 * can answer questions like "which preview points need network consent?"
 * without scanning. Invocation is guarded: failures are captured as
 * [GuardedOutcome] values and counted toward quarantine.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityKind
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionDomain
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionPointSpec
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.GuardedOutcome
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.LifecyclePhase
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.OrderingStrategy
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.PluginManifest
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SandboxTier

/** One implementation registered against a point. */
public data class RegisteredExtension(
    public val extensionId: String,
    public val pointId: String,
    public val priority: Int,
    public val manifest: PluginManifest,
    public val enabled: Boolean = true,
) {
    init {
        require(extensionId.isNotBlank()) { "extensionId must not be blank" }
        require(pointId.isNotBlank()) { "pointId must not be blank" }
    }

    public fun orderingKey(): String = pointId + "#" + extensionId
}

/** Per-extension counters kept by the registry. */
public data class RegistryMetrics(
    public val extensionId: String,
    public val calls: Long,
    public val failures: Long,
    public val skipped: Long,
    public val totalMillis: Long,
) {
    public fun failureRate(): Double = if (calls == 0L) 0.0 else failures.toDouble() / calls.toDouble()

    public fun averageMillis(): Double = if (calls == 0L) 0.0 else totalMillis.toDouble() / calls.toDouble()
}

/** Immutable view of everything registered at one moment. */
public data class RegistrySnapshot(
    public val specs: List<ExtensionPointSpec>,
    public val extensions: List<RegisteredExtension>,
) {
    public fun specIds(): Set<String> = specs.map { it.id }.toSet()

    public fun extensionIds(): Set<String> = extensions.map { it.extensionId }.toSet()

    public fun pointsWithoutExtensions(): List<ExtensionPointSpec> {
        val covered = extensions.map { it.pointId }.toSet()
        return specs.filter { it.id !in covered }
    }

    public fun extensionsWithoutPoint(): List<RegisteredExtension> {
        val known = specIds()
        return extensions.filter { it.pointId !in known }
    }
}

/** Difference between two snapshots, for reload reporting. */
public data class RegistryDiff(
    public val addedSpecs: List<String>,
    public val removedSpecs: List<String>,
    public val addedExtensions: List<String>,
    public val removedExtensions: List<String>,
) {
    public fun isEmpty(): Boolean = addedSpecs.isEmpty() &&
        removedSpecs.isEmpty() &&
        addedExtensions.isEmpty() &&
        removedExtensions.isEmpty()

    public fun summary(): String = "+" + addedSpecs.size + "/-" + removedSpecs.size + " points, " +
        "+" + addedExtensions.size + "/-" + removedExtensions.size + " extensions"
}

/**
 * Declared points plus implementations, with guarded invocation.
 * Not thread-safe: confine to one thread or synchronize externally.
 */
public class ExtensionPointRegistry(
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val maxConsecutiveFailures: Int = 3,
) {
    private val specs = LinkedHashMap<String, ExtensionPointSpec>()
    private val extensions = LinkedHashMap<String, RegisteredExtension>()
    private val calls = HashMap<String, Long>()
    private val failures = HashMap<String, Long>()
    private val skipped = HashMap<String, Long>()
    private val totalMillis = HashMap<String, Long>()
    private val consecutiveFailures = HashMap<String, Int>()
    private val quarantined = HashSet<String>()
    private var registrationCounter = 0
    private val registrationOrder = HashMap<String, Int>()

    init {
        require(maxConsecutiveFailures > 0) { "maxConsecutiveFailures must be > 0" }
    }

    /** Declares a point; redeclaring the same id replaces the spec. */
    public fun declare(spec: ExtensionPointSpec): ExtensionPointSpec? = specs.put(spec.id, spec)

    public fun declareAll(newSpecs: Collection<ExtensionPointSpec>): Int {
        var added = 0
        for (spec in newSpecs) {
            if (specs.put(spec.id, spec) == null) added++
        }
        return added
    }

    public fun spec(pointId: String): ExtensionPointSpec? = specs[pointId]

    public fun allSpecs(): List<ExtensionPointSpec> = specs.values.sortedBy { it.id }

    public fun specsInDomain(domain: ExtensionDomain): List<ExtensionPointSpec> =
        allSpecs().filter { it.domain == domain }

    public fun specsAtPhase(phase: LifecyclePhase): List<ExtensionPointSpec> = allSpecs().filter { it.phase == phase }

    public fun specsRequiring(kind: CapabilityKind): List<ExtensionPointSpec> =
        allSpecs().filter { it.requiresCapability(kind) }

    public fun specsForTier(tier: SandboxTier): List<ExtensionPointSpec> =
        allSpecs().filter { it.tier.strictness >= tier.strictness }

    public fun specsNeedingConsent(): List<ExtensionPointSpec> = allSpecs().filter { it.needsConsent() }

    /** Registers an implementation; unknown points are rejected. */
    public fun register(extension: RegisteredExtension): Boolean {
        if (extension.pointId !in specs) return false
        if (extension.extensionId !in registrationOrder) {
            registrationOrder[extension.extensionId] = registrationCounter++
        }
        extensions[extension.extensionId] = extension
        return true
    }

    public fun unregister(extensionId: String): Boolean = extensions.remove(extensionId) != null

    public fun setEnabled(extensionId: String, enabled: Boolean): Boolean {
        val current = extensions[extensionId] ?: return false
        extensions[extensionId] = current.copy(enabled = enabled)
        return true
    }

    public fun extensionsFor(pointId: String): List<RegisteredExtension> =
        extensions.values.filter { it.pointId == pointId }

    public fun orderedFor(
        pointId: String,
        strategy: OrderingStrategy = OrderingStrategy.PRIORITY_THEN_ID,
    ): List<RegisteredExtension> {
        val candidates = extensionsFor(pointId).filter { it.enabled }
        return when (strategy) {
            OrderingStrategy.PRIORITY_THEN_ID ->
                candidates.sortedWith(
                    compareByDescending<RegisteredExtension> { it.priority }
                        .thenBy { it.extensionId },
                )
            OrderingStrategy.ID_ONLY -> candidates.sortedBy { it.extensionId }
            OrderingStrategy.REGISTRATION_ORDER ->
                candidates.sortedBy { registrationOrder[it.extensionId] ?: Int.MAX_VALUE }
            OrderingStrategy.DEPENDENCY_ORDER ->
                candidates.sortedWith(
                    compareBy<RegisteredExtension> { it.manifest.dependencies.size }
                        .thenByDescending { it.priority }
                        .thenBy { it.extensionId },
                )
        }
    }

    public fun isQuarantined(extensionId: String): Boolean = extensionId in quarantined

    public fun rehabilitate(extensionId: String): Boolean {
        consecutiveFailures.remove(extensionId)
        return quarantined.remove(extensionId)
    }

    public fun metrics(extensionId: String): RegistryMetrics = RegistryMetrics(
        extensionId = extensionId,
        calls = calls[extensionId] ?: 0L,
        failures = failures[extensionId] ?: 0L,
        skipped = skipped[extensionId] ?: 0L,
        totalMillis = totalMillis[extensionId] ?: 0L,
    )

    public fun allMetrics(): List<RegistryMetrics> = extensions.keys.sorted().map { metrics(it) }

    /**
     * Invokes [block] for every enabled extension at [pointId], guarding
     * failures and quarantining repeat offenders. Never throws for
     * extension failures; [VirtualMachineError] still propagates.
     */
    public fun <T> invokeAll(pointId: String, block: (RegisteredExtension) -> T): List<GuardedOutcome<T>> {
        val outcomes = ArrayList<GuardedOutcome<T>>()
        for (extension in orderedFor(pointId)) {
            outcomes.add(invokeOne(extension, block))
        }
        return outcomes
    }

    public fun <T> invokeOne(extension: RegisteredExtension, block: (RegisteredExtension) -> T): GuardedOutcome<T> {
        if (extension.extensionId in quarantined) {
            skipped[extension.extensionId] = (skipped[extension.extensionId] ?: 0L) + 1L
            return GuardedOutcome.Skipped(extension.extensionId, "quarantined")
        }
        val started = clockMillis()
        return try {
            val value = block(extension)
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            recordCall(extension.extensionId, elapsed, failed = false)
            GuardedOutcome.Success(extension.extensionId, value, elapsed)
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            recordCall(extension.extensionId, elapsed, failed = true)
            GuardedOutcome.Failure(
                extension.extensionId,
                t.message ?: t::class.simpleName ?: "failure",
                elapsed,
            )
        }
    }

    private fun recordCall(extensionId: String, elapsed: Long, failed: Boolean) {
        calls[extensionId] = (calls[extensionId] ?: 0L) + 1L
        totalMillis[extensionId] = (totalMillis[extensionId] ?: 0L) + elapsed
        if (failed) {
            failures[extensionId] = (failures[extensionId] ?: 0L) + 1L
            val streak = (consecutiveFailures[extensionId] ?: 0) + 1
            consecutiveFailures[extensionId] = streak
            if (streak >= maxConsecutiveFailures) quarantined.add(extensionId)
        } else {
            consecutiveFailures.remove(extensionId)
        }
    }

    public fun snapshot(): RegistrySnapshot =
        RegistrySnapshot(allSpecs(), extensions.values.sortedBy { it.extensionId })

    public fun diffSince(previous: RegistrySnapshot): RegistryDiff {
        val now = snapshot()
        return RegistryDiff(
            addedSpecs = (now.specIds() - previous.specIds()).sorted(),
            removedSpecs = (previous.specIds() - now.specIds()).sorted(),
            addedExtensions = (now.extensionIds() - previous.extensionIds()).sorted(),
            removedExtensions = (previous.extensionIds() - now.extensionIds()).sorted(),
        )
    }

    /** Validates cross-references; returns human-readable problems. */
    public fun validate(): List<String> {
        val problems = ArrayList<String>()
        for (extension in extensions.values) {
            val spec = specs[extension.pointId]
            if (spec == null) {
                problems.add(extension.extensionId + " targets unknown point " + extension.pointId)
            } else if (extension.manifest.tier.strictness < spec.tier.strictness) {
                problems.add(
                    extension.extensionId + " tier " + extension.manifest.tier +
                        " is more permissive than point " + spec.id + " allows",
                )
            }
            for (dependency in extension.manifest.dependencies) {
                if (extensions.values.none { it.manifest.id == dependency }) {
                    problems.add(extension.extensionId + " depends on missing plugin " + dependency)
                }
            }
        }
        return problems.sorted()
    }
}

/**
 * Queries scoped to editor points (text editing, caret, selection and document lifecycle).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object EditorPointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.EDITOR }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Editor: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}

/**
 * Queries scoped to preview points (live rendering of layouts, composables and resources).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object PreviewPointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.PREVIEW }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Preview: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}

/**
 * Queries scoped to language points (parsing, symbols, diagnostics and refactoring).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object LanguagePointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.LANGUAGE }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Language: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}

/**
 * Queries scoped to build points (compilation, packaging and task execution).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object BuildPointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.BUILD }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Build: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}

/**
 * Queries scoped to version control points (repositories, diffs, blame and history).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object VersionControlPointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.VCS }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Version control: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}

/**
 * Queries scoped to debug points (breakpoints, stepping and variable inspection).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object DebugPointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.DEBUG }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Debug: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}

/**
 * Queries scoped to test points (discovery, execution and coverage).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object TestPointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.TEST }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Test: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}

/**
 * Queries scoped to workbench ui points (views, tool windows, menus and status bar).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object WorkbenchPointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.UI }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Workbench UI: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}

/**
 * Queries scoped to data points (databases, files and structured documents).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object DataPointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.DATA }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Data: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}

/**
 * Queries scoped to theme points (colors, icons, fonts and density).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object ThemePointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.THEME }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Theme: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}

/**
 * Queries scoped to collaboration points (sharing, comments and presence).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object CollaborationPointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.COLLABORATION }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Collaboration: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}

/**
 * Queries scoped to tooling points (SDKs, devices, emulators and external tools).
 * Pure functions over a spec list so catalogs can be inspected offline.
 */
public object ToolingPointQueries {
    public fun all(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        specs.filter { it.domain == ExtensionDomain.TOOLING }.sortedBy { it.id }

    public fun interactive(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.phase.interactive }

    public fun needingConsent(specs: List<ExtensionPointSpec>): List<ExtensionPointSpec> =
        all(specs).filter { it.needsConsent() }

    public fun byPhase(specs: List<ExtensionPointSpec>, phase: LifecyclePhase): List<ExtensionPointSpec> =
        all(specs).filter { it.phase == phase }

    public fun byCapability(specs: List<ExtensionPointSpec>, kind: CapabilityKind): List<ExtensionPointSpec> =
        all(specs).filter { it.requiresCapability(kind) }

    public fun allowedForTier(specs: List<ExtensionPointSpec>, tier: SandboxTier): List<ExtensionPointSpec> =
        all(specs).filter { it.tier.strictness >= tier.strictness }

    public fun contracts(specs: List<ExtensionPointSpec>): List<String> =
        all(specs).map { it.contract }.distinct().sorted()

    public fun countByPhase(specs: List<ExtensionPointSpec>): Map<LifecyclePhase, Int> =
        all(specs).groupingBy { it.phase }.eachCount()

    public fun highestRisk(specs: List<ExtensionPointSpec>): ExtensionPointSpec? =
        all(specs).maxByOrNull { it.maxRisk() }

    public fun describe(specs: List<ExtensionPointSpec>): String {
        val scoped = all(specs)
        return "Tooling: " + scoped.size + " points, " +
            scoped.count { it.needsConsent() } + " need consent, " +
            contracts(specs).size + " contracts"
    }
}
