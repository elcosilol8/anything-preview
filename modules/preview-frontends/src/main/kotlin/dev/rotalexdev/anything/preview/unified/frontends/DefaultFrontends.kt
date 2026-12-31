package dev.rotalexdev.anything.preview.unified.frontends

import dev.rotalexdev.anything.preview.compose.PreviewConfig
import dev.rotalexdev.anything.preview.compose.PreviewHooks
import dev.rotalexdev.anything.preview.unified.spi.FrontendRegistry
import dev.rotalexdev.anything.preview.unified.spi.frontends
import dev.rotalexdev.anything.preview.xml.Density
import dev.rotalexdev.anything.preview.xml.ResourceTable
import dev.rotalexdev.anything.preview.xml.Theme
import dev.rotalexdev.anything.preview.xml.Themes

/** DSL marker for [defaultFrontends] configuration. */
@DslMarker
public annotation class FrontendsDsl

/**
 * Configuration for the built-in frontends, so an app wires its resource
 * table, theme and Compose budget once instead of constructing each
 * adapter by hand:
 *
 * ```kotlin
 * val registry = defaultFrontends {
 *     xmlResources = myResourceTable
 *     xmlTheme = Themes.Dark
 *     composeConfig = PreviewConfig(maxSteps = 50_000)
 * }
 * ```
 */
@FrontendsDsl
public class DefaultFrontendsBuilder {
    /** Resource table every XML session resolves `@string/…` against. */
    public var xmlResources: ResourceTable = ResourceTable.EMPTY

    /** Theme XML sessions use when a request names none. */
    public var xmlTheme: Theme = Themes.Light

    /** Density XML layout math converts px through. */
    public var xmlDensity: Density = Density.MDPI

    /** Supplies `<include>` layout sources not in [xmlResources]. */
    public var xmlLayoutProvider: (String) -> String? = { null }

    /** Fail XML evaluation on tags the interpreter does not model. */
    public var xmlStrictUnknownTags: Boolean = false

    /** Budget/limits every Compose session starts from. */
    public var composeConfig: PreviewConfig = PreviewConfig()

    /** Observation hooks forwarded to every Compose session. */
    public var composeHooks: PreviewHooks = PreviewHooks.NONE

    internal fun build(): FrontendRegistry = frontends {
        register(
            XmlFrontend(
                resources = xmlResources,
                theme = xmlTheme,
                density = xmlDensity,
                layoutProvider = xmlLayoutProvider,
                strictUnknownTags = xmlStrictUnknownTags,
            ),
        )
        register(ComposeFrontend(config = composeConfig, hooks = composeHooks))
    }
}

/**
 * The registry an app gets out of the box: Android XML and Jetpack
 * Compose, both converting to the unified IR. This is the one place
 * outside the app that imports the concrete frontends.
 */
public fun defaultFrontends(block: DefaultFrontendsBuilder.() -> Unit = {}): FrontendRegistry =
    DefaultFrontendsBuilder().apply(block).build()
