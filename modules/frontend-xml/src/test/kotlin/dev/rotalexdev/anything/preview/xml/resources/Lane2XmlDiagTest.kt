package dev.rotalexdev.anything.preview.xml.resources

import dev.rotalexdev.anything.preview.analysis.ide.DiagnosticJson
import dev.rotalexdev.anything.preview.analysis.ide.DiagnosticStore
import dev.rotalexdev.anything.preview.analysis.ide.EditOutcome
import dev.rotalexdev.anything.preview.analysis.ide.IdeSeverity
import dev.rotalexdev.anything.preview.analysis.ide.IdeSpan
import dev.rotalexdev.anything.preview.analysis.ide.MappedNode
import dev.rotalexdev.anything.preview.analysis.ide.PreviewBounds
import dev.rotalexdev.anything.preview.analysis.ide.QuickFixAction
import dev.rotalexdev.anything.preview.analysis.ide.SourceMap
import dev.rotalexdev.anything.preview.analysis.ide.SourceMapBuilder
import dev.rotalexdev.anything.preview.analysis.ide.WorkspaceEditApplier
import dev.rotalexdev.anything.preview.xml.ide.Degrader
import dev.rotalexdev.anything.preview.xml.ide.KnownTags
import dev.rotalexdev.anything.preview.xml.ide.XmlIdeChecks

private var checks = 0
private var failures = 0

private fun check(name: String, condition: Boolean) {
    checks++
    if (!condition) {
        failures++
        println("FAIL: $name")
    }
}

private fun <T> checkEq(name: String, expected: T, actual: T) {
    checks++
    if (expected != actual) {
        failures++
        println("FAIL: $name expected=<$expected> actual=<$actual>")
    }
}

private fun linkedApp(): LinkResult = ResourceLinker.linkTrees(
    listOf(
        Triple(
            "app",
            100,
            mapOf(
                "res/values/strings.xml" to """
                    <resources>
                        <string name="title">Hello</string>
                        <string name="greeting">Hi %1${'$'}s, %2${'$'}d new</string>
                        <string name="escaped">It\'s fine\nnext</string>
                        <plurals name="items">
                            <item quantity="one">%d item</item>
                            <item quantity="other">%d items</item>
                        </plurals>
                        <string-array name="tabs"><item>Home</item><item>Settings</item></string-array>
                    </resources>
                """.trimIndent(),
                "res/values-es/strings.xml" to """<resources><string name="title">Hola</string></resources>""",
                "res/values/colors.xml" to """
                    <resources>
                        <color name="brand">#FF3F51B5</color>
                        <color name="primary">@color/brand</color>
                        <color name="short">#F00</color>
                    </resources>
                """.trimIndent(),
                "res/values-night/colors.xml" to """<resources><color name="brand">#FF9FA8DA</color></resources>""",
                "res/values/dimens.xml" to """
                    <resources>
                        <dimen name="pad">16dp</dimen>
                        <dimen name="pad_big">@dimen/pad</dimen>
                        <bool name="is_tablet">false</bool>
                        <integer name="cols">2</integer>
                        <fraction name="half">50%</fraction>
                    </resources>
                """.trimIndent(),
                "res/values-sw600dp/dimens.xml" to """
                    <resources><bool name="is_tablet">true</bool><integer name="cols">4</integer></resources>
                """.trimIndent(),
                "res/values/themes.xml" to """
                    <resources>
                        <style name="Theme.App" parent="Theme.Base">
                            <item name="colorPrimary">@color/primary</item>
                            <item name="android:windowBackground">?attr/colorSurface</item>
                        </style>
                        <style name="Theme.Base">
                            <item name="colorSurface">#FFFFFFFF</item>
                            <item name="colorPrimary">#FF000000</item>
                        </style>
                        <style name="Widget.Card">
                            <item name="cardCornerRadius">8dp</item>
                        </style>
                        <style name="Widget.Card.Elevated">
                            <item name="cardElevation">4dp</item>
                        </style>
                        <attr name="cardCornerRadius" format="dimension" />
                        <attr name="gravityMode" format="enum">
                            <enum name="start" value="0" /><enum name="end" value="1" />
                        </attr>
                        <declare-styleable name="Card">
                            <attr name="cardCornerRadius" />
                            <attr name="cardElevation" format="dimension" />
                        </declare-styleable>
                        <item type="id" name="toolbar" />
                    </resources>
                """.trimIndent(),
                "res/drawable/bg_card.xml" to """
                    <shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
                        <solid android:color="?attr/colorSurface" />
                        <corners android:radius="@dimen/pad" />
                        <stroke android:width="1dp" android:color="@color/brand" />
                    </shape>
                """.trimIndent(),
                "res/drawable/btn_bg.xml" to """
                    <selector xmlns:android="http://schemas.android.com/apk/res/android">
                        <item android:state_pressed="true"><shape><solid android:color="@color/brand" /></shape></item>
                        <item><shape><solid android:color="#FFEEEEEE" /></shape></item>
                    </selector>
                """.trimIndent(),
                "res/drawable/ic_logo.png" to null,
                "res/drawable-xxhdpi/ic_logo.png" to null,
                "res/layout/main.xml" to
                    """<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android" """ +
                    """android:layout_width="match_parent" android:layout_height="match_parent" />""",
                "res/layout-land/main.xml" to
                    """<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android" """ +
                    """android:layout_width="match_parent" android:layout_height="match_parent" />""",
                "res/color/text_color.xml" to """
                    <selector xmlns:android="http://schemas.android.com/apk/res/android">
                        <item android:state_enabled="false" android:color="#FF999999" />
                        <item android:color="?attr/colorPrimary" />
                    </selector>
                """.trimIndent(),
            ),
        ),
        Triple(
            "lib",
            10,
            mapOf(
                "res/values/strings.xml" to
                    """<resources><string name="title">Lib title</string>""" +
                    """<string name="lib_only">Lib</string></resources>""",
            ),
        ),
    ),
)

