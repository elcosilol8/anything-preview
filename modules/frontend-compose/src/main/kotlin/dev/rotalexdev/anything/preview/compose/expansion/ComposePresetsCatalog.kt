package dev.rotalexdev.anything.preview.compose.expansion

public object ComposePresets {
    public val all: List<ComposePresetSpec> =
        ComposePresetsChunk01.entries +
            ComposePresetsChunk02.entries
}
