package dev.rotalexdev.anything.preview.platform.expansion.extension.config

/*
 * Extension configuration schemas and validation.
 *
 * Settings are declared as typed fields with defaults and constraints;
 * user values are validated and coerced, with every problem reported
 * instead of failing on the first one.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionDomain

/** Kind of a configuration field. */
public enum class ConfigFieldKind {
    STRING,
    INTEGER,
    BOOLEAN,
    DECIMAL,
    ENUM,
    STRING_LIST,
    PATH,
    COLOR,
    DURATION,
    REGEX,
    URL,
}

/** One declared setting. */
public data class ConfigField(
    public val key: String,
    public val kind: ConfigFieldKind,
    public val defaultValue: String,
    public val description: String,
    public val allowedValues: List<String> = emptyList(),
    public val minValue: Long? = null,
    public val maxValue: Long? = null,
) {
    init {
        require(key.isNotBlank()) { "config key must not be blank" }
        require(description.isNotBlank()) { "description required for " + key }
    }

    public fun namespace(): String = key.substringBefore('.', key)
}

/** One validation problem. */
public data class ConfigProblem(public val key: String, public val message: String, public val value: String)

/** Validated configuration values with typed accessors. */
public class ConfigValues(private val values: Map<String, String>) {
    public fun raw(key: String): String? = values[key]

    public fun string(key: String, fallback: String = ""): String = values[key] ?: fallback

    public fun integer(key: String, fallback: Int = 0): Int = values[key]?.toIntOrNull() ?: fallback

    public fun long(key: String, fallback: Long = 0L): Long = values[key]?.toLongOrNull() ?: fallback

    public fun boolean(key: String, fallback: Boolean = false): Boolean =
        values[key]?.toBooleanStrictOrNull() ?: fallback

    public fun decimal(key: String, fallback: Double = 0.0): Double = values[key]?.toDoubleOrNull() ?: fallback

    public fun stringList(key: String): List<String> =
        values[key]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    public fun keys(): Set<String> = values.keys

    public fun asMap(): Map<String, String> = values.toMap()
}

/** Schema of settings one extension declares. */
public class ConfigSchema(public val ownerId: String, public val fields: List<ConfigField>) {
    init {
        val duplicates = fields.groupBy { it.key }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate config keys: " + duplicates.sorted() }
    }

    public fun field(key: String): ConfigField? = fields.firstOrNull { it.key == key }

    public fun defaults(): ConfigValues = ConfigValues(fields.associate { it.key to it.defaultValue })

    /** Merges user values over defaults, validating every field. */
    public fun validate(userValues: Map<String, String>): Pair<ConfigValues, List<ConfigProblem>> {
        val problems = ArrayList<ConfigProblem>()
        val merged = LinkedHashMap<String, String>()
        for (field in fields) {
            val value = userValues[field.key] ?: field.defaultValue
            val problem = validateField(field, value)
            if (problem != null) {
                problems.add(problem)
                merged[field.key] = field.defaultValue
            } else {
                merged[field.key] = value
            }
        }
        for (key in userValues.keys) {
            if (field(key) == null) {
                problems.add(ConfigProblem(key, "unknown setting", userValues[key] ?: ""))
            }
        }
        return ConfigValues(merged) to problems
    }

    private fun validateField(field: ConfigField, value: String): ConfigProblem? {
        val problem = when (field.kind) {
            ConfigFieldKind.STRING -> null
            ConfigFieldKind.INTEGER -> checkInteger(field, value)
            ConfigFieldKind.BOOLEAN ->
                if (value.toBooleanStrictOrNull() == null) "not a boolean" else null
            ConfigFieldKind.DECIMAL ->
                if (value.toDoubleOrNull() == null) "not a decimal" else null
            ConfigFieldKind.ENUM ->
                if (field.allowedValues.isNotEmpty() && value !in field.allowedValues) {
                    "must be one of " + field.allowedValues
                } else {
                    null
                }
            ConfigFieldKind.STRING_LIST -> null
            ConfigFieldKind.PATH ->
                if (value.contains("..")) "path must not contain .." else null
            ConfigFieldKind.COLOR -> checkColor(value)
            ConfigFieldKind.DURATION -> checkDuration(value)
            ConfigFieldKind.REGEX -> checkRegex(value)
            ConfigFieldKind.URL -> checkUrl(value)
        }
        return problem?.let { ConfigProblem(field.key, it, value) }
    }

