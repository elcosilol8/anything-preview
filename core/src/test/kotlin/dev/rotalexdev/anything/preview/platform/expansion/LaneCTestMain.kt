package dev.rotalexdev.anything.preview.platform.expansion

import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.android.androidCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.commands.commandsCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.compose.composeCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.css.cssCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.gradle.gradleCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.html.htmlCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.icons.iconsCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.kotlin.kotlinCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.kotlintypes.kotlintypesCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.materialtokens.materialtokensCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.modifiers.modifiersCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.permissions.permissionsCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.resources.resourcesCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.snippets.snippetsCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.sql.sqlCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.structured.structuredCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.xmlattrs.xmlattrsCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.catalog.xmlviews.xmlviewsCatalog
import dev.rotalexdev.anything.preview.platform.expansion.completion.context.ContextClassifier
import dev.rotalexdev.anything.preview.platform.expansion.completion.context.ContextKind
import dev.rotalexdev.anything.preview.platform.expansion.completion.contributors.CatalogContributor
import dev.rotalexdev.anything.preview.platform.expansion.completion.contributors.CompletionEngineX
import dev.rotalexdev.anything.preview.platform.expansion.completion.contributors.DocumentWordContributor
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CatalogEntry
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CompletionRequest
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.ItemKind
import dev.rotalexdev.anything.preview.platform.expansion.completion.index.SymbolIndexBuilder
import dev.rotalexdev.anything.preview.platform.expansion.completion.insert.InsertionEngine
import dev.rotalexdev.anything.preview.platform.expansion.completion.ranking.FuzzyMatcher
import dev.rotalexdev.anything.preview.platform.expansion.completion.ranking.RankingPipeline
import dev.rotalexdev.anything.preview.platform.expansion.completion.ranking.RecencyWeigher
import dev.rotalexdev.anything.preview.platform.expansion.completion.session.CompletionSession
import dev.rotalexdev.anything.preview.platform.expansion.completion.snippet.SnippetExpander
import dev.rotalexdev.anything.preview.platform.expansion.completion.snippet.SnippetParser
import dev.rotalexdev.anything.preview.platform.expansion.completion.snippet.SnippetTransforms
import dev.rotalexdev.anything.preview.platform.expansion.extension.capability.CapabilityContext
import dev.rotalexdev.anything.preview.platform.expansion.extension.capability.CapabilityNegotiator
import dev.rotalexdev.anything.preview.platform.expansion.extension.capability.CapabilityPolicy
import dev.rotalexdev.anything.preview.platform.expansion.extension.capability.GrantSet
import dev.rotalexdev.anything.preview.platform.expansion.extension.capability.NetworkCapabilityCheck
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.build.buildPointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.collaboration.collaborationPointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.data.dataPointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.debug.debugPointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.editor.editorPointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.language.languagePointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.preview.previewPointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.test.testPointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.theme.themePointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.tooling.toolingPointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.vcs.vcsPointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.catalog.workbench.workbenchPointCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.config.ConfigField
import dev.rotalexdev.anything.preview.platform.expansion.extension.config.ConfigFieldKind
import dev.rotalexdev.anything.preview.platform.expansion.extension.config.ConfigSchema
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityKind
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionDomain
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionId
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.GuardedOutcome
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.LifecyclePhase
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.PluginManifest
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SandboxTier
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SemanticVersion
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.VersionRange
import dev.rotalexdev.anything.preview.platform.expansion.extension.dependency.DependencyResolver
import dev.rotalexdev.anything.preview.platform.expansion.extension.dependency.ResolutionResult
import dev.rotalexdev.anything.preview.platform.expansion.extension.diagnostics.LatencyStats
import dev.rotalexdev.anything.preview.platform.expansion.extension.dsl.editorCatalog
import dev.rotalexdev.anything.preview.platform.expansion.extension.dsl.extensionPoint
import dev.rotalexdev.anything.preview.platform.expansion.extension.dsl.pluginManifest
import dev.rotalexdev.anything.preview.platform.expansion.extension.dsl.previewPoint
import dev.rotalexdev.anything.preview.platform.expansion.extension.event.ExtensionEvent
import dev.rotalexdev.anything.preview.platform.expansion.extension.event.ExtensionEventBus
import dev.rotalexdev.anything.preview.platform.expansion.extension.lifecycle.ActivationEvent
import dev.rotalexdev.anything.preview.platform.expansion.extension.lifecycle.ActivationIndex
import dev.rotalexdev.anything.preview.platform.expansion.extension.lifecycle.LifecycleGraph
import dev.rotalexdev.anything.preview.platform.expansion.extension.lifecycle.LifecycleManager
import dev.rotalexdev.anything.preview.platform.expansion.extension.lifecycle.TransitionResult
import dev.rotalexdev.anything.preview.platform.expansion.extension.registry.ExtensionPointRegistry
import dev.rotalexdev.anything.preview.platform.expansion.extension.registry.RegisteredExtension
import dev.rotalexdev.anything.preview.platform.expansion.extension.sandbox.HostPolicy
import dev.rotalexdev.anything.preview.platform.expansion.extension.sandbox.PathPolicy
import dev.rotalexdev.anything.preview.platform.expansion.extension.sandbox.QuotaTracker
import dev.rotalexdev.anything.preview.platform.expansion.extension.sandbox.SandboxContext
import dev.rotalexdev.anything.preview.platform.expansion.extension.sandbox.SandboxEngine
import dev.rotalexdev.anything.preview.platform.expansion.extension.sandbox.SandboxQuota
import dev.rotalexdev.anything.preview.platform.expansion.extension.sandbox.SandboxRequest
import dev.rotalexdev.anything.preview.platform.expansion.extension.sandbox.SandboxResource
import dev.rotalexdev.anything.preview.platform.expansion.extension.security.Fingerprints
import dev.rotalexdev.anything.preview.platform.expansion.extension.security.PermissionPrompt
import dev.rotalexdev.anything.preview.platform.expansion.extension.security.TrustStore
import dev.rotalexdev.anything.preview.platform.expansion.extension.versioning.ApiDiffer

