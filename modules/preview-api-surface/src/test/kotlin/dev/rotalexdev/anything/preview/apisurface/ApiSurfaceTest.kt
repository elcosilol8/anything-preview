package dev.rotalexdev.anything.preview.apisurface

import dev.rotalexdev.anything.preview.apisurface.adapters.AndroidXmlAdapter
import dev.rotalexdev.anything.preview.apisurface.adapters.ComposeAdapter
import dev.rotalexdev.anything.preview.apisurface.adapters.HtmlCssAdapter
import dev.rotalexdev.anything.preview.apisurface.extract.ArtifactExtractor
import dev.rotalexdev.anything.preview.apisurface.extract.AttrsXmlExtractor
import dev.rotalexdev.anything.preview.apisurface.extract.ClassFileExtractor
import dev.rotalexdev.anything.preview.apisurface.extract.CssHtmlExtractor
import dev.rotalexdev.anything.preview.apisurface.extract.JavaSourceExtractor
import dev.rotalexdev.anything.preview.apisurface.extract.KotlinSourceExtractor
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Standalone test runner (kotlinc + JRE, no test framework dependency):
 * synthetic source / sources-jar / binary-jar / attrs.xml fixtures are
 * built in-test, exactly like a real library artifact would arrive.
 */
private var checks = 0
private var failures = 0

private fun check(name: String, condition: Boolean, detail: String = "") {
    checks++
    if (!condition) {
        failures++
        println("FAIL: $name ${if (detail.isEmpty()) "" else "($detail)"}")
    }
}

private fun <T> checkEq(name: String, expected: T, actual: T) =
    check(name, expected == actual, "expected=$expected actual=$actual")

private const val COMPOSE_SOURCE = """
package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A button. */
@Composable
public fun Button(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit = {},
) { }

@Composable
public fun Column(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) { }

public fun Modifier.padding(all: Int): Modifier = this

public fun Modifier.background(color: Long, shape: String = "rect"): Modifier = this

@Deprecated("Use Button", ReplaceWith("Button(text)"), level = DeprecationLevel.WARNING)
@Composable
public fun OldButton(text: String) { }

private fun helper(): Int = 42

public data class CardStyle(val elevation: Int = 2, val rounded: Boolean = true)

public enum class Alignment { Start, Center, End }

public object Icons { public val Star: String = "star" }

public typealias ClickHandler = () -> Unit

public interface Shape { public fun outline(): String }
"""

private const val JAVA_SOURCE = """
package com.example.widget;

import android.view.View;
import android.content.Context;

public class FancyButton extends View {
    public static final int MAX_LINES = 3;
    private int secret;

    public FancyButton(Context context) { super(context); }

    public void setText(CharSequence text) { }
    public CharSequence getText() { return null; }

    @Deprecated
    public void setOldMode(boolean on) { }
}

class PackagePrivate { }
"""

private const val ATTRS_XML = """
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <attr name="fancyColor" format="color|reference" />
    <declare-styleable name="FancyButton">
        <attr name="fancyColor" />
        <attr name="fancyMode">
            <enum name="flat" value="0" />
            <enum name="raised" value="1" />
        </attr>
        <attr name="android:text" />
        <attr name="cornerRadius" format="dimension" />
    </declare-styleable>
</resources>
"""

