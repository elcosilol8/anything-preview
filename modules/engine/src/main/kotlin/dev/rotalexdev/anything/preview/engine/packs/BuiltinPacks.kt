package dev.rotalexdev.anything.preview.engine.packs

import dev.rotalexdev.anything.preview.engine.a11y.Role
import dev.rotalexdev.anything.preview.engine.paint.ArgbColor
import dev.rotalexdev.anything.preview.engine.paint.Brush
import dev.rotalexdev.anything.preview.engine.paint.CornerRadii
import dev.rotalexdev.anything.preview.engine.paint.DrawOp
import dev.rotalexdev.anything.preview.engine.paint.Paint
import dev.rotalexdev.anything.preview.engine.paint.PaintStyle
import dev.rotalexdev.anything.preview.engine.paint.Point
import dev.rotalexdev.anything.preview.engine.paint.Rect
import dev.rotalexdev.anything.preview.engine.paint.Shadow
import dev.rotalexdev.anything.preview.engine.paint.Size
import dev.rotalexdev.anything.preview.engine.paint.TextStyle

/*
 * Built-in versioned packs. Metrics/colors approximate each platform's
 * defaults (Material 3 baseline, Glance widget, Wear, TV focus) closely
 * enough for preview; coverage declarations are honest about the level
 * each component is actually implemented at here, not upstream.
 */
public object BuiltinPacks {
    private val primary = ArgbColor.rgb(103, 80, 164)
    private val onPrimary = ArgbColor.WHITE
    private val surface = ArgbColor.rgb(254, 247, 255)
    private val surfaceVariant = ArgbColor.rgb(231, 224, 236)
    private val outline = ArgbColor.rgb(121, 116, 126)
    private val onSurface = ArgbColor.rgb(29, 27, 32)

    public fun material3(version: SemVer = SemVer(1, 3, 0)): Pack {
        val t = ComponentTemplates
        return Pack(
            id = "material3",
            version = version,
            description = "Material 3 components (baseline color scheme)",
            components = listOf(
                t.button("Button", primary, onPrimary, 20f, 40f, 24f),
                t.button("FilledTonalButton", surfaceVariant, onSurface, 20f, 40f, 24f),
                t.button("OutlinedButton", outline, primary, 20f, 40f, 24f, outlined = true),
                t.button("TextButton", ArgbColor.TRANSPARENT, primary, 20f, 40f, 12f),
                t.button("ElevatedButton", surface, primary, 20f, 40f, 24f, elevation = 1f),
                t.button("FloatingActionButton", surfaceVariant, onSurface, 16f, 56f, 16f, elevation = 3f),
                t.button("AssistChip", outline, onSurface, 8f, 32f, 16f, fontSize = 14f, outlined = true),
                t.button("FilterChip", surfaceVariant, onSurface, 8f, 32f, 16f),
                t.card("Card", surfaceVariant, 12f, elevation = 0f),
                t.card("ElevatedCard", surface, 12f, elevation = 1f),
                t.card("OutlinedCard", surface, 12f, elevation = 0f, outlined = true),
                t.toggle("Switch", Role.SWITCH, primary, surfaceVariant, onPrimary, 52f, 32f),
                t.toggle("Checkbox", Role.CHECKBOX, primary, outline, onPrimary, 24f, 24f),
                t.toggle("RadioButton", Role.RADIO_BUTTON, primary, outline, onPrimary, 24f, 24f),
                t.slider("Slider", primary, surfaceVariant, primary),
                t.slider(
                    "LinearProgressIndicator",
                    primary,
                    surfaceVariant,
                    thumb = null,
                    coverage = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
                    role = Role.PROGRESS,
                ),
                t.textField("OutlinedTextField", outline),
                t.textField("TextField", primary),
                t.text("Text", 14f, onSurface),
                t.text("Headline", 28f, onSurface, heading = true),
                navigationBar(),
                navigationBarItem(),
                topAppBar(),
                listItem(),
                tab(),
                badge(),
                divider(),
                alertDialog(),
                searchBar(),
            ),
        )
    }