private fun qualifierTests() {
    val (type, q) = QualifierSet.parseDirectory("values-es-night-v21")
    checkEq("dir type", "values", type)
    checkEq("locale parsed", "es", q.locale)
    checkEq("night parsed", NightMode.NIGHT, q.nightMode)
    checkEq("api parsed", 21, q.apiLevel)
    checkEq("suffix roundtrip", "es-night-v21", q.suffix())
    checkEq("b+ locale", "es-419", QualifierSet.parseDirectory("values-b+es+419").second.locale)
    checkEq("legacy region", "es-419", QualifierSet.parseDirectory("values-es-r419").second.locale)
    checkEq("sw", 600, QualifierSet.parseDirectory("layout-sw600dp-land").second.smallestWidthDp)
    checkEq("density", Densities.XXHDPI, QualifierSet.parseDirectory("drawable-xxhdpi").second.densityDpi)
    check("unknown qualifier kept", QualifierSet.parseDirectory("values-foobar").second.unknown == listOf("foobar"))
    check("locale es matches es-419 device", BestMatch.localeMatches("es", "es-419"))
    check("locale es-419 does not match es-ES", !BestMatch.localeMatches("es-419", "es-ES"))
    // Precedence: locale beats night (documented Android order).
    val candidates = listOf(
        QualifierSet.parseSuffix("night"),
        QualifierSet.parseSuffix("es"),
        QualifierSet.DEFAULT,
    )
    val device = DeviceConfig(locale = "es", nightMode = NightMode.NIGHT)
    checkEq("locale beats night", "es", BestMatch.pick(candidates, device) { it }?.suffix())
    // Density: closest, tie prefers larger; never contradicts.
    val densities = listOf(
        QualifierSet.parseSuffix("hdpi"),
        QualifierSet.parseSuffix("xhdpi"),
        QualifierSet.parseSuffix("xxxhdpi"),
    )
    checkEq(
        "density closest larger on tie",
        Densities.XHDPI,
        BestMatch.pick(densities, DeviceConfig(densityDpi = 280)) { it }?.densityDpi,
    )
    check("density never contradicts", !BestMatch.contradicts(QualifierSet.parseSuffix("ldpi"), DeviceConfig()))
    check("api above device contradicts", BestMatch.contradicts(QualifierSet.parseSuffix("v99"), DeviceConfig()))
    check("sw above device contradicts", BestMatch.contradicts(QualifierSet.parseSuffix("sw600dp"), DeviceConfig()))
}

