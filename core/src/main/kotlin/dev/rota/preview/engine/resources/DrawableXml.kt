package dev.rota.preview.engine.resources

import dev.rota.preview.xml.PreviewResult
import dev.rota.preview.xml.XmlElement
import dev.rota.preview.xml.XmlParser

/**
 * Parses `res/drawable/…xml` into [DrawableNode] IR: vector, selector,
 * layer-list, ripple, inset, clip, scale, shape (gradient/stroke/corners),
 * bitmap, color, animated-vector and animated-selector (as selector).
 *
 * Attribute values that are references (`@color/...`, `?attr/...`) are kept
 * resolvable through the optional [resolveColor]/[resolveDimen] hooks; when
 * no linker is supplied, literal values still parse and references degrade
 * to [RefDrawable]/null color instead of failing the whole drawable.
 */
public class DrawableXmlParser(
    internal val resolveColor: (String) -> Int? = { Colors.parse(it) },
    internal val resolveDimenDp: (String) -> Float? = { raw ->
        Dimens.parse(raw)?.let { if (it.unit == DimenUnit.PX) it.amount else it.amount }
    },
) {
    public fun parse(xml: String): DrawableNode? {
        val document = (XmlParser.parse(xml) as? PreviewResult.Success)?.value ?: return null
        return parseElement(document.root)
    }

    public fun parseElement(element: XmlElement): DrawableNode? = when (element.localName) {
        "vector" -> parseVector(element)
        "selector" -> parseSelector(element)
        "layer-list" -> parseLayerList(element)
        "ripple" -> parseRipple(element)
        "inset" -> parseInset(element)
        "clip" -> parseClip(element)
        "scale" -> parseScale(element)
        "shape" -> parseShape(element)
        "bitmap" -> parseBitmap(element)
        "color" -> colorAttr(element, "color")?.let { ColorDrawable(it) }
        "animated-vector" -> parseAnimatedVector(element)
        "animated-selector" -> parseSelector(element)
        "transition" -> parseLayerList(element)
        "level-list" -> parseLevelList(element)
        "rotate" -> childDrawable(element)?.let {
            InsetDrawable(it, Insets.ZERO)
        }
        else -> element.attributeValue("drawable")?.let { refDrawable(it) }
    }

    private fun refDrawable(raw: String): DrawableNode? =
        ResRef.parse(raw)?.let { RefDrawable(it) } ?: Colors.parse(raw)?.let { ColorDrawable(it) }

    private fun childDrawable(element: XmlElement): DrawableNode? {
        element.attributeValue("drawable")?.let { raw ->
            refDrawable(raw)?.let { return it }
        }
        return element.children.firstOrNull { it.localName != "item" }
            ?.let { parseElement(it) }
    }

    internal fun parseVector(element: XmlElement): VectorDrawable = VectorDrawable(
        widthDp = dimenAttr(element, "width") ?: 24f,
        heightDp = dimenAttr(element, "height") ?: 24f,
        viewportWidth = floatAttr(element, "viewportWidth") ?: 24f,
        viewportHeight = floatAttr(element, "viewportHeight") ?: 24f,
        tint = colorAttr(element, "tint"),
        tintMode = tintModeAttr(element),
        alpha = floatAttr(element, "alpha") ?: 1f,
        autoMirrored = boolAttr(element, "autoMirrored"),
        children = element.children.mapNotNull { parseVectorChild(it) },
    )

    private fun parseVectorChild(element: XmlElement): VectorChild? = when (element.localName) {
        "path" -> VectorChild.PathChild(parseVectorPath(element))
        "clip-path" -> VectorChild.ClipChild(parseVectorPath(element))
        "group" -> VectorChild.GroupChild(parseVectorGroup(element))
        else -> null
    }

    private fun parseVectorGroup(element: XmlElement): VectorGroup = VectorGroup(
        name = element.attributeValue("name"),
        rotation = floatAttr(element, "rotation") ?: 0f,
        pivotX = floatAttr(element, "pivotX") ?: 0f,
        pivotY = floatAttr(element, "pivotY") ?: 0f,
        scaleX = floatAttr(element, "scaleX") ?: 1f,
        scaleY = floatAttr(element, "scaleY") ?: 1f,
        translateX = floatAttr(element, "translateX") ?: 0f,
        translateY = floatAttr(element, "translateY") ?: 0f,
        children = element.children.mapNotNull { parseVectorChild(it) },
    )

    private fun parseVectorPath(element: XmlElement): VectorPath {
        val pathData = element.attributeValue("pathData").orEmpty()
        return VectorPath(
            name = element.attributeValue("name"),
            commands = PathDataParser.parse(pathData),
            pathData = pathData,
            fillColor = colorAttr(element, "fillColor"),
            fillAlpha = floatAttr(element, "fillAlpha") ?: 1f,
            strokeColor = colorAttr(element, "strokeColor"),
            strokeAlpha = floatAttr(element, "strokeAlpha") ?: 1f,
            strokeWidth = floatAttr(element, "strokeWidth") ?: 0f,
            strokeLineCap = when (element.attributeValue("strokeLineCap")) {
                "round" -> LineCap.ROUND
                "square" -> LineCap.SQUARE
                else -> LineCap.BUTT
            },
            strokeLineJoin = when (element.attributeValue("strokeLineJoin")) {
                "round" -> LineJoin.ROUND
                "bevel" -> LineJoin.BEVEL
                else -> LineJoin.MITER
            },
            strokeMiterLimit = floatAttr(element, "strokeMiterLimit") ?: 4f,
            fillType = if (element.attributeValue("fillType") == "evenOdd") {
                FillType.EVEN_ODD
            } else {
                FillType.NON_ZERO
            },
            trimPathStart = floatAttr(element, "trimPathStart") ?: 0f,
            trimPathEnd = floatAttr(element, "trimPathEnd") ?: 1f,
            trimPathOffset = floatAttr(element, "trimPathOffset") ?: 0f,
        )
    }

    private fun parseSelector(element: XmlElement): SelectorDrawable {
        val items = mutableListOf<SelectorItem>()
        for (child in element.children) {
            if (child.localName != "item") continue
            val drawable = childDrawable(child) ?: continue
            items += SelectorItem(stateSpecOf(child), drawable)
        }
        return SelectorDrawable(
            items = items,
            constantSize = boolAttr(element, "constantSize"),
            variablePadding = boolAttr(element, "variablePadding"),
        )
    }

    private fun parseLevelList(element: XmlElement): SelectorDrawable {
        val items = mutableListOf<SelectorItem>()
        for (child in element.children) {
            if (child.localName != "item") continue
            val drawable = childDrawable(child) ?: continue
            items += SelectorItem(StateSpec.DEFAULT, drawable)
        }
        return SelectorDrawable(items)
    }

    private fun parseLayerList(element: XmlElement): LayerListDrawable {
        val items = mutableListOf<LayerItem>()
        for (child in element.children) {
            if (child.localName != "item") continue
            val drawable = childDrawable(child) ?: continue
            items += LayerItem(
                id = child.attributeValue("id")?.substringAfterLast('/'),
                drawable = drawable,
                leftDp = dimenAttr(child, "left") ?: dimenAttr(child, "start") ?: 0f,
                topDp = dimenAttr(child, "top") ?: 0f,
                rightDp = dimenAttr(child, "right") ?: dimenAttr(child, "end") ?: 0f,
                bottomDp = dimenAttr(child, "bottom") ?: 0f,
                widthDp = dimenAttr(child, "width"),
                heightDp = dimenAttr(child, "height"),
                gravity = child.attributeValue("gravity")
                    ?.let { Gravity.parse(it) } ?: Gravity.FILL,
            )
        }
        return LayerListDrawable(
            items = items,
            paddingMode = if (element.attributeValue("paddingMode") == "stack") {
                LayerPaddingMode.STACK
            } else {
                LayerPaddingMode.NEST
            },
        )
    }

    private fun parseRipple(element: XmlElement): RippleDrawable {
        var content: DrawableNode? = null
        var mask: DrawableNode? = null
        for (child in element.children) {
            if (child.localName != "item") continue
            val id = child.attributeValue("id")?.substringAfterLast('/')
            val drawable = childDrawable(child) ?: continue
            if (id == "mask") mask = drawable else content = drawable
        }
        return RippleDrawable(
            color = colorAttr(element, "color") ?: 0x33000000,
            content = content,
            mask = mask,
            radiusDp = dimenAttr(element, "radius"),
        )
    }

    private fun parseInset(element: XmlElement): InsetDrawable? {
        val drawable = childDrawable(element) ?: return null
        fun fraction(name: String): Float? =
            element.attributeValue(name)?.removeSuffix("%")?.toFloatOrNull()?.div(100f)
        val fractions = listOf(
            fraction("insetLeft"),
            fraction("insetTop"),
            fraction("insetRight"),
            fraction("insetBottom"),
        )
        val hasFraction = element.attributeValue("insetLeft")?.contains('%') == true ||
            element.attributeValue("inset")?.contains('%') == true
        val uniform = dimenAttr(element, "inset") ?: 0f
        return InsetDrawable(
            drawable = drawable,
            insets = Insets(
                left = dimenAttr(element, "insetLeft") ?: uniform,
                top = dimenAttr(element, "insetTop") ?: uniform,
                right = dimenAttr(element, "insetRight") ?: uniform,
                bottom = dimenAttr(element, "insetBottom") ?: uniform,
            ),
            insetFraction = if (hasFraction) {
                Insets(
                    fractions[0] ?: 0f,
                    fractions[1] ?: 0f,
                    fractions[2] ?: 0f,
                    fractions[3] ?: 0f,
                )
            } else {
                null
            },
        )
    }

    private fun parseClip(element: XmlElement): ClipDrawable? {
        val drawable = childDrawable(element) ?: return null
        return ClipDrawable(
            drawable = drawable,
            orientation = if (element.attributeValue("clipOrientation") == "vertical") {
                ClipOrientation.VERTICAL
            } else {
                ClipOrientation.HORIZONTAL
            },
            gravity = element.attributeValue("gravity")
                ?.let { Gravity.parse(it) } ?: Gravity(Gravity.Horizontal.LEFT, Gravity.Vertical.TOP),
        )
    }

    private fun parseScale(element: XmlElement): ScaleDrawable? {
        val drawable = childDrawable(element) ?: return null
        fun fraction(name: String): Float =
            element.attributeValue(name)?.removeSuffix("%")?.toFloatOrNull()?.div(100f) ?: -1f
        return ScaleDrawable(
            drawable = drawable,
            gravity = element.attributeValue("gravity")
                ?.let { Gravity.parse(it) } ?: Gravity.CENTER,
            scaleWidthFraction = fraction("scaleWidth"),
            scaleHeightFraction = fraction("scaleHeight"),
            useIntrinsicSizeAsMin = boolAttr(element, "useIntrinsicSizeAsMin"),
        )
    }


    private fun parseBitmap(element: XmlElement): BitmapDrawable = BitmapDrawable(
        source = element.attributeValue("src").orEmpty(),
        tileMode = when (element.attributeValue("tileMode")) {
            "clamp" -> TileMode.CLAMP
            "repeat" -> TileMode.REPEAT
            "mirror" -> TileMode.MIRROR
            else -> TileMode.DISABLED
        },
        gravity = element.attributeValue("gravity")
            ?.let { Gravity.parse(it) } ?: Gravity.FILL,
        tint = colorAttr(element, "tint"),
        alpha = floatAttr(element, "alpha") ?: 1f,
        antialias = boolAttr(element, "antialias"),
        filter = boolAttr(element, "filter"),
        mipMap = boolAttr(element, "mipMap"),
    )



    private fun tintModeAttr(element: XmlElement): TintMode =
        when (element.attributeValue("tintMode")) {
            "src_over" -> TintMode.SRC_OVER
            "src_atop" -> TintMode.SRC_ATOP
            "multiply" -> TintMode.MULTIPLY
            "screen" -> TintMode.SCREEN
            "add" -> TintMode.ADD
            else -> TintMode.SRC_IN
        }

    internal fun colorAttr(element: XmlElement, name: String): Int? =
        element.attributeValue(name)?.let { resolveColor(it) }

    internal fun dimenAttr(element: XmlElement, name: String): Float? =
        element.attributeValue(name)?.let { resolveDimenDp(it) }

    internal fun floatAttr(element: XmlElement, name: String): Float? =
        element.attributeValue(name)?.toFloatOrNull()

    internal fun fractionAttr(element: XmlElement, name: String): Float? {
        val raw = element.attributeValue(name) ?: return null
        return if (raw.endsWith("%")) {
            raw.dropLast(1).toFloatOrNull()?.div(100f)
        } else {
            raw.toFloatOrNull()
        }
    }

    internal fun boolAttr(element: XmlElement, name: String): Boolean =
        element.attributeValue(name)?.equals("true", ignoreCase = true) == true

    public companion object {
        /** State spec from `android:state_*="true|false"` attributes. */
        public fun stateSpecOf(element: XmlElement): StateSpec {
            val required = mutableSetOf<ViewState>()
            val forbidden = mutableSetOf<ViewState>()
            for (attribute in element.attributes) {
                val state = ViewState.fromAttribute(attribute.localName) ?: continue
                if (attribute.value.equals("true", ignoreCase = true)) {
                    required += state
                } else {
                    forbidden += state
                }
            }
            return StateSpec(required, forbidden)
        }
    }
}

