package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Probe verification for [CssDenominator]: the classification in main
 * code is derived from the converter catalogs, and this suite checks it
 * against real evaluation instead of trusting those catalogs. Every
 * denominator property is applied alone to a text-bearing element and
 * the observed tier is computed from the IR:
 * - raw `css` prop + `html.css-property-unsupported` warning and an IR
 *   identical to the no-style baseline → UNSUPPORTED;
 * - the only IR change is one verbatim camelCase string prop → PARTIAL;
 * - any other IR change (Style, typed prop, kind, bounds) → SUPPORTED;
 * - no IR change and nothing raw → silently dropped, always a failure.
 */
class CssDenominatorTest {
    private fun evaluate(source: String): PreviewResult =
        HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }

    private fun success(result: PreviewResult): PreviewResult.Success {
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    /** One node's IR minus the raw `css` prop, for baseline comparison. */
    private data class NodeSnapshot(
        val kind: String,
        val props: Map<String, PropValue>,
        val style: String,
        val bounds: String,
    )

    private fun snapshot(root: UiNode): List<NodeSnapshot> = root.walk().map { node ->
        NodeSnapshot(
            kind = node.kind.id,
            props = node.props.asMap() - "css",
            style = node.style.toString(),
            bounds = node.bounds.toString(),
        )
    }.toList()

    private fun camelCase(name: String): String = name.split('-')
        .mapIndexed { index, part -> if (index == 0) part else part.replaceFirstChar { it.uppercaseChar() } }
        .joinToString("")

    /** True when the only change from [baseline] is the verbatim declared prop. */
    private fun isVerbatimOnly(
        baseline: List<NodeSnapshot>,
        probed: List<NodeSnapshot>,
        probe: CssPropertyProbe,
    ): Boolean {
        if (baseline.size != probed.size) return false
        val declared = camelCase(probe.name) to PropValue.Str(probe.probeValue)
        val onlyDeclared = baseline.zip(probed).all { (before, after) ->
            after.kind == before.kind &&
                after.style == before.style &&
                after.bounds == before.bounds &&
                (after.props == before.props || after.props == before.props + declared)
        }
        return onlyDeclared &&
            probed.any { it.props[camelCase(probe.name)] == PropValue.Str(probe.probeValue) }
    }

    @Test
    fun `denominator partitions and catalogs stay inside it`() {
        assertEquals(
            CssDenominator.properties.size,
            CssDenominator.properties.toSet().size,
            "denominator has no duplicates",
        )
        assertEquals(
            CssDenominator.properties.toSet(),
            CssDenominator.supported + CssDenominator.partial + CssDenominator.unsupported,
            "tiers partition the denominator",
        )
        assertEquals(
            CssDenominator.properties.toSet(),
            CssDenominator.groups.values.flatten().toSet(),
            "groups partition the denominator",
        )
        // Catalog entries outside the denominator would be hidden by the
        // derived sets; forbid them so counts cannot silently shrink.
        assertTrue(
            INTERPRETED_CSS_PROPERTIES.all { it in CssDenominator.properties },
            "interpreted catalog outside denominator: " +
                INTERPRETED_CSS_PROPERTIES.filter { it !in CssDenominator.properties },
        )
        assertTrue(
            RAW_PROP_PROPERTIES.all { it in CssDenominator.properties },
            "raw-prop catalog outside denominator: " +
                RAW_PROP_PROPERTIES.filter { it !in CssDenominator.properties },
        )
        assertTrue(
            CssDenominator.supported.intersect(CssDenominator.partial).isEmpty(),
            "a property cannot be both interpreted and verbatim-only",
        )
        assertEquals(
            CssDenominator.properties.size,
            CssDenominator.supportedCount + CssDenominator.partialCount + CssDenominator.unsupportedCount,
        )
    }

    @Test
    fun `css denominator classification matches probed evaluation`() {
        val baseline = snapshot(success(evaluate("<p>Texto</p>")).root)
        val mismatches = mutableListOf<String>()
        for (probe in CssDenominator.probes) {
            val result = success(evaluate("<p style=\"${probe.name}: ${probe.probeValue}\">Texto</p>"))
            val probed = snapshot(result.root)
            val raw = result.root.props.map("css")?.get(probe.name)
            val warned = result.diagnostics.any {
                it.code == "html.css-property-unsupported" && it.message.contains("'${probe.name}'")
            }
            val observed = when {
                raw != null -> {
                    if (!warned) mismatches += "${probe.name}: raw but no unsupported warning"
                    if (probed != baseline) mismatches += "${probe.name}: raw but IR differs from baseline"
                    CssPropertySupport.UNSUPPORTED
                }
                probed == baseline -> {
                    mismatches += "${probe.name}: no IR effect and nothing raw (silently dropped)"
                    null
                }
                isVerbatimOnly(baseline, probed, probe) -> CssPropertySupport.PARTIAL
                else -> CssPropertySupport.SUPPORTED
            }
            if (observed != null && observed != CssDenominator.supportOf(probe.name)) {
                mismatches += "${probe.name}: declared ${CssDenominator.supportOf(probe.name)} " +
                    "but probe observed $observed (props=${probed.firstOrNull()?.props}, " +
                    "style=${probed.firstOrNull()?.style}, raw=$raw)"
            }
            if (observed != CssPropertySupport.UNSUPPORTED && warned) {
                mismatches += "${probe.name}: warned unsupported but observed $observed"
            }
        }
        assertTrue(mismatches.isEmpty(), mismatches.joinToString("\n"))

        val notes = HtmlFrontend().coverage().notes.orEmpty()
        assertTrue(
            notes.contains(
                "${CssDenominator.supportedCount} supported / ${CssDenominator.partialCount} partial / " +
                    "${CssDenominator.unsupportedCount} unsupported of ${CssDenominator.properties.size}",
            ),
            notes,
        )
    }

    @Test
    fun `unknown property warns raw and custom property does not`() {
        assertNull(CssDenominator.supportOf("made-up-prop"))
        assertNull(CssDenominator.supportOf("--brand"))
        val unknown = success(evaluate("<p style=\"made-up-prop: 1\">Texto</p>"))
        assertEquals(
            "1",
            (unknown.root.props.map("css")?.get("made-up-prop") as? PropValue.Str)?.value,
        )
        assertTrue(
            unknown.diagnostics.any { it.code == "html.css-property-unsupported" },
            unknown.diagnostics.toString(),
        )
        val custom = success(evaluate("<p style=\"--brand: #112233; color: var(--brand)\">Texto</p>"))
        assertTrue(custom.diagnostics.isEmpty(), custom.diagnostics.toString())
        assertNull(custom.root.props.map("css"))
    }
}