    private fun checkInteger(field: ConfigField, value: String): String? {
        val parsed = value.toLongOrNull() ?: return "not an integer"
        if (field.minValue != null && parsed < field.minValue) return "below minimum " + field.minValue
        if (field.maxValue != null && parsed > field.maxValue) return "above maximum " + field.maxValue
        return null
    }

    private fun checkColor(value: String): String? {
        val hex = value.removePrefix("#")
        val ok = (hex.length == 6 || hex.length == 8) &&
            hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
        return if (ok) null else "not a #RRGGBB or #AARRGGBB color"
    }

    private fun checkDuration(value: String): String? {
        val suffixes = listOf("ms", "s", "m", "h")
        val suffix = suffixes.firstOrNull { value.endsWith(it) } ?: return "duration needs ms/s/m/h"
        val number = value.dropLast(suffix.length).toLongOrNull() ?: return "bad duration number"
        return if (number < 0) "duration must be >= 0" else null
    }

    private fun checkRegex(value: String): String? = try {
        val compiled = Regex(value)
        if (compiled.pattern != value) "invalid regex" else null
    } catch (t: Throwable) {
        if (t is VirtualMachineError) throw t
        "invalid regex: " + (t.message ?: "error")
    }

    private fun checkUrl(value: String): String? = if (value.startsWith("https://") || value.startsWith("http://")) {
        null
    } else {
        "url must start with http:// or https://"
    }

    /** Parses a duration setting into milliseconds. */
    public fun durationMillis(values: ConfigValues, key: String, fallback: Long = 0L): Long {
        val raw = values.raw(key) ?: return fallback
        return parseDurationMillis(raw) ?: fallback
    }

    public companion object {
        public fun parseDurationMillis(raw: String): Long? {
            val units = listOf("ms" to 1L, "s" to 1_000L, "m" to 60_000L, "h" to 3_600_000L)
            for ((suffix, factor) in units) {
                if (raw.endsWith(suffix)) {
                    val number = raw.dropLast(suffix.length).toLongOrNull() ?: return null
                    return number * factor
                }
            }
            return raw.toLongOrNull()
        }
    }
}

/** Domain tag used to group settings in the UI. */
public fun ConfigField.domain(): ExtensionDomain? {
    val head = namespace().uppercase()
    return ExtensionDomain.entries.firstOrNull { it.name == head }
}

/**
 * Setting `tabSize`: spaces per tab.
 * Factory builds the field declaration under a namespace.
 */
public object TabSizeSetting {
    public const val KEY: String = "tabSize"
    public const val DEFAULT: String = "4"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.INTEGER,
        defaultValue = DEFAULT,
        description = "spaces per tab",
        allowedValues = emptyList(),
        minValue = 1L,
        maxValue = 16L,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (integer): spaces per tab, default " + DEFAULT
}

/**
 * Setting `fontSize`: editor font size in px.
 * Factory builds the field declaration under a namespace.
 */
public object FontSizeSetting {
    public const val KEY: String = "fontSize"
    public const val DEFAULT: String = "14"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.INTEGER,
        defaultValue = DEFAULT,
        description = "editor font size in px",
        allowedValues = emptyList(),
        minValue = 8L,
        maxValue = 32L,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (integer): editor font size in px, default " + DEFAULT
}

/**
 * Setting `wordWrap`: soft wrap mode.
 * Factory builds the field declaration under a namespace.
 */
public object WordWrapSetting {
    public const val KEY: String = "wordWrap"
    public const val DEFAULT: String = "off"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.ENUM,
        defaultValue = DEFAULT,
        description = "soft wrap mode",
        allowedValues = listOf("off", "on", "bounded"),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (enum): soft wrap mode, default " + DEFAULT
}

/**
 * Setting `formatOnSave`: format when saving.
 * Factory builds the field declaration under a namespace.
 */
public object FormatOnSaveSetting {
    public const val KEY: String = "formatOnSave"
    public const val DEFAULT: String = "false"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.BOOLEAN,
        defaultValue = DEFAULT,
        description = "format when saving",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (boolean): format when saving, default " + DEFAULT
}

