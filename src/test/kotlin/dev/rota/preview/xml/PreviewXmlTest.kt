package dev.rota.preview.xml

import kotlin.math.abs

/**
 * Self-contained test runner: `main` executes every check and exits non-zero
 * (via a thrown AssertionError) on the first failure. No test framework, in
 * keeping with the module's zero-dependency rule.
 *
 * Run:
 *   kotlinc src/main/.../xml (all Kotlin files) \
 *           src/test/.../xml (all Kotlin files) \
 *           -include-runtime -d preview-xml-test.jar
 *   java -jar preview-xml-test.jar
 */

private var checks = 0

private fun check(condition: Boolean, message: String) {
    checks++
    if (!condition) throw AssertionError("check #$checks failed: $message")
}

private fun <T> checkEq(expected: T, actual: T, message: String) {
    checks++
    if (expected != actual) {
        throw AssertionError("check #$checks failed: $message\n  expected: $expected\n  actual:   $actual")
    }
}

private fun checkNear(expected: Float, actual: Float, message: String, tolerance: Float = 0.6f) {
    checks++
    if (abs(expected - actual) > tolerance) {
        throw AssertionError("check #$checks failed: $message\n  expected: $expected\n  actual:   $actual")
    }
}

private const val NS =
    """xmlns:android="http://schemas.android.com/apk/res/android" """ +
        """xmlns:app="http://schemas.android.com/apk/res-auto" """ +
        """xmlns:tools="http://schemas.android.com/tools""""

private fun testXmlParser() {
    val doc = XmlParser.parse(
        """
        <?xml version="1.0" encoding="utf-8"?>
        <!-- a comment -->
        <LinearLayout $NS android:id="@+id/root" android:orientation='vertical'>
            <TextView android:text="a &amp; b &lt;c&gt; &#65;&#x42;" />
            <TextView android:text="x"><![CDATA[raw <not-a-tag> & stuff]]></TextView>
            <?pi ignored?>
        </LinearLayout>
        """.trimIndent(),
    ).valueOrThrow()
    checkEq("utf-8", doc.encoding, "encoding parsed")
    checkEq("LinearLayout", doc.root.localName, "root tag")
    checkEq(2, doc.root.children.size, "two children")
    checkEq("a & b <c> AB", doc.root.children[0].attributeValue("text"), "entities decoded")
    checkEq("raw <not-a-tag> & stuff", doc.root.children[1].text, "CDATA kept raw")
    checkEq("vertical", doc.root.attributeValue("orientation"), "single-quoted attr")
    check(doc.root.namespaceDeclarations.containsKey("android"), "xmlns recorded")
    check(doc.root.span.line >= 3, "span tracks line")

    val mismatched = XmlParser.parse("<A><B></A>")
    check(mismatched is PreviewResult.Failure, "mismatched tags fail")
    checkEq(
        DiagnosticCode.XML_MISMATCHED_TAG,
        (mismatched as PreviewResult.Failure).diagnostics.single().code,
        "mismatch code",
    )
    check(XmlParser.parse("") is PreviewResult.Failure, "empty document fails")
    check(XmlParser.parse("<A b=\"1\" b=\"2\"/>") is PreviewResult.Failure, "duplicate attr fails")
    check(XmlParser.parse("<A>&bogus;</A>") is PreviewResult.Failure, "bad entity fails")
    check(XmlParser.parse("<A>") is PreviewResult.Failure, "unclosed fails")
    check(XmlParser.parse("<A/><B/>") is PreviewResult.Failure, "two roots fail")
}