/** State resolution and bounds math over drawable IR. */
public object DrawableResolver {
    /**
     * Collapses selectors to the item matching [states] and inlines
     * references through [lookup], recursively. Other nodes are rebuilt
     * with resolved children so a renderer sees a concrete tree.
     */
    public fun resolveState(
        node: DrawableNode,
        states: Set<ViewState>,
        lookup: (ResRef) -> DrawableNode? = { null },
    ): DrawableNode = when (node) {
        is SelectorDrawable -> node.select(states)
            ?.let { resolveState(it, states, lookup) }
            ?: ColorDrawable(0)
        is RefDrawable -> lookup(node.reference)
            ?.let { resolveState(it, states, lookup) }
            ?: node
        is LayerListDrawable -> node.copy(
            items = node.items.map {
                it.copy(drawable = resolveState(it.drawable, states, lookup))
            },
        )
        is RippleDrawable -> node.copy(
            content = node.content?.let { resolveState(it, states, lookup) },
            mask = node.mask?.let { resolveState(it, states, lookup) },
        )
        is InsetDrawable -> node.copy(drawable = resolveState(node.drawable, states, lookup))
        is ClipDrawable -> node.copy(drawable = resolveState(node.drawable, states, lookup))
        is ScaleDrawable -> node.copy(drawable = resolveState(node.drawable, states, lookup))
        else -> node
    }

