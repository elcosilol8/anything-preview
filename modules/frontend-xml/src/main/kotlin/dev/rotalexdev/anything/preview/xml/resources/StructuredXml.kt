package dev.rotalexdev.anything.preview.xml.resources

/**
 * Structured file-based resources beyond layout/drawable/values:
 * `res/menu`, `res/navigation`, `res/animator` + `res/anim`,
 * `res/transition`, `res/font` (font-family) and adaptive icons
 * (`mipmap-anydpi` / drawable `<adaptive-icon>`).
 *
 * Each parser returns a typed model plus diagnostics. Unknown tags or
 * attributes degrade with a warning and are kept as raw entries where
 * possible — never an exception, never a blank preview (10A). These
 * models are what the preview/IDE consume: menu items for toolbar /
 * bottom-nav placeholders, destinations for navigation previews,
 * animator keyframes for seek(t), transition targets, font faces for
 * text rendering, adaptive-icon layers for launcher previews.
 */

public data class StructuredResult<T>(
    public val value: T?,
    public val diagnostics: List<ResDiagnostic>,
)

// ---- menu ---------------------------------------------------------------

public data class MenuItemSpec(
    public val id: String?,
    public val title: String?,
    public val icon: String?,
    public val orderInCategory: Int = 0,
    public val showAsAction: String? = null,
    public val checkable: Boolean = false,
    public val checked: Boolean = false,
    public val visible: Boolean = true,
    public val enabled: Boolean = true,
    public val actionViewClass: String? = null,
    public val actionLayout: String? = null,
    /** Nested `<menu>` (submenu) items, empty for leaf items. */
    public val children: List<MenuItemSpec> = emptyList(),
    public val span: ResSpan? = null,
)

public data class MenuGroupSpec(
    public val id: String?,
    public val checkableBehavior: String? = null,
    public val visible: Boolean = true,
    public val enabled: Boolean = true,
    public val items: List<MenuItemSpec> = emptyList(),
)

public data class MenuSpec(
    public val items: List<MenuItemSpec>,
    public val groups: List<MenuGroupSpec>,
) {
    /** All leaf items in declaration order, submenus flattened after their parent. */
    public fun flatten(): List<MenuItemSpec> = buildList {
        fun add(item: MenuItemSpec) {
            add(item)
            item.children.forEach(::add)
        }
        items.forEach(::add)
        groups.forEach { group -> group.items.forEach(::add) }
    }
}

// ---- navigation ---------------------------------------------------------

public data class NavArgumentSpec(
    public val name: String,
    public val argType: String? = null,
    public val nullable: Boolean = false,
    public val defaultValue: String? = null,
)

public data class NavActionSpec(
    public val id: String?,
    public val destination: String?,
    public val popUpTo: String? = null,
    public val popUpToInclusive: Boolean = false,
    public val launchSingleTop: Boolean = false,
    public val enterAnim: String? = null,
    public val exitAnim: String? = null,
)

public data class NavDestinationSpec(
    public val id: String?,
    public val kind: String, // fragment | activity | dialog | navigation | include
    public val name: String? = null,
    public val label: String? = null,
    public val layout: String? = null,
    public val startDestination: String? = null,
    public val arguments: List<NavArgumentSpec> = emptyList(),
    public val actions: List<NavActionSpec> = emptyList(),
    public val deepLinks: List<String> = emptyList(),
    public val children: List<NavDestinationSpec> = emptyList(),
    public val span: ResSpan? = null,
)

// ---- animator / anim ----------------------------------------------------

public data class KeyframeSpec(
    public val fraction: Float? = null,
    public val value: String? = null,
    public val valueType: String? = null,
)