private fun testValues() {
    checkEq(Dimension.Dp(16f), Dimension.parse("16dp"), "dp")
    checkEq(Dimension.Sp(14f), Dimension.parse("14sp"), "sp")
    checkEq(Dimension.MatchParent, Dimension.parse("fill_parent"), "fill_parent alias")
    checkEq(Dimension.Percent(0.5f), Dimension.parse("50%"), "percent")
    checkEq(null, Dimension.parse("banana"), "invalid dimension")
    checkEq("#FFFF0000", ColorValue.parse("#F00")!!.toHexString(), "short hex expands")
    checkEq("#80FF0000", ColorValue.parse("#80FF0000")!!.toHexString(), "argb hex")
    checkEq(ColorValue.WHITE, ColorValue.parse("white"), "named color")
    checkEq(null, ColorValue.parse("#12"), "invalid color")
    val gravity = Gravity.parse("center|bottom")!!
    checkEq(HorizontalAlignment.CENTER, gravity.horizontal, "gravity horizontal")
    checkEq(VerticalAlignment.BOTTOM, gravity.vertical, "gravity vertical")
    checkEq(null, Gravity.parse("sideways"), "invalid gravity")
    val ref = ResourceRef.parse("@+id/title")!!
    check(ref.create && ref.type == ResourceType.ID && ref.name == "title", "@+id ref")
    check(ResourceRef.parse("?attr/colorPrimary")!!.themeAttribute, "?attr ref")
    check(ResourceRef.parse("@android:string/ok")!!.platform, "platform ref")
    checkEq(null, ResourceRef.parse("literal"), "literal is not a ref")
}

private fun testResourcesAndTheme() {
    val table = ResourceTable.fromValuesXml(
        """
        <resources>
            <string name="title">Hola &amp; chau</string>
            <string name="alias">@string/title</string>
            <color name="brand">#FF3F51B5</color>
            <color name="brand_alias">@color/brand</color>
            <dimen name="pad">16dp</dimen>
            <bool name="flag">true</bool>
            <integer name="count">3</integer>
            <style name="Title" parent="Base">
                <item name="android:textSize">20sp</item>
            </style>
            <style name="Base">
                <item name="textColor">@color/brand</item>
                <item name="textSize">14sp</item>
            </style>
            <string-array name="items"><item>one</item><item>two</item></string-array>
        </resources>
        """.trimIndent(),
    ).valueOrThrow()
    checkEq("Hola & chau", table.strings["title"], "values string")
    checkEq(listOf("one", "two"), table.stringArrays["items"], "string array")

    val bag = DiagnosticBag()
    val resolver = ResourceResolver(table, Themes.Light, bag)
    checkEq("Hola & chau", resolver.resolveString("@string/alias"), "string chain")
    checkEq("#FF3F51B5", resolver.resolveColor("@color/brand_alias")!!.toHexString(), "color chain")
    checkEq(Dimension.Dp(16f), resolver.resolveDimension("@dimen/pad"), "dimen ref")
    checkEq(true, resolver.resolveBool("@bool/flag"), "bool ref")
    checkEq(3, resolver.resolveInt("@integer/count"), "integer ref")
    checkEq("OK", resolver.resolveString("@android:string/ok"), "platform string")
    check(resolver.resolveColor("?attr/colorPrimary") != null, "theme attr color")
    checkEq(null, resolver.resolveString("@string/missing"), "missing string is null")
    check(bag.snapshot().any { it.code == DiagnosticCode.UNRESOLVED_RESOURCE }, "missing diagnosed")

    val cyclic = resourceTable {
        string("a", "@string/b")
        string("b", "@string/a")
    }
    val cycleBag = DiagnosticBag()
    checkEq(
        null,
        ResourceResolver(cyclic, Themes.Light, cycleBag).resolveString("@string/a"),
        "cycle resolves to null",
    )
    check(cycleBag.snapshot().any { it.code == DiagnosticCode.RESOURCE_CYCLE }, "cycle diagnosed")

    val overlay = table.overlay(resourceTable { string("title", "Overridden") })
    checkEq("Overridden", overlay.strings["title"], "overlay wins")
}

