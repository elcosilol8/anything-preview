package dev.rotalexdev.anything.preview.unified.coverage.measure.bridge

import dev.rotalexdev.anything.preview.unified.coverage.measure.OracleRenderRequest
import dev.rotalexdev.anything.preview.unified.coverage.measure.OracleRenderResult
import dev.rotalexdev.anything.preview.unified.coverage.measure.PaparazziBridge
import dev.rotalexdev.anything.preview.unified.coverage.measure.RoborazziBridge
import java.util.ServiceLoader

/**
 * Own SPI for real oracle bridges (Paparazzi / Roborazzi), decision 1A.
 *
 * Why an own SPI instead of a compile dependency: at the time this lane
 * ran, the current Paparazzi/Roborazzi versions and licenses could NOT be
 * verified from this environment (web search failed; see
 * `docs/oracle-bridges.md`). Adding either library — or inventing calls
 * against a remembered API — would violate "libraries first, verified
 * version/license before pinning". So `preview-coverage` compiles and
 * tests with zero oracle dependencies, and the module that eventually
 * owns the verified dependency implements [OracleBridgeProvider] (a few
 * lines over the real library) and registers it either through
 * `META-INF/services` ([ServiceLoader]) or by class name
 * ([ReflectiveOracleBridgeLoader]). Nothing here references Paparazzi or
 * Roborazzi types.
 *
 * Honesty rule: a provider must declare what it actually is in
 * [OracleBridgeDescriptor]. A fake/test provider must set
 * [OracleBridgeDescriptor.isFake] so it can never be mistaken for an
 * external oracle; [ReflectiveOracleBridgeLoader] refuses to hand a fake
 * to the external adapters unless the caller explicitly opts in.
 */

/** Which external library a bridge claims to wrap. */
public enum class OracleBridgeLibrary {
    PAPARAZZI,
    ROBORAZZI,
    /** Test double / pipeline plumbing. Never an external oracle. */
    FAKE,
}

/**
 * Self-declared provenance of a bridge implementation. [libraryVersion]
 * and [libraryLicense] are claims by the implementing module, recorded
 * verbatim into diagnostics; this package cannot verify them. The wiring
 * module must pin a version whose license it has actually checked
 * (project rule: Apache-2.0; see docs/oracle-bridges.md).
 */
public data class OracleBridgeDescriptor(
    public val library: OracleBridgeLibrary,
    /** Stable oracle identity, must match the adapter's `oracleId`. */
    public val oracleId: String,
    /** Version of the wrapped library as pinned by the wiring module. */
    public val libraryVersion: String,
    /** SPDX id of the wrapped library's license, e.g. `Apache-2.0`. */
    public val libraryLicense: String,
    public val isFake: Boolean = library == OracleBridgeLibrary.FAKE,
) {
    init {
        require(oracleId.isNotBlank()) { "bridge descriptor oracleId must not be blank" }
        require(libraryVersion.isNotBlank()) {
            "bridge descriptor libraryVersion must not be blank: an unpinned oracle is not auditable"
        }
        require(libraryLicense.isNotBlank()) {
            "bridge descriptor libraryLicense must not be blank: verify the license before wiring"
        }
        require(!isFake || library == OracleBridgeLibrary.FAKE) {
            "a bridge wrapping a real library must not declare itself fake, and vice versa"
        }
    }
}

/**
 * Implemented by the module that owns the real Paparazzi/Roborazzi
 * dependency. Must have a public no-arg constructor to be loadable via
 * [ServiceLoader] or reflection. [render] returns raw measurements only
 * (bounds/pixels/semantics in [dev.rotalexdev.anything.preview.unified.coverage.measure.OracleFrame]);
 * verdicts are recomputed by the harness, never by the bridge.
 */
public interface OracleBridgeProvider {
    public val descriptor: OracleBridgeDescriptor

    public fun render(request: OracleRenderRequest): OracleRenderResult
}

/** Outcome of trying to obtain a bridge. Absence is a value, not a crash. */
public sealed interface OracleBridgeLoadResult {
    public data class Loaded(public val provider: OracleBridgeProvider) : OracleBridgeLoadResult

    /** No provider on the classpath / not registered: oracle not wired. */
    public data class Unavailable(public val reason: String) : OracleBridgeLoadResult

    /** A provider was found but is unusable (wrong type, fake, crashed). */
    public data class Rejected(public val reason: String) : OracleBridgeLoadResult
}

/**
 * Discovers [OracleBridgeProvider]s without any compile-time reference to
 * Paparazzi/Roborazzi. Two routes, both optional at runtime:
 *
 * 1. [loadFromServices]: `ServiceLoader` over
 *    `META-INF/services/dev.rotalexdev...bridge.OracleBridgeProvider`.
 * 2. [loadByClassName]: reflection over an explicit FQCN (useful when the
 *    wiring module cannot ship a services file, e.g. Android test APKs).
 *
 * Every failure mode degrades to [OracleBridgeLoadResult.Unavailable] or
 * [OracleBridgeLoadResult.Rejected] with a reason; this loader never
 * throws and never fabricates a provider.
 */
public object ReflectiveOracleBridgeLoader {