public data class AnimatorSpec(
    public val kind: String, // objectAnimator | animator | set | alpha | scale | translate | rotate
    public val propertyName: String? = null,
    public val durationMs: Long? = null,
    public val startOffsetMs: Long = 0,
    public val repeatCount: Int = 0, // -1 = infinite
    public val repeatMode: String? = null,
    public val interpolator: String? = null,
    public val valueFrom: String? = null,
    public val valueTo: String? = null,
    public val valueType: String? = null,
    public val ordering: String? = null, // set: together | sequentially
    public val keyframes: List<KeyframeSpec> = emptyList(),
    public val children: List<AnimatorSpec> = emptyList(),
    /** Raw attributes for view-animation tags (fromXDelta, pivotX, ...). */
    public val rawAttrs: Map<String, String> = emptyMap(),
    public val span: ResSpan? = null,
) {
    /** Total wall time of this animator tree at speed 1, infinite = -1. */
    public fun totalDurationMs(): Long {
        if (repeatCount < 0) return -1
        val own = (durationMs ?: 0L) * (repeatCount + 1L) + startOffsetMs
        if (children.isEmpty()) return own
        val childTotals = children.map { it.totalDurationMs() }
        if (childTotals.any { it < 0 }) return -1
        val combined = if (ordering == "sequentially") childTotals.sum() else childTotals.max()
        return maxOf(own, combined + startOffsetMs)
    }
}

// ---- transition ---------------------------------------------------------

public data class TransitionSpec(
    public val kind: String, // transitionSet | fade | slide | explode | changeBounds | ...
    public val durationMs: Long? = null,
    public val startDelayMs: Long = 0,
    public val interpolator: String? = null,
    public val ordering: String? = null,
    public val targets: List<String> = emptyList(),
    public val excludeTargets: List<String> = emptyList(),
    public val children: List<TransitionSpec> = emptyList(),
    public val rawAttrs: Map<String, String> = emptyMap(),
    public val span: ResSpan? = null,
)

// ---- font-family --------------------------------------------------------

public data class FontFaceSpec(
    public val font: String?, // @font/name or file reference
    public val weight: Int = 400,
    public val style: String = "normal", // normal | italic
    public val variationSettings: String? = null,
)

public data class FontFamilySpec(
    public val faces: List<FontFaceSpec>,
    /** Downloadable-font provider query, when declared instead of files. */
    public val providerQuery: String? = null,
    public val providerAuthority: String? = null,
    public val providerPackage: String? = null,
) {
    /** Best face for [weight]/[italic]: exact style first, nearest weight. */
    public fun bestMatch(weight: Int, italic: Boolean): FontFaceSpec? {
        if (faces.isEmpty()) return null
        val wantedStyle = if (italic) "italic" else "normal"
        val styled = faces.filter { it.style == wantedStyle }.ifEmpty { faces }
        return styled.minByOrNull { kotlin.math.abs(it.weight - weight) }
    }
}

// ---- adaptive icon ------------------------------------------------------

public data class AdaptiveIconSpec(
    public val background: String?,
    public val foreground: String?,
    public val monochrome: String? = null,
    public val foregroundInsetPercent: Float = 0f,
    public val backgroundInsetPercent: Float = 0f,
)

// ---- parsers ------------------------------------------------------------

public object StructuredXml {
    private fun warn(code: String, message: String, span: ResSpan?) =
        ResDiagnostic(ResSeverity.WARNING, code, message, span)

    private fun idName(raw: String?): String? =
        raw?.let { ResRef.parse(it)?.name ?: it.substringAfterLast('/') }