private var checks = 0

private fun check(condition: Boolean, message: String) {
    checks++
    if (!condition) throw AssertionError("FAILED: " + message)
}

private fun <T> checkEquals(expected: T, actual: T, message: String) {
    checks++
    if (expected != actual) {
        throw AssertionError("FAILED: " + message + " expected=" + expected + " actual=" + actual)
    }
}

private fun manifest(
    id: String,
    capabilities: List<CapabilityKind> = listOf(CapabilityKind.READ_FILES),
    tier: SandboxTier = SandboxTier.STANDARD,
    dependencies: List<String> = emptyList(),
): PluginManifest = PluginManifest(
    id = id,
    displayName = id,
    version = "1.2.0",
    publisher = "test",
    points = listOf("editor.document.onDidOpen"),
    capabilities = capabilities,
    tier = tier,
    dependencies = dependencies,
)

private fun testCoreTypes() {
    val id = ExtensionId("editor.document.onDidOpen")
    checkEquals("editor", id.namespace(), "namespace")
    checkEquals("onDidOpen", id.leaf(), "leaf")
    check(id.isUnder("editor.document"), "isUnder")
    checkEquals("editor.document", id.parent()?.value, "parent")
    val version = SemanticVersion.parse("1.2.3-beta")
    checkEquals(1, version.major, "major")
    check(SemanticVersion(1, 2, 3) > version, "release after prerelease")
    check(VersionRange.caret(SemanticVersion(1, 2, 0)).contains(SemanticVersion(1, 9, 0)), "caret")
    check(!VersionRange.caret(SemanticVersion(1, 2, 0)).contains(SemanticVersion(2, 0, 0)), "caret max")
    check(VersionRange.tilde(SemanticVersion(1, 2, 0)).contains(SemanticVersion(1, 2, 9)), "tilde")
    val intersection = VersionRange.caret(SemanticVersion(1, 0, 0))
        .intersect(VersionRange.tilde(SemanticVersion(1, 2, 0)))
    check(intersection != null && intersection.contains(SemanticVersion(1, 2, 5)), "intersect")
}