private fun linkerTests(linked: LinkResult) {
    val table = linked.table
    check("app shadows lib (info diag)", linked.diagnostics.any { it.code == ResCodes.SHADOWED_RESOURCE })
    val en = ResourceResolver2(table, DeviceConfig(locale = "en"))
    val es = ResourceResolver2(table, DeviceConfig(locale = "es-419"))
    checkEq("overlay app wins", "Hello", (en.resolve("@string/title").value as TypedValue.Text).value)
    checkEq("locale variant", "Hola", (es.resolve("@string/title").value as TypedValue.Text).value)
    checkEq("lib-only visible", "Lib", (en.resolve("@string/lib_only").value as TypedValue.Text).value)
    checkEq("escaped string", "It's fine\nnext", (en.resolve("@string/escaped").value as TypedValue.Text).value)
    checkEq(
        "formatted string",
        "Hi Ana, 3 new",
        (en.resolveString("@string/greeting", listOf("Ana", 3)).value as TypedValue.Text).value,
    )
    checkEq("plural one", "1 item", (en.resolvePlural("items", 1).value as TypedValue.Text).value)
    checkEq("plural other", "5 items", (en.resolvePlural("items", 5).value as TypedValue.Text).value)
    // Night variant + reference chain @color/primary -> @color/brand (night).
    val night = ResourceResolver2(table, DeviceConfig(nightMode = NightMode.NIGHT))
    checkEq(
        "night color via chain",
        0xFF9FA8DA.toInt(),
        (night.resolve("@color/primary").value as TypedValue.Color).argb,
    )
    checkEq("chain recorded", listOf("@color/primary", "@color/brand"), night.resolve("@color/primary").chain)
    checkEq("short color", 0xFFFF0000.toInt(), (en.resolve("@color/short").value as TypedValue.Color).argb)
    // Dimen: 16dp at xxhdpi (density 3) = 48px, through an alias.
    checkEq("dimen alias px", 48f, (en.resolve("@dimen/pad_big").value as TypedValue.DimenPx).px)
    checkEq("bool phone", false, (en.resolve("@bool/is_tablet").value as TypedValue.Bool).value)
    val tablet = ResourceResolver2(table, DeviceConfig.TABLET)
    checkEq("bool sw600 tablet", true, (tablet.resolve("@bool/is_tablet").value as TypedValue.Bool).value)
    checkEq("integer sw600", 4, (tablet.resolve("@integer/cols").value as TypedValue.IntValue).value)
    checkEq("fraction", 0.5f, (en.resolve("@fraction/half").value as TypedValue.Fraction).value)
    // Layout orientation variant.
    val landEntry = table.lookup(ResourceKey(ResType.LAYOUT, "main"), DeviceConfig.PHONE_LAND)
    checkEq("land layout variant", Orientation.LAND, landEntry?.qualifiers?.orientation)
    // Attr defs + styleable.
    checkEq("attr format", setOf(AttrFormat.DIMENSION), table.attrDefs["cardCornerRadius"]?.formats)
    checkEq("enum symbols", 1, table.attrDefs["gravityMode"]?.symbols?.get("end"))
    checkEq("styleable attrs", listOf("cardCornerRadius", "cardElevation"), table.styleables["Card"])
    // Id allocation stable + AAPT2 shape.
    val toolbarId = table.idOf("toolbar")
    check("id allocated 0x7f..", toolbarId != null && (toolbarId ushr 24) == 0x7f)
    checkEq("id ref resolves", toolbarId, (en.resolve("@id/toolbar").value as TypedValue.IdRef).id)
    // Theme from style + ?attr chain.
    val theme = ResTheme.fromStyle("Theme.App", table, DeviceConfig())
    val themed = ResourceResolver2(table, DeviceConfig(), theme)
    checkEq(
        "?attr through theme+style+color chain",
        0xFF3F51B5.toInt(),
        (themed.resolve("?attr/colorPrimary").value as TypedValue.Color).argb,
    )
    checkEq(
        "?attr inherited from parent style",
        0xFFFFFFFF.toInt(),
        (themed.resolve("?attr/colorSurface").value as TypedValue.Color).argb,
    )
    // Style flattening: explicit parent and implicit dotted parent.
    val card = StyleFlattener.flatten("Widget.Card.Elevated", table, DeviceConfig())
    checkEq("implicit parent item", "8dp", card["cardCornerRadius"])
    checkEq("child item", "4dp", card["cardElevation"])
    // Unresolved: placeholder + diagnostic, never throws.
    val missing = en.resolve("@string/nope")
    check("unresolved string placeholder text", (missing.value as TypedValue.Text).value == "@nope")
    check("unresolved diagnostic", missing.diagnostics.any { it.code == ResCodes.UNRESOLVED_RESOURCE })
    val missingColor = en.resolve("@color/nope", ResType.COLOR)
    checkEq(
        "unresolved color magenta",
        ResourceResolver2.PLACEHOLDER_COLOR,
        (missingColor.value as TypedValue.Color).argb,
    )
    val missingAttr = themed.resolve("?attr/nope")
    check("unresolved ?attr placeholder", missingAttr.value.isPlaceholder)
    check("unresolved ?attr diag", missingAttr.diagnostics.any { it.code == ResCodes.UNRESOLVED_THEME_ATTR })
    checkEq("platform stub", 0xFFFFFFFF.toInt(), (en.resolve("@android:color/white").value as TypedValue.Color).argb)
    // Explain lookup produces a trace.
    check(
        "explain trace",
        table.explainLookup(
            ResourceKey(ResType.COLOR, "brand"),
            DeviceConfig(nightMode = NightMode.NIGHT),
        ).isNotEmpty(),
    )
    // Duplicate same priority = error.
    val dup = ResourceLinker.link(
        listOf(
            SourceSet(
                "a",
                0,
                ValuesXml.compileValues(
                    "f1",
                    "values",
                    """<resources><string name="x">1</string></resources>""",
                    "a",
                    0,
                ).entries,
            ),
            SourceSet(
                "b",
                0,
                ValuesXml.compileValues(
                    "f2",
                    "values",
                    """<resources><string name="x">2</string></resources>""",
                    "b",
                    0,
                ).entries,
            ),
        ),
    )
    check(
        "same-priority duplicate error",
        dup.diagnostics.any { it.code == ResCodes.DUPLICATE_RESOURCE && it.severity == ResSeverity.ERROR },
    )
    // Cycle detection.
    val cyclic = ResourceLinker.linkTrees(
        listOf(
            Triple(
                "app",
                1,
                mapOf(
                    "res/values/c.xml" to
                        """<resources><color name="a">@color/b</color><color name="b">@color/a</color></resources>""",
                ),
            ),
        ),
    )
    val cycleRes = ResourceResolver2(cyclic.table).resolve("@color/a")
    check("cycle placeholder", cycleRes.value.isPlaceholder || cycleRes.value is TypedValue.Color)
    check("cycle diagnostic", cycleRes.diagnostics.any { it.code == ResCodes.RESOURCE_CYCLE })
}

