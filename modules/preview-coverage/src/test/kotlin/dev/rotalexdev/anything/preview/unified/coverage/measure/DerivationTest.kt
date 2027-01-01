package dev.rotalexdev.anything.preview.unified.coverage.measure

import dev.rotalexdev.anything.preview.unified.coverage.DenominatorKind
import dev.rotalexdev.anything.preview.unified.spi.FrontendId

internal object DerivationTest {
    fun xmlDenominatorDerivedFromExtractedSurface() {
        val result = SurfaceDerivation.derive(
            surfaces = listOf(fakeXmlSurface()),
            rules = DerivationRules.xml(),
            catalogVersion = "xml-test-1",
        )
        val catalog = checkNotNull(result.catalog) { "catalog must derive" }
        check(catalog.contains("tag:TextView"), "TextView is a View subclass -> tag")
        check(catalog.contains("tag:Button"), "Button via TextView chain -> tag")
        check(catalog.contains("tag:LinearLayout"), "LinearLayout via ViewGroup -> tag")
        check(!catalog.contains("tag:View"), "base type itself is not a tag")
        check(!catalog.contains("tag:Canvas"), "non-View class is not a tag")
        check(!catalog.contains("tag:MysteryView"), "unknown supertype -> not assumed a tag")
        check(!catalog.contains("tag:InternalWidget"), "non-public -> never denominator")
        check(catalog.contains("attr:TextView/textSize"), "owner-scoped attribute")
        check(catalog.contains("attr:LinearLayout/orientation"), "owner-scoped attribute")
        check(catalog.contains("attr:visibility"), "global attribute")
        check(catalog.contains("value:visibility=gone"), "enum value entry")
        check(
            result.diagnostics.any { it.code == "derive.unknown-supertype" },
            "unknown supertype degrades into a diagnostic",
        )
        checkEquals(FrontendId.Xml, catalog.frontendId)
        checkEquals(
            DenominatorKind.HARVESTED,
            catalog.toCoverageDescriptor().denominator.kind,
            "derived denominator declares HARVESTED provenance",
        )
    }

    fun composeDenominatorDerivedFromExtractedSurface() {
        val result = SurfaceDerivation.derive(
            surfaces = listOf(fakeComposeSurface()),
            rules = DerivationRules.compose(),
            catalogVersion = "compose-test-1",
        )
        val catalog = checkNotNull(result.catalog) { "catalog must derive" }
        check(catalog.contains("composable:Button"), "@Composable -> composable entry")
        check(catalog.contains("composable:Text"), "@Composable -> composable entry")
        check(catalog.contains("param:Button/enabled"), "user parameter entry")
        check(!catalog.contains("param:Button/\$changed"), "synthetic parameter excluded")
        check(!catalog.contains("param:Button/composer"), "Composer parameter excluded")
        check(catalog.contains("modifier:padding"), "Modifier extension -> modifier entry")
        check(catalog.contains("modifier:fillMaxWidth"), "Modifier extension -> modifier entry")
        check(!catalog.contains("composable:helper"), "plain function is not surface")
        check(catalog.contains("property:ScrollState.value"), "state property entry")
    }

    fun emptyExtractionDegradesToNullCatalogWithDiagnostic() {
        val empty = ExtractedSurface(
            artifact = ApiArtifact("x:y", "1", ArtifactOrigin.API_DUMP, "x"),
            declarations = emptyList(),
            diagnostics = listOf(SurfaceDiagnostic("extract.unreadable", "jar missing")),
        )
        val result = SurfaceDerivation.derive(
            listOf(empty),
            DerivationRules.xml(),
            "xml-test-empty",
        )
        checkEquals(null, result.catalog, "nothing extracted -> no catalog, no crash")
        check(result.diagnostics.any { it.code == "extract.unreadable" }, "extraction diagnostic kept")
        check(result.diagnostics.any { it.code == "derive.empty" }, "empty derivation diagnosed")
    }

    fun catalogDiffSeparatesGrowthFromRegression() {
        val v1 = SurfaceDerivation.derive(
            listOf(fakeXmlSurface()),
            DerivationRules.xml(),
            "v1",
        ).catalog!!
        val grownSurface = fakeXmlSurface().let { surface ->
            surface.copy(
                declarations = surface.declarations + ApiDeclaration(
                    "android.widget.Switch",
                    DeclarationKind.CLASS,
                    supertypes = listOf("android.view.View"),
                ),
            )
        }
        val v2 = SurfaceDerivation.derive(
            listOf(grownSurface),
            DerivationRules.xml(),
            "v2",
        ).catalog!!
        val diff = v1.diff(v2)
        checkEquals(listOf("tag:Switch"), diff.added)
        checkEquals(emptyList<String>(), diff.removed)
        check(diff.isPureGrowth, "new widget in new version = denominator growth")
    }

    fun tolerantRowsSkipUnknownKinds() {
        val result = SurfaceCatalog.fromRows(
            frontendId = FrontendId.Xml,
            version = "rows-1",
            source = "test rows",
            scopeNote = "test scope",
            rows = listOf(
                SurfaceRow("tag:TextView", "Text", "android-framework"),
                SurfaceRow("weird:Thing", "Text", "android-framework"),
                SurfaceRow("", "Text", "android-framework"),
                SurfaceRow("tag:Button", "Text", "android-framework", baseWeight = -1.0),
            ),
        )
        val catalog = checkNotNull(result.catalog) { "usable rows still form a catalog" }
        checkEquals(1, catalog.total)
        checkEquals(3, result.diagnostics.size, "each bad row diagnosed, none fatal")
    }

    fun mergeWithWrongFrontendDegrades() {
        val xml = SurfaceDerivation.derive(
            listOf(fakeXmlSurface()),
            DerivationRules.xml(),
            "v1",
        ).catalog!!
        val compose = SurfaceDerivation.derive(
            listOf(fakeComposeSurface()),
            DerivationRules.compose(),
            "v1",
        ).catalog!!
        val merged = xml.mergedWith(compose)
        checkEquals(xml.total, merged.catalog!!.total, "mismatch keeps original catalog")
        check(
            merged.diagnostics.any { it.code == "catalog.frontend-mismatch" },
            "mismatch diagnosed",
        )
    }
}
