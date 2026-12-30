#!/usr/bin/env kotlin
/*
 * Optional external-dependency example for preview-apis.
 *
 * The library itself has zero mandatory dependencies. This script shows how
 * an external library is pulled in when one is wanted: @file:DependsOn
 * resolves the artifact (and its transitives) from Maven Central into the
 * local Maven repository (~/.m2) on first run and reuses the cache after.
 *
 * Run directly:   kotlin deps/serialization-json.main.kts
 * Or via build:   kotlin build.main.kts resolve-deps
 */
@file:Repository("https://repo.maven.apache.org/maven2/")
@file:DependsOn("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

val report = buildJsonObject {
    put("project", "preview-apis")
    put("externalDependency", "org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")
    putJsonArray("apis") {
        add(
            buildJsonObject {
                put("id", 7)
                put("name", "TaskGraph")
            },
        )
        add(
            buildJsonObject {
                put("id", 9)
                put("name", "VirtualFileSystem")
            },
        )
        add(
            buildJsonObject {
                put("id", 10)
                put("name", "Analyzer")
            },
        )
    }
    putJsonObject("resolution") {
        put("mechanism", "@file:DependsOn")
        put("repository", "Maven Central")
        put("mandatory", false)
    }
}

println(Json { prettyPrint = true }.encodeToString(report))