    /**
     * Bounds of each layer inside [width]x[height] (dp), honoring item
     * insets, explicit size and gravity. Returns (item, rect) pairs in
     * draw order.
     */
    public fun layerBounds(
        layerList: LayerListDrawable,
        width: Float,
        height: Float,
        rtl: Boolean = false,
    ): List<Pair<LayerItem, FloatRect>> = layerList.items.map { item ->
        val availableWidth = width - item.leftDp - item.rightDp
        val availableHeight = height - item.topDp - item.bottomDp
        val itemWidth = item.widthDp ?: availableWidth
        val itemHeight = item.heightDp ?: availableHeight
        val left = item.leftDp + gravityOffset(
            item.gravity.horizontal,
            availableWidth,
            itemWidth,
            rtl,
        )
        val top = item.topDp + when (item.gravity.vertical) {
            Gravity.Vertical.TOP, Gravity.Vertical.FILL -> 0f
            Gravity.Vertical.BOTTOM -> availableHeight - itemHeight
            Gravity.Vertical.CENTER -> (availableHeight - itemHeight) / 2f
        }
        item to FloatRect(left, top, left + itemWidth, top + itemHeight)
    }

    private fun gravityOffset(
        horizontal: Gravity.Horizontal,
        available: Float,
        size: Float,
        rtl: Boolean,
    ): Float = when (horizontal) {
        Gravity.Horizontal.LEFT, Gravity.Horizontal.FILL -> 0f
        Gravity.Horizontal.RIGHT -> available - size
        Gravity.Horizontal.CENTER -> (available - size) / 2f
        Gravity.Horizontal.START -> if (rtl) available - size else 0f
        Gravity.Horizontal.END -> if (rtl) 0f else available - size
    }