    private fun navigationBar(): ComponentSpec = ComponentSpec(
        name = "NavigationBar",
        props = listOf(
            PropSpec("selectedIndex", PropType.INT, default = PropValue.IntValue(0)),
            PropSpec("itemCount", PropType.INT, default = PropValue.IntValue(3)),
        ),
        coverage = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
        role = Role.CONTAINER,
        measureFn = { _, constraints ->
            Size(if (constraints.maxWidth.isFinite()) constraints.maxWidth else 360f, 80f)
        },
        paintFn = { props, bounds ->
            val ops = mutableListOf<DrawOp>(
                DrawOp.FillRect(bounds, Paint.solid(surfaceVariant)),
            )
            val count = props.int("itemCount", 3).coerceAtLeast(1)
            val selected = props.int("selectedIndex")
            val itemWidth = bounds.width / count
            for (i in 0 until count) {
                val centerX = bounds.left + itemWidth * i + itemWidth / 2
                if (i == selected) {
                    ops += DrawOp.RoundRect(
                        Rect(centerX - 32f, bounds.top + 12f, centerX + 32f, bounds.top + 44f),
                        CornerRadii.all(16f),
                        Paint.solid(surfaceVariant.darken(0.15f)),
                    )
                }
                ops += DrawOp.Circle(Point(centerX, bounds.top + 28f), 10f, Paint.solid(primary))
                ops += DrawOp.Text(
                    "Item ${i + 1}",
                    Point(centerX - 20f, bounds.top + 52f),
                    TextStyle(fontSize = 12f),
                )
            }
            ops
        },
    )

    private fun navigationBarItem(): ComponentSpec =
        ComponentTemplates.button("NavigationBarItem", surfaceVariant, onSurface, 16f, 64f, 12f, fontSize = 12f)

    private fun topAppBar(): ComponentSpec = ComponentSpec(
        name = "TopAppBar",
        props = listOf(PropSpec("title", PropType.STRING, default = PropValue.Text(""))),
        coverage = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
        role = Role.HEADING,
        measureFn = { _, constraints ->
            Size(if (constraints.maxWidth.isFinite()) constraints.maxWidth else 360f, 64f)
        },
        paintFn = { props, bounds ->
            listOf(
                DrawOp.FillRect(bounds, Paint.solid(surface)),
                DrawOp.Text(
                    props.text("title"),
                    Point(bounds.left + 16f, bounds.center.y - 11f),
                    TextStyle(fontSize = 22f, color = onSurface),
                ),
            )
        },
    )

    private fun listItem(): ComponentSpec = ComponentSpec(
        name = "ListItem",
        props = listOf(
            PropSpec("headline", PropType.STRING, default = PropValue.Text("")),
            PropSpec("supporting", PropType.STRING, default = PropValue.Text("")),
            PropSpec("onClick", PropType.CALLBACK),
        ),
        coverage = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
        role = Role.LIST_ITEM,
        measureFn = { props, constraints ->
            val height = if (props.text("supporting").isBlank()) 56f else 72f
            Size(if (constraints.maxWidth.isFinite()) constraints.maxWidth else 360f, height)
        },
        paintFn = { props, bounds ->
            val ops = mutableListOf<DrawOp>(
                DrawOp.Text(
                    props.text("headline"),
                    Point(bounds.left + 16f, bounds.top + 12f),
                    TextStyle(fontSize = 16f, color = onSurface),
                ),
            )
            val supporting = props.text("supporting")
            if (supporting.isNotBlank()) {
                ops += DrawOp.Text(
                    supporting,
                    Point(bounds.left + 16f, bounds.top + 36f),
                    TextStyle(fontSize = 14f, color = outline),
                )
            }
            ops
        },
    )

    private fun tab(): ComponentSpec = ComponentSpec(
        name = "Tab",
        props = ComponentTemplates.labelProps() +
            PropSpec("selected", PropType.BOOLEAN, default = PropValue.BoolValue(false)),
        coverage = CoverageDecl.upTo(FidelityLevel.L3_INTERACTION),
        role = Role.TAB,
        measureFn = { props, _ ->
            Size(ComponentTemplates.textWidth(props.text("text"), 14f) + 32f, 48f)
        },
        paintFn = { props, bounds ->
            val selected = props.bool("selected")
            val ops = mutableListOf<DrawOp>(
                ComponentTemplates.centeredText(
                    props.text("text"),
                    bounds,
                    if (selected) primary else outline,
                    14f,
                ),
            )
            if (selected) {
                ops += DrawOp.FillRect(
                    Rect(bounds.left + 8f, bounds.bottom - 3f, bounds.right - 8f, bounds.bottom),
                    Paint.solid(primary),
                )
            }
            ops
        },
    )