private fun testRegistryAndLifecycle() {
    val registry = ExtensionPointRegistry(clockMillis = { 1000L }, maxConsecutiveFailures = 2)
    registry.declareAll(editorPointCatalog)
    check(registry.allSpecs().size == editorPointCatalog.size, "declared catalog")
    check(registry.specsInDomain(ExtensionDomain.EDITOR).isNotEmpty(), "domain query")
    val point = editorPointCatalog.first()
    check(
        registry.register(RegisteredExtension("ext.a", point.id, 10, manifest("a"))),
        "register known point",
    )
    check(
        !registry.register(RegisteredExtension("ext.b", "no.such.point", 0, manifest("b"))),
        "reject unknown point",
    )
    val outcomes = registry.invokeAll(point.id) { it.extensionId }
    check(outcomes.single() is GuardedOutcome.Success, "invoke success")
    repeat(2) {
        registry.invokeAll(point.id) { throw IllegalStateException("boom") }
    }
    check(registry.isQuarantined("ext.a"), "quarantine after failures")
    val skipped = registry.invokeAll(point.id) { it.extensionId }
    check(skipped.single() is GuardedOutcome.Skipped, "skipped while quarantined")
    check(registry.rehabilitate("ext.a"), "rehabilitate")
    checkEquals(3L, registry.metrics("ext.a").calls, "metrics calls")
    checkEquals(2L, registry.metrics("ext.a").failures, "metrics failures")

    val manager = LifecycleManager(clockMillis = { 5L })
    manager.register(manifest("p1"))
    val illegal = manager.transition("p1", LifecyclePhase.STARTED)
    check(illegal is TransitionResult.Rejected, "illegal transition rejected")
    val walked = manager.transitionTo("p1", LifecyclePhase.STARTED)
    check(walked is TransitionResult.Accepted, "path walk accepted")
    checkEquals(LifecyclePhase.STARTED, manager.phaseOf("p1"), "phase after walk")
    check(LifecycleGraph.path(LifecyclePhase.DISCOVERED, LifecyclePhase.DISPOSED) != null, "path exists")
    check(LifecycleGraph.path(LifecyclePhase.DISPOSED, LifecyclePhase.ACTIVATED) == null, "no path out")

    val index = ActivationIndex()
    index.register("p1", listOf(ActivationEvent.onLanguage("kotlin")))
    index.register("p2", listOf(ActivationEvent.ON_STARTUP))
    checkEquals(listOf("p1"), index.pluginsFor(ActivationEvent.onLanguage("kotlin")), "activation")
    checkEquals(listOf("p2"), index.eagerPlugins(), "eager")
}

private fun testCapabilitySandboxSecurity() {
    val negotiator = CapabilityNegotiator(
        CapabilityPolicy(workspaceTrusted = true, consented = setOf(CapabilityKind.NETWORK)),
    )
    val result = negotiator.negotiate(
        manifest(
            "net",
            capabilities = listOf(CapabilityKind.NETWORK, CapabilityKind.SECRET_READ),
        ),
    )
    check(CapabilityKind.NETWORK in result.granted(), "network granted with consent")
    check(result.denied().any { it.kind == CapabilityKind.SECRET_READ }, "secret denied in tier")
    val grants = GrantSet("net")
    grants.grant(CapabilityKind.NETWORK, "user")
    check(
        NetworkCapabilityCheck.evaluate(grants, CapabilityContext(host = "example.com")).allowed,
        "network check allows host",
    )
    check(
        !NetworkCapabilityCheck.evaluate(grants, CapabilityContext(host = "localhost")).allowed,
        "network check needs dotted host",
    )
    check(PathPolicy.escapesWorkspace("../secret"), "traversal detected")
    check(PathPolicy.isSensitive(".ssh/id_rsa"), "sensitive path")
    checkEquals("a/c", PathPolicy.normalize("a/b/../c"), "normalize")
    val hosts = HostPolicy(listOf("*.example.com", "api.test.dev"))
    check(hosts.allows("www.example.com"), "wildcard host")
    check(!hosts.allows("example.com"), "wildcard needs subdomain")
    check(hosts.isPrivateAddress("192.168.1.1"), "private address")

    val engine = SandboxEngine(QuotaTracker(SandboxQuota.forTier(SandboxTier.STANDARD)))
    val context = SandboxContext(
        tier = SandboxTier.STANDARD,
        granted = setOf(CapabilityKind.READ_FILES),
    )
    val allowed = engine.evaluate(
        SandboxRequest("p", SandboxResource.FILE_READ, "src/Main.kt", byteCount = 10),
        context,
    )
    check(allowed.allowed, "sandbox allows workspace read")
    val denied = engine.evaluate(
        SandboxRequest("p", SandboxResource.FILE_READ, "../secret", byteCount = 10),
        context,
    )
    check(!denied.allowed, "sandbox denies traversal")

    val fingerprint = Fingerprints.manifestFingerprint(manifest("a"))
    check(Fingerprints.matches(manifest("a"), fingerprint), "fingerprint stable")
    val store = TrustStore()
    check(store.verifyFingerprint(manifest("a")), "first fingerprint recorded")
    check(store.mayRun(manifest("a", tier = SandboxTier.RESTRICTED)), "community restricted may run")
    val prompt = PermissionPrompt(
        "a",
        "Plugin A",
        listOf(CapabilityKind.NETWORK, CapabilityKind.READ_FILES),
        SandboxTier.STANDARD,
    )
    check(prompt.needsPrompt(), "prompt needed for network")
    check(prompt.render().contains("Network"), "prompt renders")
}