    /** Applies a tint color to vector paths that have no explicit fill. */
    public fun applyTint(vector: VectorDrawable, tint: Int): VectorDrawable {
        fun tintChild(child: VectorChild): VectorChild = when (child) {
            is VectorChild.PathChild -> VectorChild.PathChild(
                child.path.copy(
                    fillColor = child.path.fillColor ?: tint,
                    strokeColor = child.path.strokeColor,
                ),
            )
            is VectorChild.ClipChild -> child
            is VectorChild.GroupChild -> VectorChild.GroupChild(
                child.group.copy(children = child.group.children.map { tintChild(it) }),
            )
        }
        return vector.copy(tint = tint, children = vector.children.map { tintChild(it) })
    }

    /** Animated-vector property values at [timeMs], keyed by target name. */
    public fun animatedValues(
        animated: AnimatedVectorDrawable,
        timeMs: Long,
    ): Map<String, Map<String, Float>> {
        val result = linkedMapOf<String, MutableMap<String, Float>>()
        for (target in animated.targets) {
            val byProperty = result.getOrPut(target.name) { linkedMapOf() }
            byProperty[target.animation.propertyName] = target.animation.valueAt(timeMs)
        }
        return result
    }

    /** Vector with group transforms replaced by animated values at [timeMs]. */
    public fun animatedVectorAt(animated: AnimatedVectorDrawable, timeMs: Long): VectorDrawable {
        val values = animatedValues(animated, timeMs)
        fun applyToGroup(group: VectorGroup): VectorGroup {
            val animatedProps = group.name?.let { values[it] }.orEmpty()
            return group.copy(
                rotation = animatedProps["rotation"] ?: group.rotation,
                scaleX = animatedProps["scaleX"] ?: group.scaleX,
                scaleY = animatedProps["scaleY"] ?: group.scaleY,
                translateX = animatedProps["translateX"] ?: group.translateX,
                translateY = animatedProps["translateY"] ?: group.translateY,
                pivotX = animatedProps["pivotX"] ?: group.pivotX,
                pivotY = animatedProps["pivotY"] ?: group.pivotY,
                children = group.children.map { child ->
                    if (child is VectorChild.GroupChild) {
                        VectorChild.GroupChild(applyToGroup(child.group))
                    } else {
                        child
                    }
                },
            )
        }
        return animated.vector.copy(
            children = animated.vector.children.map { child ->
                if (child is VectorChild.GroupChild) {
                    VectorChild.GroupChild(applyToGroup(child.group))
                } else {
                    child
                }
            },
        )
    }
}