    public fun parseMenu(doc: XmlDocument): StructuredResult<MenuSpec> {
        val root = doc.root ?: return StructuredResult(null, doc.diagnostics)
        val diags = doc.diagnostics.toMutableList()
        if (root.localName != "menu") {
            diags += warn("xml.menu-root", "expected <menu> root, found <${root.localName}>; degraded", root.span)
            return StructuredResult(MenuSpec(emptyList(), emptyList()), diags)
        }

        fun item(el: XmlElement): MenuItemSpec {
            val submenu = el.child("menu")
            for (child in el.children) {
                if (child.localName != "menu") {
                    diags += warn(
                        "xml.menu-unknown",
                        "unknown <${child.localName}> inside menu item; ignored, preview continues",
                        child.span,
                    )
                }
            }
            return MenuItemSpec(
                id = idName(el.attrValue("id")),
                title = el.attrValue("title"),
                icon = el.attrValue("icon"),
                orderInCategory = el.attrValue("orderInCategory")?.toIntOrNull() ?: 0,
                showAsAction = el.attrValue("showAsAction"),
                checkable = el.attrValue("checkable")?.toBooleanStrictOrNull() ?: false,
                checked = el.attrValue("checked")?.toBooleanStrictOrNull() ?: false,
                visible = el.attrValue("visible")?.toBooleanStrictOrNull() ?: true,
                enabled = el.attrValue("enabled")?.toBooleanStrictOrNull() ?: true,
                actionViewClass = el.attrValue("actionViewClass"),
                actionLayout = el.attrValue("actionLayout"),
                children = submenu?.childrenNamed("item")?.map(::item).orEmpty(),
                span = el.span,
            )
        }

        val items = mutableListOf<MenuItemSpec>()
        val groups = mutableListOf<MenuGroupSpec>()
        for (child in root.children) {
            when (child.localName) {
                "item" -> items += item(child)
                "group" -> groups += MenuGroupSpec(
                    id = idName(child.attrValue("id")),
                    checkableBehavior = child.attrValue("checkableBehavior"),
                    visible = child.attrValue("visible")?.toBooleanStrictOrNull() ?: true,
                    enabled = child.attrValue("enabled")?.toBooleanStrictOrNull() ?: true,
                    items = child.childrenNamed("item").map(::item),
                )
                else -> diags += warn(
                    "xml.menu-unknown",
                    "unknown <${child.localName}> in menu; ignored, preview continues",
                    child.span,
                )
            }
        }
        // Android orders by orderInCategory within the menu.
        return StructuredResult(
            MenuSpec(items.sortedBy { it.orderInCategory }, groups),
            diags,
        )
    }

    public fun parseNavigation(doc: XmlDocument): StructuredResult<NavDestinationSpec> {
        val root = doc.root ?: return StructuredResult(null, doc.diagnostics)
        val diags = doc.diagnostics.toMutableList()

        fun destination(el: XmlElement): NavDestinationSpec {
            val args = mutableListOf<NavArgumentSpec>()
            val actions = mutableListOf<NavActionSpec>()
            val deepLinks = mutableListOf<String>()
            val children = mutableListOf<NavDestinationSpec>()
            for (child in el.children) {
                when (child.localName) {
                    "argument" -> child.attrValue("name")?.let { name ->
                        args += NavArgumentSpec(
                            name = name,
                            argType = child.attrValue("argType"),
                            nullable = child.attrValue("nullable")?.toBooleanStrictOrNull() ?: false,
                            defaultValue = child.attrValue("defaultValue"),
                        )
                    } ?: diags.add(
                        warn("xml.nav-argument", "<argument> without android:name; skipped", child.span),
                    )
                    "action" -> actions += NavActionSpec(
                        id = idName(child.attrValue("id")),
                        destination = idName(child.attrValue("destination")),
                        popUpTo = idName(child.attrValue("popUpTo")),
                        popUpToInclusive = child.attrValue("popUpToInclusive")
                            ?.toBooleanStrictOrNull() ?: false,
                        launchSingleTop = child.attrValue("launchSingleTop")
                            ?.toBooleanStrictOrNull() ?: false,
                        enterAnim = child.attrValue("enterAnim"),
                        exitAnim = child.attrValue("exitAnim"),
                    )
                    "deepLink" -> child.attrValue("uri")?.let(deepLinks::add)
                    "fragment", "activity", "dialog", "navigation", "include" ->
                        children += destination(child)
                    else -> diags += warn(
                        "xml.nav-unknown",
                        "unknown <${child.localName}> in navigation graph; kept out, preview continues",
                        child.span,
                    )
                }
            }
            return NavDestinationSpec(
                id = idName(el.attrValue("id")),
                kind = el.localName,
                name = el.attrValue("name"),
                label = el.attrValue("label"),
                layout = el.attrValue("layout") ?: el.child("argument")?.attrValue("layout"),
                startDestination = idName(el.attrValue("startDestination")),
                arguments = args,
                actions = actions,
                deepLinks = deepLinks,
                children = children,
                span = el.span,
            )
        }
        if (root.localName != "navigation") {
            diags += warn(
                "xml.nav-root",
                "expected <navigation> root, found <${root.localName}>; degraded",
                root.span,
            )
        }
        return StructuredResult(destination(root), diags)
    }

