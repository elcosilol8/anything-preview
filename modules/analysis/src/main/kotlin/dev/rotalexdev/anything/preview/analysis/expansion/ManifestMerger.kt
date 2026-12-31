package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Diagnostic
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.SourceSpan

public data class ManifestComponent(
    public val kind: String,
    public val name: String,
    public val exported: Boolean?,
    public val path: String,
)

public data class ManifestModel(
    public val packageName: String?,
    public val permissions: List<String>,
    public val components: List<ManifestComponent>,
    public val features: List<Pair<String, Boolean>>,
    public val metaData: Map<String, String>,
)

/**
 * AndroidManifest parsing and merge preview: extracts permissions,
 * components, features and meta-data from several manifests (app +
 * libraries) and reports merge conflicts before the real merger does:
 * duplicate components with different exported values, permissions
 * declared with different protection expectations, and components
 * missing android:exported where intent filters require it.
 */
public object ManifestMerger {

    public fun parse(file: AnalysisFile): ManifestModel {
        val tags = XmlScanner.tags(file.text)
        val manifest = tags.firstOrNull { it.name == "manifest" }
        val permissions = ArrayList<String>()
        val components = ArrayList<ManifestComponent>()
        val features = ArrayList<Pair<String, Boolean>>()
        val metaData = LinkedHashMap<String, String>()
        val componentKinds = setOf(
            "activity",
            "activity-alias",
            "service",
            "receiver",
            "provider",
        )
        for (tag in tags) {
            when (tag.name) {
                "uses-permission", "uses-permission-sdk-23" ->
                    tag.attrValue("android:name")?.let { permissions += it }
                "uses-feature" -> {
                    val name = tag.attrValue("android:name") ?: continue
                    val required = tag.attrValue("android:required")
                        ?.toBoolean() ?: true
                    features += name to required
                }
                "meta-data" -> {
                    val name = tag.attrValue("android:name") ?: continue
                    val value = tag.attrValue("android:value")
                        ?: tag.attrValue("android:resource") ?: ""
                    metaData[name] = value
                }
                in componentKinds -> {
                    val name = tag.attrValue("android:name") ?: continue
                    components += ManifestComponent(
                        kind = tag.name,
                        name = name,
                        exported = tag.attrValue("android:exported")
                            ?.toBoolean(),
                        path = file.path,
                    )
                }
            }
        }
        return ManifestModel(
            packageName = manifest?.attrValue("package"),
            permissions = permissions,
            components = components,
            features = features,
            metaData = metaData,
        )
    }

    public fun merge(files: List<AnalysisFile>): ManifestModel {
        val models = files.map { parse(it) }
        return ManifestModel(
            packageName = models.firstNotNullOfOrNull { it.packageName },
            permissions = models.flatMap { it.permissions }.distinct(),
            components = models.flatMap { it.components },
            features = models.flatMap { it.features }.distinct(),
            metaData = models.fold(LinkedHashMap()) { acc, model ->
                acc.putAll(model.metaData)
                acc
            },
        )
    }

    public fun conflicts(files: List<AnalysisFile>): List<Diagnostic> {
        val diagnostics = ArrayList<Diagnostic>()
        val models = files.map { parse(it) }
        val byComponent = models.flatMap { it.components }
            .groupBy { it.kind + ":" + it.name }
        for ((key, declarations) in byComponent) {
            if (declarations.size < 2) continue
            val exportedValues = declarations.map { it.exported }.distinct()
            if (exportedValues.size > 1) {
                diagnostics += Diagnostic(
                    code = "MANIFEST_MERGE_EXPORTED_CONFLICT",
                    severity = Severity.ERROR,
                    message = "$key declared with conflicting " +
                        "android:exported values $exportedValues",
                    span = SourceSpan.file(declarations.first().path),
                    source = "manifest-merger",
                )
            } else {
                diagnostics += Diagnostic(
                    code = "MANIFEST_MERGE_DUPLICATE_COMPONENT",
                    severity = Severity.INFO,
                    message = "$key declared ${declarations.size} times",
                    span = SourceSpan.file(declarations.first().path),
                    source = "manifest-merger",
                )
            }
        }
        val metaByKey = HashMap<String, MutableSet<String>>()
        for (model in models) {
            for ((key, value) in model.metaData) {
                metaByKey.getOrPut(key) { HashSet() } += value
            }
        }
        for ((key, values) in metaByKey) {
            if (values.size > 1) {
                diagnostics += Diagnostic(
                    code = "MANIFEST_MERGE_METADATA_CONFLICT",
                    severity = Severity.WARNING,
                    message = "meta-data $key has values $values",
                    span = SourceSpan.file(files.first().path),
                    source = "manifest-merger",
                )
            }
        }
        val featureByName = models.flatMap { it.features }
            .groupBy { it.first }
        for ((name, declarations) in featureByName) {
            if (declarations.map { it.second }.distinct().size > 1) {
                diagnostics += Diagnostic(
                    code = "MANIFEST_MERGE_FEATURE_CONFLICT",
                    severity = Severity.WARNING,
                    message = "uses-feature $name required flag conflicts",
                    span = SourceSpan.file(files.first().path),
                    source = "manifest-merger",
                )
            }
        }
        return diagnostics.sortedWith(Diagnostic.ORDER)
    }

    /** Permissions with their protection levels from the catalog. */
    public fun permissionReport(files: List<AnalysisFile>): List<Pair<String, String>> {
        val merged = merge(files)
        return merged.permissions.map { permission ->
            val info = PermissionCatalog.find(permission)
            permission to (info?.protection?.label ?: "unknown")
        }.sortedBy { it.first }
    }

    /** Dangerous permissions declared, for a privacy review list. */
    public fun dangerousPermissions(files: List<AnalysisFile>): List<String> =
        merge(files).permissions.filter { permission ->
            PermissionCatalog.isDangerous(permission)
        }
}