private fun drawableTests(linked: LinkResult) {
    val theme = ResTheme.fromStyle("Theme.App", linked.table, DeviceConfig())
    val resolver = ResourceResolver2(linked.table, DeviceConfig(), theme)
    val drawables = DrawableResolver(resolver)
    val shape = drawables.resolveDrawable("bg_card").spec as DrawableSpec.Shape
    checkEq("shape fill ?attr", 0xFFFFFFFF.toInt(), shape.fillColor)
    checkEq("shape corner @dimen px", 48f, shape.cornerRadiusPx)
    checkEq("shape stroke color", 0xFF3F51B5.toInt(), shape.strokeColor)
    val selector = drawables.resolveDrawable("btn_bg").spec as DrawableSpec.Selector
    val pressed = selector.pick(ViewState(pressed = true)) as DrawableSpec.Shape
    val normal = selector.pick(ViewState()) as DrawableSpec.Shape
    checkEq("selector pressed", 0xFF3F51B5.toInt(), pressed.fillColor)
    checkEq("selector default", 0xFFEEEEEE.toInt(), normal.fillColor)
    val bitmap = drawables.resolveDrawable("ic_logo").spec as DrawableSpec.BitmapRef
    check("bitmap variant xxhdpi", bitmap.source.contains("xxhdpi"))
    val missing = drawables.resolveDrawable("nope")
    check("missing drawable placeholder", missing.spec is DrawableSpec.Placeholder)
    check("missing drawable diag", missing.diagnostics.isNotEmpty())
    val disabled = drawables.resolveColorStateList("text_color", ViewState(enabled = false))
    checkEq("color state disabled", 0xFF999999.toInt(), (disabled.value as TypedValue.Color).argb)
    val enabled = drawables.resolveColorStateList("text_color", ViewState(enabled = true))
    checkEq("color state ?attr", 0xFF3F51B5.toInt(), (enabled.value as TypedValue.Color).argb)
    // Vector + unknown drawable degrade.
    val vec = ResourceLinker.linkTrees(
        listOf(
            Triple(
                "app",
                1,
                mapOf(
                    "res/drawable/ic.xml" to
                        """<vector xmlns:android="http://schemas.android.com/apk/res/android" """ +
                        """android:width="24dp" android:height="24dp" android:viewportWidth="24" """ +
                        """android:viewportHeight="24"><path android:pathData="M0,0h24v24H0z" """ +
                        """android:fillColor="#FF000000" /></vector>""",
                    "res/drawable/weird.xml" to
                        """<frobnicate xmlns:android="http://schemas.android.com/apk/res/android" />""",
                ),
            ),
        ),
    )
    val vecDrawables = DrawableResolver(ResourceResolver2(vec.table))
    val vector = vecDrawables.resolveDrawable("ic").spec as DrawableSpec.Vector
    checkEq("vector paths", 1, vector.paths.size)
    checkEq("vector fill", 0xFF000000.toInt(), vector.paths[0].fillColor)
    val weird = vecDrawables.resolveDrawable("weird")
    check("unknown drawable placeholder", weird.spec is DrawableSpec.Placeholder)
    check("unknown drawable diag", weird.diagnostics.any { it.code == ResCodes.UNKNOWN_DRAWABLE })
}