    private fun badge(): ComponentSpec = ComponentSpec(
        name = "Badge",
        props = listOf(PropSpec("text", PropType.STRING, default = PropValue.Text(""))),
        coverage = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
        role = Role.TEXT,
        measureFn = { props, _ ->
            val text = props.text("text")
            Size(maxOf(16f, ComponentTemplates.textWidth(text, 11f) + 8f), 16f)
        },
        paintFn = { props, bounds ->
            listOf(
                DrawOp.RoundRect(
                    bounds,
                    CornerRadii.all(8f),
                    Paint.solid(ArgbColor.rgb(186, 26, 26)),
                ),
                ComponentTemplates.centeredText(props.text("text"), bounds, ArgbColor.WHITE, 11f),
            )
        },
    )

    private fun divider(): ComponentSpec = ComponentSpec(
        name = "HorizontalDivider",
        coverage = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
        measureFn = { _, constraints ->
            Size(if (constraints.maxWidth.isFinite()) constraints.maxWidth else 360f, 1f)
        },
        paintFn = { _, bounds -> listOf(DrawOp.FillRect(bounds, Paint.solid(outline))) },
    )

    private fun alertDialog(): ComponentSpec = ComponentSpec(
        name = "AlertDialog",
        props = listOf(
            PropSpec("title", PropType.STRING, default = PropValue.Text("")),
            PropSpec("text", PropType.STRING, default = PropValue.Text("")),
            PropSpec("confirmText", PropType.STRING, default = PropValue.Text("OK")),
            PropSpec("dismissText", PropType.STRING, default = PropValue.Text("")),
        ),
        coverage = CoverageDecl.upTo(FidelityLevel.L3_INTERACTION),
        role = Role.DIALOG,
        measureFn = { _, constraints ->
            val width = if (constraints.maxWidth.isFinite()) {
                minOf(constraints.maxWidth - 48f, 320f)
            } else {
                320f
            }
            Size(width, 200f)
        },
        paintFn = { props, bounds ->
            val ops = mutableListOf<DrawOp>(
                DrawOp.RoundRect(
                    bounds,
                    CornerRadii.all(28f),
                    Paint(Brush.Solid(surface), shadow = Shadow.elevation(6f)),
                ),
                DrawOp.Text(
                    props.text("title"),
                    Point(bounds.left + 24f, bounds.top + 24f),
                    TextStyle(fontSize = 24f, color = onSurface),
                ),
                DrawOp.Text(
                    props.text("text"),
                    Point(bounds.left + 24f, bounds.top + 64f),
                    TextStyle(fontSize = 14f, color = outline),
                    maxWidth = bounds.width - 48f,
                ),
                DrawOp.Text(
                    props.text("confirmText"),
                    Point(
                        bounds.right - 24f - ComponentTemplates.textWidth(props.text("confirmText"), 14f),
                        bounds.bottom - 40f,
                    ),
                    TextStyle(fontSize = 14f, color = primary),
                ),
            )
            val dismiss = props.text("dismissText")
            if (dismiss.isNotBlank()) {
                val confirmWidth = ComponentTemplates.textWidth(props.text("confirmText"), 14f)
                ops += DrawOp.Text(
                    dismiss,
                    Point(
                        bounds.right - 48f - confirmWidth -
                            ComponentTemplates.textWidth(dismiss, 14f),
                        bounds.bottom - 40f,
                    ),
                    TextStyle(fontSize = 14f, color = primary),
                )
            }
            ops
        },
    )

    private fun searchBar(): ComponentSpec = ComponentTemplates.textField("SearchBar", outline)

    public fun navigation(version: SemVer = SemVer(2, 8, 0)): Pack {
        val t = ComponentTemplates
        return Pack(
            id = "navigation",
            version = version,
            description = "Navigation Compose surfaces",
            components = listOf(
                t.card("NavHost", surface, 0f, elevation = 0f),
                t.button("NavigationRailItem", surfaceVariant, onSurface, 16f, 56f, 8f, fontSize = 12f),
                navigationRail(),
                navigationDrawer(),
                t.listItemLike("ModalDrawerItem"),
                t.button("BackButton", ArgbColor.TRANSPARENT, primary, 20f, 40f, 12f),
            ),
        )
    }