private fun testLinearLayout() {
    val preview = preview {
        viewport(360, 640)
        resources {
            string("title", "Hola mundo")
            color("brand", "#FF112233")
            dimen("pad", "16dp")
        }
        xml(
            """
            <LinearLayout $NS
                android:id="@+id/root"
                android:layout_width="match_parent"
                android:layout_height="match_parent"
                android:orientation="vertical"
                android:padding="@dimen/pad"
                android:background="@color/brand">
                <TextView android:id="@+id/title"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="@string/title"
                    android:textSize="20sp"
                    android:textStyle="bold" />
                <View android:id="@+id/spacer"
                    android:layout_width="match_parent"
                    android:layout_height="0dp"
                    android:layout_weight="1" />
                <Button android:id="@+id/cta"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:text="Continuar" />
            </LinearLayout>
            """.trimIndent(),
        )
    }.valueOrThrow()

    val root = preview.root as LinearNode
    checkEq(Orientation.VERTICAL, root.orientation, "orientation")
    checkEq(Insets.all(16f), root.common.padding, "padding from dimen")
    checkEq(
        "#FF112233",
        (root.common.background as Background.Color).color.toHexString(),
        "background from color",
    )
    val title = preview.placed.findById("title")!!
    checkNear(16f, title.rect.left, "title x = padding")
    checkNear(16f, title.rect.top, "title y = padding")
    val cta = preview.placed.findById("cta")!!
    checkNear(640f - 16f, cta.rect.bottom, "weighted spacer pushes button to bottom")
    checkNear(360f - 32f, cta.rect.width, "button match_parent minus padding")
    val spacer = preview.placed.findById("spacer")!!
    check(spacer.rect.height > 400f, "spacer absorbs remaining height")
    check(preview.dump().contains("Button id=cta"), "dump mentions button")
    check(preview.toJson().contains("\"id\":\"cta\""), "json mentions button")
}

private fun testFrameGravityAndTools() {
    val preview = previewXml(
        """
        <FrameLayout $NS
            android:layout_width="match_parent"
            android:layout_height="match_parent">
            <TextView android:id="@+id/centered"
                android:layout_width="100dp"
                android:layout_height="40dp"
                android:layout_gravity="center"
                android:text="real"
                tools:text="preview only" />
            <TextView android:id="@+id/gone"
                android:layout_width="50dp"
                android:layout_height="50dp"
                android:visibility="gone"
                android:text="x" />
        </FrameLayout>
        """.trimIndent(),
        viewport = Viewport(360f, 640f),
    ).valueOrThrow()
    val centered = preview.placed.findById("centered")!!
    checkNear((360f - 100f) / 2f, centered.rect.left, "frame center x")
    checkNear((640f - 40f) / 2f, centered.rect.top, "frame center y")
    val node = preview.root.findById("centered") as TextNode
    checkEq("preview only", node.text, "tools:text overrides at design time")
    val gone = preview.placed.findById("gone")!!
    checkNear(0f, gone.rect.width, "gone has zero size")
}

private fun testConstraintLayout() {
    val preview = previewXml(
        """
        <androidx.constraintlayout.widget.ConstraintLayout $NS
            android:layout_width="match_parent"
            android:layout_height="match_parent">
            <TextView android:id="@+id/header"
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:text="Header"
                app:layout_constraintStart_toStartOf="parent"
                app:layout_constraintEnd_toEndOf="parent"
                app:layout_constraintTop_toTopOf="parent"
                android:layout_margin="16dp" />
            <Button android:id="@+id/ok"
                android:layout_width="120dp"
                android:layout_height="48dp"
                android:text="OK"
                app:layout_constraintStart_toStartOf="parent"
                app:layout_constraintEnd_toEndOf="parent"
                app:layout_constraintTop_toBottomOf="@id/header"
                app:layout_constraintHorizontal_bias="0.25"
                android:layout_marginTop="24dp" />
            <View android:id="@+id/box"
                android:layout_width="0dp"
                android:layout_height="0dp"
                app:layout_constraintDimensionRatio="1:1"
                app:layout_constraintStart_toStartOf="parent"
                app:layout_constraintEnd_toEndOf="parent"
                app:layout_constraintTop_toBottomOf="@id/ok"
                android:layout_marginTop="16dp" />
        </androidx.constraintlayout.widget.ConstraintLayout>
        """.trimIndent(),
        viewport = Viewport(360f, 640f),
    ).valueOrThrow()

    check(preview.root is ConstraintNode, "fqcn ConstraintLayout recognized")
    val header = preview.placed.findById("header")!!
    checkNear(16f, header.rect.left, "header margin start")
    checkNear(360f - 32f, header.rect.width, "0dp fills between anchors")
    val ok = preview.placed.findById("ok")!!
    checkNear((360f - 120f) * 0.25f, ok.rect.left, "bias positions button")
    checkNear(header.rect.bottom + 24f, ok.rect.top, "below header plus margin")
    val box = preview.placed.findById("box")!!
    check(box.rect.width > 0f && abs(box.rect.width - box.rect.height) < 1f, "ratio 1:1 (or degenerate)")
}

