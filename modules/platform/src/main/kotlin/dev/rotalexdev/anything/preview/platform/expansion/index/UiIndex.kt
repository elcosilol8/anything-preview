package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * UI index: component trees, previews, devices, accessibility queries.
 */

/** Axis-aligned bounds in dp, origin at the preview top-left. */
public data class UiBounds(
    public val x: Double,
    public val y: Double,
    public val width: Double,
    public val height: Double,
) {
    init {
        require(width >= 0) { "width must be >= 0" }
        require(height >= 0) { "height must be >= 0" }
    }

    /** Right edge. */
    public val right: Double get() = x + width

    /** Bottom edge. */
    public val bottom: Double get() = y + height

    /** Area in square dp. */
    public val area: Double get() = width * height

    /** True when the point lies inside, edges included. */
    public fun contains(px: Double, py: Double): Boolean = px in x..right && py in y..bottom

    /** True when [other] is fully inside. */
    public fun contains(other: UiBounds): Boolean =
        other.x >= x && other.y >= y && other.right <= right && other.bottom <= bottom

    /** True when the interiors intersect. */
    public fun intersects(other: UiBounds): Boolean =
        x < other.right && other.x < right && y < other.bottom && other.y < bottom

    /** Intersection, or null when disjoint. */
    public fun intersection(other: UiBounds): UiBounds? {
        if (!intersects(other)) return null
        val left = maxOf(x, other.x)
        val top = maxOf(y, other.y)
        return UiBounds(left, top, minOf(right, other.right) - left, minOf(bottom, other.bottom) - top)
    }

    /** Smallest bounds covering both. */
    public fun union(other: UiBounds): UiBounds {
        val left = minOf(x, other.x)
        val top = minOf(y, other.y)
        return UiBounds(left, top, maxOf(right, other.right) - left, maxOf(bottom, other.bottom) - top)
    }

    /** Bounds inset by [amount] on every side, clamped at zero size. */
    public fun inset(amount: Double): UiBounds = UiBounds(
        x = x + amount,
        y = y + amount,
        width = maxOf(0.0, width - amount * 2),
        height = maxOf(0.0, height - amount * 2),
    )

    /** True when this meets the 48dp minimum touch target guidance. */
    public val meetsTouchTarget: Boolean get() = width >= 48.0 && height >= 48.0
}

