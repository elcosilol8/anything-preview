package dev.rotalexdev.anything.preview.app

/**
 * Access to the AboutLibraries metadata (`aboutlibraries.json`)
 * generated at build time by the `exportLibraryDefinitions` task and
 * packaged as a classpath resource in both apps: a generated java
 * resources directory on Android, `processResources` output on
 * desktop. The UI feeds the returned JSON to the AboutLibraries
 * Compose container; `null` means the resource is missing (for
 * example a build that skipped generation), which the UI renders as
 * an empty licenses screen instead of crashing.
 */
public object LibrariesJson {
    /** Classpath location of the generated metadata, at the root. */
    public const val RESOURCE_PATH: String = "/aboutlibraries.json"

    /** Loads the generated libraries JSON, or `null` if absent. */
    public fun loadLibrariesJson(): String? {
        val stream = LibrariesJson::class.java.getResourceAsStream(RESOURCE_PATH)
            ?: Thread.currentThread().contextClassLoader
                ?.getResourceAsStream(RESOURCE_PATH.removePrefix("/"))
            ?: return null
        return runCatching {
            stream.bufferedReader().use { reader -> reader.readText() }
        }.getOrNull()
    }
}

/** Loads the generated libraries JSON, or `null` if absent. */
public fun loadLibrariesJson(): String? = LibrariesJson.loadLibrariesJson()