    public fun parseAnimator(doc: XmlDocument): StructuredResult<AnimatorSpec> {
        val root = doc.root ?: return StructuredResult(null, doc.diagnostics)
        val diags = doc.diagnostics.toMutableList()

        fun animator(el: XmlElement): AnimatorSpec {
            val keyframes = mutableListOf<KeyframeSpec>()
            val children = mutableListOf<AnimatorSpec>()
            for (child in el.children) {
                when (child.localName) {
                    "propertyValuesHolder" -> child.childrenNamed("keyframe").forEach { kf ->
                        keyframes += KeyframeSpec(
                            fraction = kf.attrValue("fraction")?.toFloatOrNull(),
                            value = kf.attrValue("value"),
                            valueType = kf.attrValue("valueType"),
                        )
                    }
                    "objectAnimator", "animator", "set",
                    "alpha", "scale", "translate", "rotate",
                    -> children += animator(child)
                    else -> diags += warn(
                        "xml.animator-unknown",
                        "unknown <${child.localName}> in animator; ignored, preview continues",
                        child.span,
                    )
                }
            }
            return AnimatorSpec(
                kind = el.localName,
                propertyName = el.attrValue("propertyName"),
                durationMs = el.attrValue("duration")?.toLongOrNull(),
                startOffsetMs = el.attrValue("startOffset")?.toLongOrNull() ?: 0,
                repeatCount = when (val raw = el.attrValue("repeatCount")) {
                    "infinite", "-1" -> -1
                    else -> raw?.toIntOrNull() ?: 0
                },
                repeatMode = el.attrValue("repeatMode"),
                interpolator = el.attrValue("interpolator"),
                valueFrom = el.attrValue("valueFrom"),
                valueTo = el.attrValue("valueTo"),
                valueType = el.attrValue("valueType"),
                ordering = el.attrValue("ordering"),
                keyframes = keyframes,
                children = children,
                rawAttrs = el.attrs.associate { it.localName to it.value },
                span = el.span,
            )
        }
        return StructuredResult(animator(root), diags)
    }

    public fun parseTransition(doc: XmlDocument): StructuredResult<TransitionSpec> {
        val root = doc.root ?: return StructuredResult(null, doc.diagnostics)
        val diags = doc.diagnostics.toMutableList()
        val known = setOf(
            "transitionSet", "fade", "slide", "explode", "changeBounds",
            "changeTransform", "changeClipBounds", "changeImageTransform",
            "changeScroll", "autoTransition", "arcMotion", "pathMotion",
            "patternPathMotion", "targets", "target", "excludeTarget",
        )

        fun transition(el: XmlElement): TransitionSpec {
            val targets = mutableListOf<String>()
            val excludes = mutableListOf<String>()
            val children = mutableListOf<TransitionSpec>()
            for (child in el.children) {
                when (child.localName) {
                    "targets" -> child.children.forEach { t ->
                        when (t.localName) {
                            "target" -> t.attrValue("targetId")?.let { targets += idName(it) ?: it }
                            "excludeTarget" ->
                                t.attrValue("targetId")?.let { excludes += idName(it) ?: it }
                            else -> diags += warn(
                                "xml.transition-unknown",
                                "unknown <${t.localName}> in <targets>; ignored",
                                t.span,
                            )
                        }
                    }
                    in known -> children += transition(child)
                    else -> diags += warn(
                        "xml.transition-unknown",
                        "unknown <${child.localName}> in transition; ignored, preview continues",
                        child.span,
                    )
                }
            }
            return TransitionSpec(
                kind = el.localName,
                durationMs = el.attrValue("duration")?.toLongOrNull(),
                startDelayMs = el.attrValue("startDelay")?.toLongOrNull() ?: 0,
                interpolator = el.attrValue("interpolator"),
                ordering = el.attrValue("transitionOrdering") ?: el.attrValue("ordering"),
                targets = targets,
                excludeTargets = excludes,
                children = children,
                rawAttrs = el.attrs.associate { it.localName to it.value },
                span = el.span,
            )
        }
        return StructuredResult(transition(root), diags)
    }