public data class FloatRect(
    public val left: Float,
    public val top: Float,
    public val right: Float,
    public val bottom: Float,
) {
    public val width: Float get() = right - left
    public val height: Float get() = bottom - top
    public val centerX: Float get() = (left + right) / 2f
    public val centerY: Float get() = (top + bottom) / 2f

    public fun inset(insets: Insets): FloatRect = FloatRect(
        left + insets.left,
        top + insets.top,
        right - insets.right,
        bottom - insets.bottom,
    )

    public fun contains(x: Float, y: Float): Boolean =
        x >= left && x < right && y >= top && y < bottom
}

private fun DrawableXmlParser.parseShape(element: XmlElement): ShapeDrawable {
    var solid: Int? = null
    var gradient: GradientSpec? = null
    var strokeWidth = 0f
    var strokeColor: Int? = null
    var dashWidth = 0f
    var dashGap = 0f
    var corners = CornerRadii()
    var padding = Insets.ZERO
    var width: Float? = null
    var height: Float? = null
    for (child in element.children) {
        when (child.localName) {
            "solid" -> solid = colorAttr(child, "color")
            "gradient" -> gradient = parseGradient(child)
            "stroke" -> {
                strokeWidth = dimenAttr(child, "width") ?: 0f
                strokeColor = colorAttr(child, "color")
                dashWidth = dimenAttr(child, "dashWidth") ?: 0f
                dashGap = dimenAttr(child, "dashGap") ?: 0f
            }
            "corners" -> corners = parseCorners(child)
            "padding" -> padding = Insets(
                left = dimenAttr(child, "left") ?: 0f,
                top = dimenAttr(child, "top") ?: 0f,
                right = dimenAttr(child, "right") ?: 0f,
                bottom = dimenAttr(child, "bottom") ?: 0f,
            )
            "size" -> {
                width = dimenAttr(child, "width")
                height = dimenAttr(child, "height")
            }
        }
    }
    return ShapeDrawable(
        shape = when (element.attributeValue("shape")) {
            "oval" -> ShapeKind.OVAL
            "line" -> ShapeKind.LINE
            "ring" -> ShapeKind.RING
            else -> ShapeKind.RECTANGLE
        },
        solidColor = solid,
        gradient = gradient,
        strokeWidthDp = strokeWidth,
        strokeColor = strokeColor,
        dashWidthDp = dashWidth,
        dashGapDp = dashGap,
        corners = corners,
        padding = padding,
        widthDp = width,
        heightDp = height,
        innerRadiusFraction = fractionAttr(element, "innerRadiusRatio"),
        thicknessFraction = fractionAttr(element, "thicknessRatio"),
        useLevelForRing = boolAttr(element, "useLevelForShape"),
    )
}

