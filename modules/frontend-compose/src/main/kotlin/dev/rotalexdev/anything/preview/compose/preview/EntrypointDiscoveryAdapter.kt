package dev.rotalexdev.anything.preview.compose.preview

import dev.rotalexdev.anything.preview.unified.spi.EntrypointDescriptor
import dev.rotalexdev.anything.preview.unified.spi.EntrypointDiscovery
import dev.rotalexdev.anything.preview.unified.spi.PreviewSourceKind

/**
 * Compose implementation of the SPI [EntrypointDiscovery] contract (3B):
 * `@Preview` variants become language-neutral entrypoints, exactly as a
 * future HTML/CSS frontend would expose documents/components. The core
 * only ever sees [EntrypointDescriptor]s.
 */
public object EntrypointDiscoveryAdapter : EntrypointDiscovery {
    override val sourceKind: PreviewSourceKind = PreviewSourceKind.ComposeKotlin

    override fun discover(source: String, sourceName: String?): List<EntrypointDescriptor> =
        PreviewDiscovery.discover(source).previews.map { preview ->
            EntrypointDescriptor(
                id = preview.id,
                displayName = preview.displayName,
                group = preview.group,
                viewportWidthDp = preview.viewportDp.first,
                viewportHeightDp = preview.viewportDp.second,
                inputs = preview.parameterValues.mapValues { (_, value) ->
                    value?.toString() ?: "null"
                },
                sourceLine = preview.sourceLine,
            )
        }
}