    public fun parseFontFamily(doc: XmlDocument): StructuredResult<FontFamilySpec> {
        val root = doc.root ?: return StructuredResult(null, doc.diagnostics)
        val diags = doc.diagnostics.toMutableList()
        if (root.localName != "font-family") {
            diags += warn(
                "xml.font-root",
                "expected <font-family> root, found <${root.localName}>; degraded",
                root.span,
            )
            return StructuredResult(FontFamilySpec(emptyList()), diags)
        }
        val faces = mutableListOf<FontFaceSpec>()
        for (child in root.children) {
            when (child.localName) {
                "font" -> faces += FontFaceSpec(
                    font = child.attrValue("font"),
                    weight = child.attrValue("fontWeight")?.toIntOrNull() ?: 400,
                    style = child.attrValue("fontStyle") ?: "normal",
                    variationSettings = child.attrValue("fontVariationSettings"),
                )
                else -> diags += warn(
                    "xml.font-unknown",
                    "unknown <${child.localName}> in font-family; ignored, preview continues",
                    child.span,
                )
            }
        }
        return StructuredResult(
            FontFamilySpec(
                faces = faces,
                providerQuery = root.attrValue("fontProviderQuery"),
                providerAuthority = root.attrValue("fontProviderAuthority"),
                providerPackage = root.attrValue("fontProviderPackage"),
            ),
            diags,
        )
    }

    public fun parseAdaptiveIcon(doc: XmlDocument): StructuredResult<AdaptiveIconSpec> {
        val root = doc.root ?: return StructuredResult(null, doc.diagnostics)
        val diags = doc.diagnostics.toMutableList()
        if (root.localName != "adaptive-icon") {
            diags += warn(
                "xml.adaptive-icon-root",
                "expected <adaptive-icon> root, found <${root.localName}>; degraded",
                root.span,
            )
            return StructuredResult(AdaptiveIconSpec(null, null), diags)
        }

        fun layer(name: String): Pair<String?, Float> {
            val el = root.child(name) ?: return null to 0f
            val insetEl = el.child("inset")
            val drawable = el.attrValue("drawable")
                ?: insetEl?.attrValue("drawable")
                ?: el.children.firstOrNull()?.let { "<${it.localName}>" }
            val inset = insetEl?.attrValue("inset")?.removeSuffix("%")?.toFloatOrNull() ?: 0f
            return drawable to inset
        }
        val (background, bgInset) = layer("background")
        val (foreground, fgInset) = layer("foreground")
        val (monochrome, _) = layer("monochrome")
        if (background == null || foreground == null) {
            diags += warn(
                "xml.adaptive-icon-layer",
                "adaptive-icon missing background/foreground drawable; placeholder layer used",
                root.span,
            )
        }
        return StructuredResult(
            AdaptiveIconSpec(background, foreground, monochrome, fgInset, bgInset),
            diags,
        )
    }

    /**
     * Dispatch by resource type: the entry point the linker/preview
     * calls for a file-based resource. Returns the typed model (or
     * null for types handled elsewhere) plus diagnostics.
     */
    public fun parseForType(type: ResType, doc: XmlDocument): StructuredResult<Any> {
        val result: StructuredResult<*> = when (type) {
            ResType.MENU -> parseMenu(doc)
            ResType.NAVIGATION -> parseNavigation(doc)
            ResType.ANIMATOR, ResType.ANIM -> parseAnimator(doc)
            ResType.TRANSITION -> parseTransition(doc)
            ResType.FONT -> parseFontFamily(doc)
            ResType.MIPMAP, ResType.DRAWABLE ->
                if (doc.root?.localName == "adaptive-icon") {
                    parseAdaptiveIcon(doc)
                } else {
                    StructuredResult<Any>(null, doc.diagnostics)
                }
            else -> StructuredResult<Any>(null, doc.diagnostics)
        }
        @Suppress("UNCHECKED_CAST")
        return result as StructuredResult<Any>
    }
}
