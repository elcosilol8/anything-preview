package dev.rotalexdev.anything.preview.compose.lane4

import dev.rotalexdev.anything.preview.compose.lane4Main

/**
 * Main-runner entry point for the lane 4 suite (Lane4TestMain.kt). It
 * lives in this subpackage because the suite body shares package
 * `dev.rotalexdev.anything.preview.compose` with ComposePreviewTest,
 * and two top-level `main()` functions in one package do not compile.
 */
public fun main() {
    lane4Main()
}