private fun testConstraintChain() {
    val preview = previewXml(
        """
        <ConstraintLayout $NS
            android:layout_width="match_parent"
            android:layout_height="match_parent">
            <Button android:id="@+id/a"
                android:layout_width="60dp" android:layout_height="48dp" android:text="A"
                app:layout_constraintStart_toStartOf="parent"
                app:layout_constraintEnd_toStartOf="@id/b"
                app:layout_constraintTop_toTopOf="parent"
                app:layout_constraintHorizontal_chainStyle="spread" />
            <Button android:id="@+id/b"
                android:layout_width="60dp" android:layout_height="48dp" android:text="B"
                app:layout_constraintStart_toEndOf="@id/a"
                app:layout_constraintEnd_toStartOf="@id/c"
                app:layout_constraintTop_toTopOf="parent" />
            <Button android:id="@+id/c"
                android:layout_width="60dp" android:layout_height="48dp" android:text="C"
                app:layout_constraintStart_toEndOf="@id/b"
                app:layout_constraintEnd_toEndOf="parent"
                app:layout_constraintTop_toTopOf="parent" />
        </ConstraintLayout>
        """.trimIndent(),
        viewport = Viewport(360f, 640f),
    ).valueOrThrow()
    val a = preview.placed.findById("a")!!.rect
    val b = preview.placed.findById("b")!!.rect
    val c = preview.placed.findById("c")!!.rect
    // Spread: free = 360 - 180 = 180, four gaps of 45.
    checkNear(45f, a.left, "chain spread first gap")
    checkNear(150f, b.left, "chain spread middle")
    checkNear(255f, c.left, "chain spread last")
}

private fun testIncludeMergeStyleAndUnknown() {
    val preview = preview {
        resources {
            layout(
                "row",
                """
                <LinearLayout $NS android:layout_width="match_parent"
                    android:layout_height="wrap_content" android:orientation="horizontal">
                    <TextView android:id="@+id/label" android:layout_width="wrap_content"
                        android:layout_height="wrap_content" android:text="Label" />
                </LinearLayout>
                """.trimIndent(),
            )
            style("BigTitle", parent = null) {
                "textSize"("24sp")
                "textStyle"("bold")
            }
        }
        xml(
            """
            <merge $NS>
                <include layout="@layout/row" android:id="@+id/included"
                    android:layout_width="200dp" android:layout_height="wrap_content" />
                <TextView android:id="@+id/styled"
                    android:layout_width="wrap_content" android:layout_height="wrap_content"
                    style="@style/BigTitle" android:text="Styled" />
                <com.example.FancyWidget android:id="@+id/fancy"
                    android:layout_width="match_parent" android:layout_height="80dp"
                    android:layot_width="typo" />
            </merge>
            """.trimIndent(),
        )
    }.valueOrThrow()

    check(preview.root is FrameNode, "merge root becomes frame")
    val included = preview.root.findById("included")
    check(included is LinearNode, "include resolved with overridden id")
    checkEq(Dimension.Dp(200f), included!!.layoutParams.width, "include width override")
    val styled = preview.root.findById("styled") as TextNode
    checkNear(24f, styled.style.textSizeSp, "style textSize applied")
    check(styled.style.bold, "style textStyle applied")
    check(preview.root.findById("fancy") is UnknownNode, "custom view is UnknownNode")
    check(
        preview.diagnostics.any { it.code == DiagnosticCode.UNKNOWN_TAG },
        "unknown tag warned",
    )
    check(
        preview.diagnostics.any { it.code == DiagnosticCode.UNKNOWN_ATTRIBUTE },
        "typo attribute warned",
    )

    val missingInclude = previewXml(
        """<LinearLayout $NS android:layout_width="match_parent"
            android:layout_height="match_parent">
            <include layout="@layout/nope" /></LinearLayout>""",
    )
    check(missingInclude is PreviewResult.Failure, "missing include fails")
}