private fun testDslDependencyEventConfig() {
    val point = extensionPoint("editor.custom.thing") {
        domain = ExtensionDomain.EDITOR
        contract = "CustomContributor"
        description = "custom point"
        capability(CapabilityKind.UI_CONTRIBUTE)
    }
    checkEquals("CustomContributor", point.contract, "dsl contract")
    val preview = previewPoint("preview.custom.render") {
        contract = "RenderContributor"
        description = "render preview"
    }
    checkEquals(ExtensionDomain.PREVIEW, preview.domain, "preview defaults")
    checkEquals(SandboxTier.RESTRICTED, preview.tier, "preview tier default")
    val catalog = editorCatalog {
        point("editor.a.one") {
            contract = "A"
            description = "a"
        }
        point("editor.b.two") {
            contract = "B"
            description = "b"
        }
    }
    checkEquals(2, catalog.size, "catalog dsl")
    val plugin = pluginManifest("demo") {
        displayName = "Demo"
        contributesTo("editor.a.one")
        dependsOn("base")
    }
    checkEquals(listOf("base"), plugin.dependencies, "manifest dsl")

    val resolver = DependencyResolver(
        listOf(
            manifest("app", dependencies = listOf("lib")),
            manifest("lib", dependencies = listOf("core")),
            manifest("core"),
        ),
    )
    val resolved = resolver.resolve()
    check(resolved is ResolutionResult.Ordered, "resolve ordered")
    checkEquals(
        listOf("core", "lib", "app"),
        (resolved as ResolutionResult.Ordered).plugins.map { it.id },
        "topological order",
    )
    checkEquals(setOf("lib", "core"), resolver.closure("app"), "closure")
    val cyclic = DependencyResolver(
        listOf(
            manifest("a", dependencies = listOf("b")),
            manifest("b", dependencies = listOf("a")),
        ),
    )
    check(cyclic.resolve() is ResolutionResult.Cycle, "cycle detected")
    check(cyclic.findCycle() != null, "cycle path")

    val bus = ExtensionEventBus()
    var received = 0
    bus.subscribe("owner", "editor.*") { received++ }
    bus.publish(ExtensionEvent("editor.documentOpened", "host"))
    bus.publish(ExtensionEvent("preview.renderFinished", "host"))
    checkEquals(1, received, "pattern delivery")
    checkEquals(1, bus.journalFor("editor.*").size, "journal filter")
    var replayed = 0
    bus.replay("preview.*") { replayed++ }
    checkEquals(1, replayed, "replay")

    val schema = ConfigSchema(
        "demo",
        listOf(
            ConfigField("demo.tabSize", ConfigFieldKind.INTEGER, "4", "tab size", minValue = 1, maxValue = 16),
            ConfigField("demo.theme", ConfigFieldKind.ENUM, "dark", "theme", listOf("dark", "light")),
            ConfigField("demo.delay", ConfigFieldKind.DURATION, "300ms", "delay"),
        ),
    )
    val (values, problems) = schema.validate(mapOf("demo.tabSize" to "99", "demo.theme" to "light"))
    checkEquals(1, problems.size, "one config problem")
    checkEquals(4, values.integer("demo.tabSize"), "fallback to default")
    checkEquals("light", values.string("demo.theme"), "valid value kept")
    checkEquals(300L, schema.durationMillis(values, "demo.delay"), "duration parse")

    val summary = LatencyStats.summarize(listOf(10L, 20L, 30L, 40L, 100L))
    checkEquals(30L, summary.p50Millis, "p50")
    checkEquals(100L, summary.maxMillis, "max latency")

    val oldCatalog = listOf(point)
    val newCatalog = listOf(point.copy(description = "changed"), preview)
    val diff = ApiDiffer.diff(
        oldCatalog,
        newCatalog,
        SemanticVersion(1, 0, 0),
        SemanticVersion(1, 1, 0),
    )
    check(diff.isCompatible(), "additive diff compatible")
}