private fun degradationTests() {
    val doc = SpanXml.parse(
        "res/layout/x.xml",
        """<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android">
               <TextVeiw android:text="hi" />
               <com.example.ChartView android:id="@+id/chart" />
               <TextView android:text="ok" />
           </LinearLayout>""",
    )
    val degraded = Degrader.collectDegraded(doc.root!!)
    checkEq("two degraded nodes", 2, degraded.size)
    checkEq("typo suggestion", "TextView", degraded[0].first.suggestion)
    checkEq("custom class label", "ChartView", degraded[1].first.label)
    checkEq("placeholder keeps id", "chart", degraded[1].first.idName)
    check("known tag not degraded", Degrader.degrade(doc.root!!.children[2]) == null)
    check("fq known widget known", KnownTags.isKnown("androidx.constraintlayout.widget.ConstraintLayout"))
    check("fq custom unknown", !KnownTags.isKnown("com.example.ChartView"))
}

private fun ideTests(linked: LinkResult) {
    val layout =
        (
            """
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="match_parent" android:layout_height="match_parent">
                <TextVeiw android:text="@string/titel" />
                <TextView android:id="@+id/label" android:text="Welcome home" android:textSize="16" />
                <TextView android:id="@+id/label" android:text="@string/title" />
                <ImageView android:src="@drawable/ic_logo" />
                <View android:background="?attr/missingAttr" android:layout_width="wrap_content" """ +
                """android:layout_height="wrap_content" />
            </LinearLayout>
            """
            ).trimIndent()
    val values = "<resources>\n</resources>\n"
    val checks = XmlIdeChecks(
        table = linked.table,
        theme = ResTheme.fromStyle("Theme.App", linked.table, DeviceConfig()),
        valuesFile = "res/values/strings.xml",
        valuesSource = values,
        documentVersions = mapOf("res/layout/main.xml" to 3L, "res/values/strings.xml" to 1L),
    )
    val diags = checks.check("res/layout/main.xml", layout)
    fun byCode(code: String) = diags.filter { it.code == code }
    check("unknown tag diag", byCode(ResCodes.UNKNOWN_TAG).size == 1)
    check("unresolved string diag", byCode(ResCodes.UNRESOLVED_RESOURCE).any { it.message.contains("titel") })
    check("duplicate id diag", byCode(ResCodes.DUPLICATE_ID).size == 1)
    check("hardcoded text diag", byCode("xml.hardcoded-text").size == 1)
    check("unitless dimen diag", byCode(ResCodes.INVALID_VALUE).size == 1)
    check("missing contentDescription diag", byCode("xml.missing-content-description").size == 1)
    check("unresolved ?attr diag", byCode(ResCodes.UNRESOLVED_THEME_ATTR).size == 1)
    check("every diag has span in file", diags.all { it.span.file == "res/layout/main.xml" && it.span.startLine >= 1 })

    val docs = mapOf(
        "res/layout/main.xml" to (layout to 3L),
        "res/values/strings.xml" to (values to 1L),
    )
    fun applyFix(diagCode: String, titlePart: String): Map<String, String> {
        val diag = byCode(diagCode).first()
        val fix = diag.quickFixes.filterIsInstance<QuickFixAction.ApplyEdit>()
            .first { titlePart in it.title }
        val outcome = WorkspaceEditApplier.apply(fix.edit, docs)
        check("fix applies: ${fix.title}", outcome is EditOutcome.Applied)
        return (outcome as EditOutcome.Applied).newContents
    }
    // Rename typo tag: start tag only here (self-closing), value preserved.
    val renamed = applyFix(ResCodes.UNKNOWN_TAG, "TextView")["res/layout/main.xml"]!!
    check("rename fix rewrites tag", "<TextView" in renamed && "TextVeiw" !in renamed)
    // Did-you-mean resource fix.
    val fixedRef = applyFix(ResCodes.UNRESOLVED_RESOURCE, "@string/title")["res/layout/main.xml"]!!
    check("did-you-mean fix", "@string/title" in fixedRef && "titel" !in fixedRef)
    // Create missing string in values file.
    val created = applyFix(ResCodes.UNRESOLVED_RESOURCE, "Create string")["res/values/strings.xml"]!!
    check("create-entry fix", """<string name="titel">""" in created)
    // Duplicate id rename.
    val deduped = applyFix(ResCodes.DUPLICATE_ID, "label_2")["res/layout/main.xml"]!!
    check("duplicate id fix", "@+id/label_2" in deduped)
    // Extract hardcoded string: multi-file atomic edit.
    val extracted = applyFix("xml.hardcoded-text", "Extract")
    check("extract rewrites layout", "@string/welcome_home" in extracted["res/layout/main.xml"]!!)
    check(
        "extract adds entry",
        """<string name="welcome_home">Welcome home</string>""" in extracted["res/values/strings.xml"]!!,
    )
    // Unit fix.
    val unit = applyFix(ResCodes.INVALID_VALUE, "16sp")["res/layout/main.xml"]!!
    check("unit fix", """android:textSize="16sp"""" in unit)
    // Content description insert keeps XML parseable.
    val a11y = applyFix("xml.missing-content-description", "contentDescription")["res/layout/main.xml"]!!
    check("a11y fix parseable", SpanXml.parse("x", a11y).root != null && "contentDescription" in a11y)
    // Stale version refused.
    val staleDocs = mapOf("res/layout/main.xml" to (layout to 99L), "res/values/strings.xml" to (values to 1L))
    val anyFix = byCode(ResCodes.DUPLICATE_ID).first().quickFixes
        .filterIsInstance<QuickFixAction.ApplyEdit>().first()
    check("stale fix refused", WorkspaceEditApplier.apply(anyFix.edit, staleDocs) is EditOutcome.Refused)

    // Store: dedupe, suppression, summary, JSON.
    val store = DiagnosticStore()
    store.reportAll(diags)
    store.reportAll(diags)
    checkEq("store dedupes", diags.size, store.all().size)
    check("store summary", store.summary().contains("error"))
    val json = DiagnosticJson.render(diags)
    check("json renders codes", "\"code\":\"xml.unknown-tag\"" in json)
    val suppressedSource = "<!-- anything:suppress-file xml.unknown-tag -->\n" + layout
    val store2 = DiagnosticStore()
    store2.reportAll(XmlIdeChecks(linked.table).check("res/layout/main.xml", suppressedSource))
    val dropped = store2.applySuppressions(mapOf("res/layout/main.xml" to suppressedSource))
    check("suppression drops unknown-tag", dropped >= 1 && store2.all().none { it.code == ResCodes.UNKNOWN_TAG })
    check("severity filter", store.filtered(IdeSeverity.ERROR).all { it.isError })
}

private fun mappingTests() {
    val file = "res/layout/main.xml"
    val source = "<LinearLayout>\n    <TextView android:text=\"hi\" />\n</LinearLayout>"
    val textSpan = IdeSpan.of(file, source, source.indexOf("<TextView"), source.indexOf("/>") + 2)
    val rootSpan = IdeSpan.of(file, source, 0, source.length)
    val includeSpan = IdeSpan.of("res/layout/host.xml", "<include layout=\"@layout/main\" />", 0, 10)
    val root = SourceMapBuilder().build(
        kind = "LinearLayout",
        bounds = PreviewBounds(0.0, 0.0, 360.0, 640.0),
        span = rootSpan,
        children = listOf(
            MappedNode("", "TextView", PreviewBounds(16.0, 16.0, 200.0, 24.0), textSpan),
            MappedNode(
                "",
                "ChartView",
                PreviewBounds(16.0, 56.0, 328.0, 200.0),
                textSpan,
                degraded = true,
                label = "ChartView",
            ),
            MappedNode("", "Row", PreviewBounds(0.0, 300.0, 360.0, 48.0), textSpan, includeChain = listOf(includeSpan)),
        ),
    )
    val map = SourceMap(root, mapOf(file to 1L), renderId = 7)
    val hit = map.hitTest(20.0, 20.0)
    checkEq("hit deepest", "TextView", hit?.node?.kind)
    checkEq("hit breadcrumb", listOf("LinearLayout", "TextView"), hit?.breadcrumb)
    checkEq("hit selection file", file, hit?.selection?.file)
    checkEq("hit degraded placeholder", "ChartView", map.hitTest(100.0, 100.0)?.node?.kind)
    check("degraded listed", map.degradedNodes().size == 1)
    checkEq("hit stack deepest first", "TextView", map.hitStack(20.0, 20.0).first().node.kind)
    checkEq("parent target", "LinearLayout", map.parentTarget(hit!!.node.nodeId)?.node?.kind)
    check("miss outside", map.hitTest(999.0, 999.0) == null)
    val viaInclude = map.hitTest(10.0, 320.0)
    checkEq("include chain carried", listOf(includeSpan), viaInclude?.viaIncludes)
    // Source -> preview.
    val atCaret = map.nodesAtSource(file, source.indexOf("android:text"))
    checkEq("caret maps to innermost", "TextView", atCaret.first().kind)
    // Staleness + span shifting after an edit before the node.
    check("stale detection", map.isStaleFor(mapOf(file to 2L)))
    val edited = "XX" + source
    val shifted = map.shiftedBy(file, 0, 0, 2, edited, newVersion = 2L)
    checkEq("shifted span offset", textSpan.startOffset + 2, shifted.node("0/0")?.span?.startOffset)
    check("shifted not stale", !shifted.isStaleFor(mapOf(file to 2L)))
}

public fun main() {
    qualifierTests()
    val linked = linkedApp()
    linkerTests(linked)
    drawableTests(linked)
    degradationTests()
    ideTests(linked)
    mappingTests()
    println("Lane2XmlDiagTest: $checks checks, $failures failures")
    if (failures > 0) kotlin.system.exitProcess(1)
}
