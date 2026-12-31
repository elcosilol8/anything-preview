package dev.rota.preview.engine.oracle

import dev.rota.preview.engine.coverage.FidelityLevel

/**
 * Contracts for the real oracles of proposal 2 — Paparazzi (LayoutLib, the
 * Android Studio preview engine, for static L0–L2/L5) and Roborazzi
 * (Robolectric Native Graphics, for interaction L3).
 *
 * Honest status: neither library is a dependency of this module in Ola A.
 * Adding them changes the build (LayoutLib artifacts, Robolectric, Android
 * SDK coupling) and is a coordinator decision, so these adapters define the
 * exact integration contract — configuration, capability declaration, and
 * the frame shape they must produce — and report themselves unavailable.
 * They never fabricate a frame: [render] throws [OracleUnavailableException]
 * so a CI job that mistakenly wires them fails loudly instead of minting
 * evidence against a fake oracle. When the dependencies land, only the
 * bodies of these two classes change; runner, comparisons, evidence and
 * registry stay as they are.
 */
public data class PaparazziConfig(
    public val deviceWidthPx: Int = RenderRequest.DEFAULT_WIDTH_PX,
    public val deviceHeightPx: Int = RenderRequest.DEFAULT_HEIGHT_PX,
    public val densityDpi: Int = 320,
    public val theme: String = "android:Theme.Material.Light.NoActionBar",
    /** LayoutLib differs from devices on fonts/ripple/shadows; declared. */
    public val knownDivergences: List<String> = listOf(
        "font rendering differs from device",
        "ripple and shadow rendering are approximations",
    ),
)

public class PaparazziOracleAdapter(
    public val config: PaparazziConfig = PaparazziConfig(),
) : OracleRenderer {
    override val rendererId: String = ID

    override val supportedLevels: Set<FidelityLevel> = setOf(
        FidelityLevel.L0_PARSE,
        FidelityLevel.L1_LAYOUT,
        FidelityLevel.L2_PAINT,
        FidelityLevel.L5_SEMANTICS,
    )

    /** False until the Paparazzi dependency is added to the build. */
    public val isAvailable: Boolean = false

    override fun render(request: RenderRequest): RenderedFrame {
        throw OracleUnavailableException(
            ID,
            "Paparazzi/LayoutLib is not a dependency of :core yet; " +
                "add it in the build and implement inflation of ${request.kind} " +
                "source into a LayoutLib view hierarchy, then map measured " +
                "bounds, the rendered bitmap and the semantics tree into " +
                "RenderedFrame. Until then no evidence may claim this oracle.",
        )
    }

    public companion object {
        public const val ID: String = "paparazzi-layoutlib"
    }
}

public data class RoborazziConfig(
    public val sdkInt: Int = 35,
    public val qualifiers: String = "w360dp-h640dp-xhdpi",
    /** Interaction scripts are case-provided; the adapter only executes. */
    public val captureAfterEachAction: Boolean = true,
)

public class RoborazziOracleAdapter(
    public val config: RoborazziConfig = RoborazziConfig(),
) : OracleRenderer {
    override val rendererId: String = ID

    override val supportedLevels: Set<FidelityLevel> = setOf(
        FidelityLevel.L0_PARSE,
        FidelityLevel.L1_LAYOUT,
        FidelityLevel.L2_PAINT,
        FidelityLevel.L3_INTERACTION,
        FidelityLevel.L5_SEMANTICS,
    )

    /** False until the Roborazzi/Robolectric dependency is added. */
    public val isAvailable: Boolean = false

    override fun render(request: RenderRequest): RenderedFrame {
        throw OracleUnavailableException(
            ID,
            "Roborazzi/Robolectric is not a dependency of :core yet; " +
                "add it in the build and implement setContent/inflation plus " +
                "Robolectric Native Graphics capture into RenderedFrame. " +
                "Until then no evidence may claim this oracle.",
        )
    }

    public companion object {
        public const val ID: String = "roborazzi-rng"
    }
}

/** Picks the self-reference subject renderer for a source kind. */
public object SubjectRenderers {
    public fun forKind(kind: SourceKind): OracleRenderer = when (kind) {
        SourceKind.XML -> XmlSubjectRenderer()
        SourceKind.COMPOSE -> ComposeSubjectRenderer()
    }
}
