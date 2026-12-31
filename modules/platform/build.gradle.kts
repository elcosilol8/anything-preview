// :modules:platform — Platform APIs: incremental parser, quickfix, extension points, completion, index.
plugins {
    id("anything.kotlin-library")
}

// Historical main-runner suites owned by this module (see
// anything.kotlin-library): task name -> main class. `test` runs them
// via verifyMainRunners.
val pkg = "dev.rotalexdev.anything.preview.platform"
extra["mainRunners"] = mapOf(
    "verifyPlatform" to "$pkg.PlatformTestMainKt",
    "verifyLaneBParser" to "$pkg.expansion.laneb.parser.ParserExpansionTestKt",
    "verifyLaneBQuickFix" to "$pkg.expansion.laneb.quickfix.QuickFixExpansionTestKt",
    "verifyLaneC" to "$pkg.expansion.LaneCTestMainKt",
)
