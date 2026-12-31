package dev.rotalexdev.anything.preview.engine.coverage

@DslMarker
public annotation class CoverageDslMarker

/**
 * Declarative denominator + evidence construction for tests and small
 * hand-checked fixtures. Production denominators come from the harvester
 * (engine.harvest); this DSL exists so a test can state a tiny surface and
 * its evidence readably, with the same no-evidence-no-claim rule enforced.
 *
 * ```kotlin
 * val registry = coverageRegistry {
 *     library("material3", "1.3.1") {
 *         function("androidx.compose.material3.ButtonKt", "Button") {
 *             parameter("modifier")
 *             parameter("onClick")
 *         }
 *     }
 *     evidence(
 *         entryId = "compose-function:androidx.compose.material3.ButtonKt/Button",
 *         level = FidelityLevel.L1_LAYOUT,
 *         testId = "corpus:compose-button",
 *         oracleId = "paparazzi-layoutlib",
 *         oracleKind = OracleKind.EXTERNAL,
 *         passed = true,
 *     )
 * }
 * ```
 */
public fun coverageRegistry(block: CoverageRegistryBuilder.() -> Unit): CoverageRegistry =
    CoverageRegistryBuilder().apply(block).build()

@CoverageDslMarker
public class CoverageRegistryBuilder {
    private val entries: MutableList<SurfaceEntry> = mutableListOf()
    private val pendingEvidence: MutableList<OracleEvidence> = mutableListOf()

    public fun library(name: String, version: String, block: LibrarySurfaceBuilder.() -> Unit) {
        val builder = LibrarySurfaceBuilder(LibraryRef(name, version))
        builder.block()
        entries += builder.entries
    }

    /** Adds pre-harvested entries (the production path). */
    public fun denominator(denominator: SurfaceDenominator) {
        entries += denominator.entries
    }

    public fun evidence(
        entryId: String,
        level: FidelityLevel,
        testId: String,
        oracleId: String,
        passed: Boolean,
        oracleKind: OracleKind = OracleKind.SELF_REFERENCE,
        metrics: Map<String, Double> = emptyMap(),
        runId: String = "",
    ) {
        pendingEvidence += OracleEvidence(
            entryId = entryId,
            level = level,
            passed = passed,
            testId = testId,
            oracleId = oracleId,
            oracleKind = oracleKind,
            metrics = metrics,
            runId = runId,
        )
    }

    public fun build(): CoverageRegistry {
        val registry = CoverageRegistry(SurfaceDenominator(entries))
        for (item in pendingEvidence) {
            val result = registry.register(item)
            require(result.isAccepted) {
                "DSL evidence rejected: ${(result as ClaimResult.Rejected).rejection.message}"
            }
        }
        return registry
    }
}

@CoverageDslMarker
public class LibrarySurfaceBuilder(public val library: LibraryRef) {
    internal val entries: MutableList<SurfaceEntry> = mutableListOf()

    public fun tag(name: String, block: TagSurfaceBuilder.() -> Unit = {}) {
        entries += SurfaceEntry(SurfaceKind.XML_TAG, "", name, library)
        val builder = TagSurfaceBuilder(library, name)
        builder.block()
        entries += builder.entries
    }

    public fun function(owner: String, name: String, block: FunctionSurfaceBuilder.() -> Unit = {}) {
        entries += SurfaceEntry(SurfaceKind.COMPOSE_FUNCTION, owner, name, library)
        val builder = FunctionSurfaceBuilder(library, "$owner#$name")
        builder.block()
        entries += builder.entries
    }

    public fun modifier(owner: String, name: String) {
        entries += SurfaceEntry(SurfaceKind.COMPOSE_MODIFIER, owner, name, library)
    }

    public fun entry(kind: SurfaceKind, owner: String, name: String, detail: String = "") {
        entries += SurfaceEntry(kind, owner, name, library, detail)
    }
}

@CoverageDslMarker
public class TagSurfaceBuilder(private val library: LibraryRef, private val tag: String) {
    internal val entries: MutableList<SurfaceEntry> = mutableListOf()

    public fun attribute(name: String, detail: String = "", block: AttributeSurfaceBuilder.() -> Unit = {}) {
        entries += SurfaceEntry(SurfaceKind.XML_ATTRIBUTE, tag, name, library, detail)
        val builder = AttributeSurfaceBuilder(library, "$tag/$name")
        builder.block()
        entries += builder.entries
    }
}

@CoverageDslMarker
public class AttributeSurfaceBuilder(private val library: LibraryRef, private val attributeOwner: String) {
    internal val entries: MutableList<SurfaceEntry> = mutableListOf()

    public fun enumValue(name: String) {
        entries += SurfaceEntry(SurfaceKind.XML_ENUM_VALUE, attributeOwner, name, library)
    }

    public fun flagValue(name: String) {
        entries += SurfaceEntry(SurfaceKind.XML_FLAG_VALUE, attributeOwner, name, library)
    }
}

@CoverageDslMarker
public class FunctionSurfaceBuilder(private val library: LibraryRef, private val functionOwner: String) {
    internal val entries: MutableList<SurfaceEntry> = mutableListOf()

    public fun parameter(name: String, detail: String = "") {
        entries += SurfaceEntry(SurfaceKind.COMPOSE_PARAMETER, functionOwner, name, library, detail)
    }
}
