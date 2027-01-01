package dev.rotalexdev.anything.preview.apisurface.adapters

import dev.rotalexdev.anything.preview.apisurface.ApiAttribute
import dev.rotalexdev.anything.preview.apisurface.ApiDeclaration
import dev.rotalexdev.anything.preview.apisurface.ApiRole
import dev.rotalexdev.anything.preview.apisurface.ApiSurface
import dev.rotalexdev.anything.preview.apisurface.DeclKind
import dev.rotalexdev.anything.preview.apisurface.FrontendAdapter
import dev.rotalexdev.anything.preview.apisurface.Support

/**
 * The three frontend adapters that prove the contract, written once each.
 * None of them contains a list of components/modifiers/attributes — those
 * come from extraction. An adapter only encodes *rules of the frontend*
 * ("a `@Composable` function is a component", "a `Modifier` extension is a
 * modifier", "a `View` subclass is a widget") plus, optionally, which of
 * those the renderer already handles.
 *
 * Handler knowledge is injected as [handlers]: name-or-id -> handlerId.
 * That table describes our renderer, so hand-maintaining it is legitimate;
 * everything about *their* API is extracted.
 */
public abstract class HandlerTableAdapter(
    private val handlers: Map<String, String>,
    private val partialHandlers: Map<String, String> = emptyMap(),
) : FrontendAdapter {
    override fun supportOf(decl: ApiDeclaration, role: ApiRole): Support {
        handlers[decl.id]?.let { return Support.supported(it) }
        handlers[decl.name]?.let { return Support.supported(it) }
        partialHandlers[decl.id]?.let { return Support.partial(it, "partial rendering") }
        partialHandlers[decl.name]?.let { return Support.partial(it, "partial rendering") }
        return Support.unsupported()
    }

    override fun supportOfAttribute(attr: ApiAttribute, role: ApiRole): Support {
        handlers[attr.id]?.let { return Support.supported(it) }
        handlers[attr.name]?.let { return Support.supported(it) }
        partialHandlers[attr.name]?.let { return Support.partial(it, "partial rendering") }
        return Support.unsupported()
    }
}

/** Transitive supertype simple-names of [decl] resolvable inside [surface]. */
public fun supertypeClosure(decl: ApiDeclaration, surface: ApiSurface): Set<String> {
    val seen = LinkedHashSet<String>()
    val queue = ArrayDeque<ApiDeclaration>()
    queue.addLast(decl)
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        for (superType in current.supertypes) {
            val base = superType.baseName
            if (seen.add(base)) {
                surface.named(base).firstOrNull { it.kind == DeclKind.CLASS || it.kind == DeclKind.INTERFACE }
                    ?.let { queue.addLast(it) }
            }
        }
    }
    return seen
}

/**
 * Compose: `@Composable` functions are components (containers when they take
 * a trailing content lambda), `Modifier`-receiver functions are modifiers,
 * `@Composable` properties / value types are tokens, everything else that
 * is not public API surface for preview purposes is ignored.
 */
public class ComposeAdapter(
    handlers: Map<String, String> = emptyMap(),
    partialHandlers: Map<String, String> = emptyMap(),
) : HandlerTableAdapter(handlers, partialHandlers) {

    override val frontendId: String = "compose"

    override fun classify(decl: ApiDeclaration, surface: ApiSurface): ApiRole = when {
        decl.kind == DeclKind.FUNCTION && decl.receiver.substringAfterLast('.') == "Modifier" ->
            ApiRole.MODIFIER
        decl.kind == DeclKind.FUNCTION && decl.hasAnnotation("Composable") ->
            // Container = trailing content slot, not any trailing lambda
            // (a Button's onClick must not make it a container).
            if (decl.params.lastOrNull()?.let {
                    it.isContentSlot && (it.name == "content" || "Composable" in it.type.raw)
                } == true
            ) {
                ApiRole.CONTAINER
            } else {
                ApiRole.COMPONENT
            }
        decl.kind == DeclKind.PROPERTY && decl.receiver.substringAfterLast('.') == "Modifier" ->
            ApiRole.MODIFIER
        decl.kind == DeclKind.PROPERTY && decl.hasAnnotation("Composable") -> ApiRole.TOKEN
        decl.kind == DeclKind.CLASS ||
            decl.kind == DeclKind.INTERFACE ||
            decl.kind == DeclKind.OBJECT ||
            decl.kind == DeclKind.ENUM -> ApiRole.TOKEN
        decl.kind == DeclKind.ENUM_ENTRY -> ApiRole.TOKEN
        else -> ApiRole.IGNORE
    }

    override fun categoryOf(decl: ApiDeclaration, role: ApiRole): String =
        decl.namespace.substringAfterLast('.').ifEmpty { role.name.lowercase() }
}