private fun zipOf(entries: Map<String, ByteArray>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        for ((path, data) in entries) {
            zip.putNextEntry(ZipEntry(path))
            zip.write(data)
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

/** Minimal hand-built .class: public class com.example.BinaryButton extends
 *  android.view.View, with @Composable method `Render(Modifier)` and a
 *  deprecated field. Built byte by byte: no compiler needed in-test. */
private fun syntheticClassFile(): ByteArray {
    val cp = ArrayList<ByteArray>()
    val index = HashMap<String, Int>()
    fun utf8(value: String): Int = index.getOrPut("u:$value") {
        val bytes = value.toByteArray(Charsets.UTF_8)
        cp += byteArrayOf(1, (bytes.size shr 8).toByte(), bytes.size.toByte()) + bytes
        cp.size
    }
    fun clazz(name: String): Int = index.getOrPut("c:$name") {
        val nameIndex = utf8(name)
        cp += byteArrayOf(7, (nameIndex shr 8).toByte(), nameIndex.toByte())
        cp.size
    }
    // Reserve all constant-pool entries first (indices are positional).
    val thisClass = clazz("com/example/BinaryButton")
    val superClass = clazz("android/view/View")
    val renderName = utf8("Render")
    val renderDesc = utf8("(Landroidx/compose/ui/Modifier;I)V")
    val composableDesc = utf8("Landroidx/compose/runtime/Composable;")
    val rvaName = utf8("RuntimeVisibleAnnotations")
    val deprecatedName = utf8("Deprecated")
    val fieldName = utf8("oldFlag")
    val fieldDesc = utf8("Z")
    val metadataDesc = utf8("Lkotlin/Metadata;")
    val ctorName = utf8("<init>")
    val ctorDesc = utf8("(Landroid/content/Context;)V")

    fun u2(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
    fun u4(v: Int) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
    fun annotationAttr(descIndex: Int): ByteArray {
        // RuntimeVisibleAnnotations: count=1, type, pairs=0
        val body = u2(1) + u2(descIndex) + u2(0)
        return u2(rvaName) + u4(body.size) + body
    }

    var bytes = byteArrayOf(0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte())
    bytes += u2(0) + u2(61) // Java 17
    bytes += u2(cp.size + 1)
    for (entry in cp) bytes += entry
    bytes += u2(0x0021) // public final? public|super
    bytes += u2(thisClass) + u2(superClass)
    bytes += u2(0) // interfaces
    // fields: public boolean oldFlag, Deprecated
    bytes += u2(1)
    bytes += u2(0x0001) + u2(fieldName) + u2(fieldDesc)
    bytes += u2(1) + u2(deprecatedName) + u4(0)
    // methods: ctor + Render
    bytes += u2(2)
    bytes += u2(0x0001) + u2(ctorName) + u2(ctorDesc) + u2(0)
    bytes += u2(0x0009) + u2(renderName) + u2(renderDesc) // public static
    bytes += u2(1) + annotationAttr(composableDesc)
    // class attributes: @Metadata
    bytes += u2(1) + annotationAttr(metadataDesc)
    return bytes
}

public fun main() {
    // ---------- Kotlin source extraction ----------
    val decls = KotlinSourceExtractor.extract(COMPOSE_SOURCE, "Ui.kt")
    val byName = decls.groupBy { it.name }
    val button = byName.getValue("Button").single()
    checkEq("button kind", DeclKind.FUNCTION, button.kind)
    checkEq("button namespace", "com.example.ui", button.namespace)
    check("button composable", button.hasAnnotation("Composable"))
    checkEq("button params", listOf("text", "modifier", "enabled", "onClick"), button.params.map { it.name })
    checkEq("button default", "true", button.params[2].defaultValue)
    check("button required text", button.params[0].defaultValue == null)
    check("button content slot", button.params.last().isContentSlot)
    checkEq("button doc", "A button.", button.doc)
    val padding = byName.getValue("padding").single()
    checkEq("modifier receiver", "Modifier", padding.receiver)
    checkEq("modifier return", "Modifier", padding.returnType.raw)
    val old = byName.getValue("OldButton").single()
    check("deprecated parsed", old.isDeprecated)
    checkEq("deprecation message", "Use Button", old.deprecation?.message)
    checkEq("deprecation replace", "Button(text)", old.deprecation?.replaceWith)
    checkEq("deprecation level", "WARNING", old.deprecation?.level)
    checkEq("private kept but flagged", Visibility.PRIVATE, byName.getValue("helper").single().visibility)
    val cardStyle = byName.getValue("CardStyle").single()
    checkEq("data class ctor params", listOf("elevation", "rounded"), cardStyle.params.map { it.name })
    check("ctor property params", cardStyle.params.all { it.isProperty })
    checkEq(
        "enum entries",
        listOf("Start", "Center", "End"),
        decls.filter { it.kind == DeclKind.ENUM_ENTRY }.map { it.name },
    )
    checkEq("nested property owner", "com.example.ui.Icons", byName.getValue("Star").single().owner)
    checkEq("typealias", DeclKind.TYPEALIAS, byName.getValue("ClickHandler").single().kind)
    checkEq("interface member owner", "com.example.ui.Shape", byName.getValue("outline").single().owner)

    // ---------- Java source extraction ----------
    val javaDecls = JavaSourceExtractor.extract(JAVA_SOURCE, "FancyButton.java")
    val fancy = javaDecls.single { it.name == "FancyButton" && it.kind == DeclKind.CLASS }
    checkEq("java supertype", listOf("View"), fancy.supertypes.map { it.raw })
    val setText = javaDecls.single { it.name == "setText" }
    checkEq("java method param", "CharSequence", setText.params.single().type.raw)
    checkEq("java param name", "text", setText.params.single().name)
    check("java deprecated", javaDecls.single { it.name == "setOldMode" }.isDeprecated)
    checkEq("java field", DeclKind.FIELD, javaDecls.single { it.name == "MAX_LINES" }.kind)
    checkEq(
        "java ctor",
        DeclKind.CONSTRUCTOR,
        javaDecls.single { it.kind == DeclKind.CONSTRUCTOR }.kind,
    )
    checkEq(
        "package-private flagged",
        Visibility.INTERNAL,
        javaDecls.single { it.name == "PackagePrivate" }.visibility,
    )

    // ---------- attrs.xml extraction ----------
    val attrs = AttrsXmlExtractor.extract(ATTRS_XML, "res/values/attrs.xml")
    val fancyColor = attrs.attributes.single { it.name == "fancyColor" }
    checkEq("attr formats merged", setOf(AttrFormat.COLOR, AttrFormat.REFERENCE), fancyColor.formats)
    checkEq("attr owner", setOf("FancyButton"), fancyColor.owners)
    val mode = attrs.attributes.single { it.name == "fancyMode" }
    checkEq("enum values", listOf("flat", "raised"), mode.enumValues)
    check("enum format", AttrFormat.ENUM in mode.formats)
    checkEq("styleable component", listOf("FancyButton"), attrs.styleables.map { it.name })
    checkEq(
        "dimension format",
        setOf(AttrFormat.DIMENSION),
        attrs.attributes.single { it.name == "cornerRadius" }.formats,
    )

    // ---------- class file extraction ----------
    val classResult = ClassFileExtractor.extract(syntheticClassFile(), "com/example/BinaryButton.class")
    check("kotlin class detected", classResult.isKotlinClass)
    val binaryButton = classResult.declarations.single { it.name == "BinaryButton" && it.kind == DeclKind.CLASS }
    checkEq("class supertype", listOf("android.view.View"), binaryButton.supertypes.map { it.raw })
    val render = classResult.declarations.single { it.name == "Render" }
    check("binary composable annotation", render.hasAnnotation("Composable"))
    checkEq(
        "descriptor params",
        listOf("androidx.compose.ui.Modifier", "Int"),
        render.params.map { it.type.raw },
    )
    check(
        "binary deprecated field",
        classResult.declarations.single { it.name == "oldFlag" }.isDeprecated,
    )
    checkEq(
        "descriptor parse",
        listOf("java.lang.String", "Int[]"),
        ClassFileExtractor.parseMethodDescriptor("(Ljava/lang/String;[I)V").first.map { it.raw },
    )
    val garbage = ClassFileExtractor.extract(byteArrayOf(1, 2, 3), "Bad.class")
    check("garbage class degrades", garbage.declarations.isEmpty() && garbage.error != null)

    // ---------- sources jar + binary jar merge ----------
    val sourcesJar = zipOf(
        mapOf(
            "com/example/ui/Ui.kt" to COMPOSE_SOURCE.toByteArray(),
            "com/example/widget/FancyButton.java" to JAVA_SOURCE.toByteArray(),
            "res/values/attrs.xml" to ATTRS_XML.toByteArray(),
            "META-INF/MANIFEST.MF" to "Manifest-Version: 1.0".toByteArray(),
        ),
    )
    val surface = ArtifactExtractor.extractArchive(sourcesJar, "example-ui", "1.2.3")
    check("jar hash present", surface.artifact.hash.length == 64)
    check("jar has button", surface.named("Button").isNotEmpty())
    check("jar has attrs", surface.attributes.isNotEmpty())
    check("jar no issues", surface.issues.isEmpty(), surface.issues.toString())

    val binaryJar = zipOf(
        mapOf(
            "com/example/BinaryButton.class" to syntheticClassFile(),
        ),
    )
    val binarySurface = ArtifactExtractor.extractArchive(binaryJar, "example-binary", "1.0")
    check(
        "binary-only issue declared",
        binarySurface.issues.any { it.code == "api-surface.binary-only" },
    )

    // Mixed jar: sources must win over binary for the same id.
    val mixed = ArtifactExtractor.extractArchive(
        zipOf(
            mapOf(
                "com/example/BinaryButton.class" to syntheticClassFile(),
                "com/example/ui/Ui.kt" to COMPOSE_SOURCE.toByteArray(),
            ),
        ),
        "mixed",
        "1.0",
    )
    check("mixed jar keeps both", mixed.named("BinaryButton").isNotEmpty() && mixed.named("Button").isNotEmpty())

    // ---------- derivation: Compose ----------
    val composeRegistry = Derivation.deriveRegistry(
        surface,
        ComposeAdapter(handlers = mapOf("Button" to "compose:button", "padding" to "compose:padding")),
    )
    checkEq(
        "compose button role",
        ApiRole.COMPONENT,
        composeRegistry.named("Button").firstOrNull()?.role,
    )
    checkEq(
        "compose column container",
        ApiRole.CONTAINER,
        composeRegistry.named("Column").firstOrNull()?.role,
    )
    checkEq(
        "compose padding modifier",
        ApiRole.MODIFIER,
        composeRegistry.named("padding").firstOrNull()?.role,
    )
    checkEq(
        "compose button supported",
        SupportStatus.SUPPORTED,
        composeRegistry.named("Button").firstOrNull()?.support?.status,
    )
    checkEq(
        "compose background unsupported",
        SupportStatus.UNSUPPORTED,
        composeRegistry.named("background").firstOrNull()?.support?.status,
    )
    checkEq(
        "deprecated uncounted",
        SupportStatus.DEPRECATED,
        composeRegistry.named("OldButton").firstOrNull()?.support?.status,
    )
    check("private excluded", composeRegistry.named("helper").isEmpty())
    val denominator = Derivation.deriveDenominator(composeRegistry)
    checkEq("denominator kind", "HARVESTED", denominator.kind)
    check(
        "denominator source has version+hash",
        denominator.source.contains("1.2.3") && denominator.source.contains("sha256:"),
    )
    check("coverage ratio sane", denominator.ratio in 0.0..1.0 && denominator.covered == 2)

    val diagnostics = composeRegistry.diagnoseUsed(listOf("Button", "background", "OldButton", "Nope"))
    checkEq(
        "diagnostic codes",
        listOf("compose.unsupported-api", "compose.deprecated-api", "compose.unknown-api"),
        diagnostics.map { it.code },
    )

    // ---------- derivation: Android XML ----------
    val xmlRegistry = Derivation.deriveRegistry(
        surface,
        AndroidXmlAdapter(handlers = mapOf("FancyButton" to "xml:fancy", "fancyColor" to "xml:color")),
    )
    check(
        "xml widget component",
        xmlRegistry.named("FancyButton").any { it.role == ApiRole.COMPONENT },
    )
    checkEq(
        "xml setter property",
        ApiRole.PROPERTY,
        xmlRegistry.named("setText").firstOrNull()?.role,
    )
    checkEq(
        "xml attr supported",
        SupportStatus.SUPPORTED,
        xmlRegistry.named("fancyColor").firstOrNull()?.support?.status,
    )
    checkEq(
        "xml attr unsupported counts",
        SupportStatus.UNSUPPORTED,
        xmlRegistry.named("cornerRadius").firstOrNull()?.support?.status,
    )

    // ---------- derivation: HTML/CSS (same machinery) ----------
    val (cssDecls, cssAttrs) = CssHtmlExtractor.extractCss(
        ":root { --brand: #3366ff; } .card { display: flex; padding: 16px; opacity: 0.5; }",
        "theme.css",
    )
    val (htmlDecls, htmlAttrs) = CssHtmlExtractor.extractHtml(
        """<div class="card"><button disabled>Ok</button></div>""",
        "index.html",
    )
    val webSurface = ApiSurface(ArtifactRef("web", "1"), cssDecls + htmlDecls, cssAttrs + htmlAttrs)
    val webRegistry = Derivation.deriveRegistry(
        webSurface,
        HtmlCssAdapter(handlers = mapOf("div" to "html:div", "display" to "css:display")),
    )
    checkEq("html container", ApiRole.CONTAINER, webRegistry.named("div").firstOrNull()?.role)
    checkEq("html component", ApiRole.COMPONENT, webRegistry.named("button").firstOrNull()?.role)
    checkEq("css token", ApiRole.TOKEN, webRegistry.named("--brand").firstOrNull()?.role)
    checkEq(
        "css color format",
        setOf(AttrFormat.COLOR),
        cssAttrs.single { it.name == "--brand" }.formats,
    )
    checkEq(
        "css dimension format",
        setOf(AttrFormat.DIMENSION),
        cssAttrs.single { it.name == "padding" }.formats,
    )
    checkEq(
        "html attr owner",
        setOf("button"),
        htmlAttrs.single { it.name == "disabled" }.owners,
    )

    // ---------- surface diff (library upgrade) ----------
    val v2Source = COMPOSE_SOURCE
        .replace("enabled: Boolean = true", "enabled: Boolean = false")
        .replace("public fun Modifier.background", "public fun Modifier.tint")
    val v2 = ApiSurface(
        ArtifactRef("example-ui", "2.0"),
        KotlinSourceExtractor.extract(v2Source, "Ui.kt"),
    )
    val v1 = ApiSurface(ArtifactRef("example-ui", "1.0"), decls)
    val diff = v1.diffTo(v2)
    check("diff added tint", diff.added.any { it.name == "tint" })
    check("diff removed background", diff.removed.any { it.name == "background" })
    check("diff changed default", diff.changed.any { it.second.name == "Button" })

    // ---------- cache + codec roundtrip ----------
    val encoded = SurfaceCodec.encode(surface)
    val decoded = SurfaceCodec.decode(encoded)
    check("codec roundtrip decls", decoded?.declarations?.size == surface.declarations.size)
    checkEq(
        "codec roundtrip button params",
        surface.named("Button").firstOrNull()?.params,
        decoded?.named("Button")?.firstOrNull()?.params,
    )
    checkEq("codec roundtrip attrs", surface.attributes.size, decoded?.attributes?.size)
    check("codec garbage degrades", SurfaceCodec.decode("nope") == null)

    val cacheDir = File(System.getProperty("java.io.tmpdir"), "api-surface-test-${System.nanoTime()}")
    val cache = SurfaceCache(cacheDir)
    val first = cache.extractArchiveCached(sourcesJar, "example-ui", "1.2.3")
    val secondCache = SurfaceCache(cacheDir) // cold memory, warm disk
    val second = secondCache.extractArchiveCached(sourcesJar, "example-ui", "1.2.3")
    checkEq("disk cache roundtrip", first.declarations.size, second.declarations.size)
    check("cache file written", cacheDir.listFiles()?.any { it.name.endsWith(".surface") } == true)
    cacheDir.deleteRecursively()

    // ---------- degrade paths ----------
    val empty = ArtifactExtractor.extractArchive(byteArrayOf(), "empty")
    check("empty archive degrades", empty.declarations.isEmpty() && empty.issues.isNotEmpty())
    val weird = KotlinSourceExtractor.extract("fun ((( broken @@@ class", "Broken.kt")
    check("broken kotlin degrades", weird.isEmpty() || weird.all { it.name.isNotEmpty() })
    val loose = ArtifactExtractor.extractFiles(
        mapOf("Ui.kt" to COMPOSE_SOURCE.toByteArray(), "notes.txt" to "hi".toByteArray()),
        "loose",
    )
    check("loose files extracted", loose.named("Button").isNotEmpty())

    println("api-surface tests: $checks checks, $failures failures")
    if (failures > 0) kotlin.system.exitProcess(1)
}