/**
 * Setting `trimTrailingWhitespace`: trim trailing whitespace on save.
 * Factory builds the field declaration under a namespace.
 */
public object TrimTrailingWhitespaceSetting {
    public const val KEY: String = "trimTrailingWhitespace"
    public const val DEFAULT: String = "true"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.BOOLEAN,
        defaultValue = DEFAULT,
        description = "trim trailing whitespace on save",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (boolean): trim trailing whitespace on save, default " + DEFAULT
}

/**
 * Setting `maxPreviewWidth`: preview width in dp.
 * Factory builds the field declaration under a namespace.
 */
public object MaxPreviewWidthSetting {
    public const val KEY: String = "maxPreviewWidth"
    public const val DEFAULT: String = "420"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.INTEGER,
        defaultValue = DEFAULT,
        description = "preview width in dp",
        allowedValues = emptyList(),
        minValue = 200L,
        maxValue = 1200L,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (integer): preview width in dp, default " + DEFAULT
}

/**
 * Setting `previewDevice`: preview device profile.
 * Factory builds the field declaration under a namespace.
 */
public object PreviewDeviceSetting {
    public const val KEY: String = "previewDevice"
    public const val DEFAULT: String = "pixel"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.STRING,
        defaultValue = DEFAULT,
        description = "preview device profile",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (string): preview device profile, default " + DEFAULT
}

/**
 * Setting `showLineNumbers`: show line numbers.
 * Factory builds the field declaration under a namespace.
 */
public object ShowLineNumbersSetting {
    public const val KEY: String = "showLineNumbers"
    public const val DEFAULT: String = "true"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.BOOLEAN,
        defaultValue = DEFAULT,
        description = "show line numbers",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (boolean): show line numbers, default " + DEFAULT
}

/**
 * Setting `bracketPairColorization`: colorize bracket pairs.
 * Factory builds the field declaration under a namespace.
 */
public object BracketPairColorizationSetting {
    public const val KEY: String = "bracketPairColorization"
    public const val DEFAULT: String = "true"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.BOOLEAN,
        defaultValue = DEFAULT,
        description = "colorize bracket pairs",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (boolean): colorize bracket pairs, default " + DEFAULT
}

/**
 * Setting `autoSaveDelay`: delay before auto save.
 * Factory builds the field declaration under a namespace.
 */
public object AutoSaveDelaySetting {
    public const val KEY: String = "autoSaveDelay"
    public const val DEFAULT: String = "1s"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.DURATION,
        defaultValue = DEFAULT,
        description = "delay before auto save",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (duration): delay before auto save, default " + DEFAULT
}

/**
 * Setting `completionDelay`: delay before completion popup.
 * Factory builds the field declaration under a namespace.
 */
public object CompletionDelaySetting {
    public const val KEY: String = "completionDelay"
    public const val DEFAULT: String = "80ms"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.DURATION,
        defaultValue = DEFAULT,
        description = "delay before completion popup",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (duration): delay before completion popup, default " + DEFAULT
}

/**
 * Setting `diagnosticsDelay`: delay before diagnostics.
 * Factory builds the field declaration under a namespace.
 */
public object DiagnosticsDelaySetting {
    public const val KEY: String = "diagnosticsDelay"
    public const val DEFAULT: String = "300ms"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.DURATION,
        defaultValue = DEFAULT,
        description = "delay before diagnostics",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (duration): delay before diagnostics, default " + DEFAULT
}

/**
 * Setting `themeName`: color theme name.
 * Factory builds the field declaration under a namespace.
 */
public object ThemeNameSetting {
    public const val KEY: String = "themeName"
    public const val DEFAULT: String = "default"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.STRING,
        defaultValue = DEFAULT,
        description = "color theme name",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (string): color theme name, default " + DEFAULT
}

/**
 * Setting `accentColor`: accent color.
 * Factory builds the field declaration under a namespace.
 */
public object AccentColorSetting {
    public const val KEY: String = "accentColor"
    public const val DEFAULT: String = "#4CC9F0"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.COLOR,
        defaultValue = DEFAULT,
        description = "accent color",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (color): accent color, default " + DEFAULT
}

/**
 * Setting `backgroundColor`: background color.
 * Factory builds the field declaration under a namespace.
 */