private fun testDiagnosticsAndTheme() {
    val preview = preview {
        theme(Themes.Dark)
        xml(
            """
            <LinearLayout $NS android:layout_width="match_parent"
                android:layout_height="match_parent" android:orientation="vertical">
                <TextView android:id="@+id/dup" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" android:text="one"
                    android:textColor="?attr/textColorPrimary" />
                <TextView android:id="@+id/dup" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" android:text="two" />
                <CheckBox android:id="@+id/check" android:layout_width="wrap_content"
                    android:layout_height="wrap_content" android:text="Acepto"
                    android:checked="true" />
                <ImageView android:id="@+id/img" android:layout_width="48dp"
                    android:layout_height="48dp" app:srcCompat="@drawable/ic_star"
                    android:scaleType="centerCrop" />
            </LinearLayout>
            """.trimIndent(),
        )
    }.valueOrThrow()
    check(
        preview.diagnostics.any { it.code == DiagnosticCode.DUPLICATE_ID },
        "duplicate id warned",
    )
    val text = preview.root.findById("dup") as TextNode
    checkEq("#FFFFFFFF", text.style.textColor!!.toHexString(), "dark theme text color")
    val checkBox = preview.root.findById("check") as CompoundNode
    check(checkBox.checked && checkBox.kind == CompoundKind.CHECKBOX, "checkbox state")
    val image = preview.root.findById("img") as ImageNode
    checkEq("ic_star", image.source, "srcCompat drawable")
    checkEq(ScaleType.CENTER_CROP, image.scaleType, "scaleType")

    val badConstraint = previewXml(
        """
        <ConstraintLayout $NS android:layout_width="match_parent"
            android:layout_height="match_parent">
            <TextView android:id="@+id/a" android:layout_width="wrap_content"
                android:layout_height="wrap_content" android:text="a"
                app:layout_constraintStart_toStartOf="@id/ghost"
                app:layout_constraintTop_toTopOf="parent" />
        </ConstraintLayout>
        """.trimIndent(),
    ).valueOrThrow()
    check(
        badConstraint.diagnostics.any { it.code == DiagnosticCode.UNRESOLVED_CONSTRAINT_TARGET },
        "dangling constraint target warned",
    )
}

private fun testHorizontalWeightsAndTextWrap() {
    val preview = previewXml(
        """
        <LinearLayout $NS android:layout_width="match_parent"
            android:layout_height="match_parent" android:orientation="horizontal">
            <TextView android:id="@+id/left" android:layout_width="0dp"
                android:layout_height="wrap_content" android:layout_weight="1"
                android:text="izquierda" />
            <TextView android:id="@+id/right" android:layout_width="0dp"
                android:layout_height="wrap_content" android:layout_weight="2"
                android:text="derecha" />
        </LinearLayout>
        """.trimIndent(),
        viewport = Viewport(300f, 100f),
    ).valueOrThrow()
    checkNear(100f, preview.placed.findById("left")!!.rect.width, "weight 1 of 3")
    checkNear(200f, preview.placed.findById("right")!!.rect.width, "weight 2 of 3")

    val wrapped = previewXml(
        """
        <TextView $NS android:id="@+id/body" android:layout_width="100dp"
            android:layout_height="wrap_content" android:textSize="10sp"
            android:text="uno dos tres cuatro cinco seis siete ocho" />
        """.trimIndent(),
        viewport = Viewport(360f, 640f),
    ).valueOrThrow()
    val body = wrapped.placed.findById("body")!!
    check(
        body.rect.height > TextMeasurer.lineHeightDp(TextStyleProps(textSizeSp = 10f)) * 1.5f,
        "long text wraps to multiple lines",
    )
}

public fun main() {
    testXmlParser()
    testValues()
    testResourcesAndTheme()
    testLinearLayout()
    testFrameGravityAndTools()
    testConstraintLayout()
    testConstraintChain()
    testIncludeMergeStyleAndUnknown()
    testDiagnosticsAndTheme()
    testHorizontalWeightsAndTextWrap()
    println("preview-xml: all $checks checks passed")
}
