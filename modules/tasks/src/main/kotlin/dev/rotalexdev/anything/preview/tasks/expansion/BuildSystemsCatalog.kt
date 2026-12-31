package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Build system / package manager / language / runtime catalog.
 */
/** Build systems, package managers, languages, runtimes (chunk A, 52 entries). */
public object BuildSystemChunkA {
    /** Entries in chunk A. */
    public val entries: List<BuildSystemDescriptor> = listOf(
        BuildSystemDescriptor(
            name = "gradle",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "maven",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "bazel",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "buck2",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "pants",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "please",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "scons",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "cmake",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "meson",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "ninja",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "make",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "autotools",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "qmake",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "premake",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "xcodebuild",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "msbuild",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "dotnet",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "cargo",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "go-build",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "npm-scripts",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "yarn",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "pnpm",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "bun",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "deno",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "webpack",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "vite",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "rollup",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "esbuild",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "parcel",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "turbopack",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "swc",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "babel",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "tsc",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "mix",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "rebar3",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "sbt",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "mill",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "bleep",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "cabal",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "stack",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "dune",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "opam",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "swiftpm",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "cocoapods",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "carthage",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "conan",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "vcpkg",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "spack",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "nix",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "guix",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "bazelisk",
            category = "build-system",
            isBuildSystem = true,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "maven-central",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
    )
}

/** Build systems, package managers, languages, runtimes (chunk B, 52 entries). */
public object BuildSystemChunkB {
    /** Entries in chunk B. */
    public val entries: List<BuildSystemDescriptor> = listOf(
        BuildSystemDescriptor(
            name = "google-maven",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "jitpack",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "gradle-plugin-portal",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "npm-registry",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "yarn-registry",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "pypi",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "conda-forge",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "crates-io",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "nuget-gallery",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "rubygems",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "packagist",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "hex-pm",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "hackage",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "cocoapods-trunk",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "swift-package-index",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "homebrew",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "apt",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "dnf",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "pacman",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "apk",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "chocolatey",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "winget",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "scoop",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "docker-hub",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "ghcr",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "quay",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "gcr",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "ecr",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "acr",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "artifactory",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "nexus",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "github-packages",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "gitlab-package-registry",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "bitbucket-downloads",
            category = "package-manager",
            isBuildSystem = false,
            supportsCache = true,
        ),
        BuildSystemDescriptor(
            name = "kotlin",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "java",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "scala",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "groovy",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "clojure",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "python",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "javascript",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "typescript",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "rust",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "go",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "c",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "cpp",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "csharp",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "fsharp",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "swift",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "objective-c",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "ruby",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "php",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
    )
}

/** Build systems, package managers, languages, runtimes (chunk C, 52 entries). */
public object BuildSystemChunkC {
    /** Entries in chunk C. */
    public val entries: List<BuildSystemDescriptor> = listOf(
        BuildSystemDescriptor(
            name = "perl",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "lua",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "haskell",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "ocaml",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "erlang",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "elixir",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "dart",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "zig",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "nim",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "crystal",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "julia",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "r",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "matlab",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "sql",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "graphql",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "protobuf",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "thrift",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "avro",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "wasm",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "glsl",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "hlsl",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "metal",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "cuda",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "opencl",
            category = "language",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "jvm",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "android-runtime",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "kotlin-native",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "kotlin-js",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "kotlin-wasm",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "node",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "deno-runtime",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "bun-runtime",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "python-cpython",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "pypy",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "ruby-mri",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "php-zend",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "dotnet-runtime",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "mono",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "go-runtime",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "rust-native",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "swift-runtime",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "erlang-beam",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "elixir-beam",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "haskell-ghc",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "ocaml-native",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "dart-vm",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "flutter-engine",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "react-native-hermes",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "v8",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "javascriptcore",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "spidermonkey",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
        BuildSystemDescriptor(
            name = "quickjs",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
    )
}

/** Build systems, package managers, languages, runtimes (chunk D, 1 entries). */
public object BuildSystemChunkD {
    /** Entries in chunk D. */
    public val entries: List<BuildSystemDescriptor> = listOf(
        BuildSystemDescriptor(
            name = "graalvm",
            category = "runtime",
            isBuildSystem = false,
            supportsCache = false,
        ),
    )
}

/** Build systems, package managers, languages, runtimes: full catalog aggregated from 4 chunk(s). */
public object BuildSystemCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<BuildSystemDescriptor> =
        BuildSystemChunkA.entries + BuildSystemChunkB.entries + BuildSystemChunkC.entries + BuildSystemChunkD.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a build system, package manager, language, or runtime. */
public data class BuildSystemDescriptor(
    public val name: String,
    public val category: String,
    public val isBuildSystem: Boolean,
    public val supportsCache: Boolean,
) {
    init {
        require(name.isNotBlank()) { "BuildSystemDescriptor.name must not be blank" }
    }
}

/** Lookups over build systems and friends. */
public object BuildSystems {
    /** Descriptor by name, or null. */
    public fun byName(name: String): BuildSystemDescriptor? =
        BuildSystemCatalog.entries.firstOrNull { descriptor -> descriptor.name == name }

    /** Entries of one category. */
    public fun ofCategory(category: String): List<BuildSystemDescriptor> =
        BuildSystemCatalog.entries.filter { descriptor -> descriptor.category == category }

    /** Build systems only. */
    public fun allBuildSystems(): List<BuildSystemDescriptor> =
        BuildSystemCatalog.entries.filter { descriptor -> descriptor.isBuildSystem }

    /** True when [name] is known. */
    public fun isKnown(name: String): Boolean = byName(name) != null
}