private fun testExtensionCatalogs() {
    val catalogs = listOf(
        editorPointCatalog, previewPointCatalog, languagePointCatalog, buildPointCatalog,
        vcsPointCatalog, debugPointCatalog, testPointCatalog, workbenchPointCatalog,
        dataPointCatalog, themePointCatalog, collaborationPointCatalog, toolingPointCatalog,
    )
    var total = 0
    for (catalog in catalogs) {
        check(catalog.size >= 100, "catalog size " + catalog.size)
        checkEquals(catalog.size, catalog.map { it.id }.distinct().size, "unique point ids")
        check(catalog.all { it.contract.isNotBlank() && it.description.isNotBlank() }, "spec fields")
        total += catalog.size
    }
    check(total >= 1200, "extension catalog total " + total)
    println("extension catalog points: " + total)
}

private fun testCompletionCore() {
    val request = CompletionRequest("val name = pri", 14, "kotlin")
    checkEquals("pri", request.prefix(), "prefix")
    checkEquals("", request.suffix(), "suffix")
    val classified = ContextClassifier.classify(request)
    checkEquals(ContextKind.CODE, classified.kind, "code context")
    val importRequest = CompletionRequest("import kotlin.col", 17, "kotlin")
    checkEquals(ContextKind.IMPORT, ContextClassifier.classify(importRequest).kind, "import context")
    val memberRequest = CompletionRequest("list.ma", 7, "kotlin")
    checkEquals(ContextKind.MEMBER_ACCESS, ContextClassifier.classify(memberRequest).kind, "member")
    val tagRequest = CompletionRequest("<Linear", 7, "xml")
    checkEquals(ContextKind.TAG_NAME, ContextClassifier.classify(tagRequest).kind, "tag context")
    val attrRequest = CompletionRequest("<TextView android:te", 20, "xml")
    check(
        ContextClassifier.classify(attrRequest).kind == ContextKind.ATTRIBUTE_NAME,
        "attribute context",
    )

    check(FuzzyMatcher.exactPrefix("println", "pri").isMatch(), "exact prefix")
    check(FuzzyMatcher.camelInitials("getViewContext", "gvc").isMatch(), "camel initials")
    check(FuzzyMatcher.acronym("layout_width", "lw").isMatch(), "acronym")
    check(FuzzyMatcher.subsequence("println", "prn").isMatch(), "subsequence")
    checkEquals(1, FuzzyMatcher.editDistance("println", "printlm"), "edit distance")
    check(FuzzyMatcher.best("println", "prntln").isMatch(), "typo tolerant")
    check(!FuzzyMatcher.best("println", "xyz").isMatch(), "no match")

    val recency = RecencyWeigher()
    recency.recordAccepted("println")
    val pipeline = RankingPipeline(
        RankingPipeline.defaultPipeline().let { listOf(recency) } +
            listOf(dev.rotalexdev.anything.preview.platform.expansion.completion.ranking.PrefixQualityWeigher),
    )
    val ranked = pipeline.rank(kotlinCatalog, CompletionRequest("pri", 3, "kotlin"), limit = 10)
    check(ranked.isNotEmpty(), "ranked not empty")
    check(ranked.first().entry.label.startsWith("pri"), "prefix first: " + ranked.first().entry.label)
}