/**
 * Android XML: `View` subclasses (transitively, within the extracted
 * surface) are widgets/components, `ViewGroup` subclasses are containers,
 * styleables extracted from attrs.xml are components, and attributes are
 * attributes. Setter methods (`setText`) are properties of their widget.
 */
public class AndroidXmlAdapter(
    handlers: Map<String, String> = emptyMap(),
    partialHandlers: Map<String, String> = emptyMap(),
    private val viewBaseNames: Set<String> = setOf("View"),
    private val containerBaseNames: Set<String> = setOf("ViewGroup"),
) : HandlerTableAdapter(handlers, partialHandlers) {

    override val frontendId: String = "android-xml"

    override fun classify(decl: ApiDeclaration, surface: ApiSurface): ApiRole {
        if (decl.kind == DeclKind.ELEMENT) return ApiRole.COMPONENT // styleable
        if (decl.kind == DeclKind.CLASS) {
            val closure = supertypeClosure(decl, surface) + decl.supertypes.map { it.baseName }
            return when {
                closure.any { it in containerBaseNames } -> ApiRole.CONTAINER
                closure.any { it in viewBaseNames } -> ApiRole.COMPONENT
                decl.name.endsWith("Layout") || decl.name.endsWith("View") -> ApiRole.COMPONENT
                else -> ApiRole.IGNORE
            }
        }
        if (decl.kind == DeclKind.FUNCTION &&
            decl.owner.isNotEmpty() &&
            decl.name.startsWith("set") &&
            decl.name.length > 3
        ) {
            return ApiRole.PROPERTY
        }
        return ApiRole.IGNORE
    }

    override fun categoryOf(decl: ApiDeclaration, role: ApiRole): String =
        decl.namespace.substringAfterLast('.').ifEmpty { role.name.lowercase() }
}

/**
 * HTML/CSS: elements are components/containers, CSS properties and HTML
 * attributes are attributes, `--custom-properties` are design tokens.
 * Exists to prove a new frontend is an extractor + this file, nothing else.
 */
public class HtmlCssAdapter(
    handlers: Map<String, String> = emptyMap(),
    partialHandlers: Map<String, String> = emptyMap(),
    private val containerElements: Set<String> = setOf(
        "div", "section", "article", "main", "header", "footer", "nav",
        "ul", "ol", "form", "table", "body", "html",
    ),
) : HandlerTableAdapter(handlers, partialHandlers) {

    override val frontendId: String = "html-css"

    override fun classify(decl: ApiDeclaration, surface: ApiSurface): ApiRole = when {
        decl.kind == DeclKind.ELEMENT && decl.name in containerElements -> ApiRole.CONTAINER
        decl.kind == DeclKind.ELEMENT -> ApiRole.COMPONENT
        else -> ApiRole.IGNORE
    }

    override fun classifyAttribute(attr: ApiAttribute, surface: ApiSurface): ApiRole =
        if (attr.name.startsWith("--")) ApiRole.TOKEN else ApiRole.ATTRIBUTE
}