    private fun navigationRail(): ComponentSpec = ComponentSpec(
        name = "NavigationRail",
        props = listOf(PropSpec("itemCount", PropType.INT, default = PropValue.IntValue(3))),
        coverage = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
        measureFn = { _, constraints ->
            Size(80f, if (constraints.maxHeight.isFinite()) constraints.maxHeight else 480f)
        },
        paintFn = { props, bounds ->
            val ops = mutableListOf<DrawOp>(DrawOp.FillRect(bounds, Paint.solid(surface)))
            val count = props.int("itemCount", 3).coerceAtLeast(1)
            for (i in 0 until count) {
                val centerY = bounds.top + 56f + i * 72f
                ops += DrawOp.Circle(Point(bounds.center.x, centerY), 12f, Paint.solid(primary))
            }
            ops
        },
    )

    private fun navigationDrawer(): ComponentSpec = ComponentSpec(
        name = "ModalNavigationDrawer",
        props = listOf(PropSpec("title", PropType.STRING, default = PropValue.Text(""))),
        coverage = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
        role = Role.DIALOG,
        measureFn = { _, constraints ->
            Size(360f, if (constraints.maxHeight.isFinite()) constraints.maxHeight else 640f)
        },
        paintFn = { props, bounds ->
            listOf(
                DrawOp.FillRect(bounds, Paint.solid(ArgbColor.BLACK.modulateAlpha(0.32f))),
                DrawOp.RoundRect(
                    Rect(bounds.left, bounds.top, bounds.left + 320f, bounds.bottom),
                    CornerRadii(topEnd = 16f, bottomEnd = 16f),
                    Paint.solid(surface),
                ),
                DrawOp.Text(
                    props.text("title"),
                    Point(bounds.left + 28f, bounds.top + 28f),
                    TextStyle(fontSize = 14f, color = outline),
                ),
            )
        },
    )

    public fun glance(version: SemVer = SemVer(1, 1, 0)): Pack {
        val t = ComponentTemplates
        return Pack(
            id = "glance",
            version = version,
            description = "Glance app widgets (RemoteViews-backed)",
            components = listOf(
                t.button("GlanceButton", primary, onPrimary, 24f, 48f, 16f),
                t.text("GlanceText", 14f, onSurface),
                t.card("GlanceBox", surfaceVariant, 16f, elevation = 0f),
                t.toggle("GlanceCheckBox", Role.CHECKBOX, primary, outline, onPrimary, 24f, 24f),
                t.toggle("GlanceSwitch", Role.SWITCH, primary, surfaceVariant, onPrimary, 52f, 32f),
                t.slider(
                    "GlanceProgress",
                    primary,
                    surfaceVariant,
                    thumb = null,
                    coverage = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
                    role = Role.PROGRESS,
                ),
                glanceImage(),
            ),
        )
    }

    private fun glanceImage(): ComponentSpec = ComponentSpec(
        name = "GlanceImage",
        props = listOf(
            PropSpec("contentDescription", PropType.STRING, default = PropValue.Text("")),
            PropSpec("sizeDp", PropType.DP, default = PropValue.FloatValue(48f)),
        ),
        coverage = CoverageDecl.upTo(FidelityLevel.L1_LAYOUT),
        role = Role.IMAGE,
        measureFn = { props, _ ->
            val size = props.float("sizeDp", 48f)
            Size(size, size)
        },
        paintFn = { _, bounds ->
            listOf(
                DrawOp.RoundRect(bounds, CornerRadii.all(8f), Paint.solid(surfaceVariant)),
                DrawOp.Oval(
                    bounds.inset(dev.rotalexdev.anything.preview.engine.paint.Insets.all(bounds.width * 0.25f)),
                    Paint.solid(outline),
                ),
            )
        },
    )

    public fun wear(version: SemVer = SemVer(1, 4, 0)): Pack {
        val t = ComponentTemplates
        val wearSurface = ArgbColor.BLACK
        val wearOnSurface = ArgbColor.WHITE
        return Pack(
            id = "wear",
            version = version,
            description = "Wear OS Compose (round, dark-first)",
            components = listOf(
                t.button("WearChip", ArgbColor.rgb(38, 38, 38), wearOnSurface, 26f, 52f, 16f),
                t.button("WearButton", primary, onPrimary, 28f, 56f, 16f),
                t.card("WearCard", ArgbColor.rgb(38, 38, 38), 20f, elevation = 0f),
                t.card("WearTitleCard", ArgbColor.rgb(38, 38, 38), 20f, elevation = 0f),
                t.toggle("WearToggleChip", Role.SWITCH, primary, outline, onPrimary, 52f, 32f),
                t.text("WearTimeText", 14f, wearOnSurface),
                t.slider(
                    "WearProgress",
                    primary,
                    outline,
                    thumb = null,
                    coverage = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
                    role = Role.PROGRESS,
                ),
                wearBackground(wearSurface),
            ),
        )
    }