private fun testSnippetInsertSession() {
    val parsed = SnippetParser.parse("fun \${1:name}(\${2:params}) {\n    \$0\n}")
    checkEquals(listOf(0, 1, 2), parsed.tabstopIndexes, "tabstops")
    val expansion = SnippetExpander.expand(parsed, choices = mapOf(1 to "greet"))
    check(expansion.text.contains("fun greet(params)"), "expansion text: " + expansion.text)
    checkEquals(listOf(1, 2, 0), expansion.visitOrder, "visit order")
    val choice = SnippetExpander.expandSource("orientation=\${1|vertical,horizontal|}")
    checkEquals("orientation=vertical", choice.text, "choice default")
    val variable = SnippetExpander.expandSource(
        "class \$TM_FILENAME_BASE",
        variables = mapOf("TM_FILENAME_BASE" to "Main"),
    )
    checkEquals("class Main", variable.text, "variable expansion")
    checkEquals("getViewContext", SnippetTransforms.camelCase("get_view_context"), "camel transform")
    checkEquals("get_view_context", SnippetTransforms.snakeCase("getViewContext"), "snake transform")

    val entry = CatalogEntry.simple("println", ItemKind.FUNCTION, "print line", "kotlin")
    val request = CompletionRequest("pri", 3, "kotlin")
    val inserted = InsertionEngine.insert(request, entry.copy(insertText = "println(\$0)"))
    checkEquals("println()", inserted.text, "insert text")
    val withImport = InsertionEngine.insert(
        CompletionRequest("package demo\n\nCol", 17, "kotlin"),
        CatalogEntry.simple("Column", ItemKind.FUNCTION, "layout", "compose"),
        importToAdd = "androidx.compose.foundation.layout.Column",
    )
    check(withImport.text.contains("import androidx.compose.foundation.layout.Column"), "import added")
    checkEquals(
        "androidx.compose.foundation.layout.Column",
        withImport.addedImport,
        "added import reported",
    )

    val engine = CompletionEngineX(
        listOf(
            CatalogContributor("kotlin", kotlinCatalog),
            DocumentWordContributor(),
        ),
    )
    val results = engine.complete(CompletionRequest("val printer = pri", 17, "kotlin"), limit = 20)
    check(results.isNotEmpty(), "engine results")
    val session = CompletionSession(pageSize = 5)
    session.open(CompletionRequest("pri", 3, "kotlin"), results)
    check(session.isShowing(), "session showing")
    val first = session.selected()
    session.moveDown()
    check(session.selected() != first || results.size == 1, "selection moves")
    session.pageDown()
    check(session.visiblePage().isNotEmpty(), "visible page")
    check(session.accept() != null, "accept")
}

private fun testCompletionCatalogs() {
    val catalogs = listOf(
        kotlinCatalog, composeCatalog, modifiersCatalog, xmlviewsCatalog, xmlattrsCatalog,
        htmlCatalog, cssCatalog, resourcesCatalog, gradleCatalog, iconsCatalog, androidCatalog,
        snippetsCatalog, structuredCatalog, kotlintypesCatalog, permissionsCatalog,
        materialtokensCatalog, sqlCatalog, commandsCatalog,
    )
    var total = 0
    for (catalog in catalogs) {
        check(catalog.size >= 60, "completion catalog size " + catalog.size)
        checkEquals(
            catalog.size,
            catalog.map { it.label to it.source }.distinct().size,
            "unique labels per catalog",
        )
        check(catalog.all { it.label.isNotBlank() && it.detail.isNotBlank() }, "entry fields")
        total += catalog.size
    }
    check(total >= 1800, "completion catalog total " + total)
    println("completion catalog entries: " + total)

    val index = SymbolIndexBuilder.build(listOf(kotlinCatalog, composeCatalog, modifiersCatalog))
    check(index.size() > 200, "index size")
    check(index.withPrefix("pri").any { it.label == "println" }, "index prefix")
    check(index.contains("Column"), "index contains")
    check(index.commonPrefix("print").startsWith("print"), "common prefix")
}

public fun main() {
    testCoreTypes()
    testRegistryAndLifecycle()
    testCapabilitySandboxSecurity()
    testDslDependencyEventConfig()
    testExtensionCatalogs()
    testCompletionCore()
    testSnippetInsertSession()
    testCompletionCatalogs()
    println("LaneC tests OK: " + checks + " checks")
}