/** Role of a UI node in accessibility semantics. */
public enum class UiRole(public val label: String) {
    BUTTON("Button"),
    CHECKBOX("Checkbox"),
    RADIO_BUTTON("Radio button"),
    SWITCH("Switch"),
    SLIDER("Slider"),
    TEXT_FIELD("Text field"),
    IMAGE("Image"),
    TEXT("Text"),
    HEADING("Heading"),
    TAB("Tab"),
    MENU_ITEM("Menu item"),
    PROGRESS("Progress"),
    CONTAINER("Container"),
    NONE("None"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/** One property assignment on a UI node, with its source text. */
public data class UiProperty(
    public val name: String,
    public val valueText: String,
    public val span: SourceSpan? = null,
    public val isModifier: Boolean = false,
) {
    init {
        require(name.isNotBlank()) { "UiProperty.name must not be blank" }
    }

    /** Rendered assignment such as `text = "Hola"`. */
    public fun render(): String = "$name = $valueText"
}

/**
 * One node of an indexed UI tree (Compose call or XML element).
 * Children are ordered; [path] is assigned by the index on insert
 * when the extractor did not provide one.
 */
public data class UiNodeRecord(
    public val id: String,
    public val component: String,
    public val documentId: IndexDocumentId,
    public val span: SourceSpan? = null,
    public val properties: List<UiProperty> = emptyList(),
    public val modifiers: List<String> = emptyList(),
    public val children: List<UiNodeRecord> = emptyList(),
    public val bounds: UiBounds? = null,
    public val role: UiRole = UiRole.NONE,
    public val contentDescription: String? = null,
    public val testTag: String? = null,
    public val text: String? = null,
    public val enabled: Boolean = true,
    public val visible: Boolean = true,
    public val version: Long = 0,
) {
    init {
        require(id.isNotBlank()) { "UiNodeRecord.id must not be blank" }
        require(component.isNotBlank()) { "UiNodeRecord.component must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Property by name, or null. */
    public fun property(name: String): UiProperty? = properties.firstOrNull { property -> property.name == name }

    /** True when this node is a leaf. */
    public val isLeaf: Boolean get() = children.isEmpty()

    /** Total nodes in this subtree, including self. */
    public val subtreeSize: Int get() = 1 + children.sumOf { child -> child.subtreeSize }

    /** Maximum depth of this subtree; a leaf has depth 1. */
    public val depth: Int get() = 1 + (children.maxOfOrNull { child -> child.depth } ?: 0)

    /** This node and all descendants, pre-order. */
    public fun flatten(): List<UiNodeRecord> = listOf(this) + children.flatMap { child -> child.flatten() }

    /** Descendants (excluding self) with the given component. */
    public fun descendants(component: String): List<UiNodeRecord> =
        flatten().drop(1).filter { node -> node.component == component }

    /** First node in this subtree with [testTag], or null. */
    public fun findByTestTag(testTag: String): UiNodeRecord? = flatten().firstOrNull { node -> node.testTag == testTag }

    /** Path of components from this node down to [nodeId], or empty. */
    public fun pathTo(nodeId: String): List<UiNodeRecord> {
        if (id == nodeId) return listOf(this)
        for (child in children) {
            val subPath = child.pathTo(nodeId)
            if (subPath.isNotEmpty()) return listOf(this) + subPath
        }
        return emptyList()
    }

    /** Interactive nodes missing a content description or text. */
    public fun accessibilityGaps(): List<UiNodeRecord> = flatten().filter { node ->
        node.role in setOf(UiRole.BUTTON, UiRole.CHECKBOX, UiRole.SWITCH, UiRole.IMAGE) &&
            node.contentDescription.isNullOrBlank() &&
            node.text.isNullOrBlank()
    }

    /** Nodes smaller than the minimum touch target, when bounds known. */
    public fun smallTouchTargets(): List<UiNodeRecord> = flatten().filter { node ->
        node.role in setOf(UiRole.BUTTON, UiRole.CHECKBOX, UiRole.RADIO_BUTTON, UiRole.SWITCH, UiRole.TAB) &&
            node.bounds != null &&
            !node.bounds.meetsTouchTarget
    }

    /** Convert this subtree to generic entries, one per node. */
    public fun toEntries(): List<IndexEntryRecord> = flatten().map { node ->
        IndexEntryRecord(
            id = IndexEntryId.of(
                IndexDomain.UI,
                node.documentId,
                node.component + ":" + node.id,
                node.span?.start ?: 0,
            ),
            domain = IndexDomain.UI,
            key = node.component,
            name = node.testTag ?: node.text ?: node.component,
            documentId = node.documentId,
            span = node.span,
            kind = "component",
            tags = buildSet {
                add(node.role.wireName)
                node.testTag?.let { tag -> add("testTag:$tag") }
                if (!node.enabled) add("disabled")
                if (!node.visible) add("hidden")
            },
            attributes = buildMap {
                put("nodeId", node.id)
                if (node.modifiers.isNotEmpty()) put("modifiers", node.modifiers.joinToString(","))
                node.contentDescription?.let { description -> put("contentDescription", description) }
                node.bounds?.let { bounds ->
                    put("bounds", "${bounds.x},${bounds.y},${bounds.width}x${bounds.height}")
                }
            },
            version = node.version,
        )
    }
}

/** Theme variant of a preview. */
public enum class PreviewTheme(public val label: String, public val isDark: Boolean) {
    LIGHT("Light", false),
    DARK("Dark", true),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase()
}

/**
 * One preview configuration: device size, theme, font scale, locale,
 * and system-bar visibility. Variants are the unit previews render.
 */
public data class PreviewVariant(
    public val name: String,
    public val widthDp: Int,
    public val heightDp: Int,
    public val densityDpi: Int = 420,
    public val theme: PreviewTheme = PreviewTheme.LIGHT,
    public val fontScale: Double = 1.0,
    public val locale: String = "en",
    public val showSystemUi: Boolean = false,
    public val showBackground: Boolean = true,
    public val backgroundColor: String? = null,
) {
    init {
        require(name.isNotBlank()) { "PreviewVariant.name must not be blank" }
        require(widthDp > 0) { "widthDp must be > 0" }
        require(heightDp > 0) { "heightDp must be > 0" }
        require(densityDpi > 0) { "densityDpi must be > 0" }
        require(fontScale > 0) { "fontScale must be > 0" }
    }

    /** True when wider than tall. */
    public val isLandscape: Boolean get() = widthDp > heightDp

    /** Aspect ratio width/height. */
    public val aspectRatio: Double get() = widthDp.toDouble() / heightDp.toDouble()

    /** Pixel width at this density. */
    public val widthPx: Int get() = (widthDp * densityDpi / 160.0).toInt()

    /** Pixel height at this density. */
    public val heightPx: Int get() = (heightDp * densityDpi / 160.0).toInt()

    /** Device config equivalent, for resource resolution. */
    public fun toDeviceConfig(sdkVersion: Int = 34): DeviceConfig = DeviceConfig(
        locale = locale,
        densityDpi = densityDpi,
        nightMode = theme.isDark,
        orientation = if (isLandscape) OrientationQualifier.LANDSCAPE else OrientationQualifier.PORTRAIT,
        smallestWidthDp = minOf(widthDp, heightDp),
        availableWidthDp = widthDp,
        availableHeightDp = heightDp,
        sdkVersion = sdkVersion,
        rtl = Locales.isRightToLeft(locale.substringBefore('-')),
    )

    /** Stable cache key for rendered previews. */
    public fun cacheKey(): String = IndexHash.combine(
        listOf(
            name, widthDp.toString(), heightDp.toString(), densityDpi.toString(),
            theme.wireName, fontScale.toString(), locale,
            showSystemUi.toString(), showBackground.toString(), backgroundColor ?: "-",
        ),
    )

    /** `@Preview` annotation text for this variant. */
    public fun toAnnotation(): String = buildString {
        append("@Preview(name = \"")
        append(name)
        append("\", widthDp = ")
        append(widthDp)
        append(", heightDp = ")
        append(heightDp)
        if (theme.isDark) append(", uiMode = Configuration.UI_MODE_NIGHT_YES")
        if (locale != "en") {
            append(", locale = \"")
            append(locale)
            append('"')
        }
        if (fontScale != 1.0) {
            append(", fontScale = ")
            append(fontScale)
            append('f')
        }
        append(')')
    }
}

/** A previewable composable plus the variants it renders in. */
public data class PreviewRecord(
    public val composableQualifiedName: String,
    public val documentId: IndexDocumentId,
    public val span: SourceSpan? = null,
    public val variants: List<PreviewVariant> = emptyList(),
    public val group: String = "",
    public val version: Long = 0,
) {
    init {
        require(composableQualifiedName.isNotBlank()) { "composableQualifiedName must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Simple composable name. */
    public val simpleName: String get() = composableQualifiedName.substringAfterLast('.')

    /** Convert to a generic entry. */
    public fun toEntry(): IndexEntryRecord = IndexEntryRecord(
        id = IndexEntryId.of(IndexDomain.UI, documentId, "preview:$composableQualifiedName", span?.start ?: 0),
        domain = IndexDomain.UI,
        key = composableQualifiedName,
        name = simpleName,
        documentId = documentId,
        span = span,
        kind = "preview",
        tags = buildSet {
            add("preview")
            if (group.isNotEmpty()) add("group:$group")
            if (variants.any { variant -> variant.theme.isDark }) add("dark")
            if (variants.any { variant -> variant.isLandscape }) add("landscape")
        },
        attributes = mapOf(
            "variants" to variants.joinToString(",") { variant -> variant.name },
            "variantCount" to variants.size.toString(),
        ),
        version = version,
    )
}

/**
 * UI index: component trees and previews per document, with
 * component, test-tag, role, and accessibility queries.
 */
public class UiIndex {
    private val rootsByDocument = mutableMapOf<IndexDocumentId, List<UiNodeRecord>>()
    private val previewsByDocument = mutableMapOf<IndexDocumentId, List<PreviewRecord>>()

    /** Total UI nodes across documents. */
    public val nodeCount: Int
        get() = rootsByDocument.values.flatten().sumOf { root -> root.subtreeSize }

    /** Total previews. */
    public val previewCount: Int get() = previewsByDocument.values.sumOf { previews -> previews.size }

    /** Replace the UI trees of [documentId]. */
    public fun replaceDocument(documentId: IndexDocumentId, roots: List<UiNodeRecord>) {
        rootsByDocument[documentId] = roots.toList()
    }

    /** Replace the previews of [documentId]. */
    public fun replacePreviews(documentId: IndexDocumentId, previews: List<PreviewRecord>) {
        previewsByDocument[documentId] = previews.toList()
    }

    /** Remove trees and previews of [documentId]. */
    public fun removeDocument(documentId: IndexDocumentId) {
        rootsByDocument.remove(documentId)
        previewsByDocument.remove(documentId)
    }

    /** Clear everything. */
    public fun clear() {
        rootsByDocument.clear()
        previewsByDocument.clear()
    }

    /** Root trees of one document. */
    public fun roots(documentId: IndexDocumentId): List<UiNodeRecord> = rootsByDocument[documentId] ?: emptyList()

    /** Every node in every document, pre-order per tree. */
    public fun allNodes(): List<UiNodeRecord> = rootsByDocument.entries.sortedBy { entry -> entry.key.value }
        .flatMap { entry -> entry.value.flatMap { root -> root.flatten() } }

    /** Nodes using [component]. */
    public fun byComponent(component: String): List<UiNodeRecord> =
        allNodes().filter { node -> node.component == component }

    /** Distinct components in use, sorted. */
    public fun components(): List<String> = allNodes().map { node -> node.component }.distinct().sorted()

    /** Component usage counts, descending. */
    public fun componentUsage(): List<Pair<String, Int>> =
        allNodes().groupingBy { node -> node.component }.eachCount().entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { entry -> entry.value }
                    .thenBy { entry -> entry.key },
            )
            .map { entry -> entry.key to entry.value }

    /** Nodes with an accessibility role. */
    public fun byRole(role: UiRole): List<UiNodeRecord> = allNodes().filter { node -> node.role == role }

    /** First node with [testTag] anywhere, or null. */
    public fun findByTestTag(testTag: String): UiNodeRecord? =
        allNodes().firstOrNull { node -> node.testTag == testTag }

    /** Duplicate test tags with their nodes; empty when unique. */
    public fun duplicateTestTags(): Map<String, List<UiNodeRecord>> = allNodes().filter { node -> node.testTag != null }
        .groupBy { node -> node.testTag ?: "" }
        .filter { entry -> entry.value.size > 1 }

    /** All previews, sorted by composable. */
    public fun previews(): List<PreviewRecord> =
        previewsByDocument.values.flatten().sortedBy { preview -> preview.composableQualifiedName }

    /** Previews of one composable. */
    public fun previewsOf(composableQualifiedName: String): List<PreviewRecord> =
        previews().filter { preview -> preview.composableQualifiedName == composableQualifiedName }

    /** Previews in one group. */
    public fun previewsInGroup(group: String): List<PreviewRecord> =
        previews().filter { preview -> preview.group == group }

    /** Every accessibility gap across documents. */
    public fun accessibilityGaps(): List<UiNodeRecord> =
        rootsByDocument.values.flatten().flatMap { root -> root.accessibilityGaps() }

    /** Convert trees and previews to generic entries. */
    public fun toEntries(): List<IndexEntryRecord> =
        rootsByDocument.values.flatten().flatMap { root -> root.toEntries() } +
            previews().map { preview -> preview.toEntry() }
}

/** Preview devices with dp sizes and density (chunk A, 26 entries). */
public object PreviewDeviceChunkA {
    /** Entries in chunk A. */
    public val entries: List<PreviewDeviceDescriptor> = listOf(
        PreviewDeviceDescriptor(
            name = "Pixel 8",
            widthDp = 412,
            heightDp = 915,
            densityDpi = 420,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Pixel 8 Pro",
            widthDp = 448,
            heightDp = 998,
            densityDpi = 490,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Pixel 7",
            widthDp = 412,
            heightDp = 915,
            densityDpi = 420,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Pixel 7a",
            widthDp = 412,
            heightDp = 892,
            densityDpi = 420,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Pixel 6",
            widthDp = 412,
            heightDp = 915,
            densityDpi = 420,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Pixel Fold",
            widthDp = 841,
            heightDp = 701,
            densityDpi = 420,
            category = "foldable",
        ),
        PreviewDeviceDescriptor(
            name = "Pixel Tablet",
            widthDp = 1280,
            heightDp = 800,
            densityDpi = 276,
            category = "tablet",
        ),
        PreviewDeviceDescriptor(
            name = "Galaxy S24",
            widthDp = 360,
            heightDp = 780,
            densityDpi = 480,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Galaxy S24 Ultra",
            widthDp = 412,
            heightDp = 915,
            densityDpi = 505,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Galaxy A05",
            widthDp = 360,
            heightDp = 800,
            densityDpi = 320,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Galaxy A54",
            widthDp = 360,
            heightDp = 780,
            densityDpi = 450,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Galaxy Z Fold 5",
            widthDp = 904,
            heightDp = 717,
            densityDpi = 420,
            category = "foldable",
        ),
        PreviewDeviceDescriptor(
            name = "Galaxy Z Flip 5",
            widthDp = 360,
            heightDp = 880,
            densityDpi = 425,
            category = "foldable",
        ),
        PreviewDeviceDescriptor(
            name = "Galaxy Tab S9",
            widthDp = 1280,
            heightDp = 800,
            densityDpi = 340,
            category = "tablet",
        ),
        PreviewDeviceDescriptor(
            name = "Nexus 5",
            widthDp = 360,
            heightDp = 640,
            densityDpi = 480,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Nexus 6P",
            widthDp = 411,
            heightDp = 731,
            densityDpi = 560,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Nexus 7",
            widthDp = 600,
            heightDp = 960,
            densityDpi = 320,
            category = "tablet",
        ),
        PreviewDeviceDescriptor(
            name = "Nexus 9",
            widthDp = 768,
            heightDp = 1024,
            densityDpi = 320,
            category = "tablet",
        ),
        PreviewDeviceDescriptor(
            name = "Nexus 10",
            widthDp = 1280,
            heightDp = 800,
            densityDpi = 320,
            category = "tablet",
        ),
        PreviewDeviceDescriptor(
            name = "Small phone",
            widthDp = 320,
            heightDp = 533,
            densityDpi = 320,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Medium phone",
            widthDp = 360,
            heightDp = 640,
            densityDpi = 420,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Large phone",
            widthDp = 412,
            heightDp = 892,
            densityDpi = 420,
            category = "phone",
        ),
        PreviewDeviceDescriptor(
            name = "Small tablet",
            widthDp = 600,
            heightDp = 1024,
            densityDpi = 240,
            category = "tablet",
        ),
        PreviewDeviceDescriptor(
            name = "Large tablet",
            widthDp = 800,
            heightDp = 1280,
            densityDpi = 240,
            category = "tablet",
        ),
        PreviewDeviceDescriptor(
            name = "Desktop",
            widthDp = 1920,
            heightDp = 1080,
            densityDpi = 160,
            category = "desktop",
        ),
        PreviewDeviceDescriptor(
            name = "Laptop",
            widthDp = 1440,
            heightDp = 900,
            densityDpi = 160,
            category = "desktop",
        ),
    )
}

/** Preview devices with dp sizes and density (chunk B, 12 entries). */
public object PreviewDeviceChunkB {
    /** Entries in chunk B. */
    public val entries: List<PreviewDeviceDescriptor> = listOf(
        PreviewDeviceDescriptor(
            name = "Chromebook",
            widthDp = 1366,
            heightDp = 768,
            densityDpi = 160,
            category = "desktop",
        ),
        PreviewDeviceDescriptor(
            name = "Wear OS small round",
            widthDp = 192,
            heightDp = 192,
            densityDpi = 320,
            category = "watch",
        ),
        PreviewDeviceDescriptor(
            name = "Wear OS large round",
            widthDp = 227,
            heightDp = 227,
            densityDpi = 320,
            category = "watch",
        ),
        PreviewDeviceDescriptor(
            name = "Wear OS square",
            widthDp = 200,
            heightDp = 200,
            densityDpi = 320,
            category = "watch",
        ),
        PreviewDeviceDescriptor(
            name = "TV 1080p",
            widthDp = 960,
            heightDp = 540,
            densityDpi = 320,
            category = "tv",
        ),
        PreviewDeviceDescriptor(
            name = "TV 4K",
            widthDp = 1920,
            heightDp = 1080,
            densityDpi = 320,
            category = "tv",
        ),
        PreviewDeviceDescriptor(
            name = "Automotive landscape",
            widthDp = 1024,
            heightDp = 600,
            densityDpi = 160,
            category = "auto",
        ),
        PreviewDeviceDescriptor(
            name = "Automotive portrait",
            widthDp = 600,
            heightDp = 1024,
            densityDpi = 160,
            category = "auto",
        ),
        PreviewDeviceDescriptor(
            name = "Reel 9:16",
            widthDp = 360,
            heightDp = 640,
            densityDpi = 320,
            category = "social",
        ),
        PreviewDeviceDescriptor(
            name = "Story 9:16",
            widthDp = 405,
            heightDp = 720,
            densityDpi = 320,
            category = "social",
        ),
        PreviewDeviceDescriptor(
            name = "Square post",
            widthDp = 540,
            heightDp = 540,
            densityDpi = 320,
            category = "social",
        ),
        PreviewDeviceDescriptor(
            name = "Wide banner",
            widthDp = 1200,
            heightDp = 628,
            densityDpi = 160,
            category = "social",
        ),
    )
}

/** Preview devices with dp sizes and density: full catalog aggregated from 2 chunk(s). */
public object PreviewDeviceCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<PreviewDeviceDescriptor> = PreviewDeviceChunkA.entries + PreviewDeviceChunkB.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a preview device. */
public data class PreviewDeviceDescriptor(
    public val name: String,
    public val widthDp: Int,
    public val heightDp: Int,
    public val densityDpi: Int,
    public val category: String,
) {
    init {
        require(name.isNotBlank()) { "PreviewDeviceDescriptor.name must not be blank" }
        require(widthDp > 0) { "widthDp must be > 0" }
        require(heightDp > 0) { "heightDp must be > 0" }
    }

    /** True when wider than tall. */
    public val isLandscape: Boolean get() = widthDp > heightDp

    /** Preview variant for this device. */
    public fun toVariant(
        theme: PreviewTheme = PreviewTheme.LIGHT,
        locale: String = "en",
        fontScale: Double = 1.0,
    ): PreviewVariant = PreviewVariant(
        name = name,
        widthDp = widthDp,
        heightDp = heightDp,
        densityDpi = densityDpi,
        theme = theme,
        fontScale = fontScale,
        locale = locale,
    )

    /** Landscape variant (dimensions swapped) when portrait, else self. */
    public fun landscape(): PreviewDeviceDescriptor =
        if (isLandscape) this else copy(widthDp = heightDp, heightDp = widthDp)
}

/** Lookups over the preview-device catalog. */
public object PreviewDevices {
    /** Device by exact name, or null. */
    public fun byName(name: String): PreviewDeviceDescriptor? =
        PreviewDeviceCatalog.entries.firstOrNull { device -> device.name == name }

    /** Devices of one category. */
    public fun ofCategory(category: String): List<PreviewDeviceDescriptor> =
        PreviewDeviceCatalog.entries.filter { device -> device.category == category }

    /** Distinct categories, sorted. */
    public fun categories(): List<String> =
        PreviewDeviceCatalog.entries.map { device -> device.category }.distinct().sorted()

    /** Standard variant matrix: light/dark on the given devices. */
    public fun variantMatrix(devices: List<PreviewDeviceDescriptor>): List<PreviewVariant> = devices.flatMap { device ->
        listOf(
            device.toVariant(theme = PreviewTheme.LIGHT),
            device.toVariant(theme = PreviewTheme.DARK),
        )
    }

    /** Font-scale sweep for accessibility checks. */
    public fun fontScaleSweep(device: PreviewDeviceDescriptor): List<PreviewVariant> =
        listOf(0.85, 1.0, 1.15, 1.3, 1.5, 2.0).map { scale ->
            device.toVariant(fontScale = scale).copy(name = "${device.name} fontScale $scale")
        }
}