    private fun wearBackground(color: ArgbColor): ComponentSpec = ComponentSpec(
        name = "WearScaffold",
        coverage = CoverageDecl.upTo(FidelityLevel.L1_LAYOUT),
        measureFn = { _, constraints ->
            val size = minOf(
                if (constraints.maxWidth.isFinite()) constraints.maxWidth else 192f,
                if (constraints.maxHeight.isFinite()) constraints.maxHeight else 192f,
            )
            Size(size, size)
        },
        paintFn = { _, bounds ->
            listOf(DrawOp.Oval(bounds, Paint.solid(color)))
        },
    )

    public fun tv(version: SemVer = SemVer(1, 0, 0)): Pack {
        val t = ComponentTemplates
        return Pack(
            id = "tv",
            version = version,
            description = "Compose for TV (focus-first, 10-foot UI)",
            components = listOf(
                tvCard(),
                t.button("TvButton", surfaceVariant, onSurface, 8f, 48f, 24f, fontSize = 16f),
                t.button("TvTab", ArgbColor.TRANSPARENT, onSurface, 8f, 48f, 20f, fontSize = 16f),
                t.text("TvText", 18f, onSurface),
                t.card("TvCarouselItem", surfaceVariant, 12f, elevation = 0f),
                t.listItemLike("TvListItem"),
            ),
        )
    }

    private fun tvCard(): ComponentSpec = ComponentSpec(
        name = "TvCard",
        props = listOf(
            PropSpec("title", PropType.STRING, default = PropValue.Text("")),
            PropSpec("focused", PropType.BOOLEAN, default = PropValue.BoolValue(false)),
            PropSpec("onClick", PropType.CALLBACK),
        ),
        coverage = CoverageDecl.upTo(FidelityLevel.L3_INTERACTION),
        role = Role.BUTTON,
        measureFn = { _, _ -> Size(240f, 135f) },
        paintFn = { props, bounds ->
            val focused = props.bool("focused")
            // TV focus treatment: scale is the caller's job; the pack
            // paints the focus ring + brighter container.
            val ops = mutableListOf<DrawOp>(
                DrawOp.RoundRect(
                    bounds,
                    CornerRadii.all(12f),
                    Paint.solid(if (focused) surface else surfaceVariant),
                ),
            )
            if (focused) {
                ops += DrawOp.RoundRect(
                    bounds,
                    CornerRadii.all(12f),
                    Paint(Brush.Solid(ArgbColor.WHITE), PaintStyle.Stroke(3f)),
                )
            }
            ops += DrawOp.Text(
                props.text("title"),
                Point(bounds.left + 16f, bounds.bottom - 32f),
                TextStyle(fontSize = 16f, color = onSurface),
            )
            ops
        },
    )

    /** All built-in packs, latest version of each. */
    public fun all(): List<Pack> = listOf(material3(), navigation(), glance(), wear(), tv())
}

private fun ComponentTemplates.listItemLike(name: String): ComponentSpec = ComponentSpec(
    name = name,
    props = listOf(
        PropSpec("label", PropType.STRING, default = PropValue.Text("")),
        PropSpec("selected", PropType.BOOLEAN, default = PropValue.BoolValue(false)),
        PropSpec("onClick", PropType.CALLBACK),
    ),
    coverage = CoverageDecl.upTo(FidelityLevel.L2_PAINT),
    role = Role.LIST_ITEM,
    measureFn = { _, constraints ->
        Size(if (constraints.maxWidth.isFinite()) constraints.maxWidth else 320f, 56f)
    },
    paintFn = { props, bounds ->
        val ops = mutableListOf<DrawOp>()
        if (props.bool("selected")) {
            ops += DrawOp.RoundRect(
                bounds,
                CornerRadii.all(28f),
                Paint.solid(ArgbColor.rgb(231, 224, 236)),
            )
        }
        ops += DrawOp.Text(
            props.text("label"),
            Point(bounds.left + 24f, bounds.center.y - 7f),
            TextStyle(fontSize = 14f),
        )
        ops
    },
)