    /**
     * First provider from [ServiceLoader] whose descriptor matches
     * [library] (and [expectedOracleId] when given). Fake providers are
     * rejected unless [allowFake] is true (tests only).
     */
    public fun loadFromServices(
        library: OracleBridgeLibrary,
        expectedOracleId: String? = null,
        allowFake: Boolean = false,
        classLoader: ClassLoader = ReflectiveOracleBridgeLoader::class.java.classLoader,
    ): OracleBridgeLoadResult {
        val providers = try {
            ServiceLoader.load(OracleBridgeProvider::class.java, classLoader).toList()
        } catch (error: Throwable) {
            return OracleBridgeLoadResult.Rejected(
                "oracle bridge service loading failed: ${error.message}",
            )
        }
        return select(providers, library, expectedOracleId, allowFake)
    }

    /**
     * Instantiate [className] reflectively (public no-arg constructor) and
     * validate it against [library] / [expectedOracleId] / [allowFake].
     */
    public fun loadByClassName(
        className: String,
        library: OracleBridgeLibrary,
        expectedOracleId: String? = null,
        allowFake: Boolean = false,
        classLoader: ClassLoader = ReflectiveOracleBridgeLoader::class.java.classLoader,
    ): OracleBridgeLoadResult {
        require(className.isNotBlank()) { "bridge className must not be blank" }
        val instance = try {
            val clazz = Class.forName(className, true, classLoader)
            clazz.getDeclaredConstructor().newInstance()
        } catch (error: ClassNotFoundException) {
            return OracleBridgeLoadResult.Unavailable(
                "oracle bridge class '$className' not on classpath: library not wired",
            )
        } catch (error: Throwable) {
            return OracleBridgeLoadResult.Rejected(
                "oracle bridge class '$className' could not be instantiated: ${error.message}",
            )
        }
        val provider = instance as? OracleBridgeProvider
            ?: return OracleBridgeLoadResult.Rejected(
                "oracle bridge class '$className' does not implement OracleBridgeProvider",
            )
        return validate(provider, library, expectedOracleId, allowFake)
    }

    /** All discoverable providers, for diagnostics/audit listings. */
    public fun discoverAll(
        classLoader: ClassLoader = ReflectiveOracleBridgeLoader::class.java.classLoader,
    ): List<OracleBridgeDescriptor> = try {
        ServiceLoader.load(OracleBridgeProvider::class.java, classLoader)
            .map { it.descriptor }
    } catch (error: Throwable) {
        emptyList()
    }

    private fun select(
        providers: List<OracleBridgeProvider>,
        library: OracleBridgeLibrary,
        expectedOracleId: String?,
        allowFake: Boolean,
    ): OracleBridgeLoadResult {
        if (providers.isEmpty()) {
            return OracleBridgeLoadResult.Unavailable(
                "no OracleBridgeProvider registered via META-INF/services: oracle not wired",
            )
        }
        val matching = providers.filter { it.descriptor.library == library }
        if (matching.isEmpty()) {
            val found = providers.joinToString { "${it.descriptor.library}/${it.descriptor.oracleId}" }
            return OracleBridgeLoadResult.Unavailable(
                "no $library oracle bridge registered (found: $found)",
            )
        }
        return validate(matching.first(), library, expectedOracleId, allowFake)
    }

    private fun validate(
        provider: OracleBridgeProvider,
        library: OracleBridgeLibrary,
        expectedOracleId: String?,
        allowFake: Boolean,
    ): OracleBridgeLoadResult {
        val descriptor = provider.descriptor
        if (descriptor.library != library) {
            return OracleBridgeLoadResult.Rejected(
                "oracle bridge '${descriptor.oracleId}' wraps ${descriptor.library}, expected $library",
            )
        }
        if (descriptor.isFake && !allowFake) {
            return OracleBridgeLoadResult.Rejected(
                "oracle bridge '${descriptor.oracleId}' is a fake: refusing to treat it as external",
            )
        }
        if (expectedOracleId != null && descriptor.oracleId != expectedOracleId) {
            return OracleBridgeLoadResult.Rejected(
                "oracle bridge id '${descriptor.oracleId}' does not match expected '$expectedOracleId'",
            )
        }
        return OracleBridgeLoadResult.Loaded(provider)
    }
}

/**
 * Adapts a discovered [OracleBridgeProvider] to the bridge function the
 * existing `PaparazziOracleAdapter` / `RoborazziOracleAdapter` already
 * accept, so wiring is:
 *
 * ```
 * val loaded = ReflectiveOracleBridgeLoader.loadFromServices(PAPARAZZI, "paparazzi-layoutlib")
 * val adapter = PaparazziOracleAdapter(bridge = (loaded as? Loaded)?.provider?.asPaparazziBridge())
 * ```
 *
 * A provider crash degrades to [OracleRenderResult.Failed]; it never
 * propagates into the scoring pipeline.
 */
private fun OracleBridgeProvider.renderSafely(request: OracleRenderRequest): OracleRenderResult =
    try {
        render(request)
    } catch (error: Throwable) {
        OracleRenderResult.Failed(
            "oracle bridge '${descriptor.oracleId}' crashed on '${request.caseId}': ${error.message}",
        )
    }

/** This provider as the bridge `PaparazziOracleAdapter` accepts. */
public fun OracleBridgeProvider.asPaparazziBridge(): PaparazziBridge =
    PaparazziBridge { request -> renderSafely(request) }

/** This provider as the bridge `RoborazziOracleAdapter` accepts. */
public fun OracleBridgeProvider.asRoborazziBridge(): RoborazziBridge =
    RoborazziBridge { request -> renderSafely(request) }