private fun DrawableXmlParser.parseGradient(element: XmlElement): GradientSpec = GradientSpec(
    type = when (element.attributeValue("type")) {
        "radial" -> GradientType.RADIAL
        "sweep" -> GradientType.SWEEP
        else -> GradientType.LINEAR
    },
    angleDegrees = element.attributeValue("angle")?.toIntOrNull() ?: 0,
    centerX = fractionAttr(element, "centerX") ?: 0.5f,
    centerY = fractionAttr(element, "centerY") ?: 0.5f,
    radiusFraction = fractionAttr(element, "gradientRadius"),
    startColor = colorAttr(element, "startColor") ?: 0,
    centerColor = colorAttr(element, "centerColor"),
    endColor = colorAttr(element, "endColor") ?: 0,
    useLevel = boolAttr(element, "useLevel"),
)

private fun DrawableXmlParser.parseCorners(element: XmlElement): CornerRadii {
    val uniform = dimenAttr(element, "radius") ?: 0f
    return CornerRadii(
        topLeft = dimenAttr(element, "topLeftRadius") ?: uniform,
        topRight = dimenAttr(element, "topRightRadius") ?: uniform,
        bottomRight = dimenAttr(element, "bottomRightRadius") ?: uniform,
        bottomLeft = dimenAttr(element, "bottomLeftRadius") ?: uniform,
    )
}

private fun DrawableXmlParser.parseAnimatedVector(element: XmlElement): AnimatedVectorDrawable? {
    val vectorRef = element.attributeValue("drawable")
    val inlineVector = element.children.firstOrNull { it.localName == "vector" }
        ?.let { parseVector(it) }
    val vector = inlineVector ?: vectorRef?.let {
        VectorDrawable(24f, 24f, 24f, 24f)
    } ?: return null
    val targets = mutableListOf<AnimatedTarget>()
    for (child in element.children) {
        if (child.localName != "target") continue
        val name = child.attributeValue("name") ?: continue
        val animator = child.children.firstOrNull {
            it.localName in setOf("objectAnimator", "set")
        } ?: continue
        parseAnimator(animator)?.let { targets += AnimatedTarget(name, it) }
    }
    return AnimatedVectorDrawable(vector, targets)
}

private fun DrawableXmlParser.parseAnimator(element: XmlElement): PropertyAnimation? {
    if (element.localName == "set") {
        return element.children.firstNotNullOfOrNull { parseAnimator(it) }
    }
    val property = element.attributeValue("propertyName") ?: return null
    val valueFrom = floatAttr(element, "valueFrom")
    val valueTo = floatAttr(element, "valueTo")
    val values = listOfNotNull(valueFrom, valueTo)
    val keyframes = element.children
        .filter { it.localName == "keyframe" }
        .mapNotNull { frame ->
            val fraction = frame.attributeValue("fraction")?.toFloatOrNull() ?: return@mapNotNull null
            val value = frame.attributeValue("value")?.toFloatOrNull() ?: return@mapNotNull null
            AnimationKeyframe(fraction, value)
        }
    return PropertyAnimation(
        propertyName = property,
        durationMs = element.attributeValue("duration")?.toLongOrNull() ?: 300L,
        startDelayMs = element.attributeValue("startOffset")?.toLongOrNull() ?: 0L,
        repeatCount = element.attributeValue("repeatCount")?.toIntOrNull() ?: 0,
        repeatMode = if (element.attributeValue("repeatMode") == "reverse") {
            RepeatMode.REVERSE
        } else {
            RepeatMode.RESTART
        },
        interpolator = element.attributeValue("interpolator")
            ?.let { Interpolator.fromName(it) } ?: Interpolator.LINEAR,
        values = values,
        valueType = when (element.attributeValue("valueType")) {
            "intType" -> AnimatedValueType.INT
            "colorType" -> AnimatedValueType.COLOR
            "pathType" -> AnimatedValueType.PATH
            else -> AnimatedValueType.FLOAT
        },
        keyframes = keyframes,
    )
}