public object BackgroundColorSetting {
    public const val KEY: String = "backgroundColor"
    public const val DEFAULT: String = "#0A1128"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.COLOR,
        defaultValue = DEFAULT,
        description = "background color",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (color): background color, default " + DEFAULT
}

/**
 * Setting `excludedPaths`: paths excluded from indexing.
 * Factory builds the field declaration under a namespace.
 */
public object ExcludedPathsSetting {
    public const val KEY: String = "excludedPaths"
    public const val DEFAULT: String = "build,.git"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.STRING_LIST,
        defaultValue = DEFAULT,
        description = "paths excluded from indexing",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (string_list): paths excluded from indexing, default " + DEFAULT
}

/**
 * Setting `includedExtensions`: file extensions to index.
 * Factory builds the field declaration under a namespace.
 */
public object IncludedExtensionsSetting {
    public const val KEY: String = "includedExtensions"
    public const val DEFAULT: String = "kt,xml,json"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.STRING_LIST,
        defaultValue = DEFAULT,
        description = "file extensions to index",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (string_list): file extensions to index, default " + DEFAULT
}

/**
 * Setting `sdkPath`: path to the SDK.
 * Factory builds the field declaration under a namespace.
 */
public object SdkPathSetting {
    public const val KEY: String = "sdkPath"
    public const val DEFAULT: String = ""

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.PATH,
        defaultValue = DEFAULT,
        description = "path to the SDK",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (path): path to the SDK, default " + DEFAULT
}

/**
 * Setting `javaHome`: path to the JDK.
 * Factory builds the field declaration under a namespace.
 */
public object JavaHomeSetting {
    public const val KEY: String = "javaHome"
    public const val DEFAULT: String = ""

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.PATH,
        defaultValue = DEFAULT,
        description = "path to the JDK",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (path): path to the JDK, default " + DEFAULT
}

/**
 * Setting `telemetryEnabled`: send anonymous telemetry.
 * Factory builds the field declaration under a namespace.
 */
public object TelemetryEnabledSetting {
    public const val KEY: String = "telemetryEnabled"
    public const val DEFAULT: String = "false"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.BOOLEAN,
        defaultValue = DEFAULT,
        description = "send anonymous telemetry",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (boolean): send anonymous telemetry, default " + DEFAULT
}

/**
 * Setting `updateChannel`: update channel.
 * Factory builds the field declaration under a namespace.
 */
public object UpdateChannelSetting {
    public const val KEY: String = "updateChannel"
    public const val DEFAULT: String = "stable"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.ENUM,
        defaultValue = DEFAULT,
        description = "update channel",
        allowedValues = listOf("stable", "beta", "nightly"),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (enum): update channel, default " + DEFAULT
}

/**
 * Setting `proxyUrl`: http proxy url.
 * Factory builds the field declaration under a namespace.
 */
public object ProxyUrlSetting {
    public const val KEY: String = "proxyUrl"
    public const val DEFAULT: String = ""

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.URL,
        defaultValue = DEFAULT,
        description = "http proxy url",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (url): http proxy url, default " + DEFAULT
}

/**
 * Setting `searchRegex`: default search pattern.
 * Factory builds the field declaration under a namespace.
 */
public object SearchRegexSetting {
    public const val KEY: String = "searchRegex"
    public const val DEFAULT: String = ".*"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.REGEX,
        defaultValue = DEFAULT,
        description = "default search pattern",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (regex): default search pattern, default " + DEFAULT
}

/**
 * Setting `zoomLevel`: workbench zoom factor.
 * Factory builds the field declaration under a namespace.
 */
public object ZoomLevelSetting {
    public const val KEY: String = "zoomLevel"
    public const val DEFAULT: String = "1.0"

    public fun field(namespace: String): ConfigField = ConfigField(
        key = namespace + "." + KEY,
        kind = ConfigFieldKind.DECIMAL,
        defaultValue = DEFAULT,
        description = "workbench zoom factor",
        allowedValues = emptyList(),
        minValue = null,
        maxValue = null,
    )

    public fun isDefault(values: ConfigValues, namespace: String): Boolean =
        values.string(namespace + "." + KEY, DEFAULT) == DEFAULT

    public fun describe(namespace: String): String =
        namespace + "." + KEY + " (decimal): workbench zoom factor, default " + DEFAULT
}
