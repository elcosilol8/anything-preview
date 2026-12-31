package dev.rota.preview.engine.resources

/**
 * Kotlin DSL for building a [ResourceTable] and for loading a whole `res/`
 * tree from an in-memory file map (path -> text), which is how previews
 * receive projects: `values/strings.xml`, `values-night/colors.xml`,
 * `drawable/ic_add.xml`, `layout/main.xml`, `color/selector.xml`.
 */
@DslMarker
public annotation class ResourceDslMarker

@ResourceDslMarker
public class ResourceTableScope internal constructor() {
    internal val builder: ResourceTable.Builder = ResourceTable.builder()

    /** One `values[-qualifiers]` folder worth of values XML. */
    public fun values(folder: String, xml: String) {
        val parsed = ValuesXmlParser.parse(xml, QualifierSet.parse(folder).qualifiers, folder)
        builder.addAll(parsed.entries)
        parsed.attrDefs.forEach { builder.attr(it) }
        parsed.styleables.forEach { builder.styleable(it) }
        parsed.diagnostics.forEach { builder.diagnostic(it) }
    }

    public fun drawable(folder: String, name: String, xml: String) {
        val node = DrawableXmlParser().parse(xml) ?: return
        builder.add(
            ResType.DRAWABLE,
            name,
            ResValue.Drawable(node),
            QualifierSet.parse(folder).qualifiers,
            "$folder/$name.xml",
        )
    }

    public fun layout(folder: String, name: String, xml: String) {
        builder.add(
            ResType.LAYOUT,
            name,
            ResValue.Layout(xml),
            QualifierSet.parse(folder).qualifiers,
            "$folder/$name.xml",
        )
    }

    public fun string(name: String, value: String, qualifiers: QualifierSet = QualifierSet.DEFAULT) {
        builder.add(ResType.STRING, name, ResValue.Str(value), qualifiers)
    }

    public fun color(name: String, argb: Int, qualifiers: QualifierSet = QualifierSet.DEFAULT) {
        builder.add(ResType.COLOR, name, ResValue.Color(argb), qualifiers)
    }

    public fun dimen(name: String, dp: Float, qualifiers: QualifierSet = QualifierSet.DEFAULT) {
        builder.add(ResType.DIMEN, name, ResValue.Dimen(dp, DimenUnit.DP), qualifiers)
    }

    public fun style(
        name: String,
        parent: String? = null,
        qualifiers: QualifierSet = QualifierSet.DEFAULT,
        items: Map<String, ResValue> = emptyMap(),
    ) {
        builder.add(ResType.STYLE, name, ResValue.Style(StyleDef(name, parent, items)), qualifiers)
    }

    /** Starts a higher-priority overlay source (app over library). */
    public fun overlay(block: ResourceTableScope.() -> Unit) {
        builder.nextSource()
        block()
    }
}

public fun resourceTable(block: ResourceTableScope.() -> Unit): ResourceTable {
    val scope = ResourceTableScope()
    scope.block()
    return scope.builder.build()
}

/**
 * Loads a `res/` tree. Keys are paths like `values-es/strings.xml` or
 * `res/drawable-night/ic.xml`; unknown folders are diagnostics, binary
 * files (png/jpg) become bitmap drawables by name.
 */
public object ResTreeLoader {
    public fun load(files: Map<String, String>): ResourceTable {
        val builder = ResourceTable.builder()
        for ((path, content) in files.toSortedMap()) {
            loadFile(builder, path, content)
        }
        return builder.build()
    }

    private fun loadFile(builder: ResourceTable.Builder, path: String, content: String) {
        val normalized = path.removePrefix("res/").trimStart('/')
        val folder = normalized.substringBefore('/', missingDelimiterValue = "")
        val fileName = normalized.substringAfterLast('/')
        val base = folder.substringBefore('-')
        val name = fileName.substringBefore('.')
        val qualifiers = QualifierSet.parse(folder).qualifiers
        when (base) {
            "values" -> loadValues(builder, folder, qualifiers, content)
            "drawable", "mipmap" -> loadDrawable(builder, folder, name, qualifiers, fileName, content)
            "layout" -> builder.add(ResType.LAYOUT, name, ResValue.Layout(content), qualifiers, normalized)
            "color" -> ValuesXmlParser.parseColorStateList(content)?.let { list ->
                builder.add(
                    ResType.COLOR,
                    name,
                    ResValue.ColorStateListValue(list),
                    qualifiers,
                    normalized,
                )
            }
            "anim", "animator", "menu", "xml", "navigation", "transition", "interpolator" ->
                builder.add(ResType.fromName(base), name, ResValue.Layout(content), qualifiers, normalized)
            "font" -> builder.add(ResType.FONT, name, ResValue.Str(content.trim()), qualifiers, normalized)
            else -> builder.diagnostic(
                LinkDiagnostic(LinkCode.UNKNOWN_QUALIFIER, "unknown res folder '$folder'", path),
            )
        }
    }

    private fun loadValues(
        builder: ResourceTable.Builder,
        folder: String,
        qualifiers: QualifierSet,
        content: String,
    ) {
        val parsed = ValuesXmlParser.parse(content, qualifiers, folder)
        builder.addAll(parsed.entries)
        parsed.attrDefs.forEach { builder.attr(it) }
        parsed.styleables.forEach { builder.styleable(it) }
        parsed.diagnostics.forEach { builder.diagnostic(it) }
    }

    private fun loadDrawable(
        builder: ResourceTable.Builder,
        folder: String,
        name: String,
        qualifiers: QualifierSet,
        fileName: String,
        content: String,
    ) {
        val node = if (fileName.endsWith(".xml")) {
            DrawableXmlParser().parse(content)
        } else {
            BitmapDrawable(source = fileName)
        } ?: return
        builder.add(ResType.DRAWABLE, name, ResValue.Drawable(node), qualifiers, "$folder/$fileName")
    }

    /** LayoutInflaterEngine backed by the table's layout resources. */
    public fun inflater(table: ResourceTable, config: DeviceConfig): LayoutInflaterEngine =
        LayoutInflaterEngine { name ->
            (table.value(ResType.LAYOUT, name, config) as? ResValue.Layout)?.xml
        }
}
