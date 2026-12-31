package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Analysis tool catalog.
 */
/** Analysis tools by category (chunk A, 52 entries). */
public object AnalysisToolChunkA {
    /** Entries in chunk A. */
    public val entries: List<AnalysisToolDescriptor> = listOf(
        AnalysisToolDescriptor(
            name = "detekt",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "ktlint",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "android-lint",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "spotless",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "checkstyle",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "pmd",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "spotbugs",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "error-prone",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "nullaway",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "sonarqube",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "sonarcloud",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "qodana",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "codeql",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "semgrep",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "snyk-code",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "codeclimate",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "codacy",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "deepsource",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "github-super-linter",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "trunk",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "pre-commit",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "lint-staged",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "eslint",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "prettier",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "stylelint",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "ruff",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "flake8",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "pylint",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "mypy",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "clippy",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "rustfmt",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "golangci-lint",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "staticcheck",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "swiftlint",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "swiftformat",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "rubocop",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "phpstan",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "psalm",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "detekt-formatting",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "ktfmt",
            category = "linter",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "jacoco",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "kover",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "cobertura",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "lcov",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "gcov",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "llvm-cov",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "istanbul",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "nyc",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "coverage-py",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "simplecov",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "tarpaulin",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "grcov",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
    )
}

/** Analysis tools by category (chunk B, 52 entries). */
public object AnalysisToolChunkB {
    /** Entries in chunk B. */
    public val entries: List<AnalysisToolDescriptor> = listOf(
        AnalysisToolDescriptor(
            name = "codecov",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "coveralls",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "sonarqube-coverage",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "qodana-coverage",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "openclover",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "dotcover",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "ncover",
            category = "coverage",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "snyk",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "dependabot",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "renovate",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "owasp-dependency-check",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "trivy",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "grype",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "syft",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "gitleaks",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "trufflehog",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "detect-secrets",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "git-secrets",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "bandit",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "brakeman",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "gosec",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "cargo-audit",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "npm-audit",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "pip-audit",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "osv-scanner",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "scorecard",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "sigstore",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "cosign",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "in-toto",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "slsa-verifier",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "step-security",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "socket",
            category = "security",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "androidx-benchmark",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "macrobenchmark",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "microbenchmark",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "jmh",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "kotlinx-benchmark",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "perfetto",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "systrace",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "android-profiler",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "leakcanary",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "strictmode",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "baseline-profile",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "startup-profile",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "r8-full-mode",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "app-size-analyzer",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "apk-analyzer",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "dex-method-count",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "method-count",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "classyshark",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "jadx",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "bytecode-viewer",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
    )
}

/** Analysis tools by category (chunk C, 24 entries). */
public object AnalysisToolChunkC {
    /** Entries in chunk C. */
    public val entries: List<AnalysisToolDescriptor> = listOf(
        AnalysisToolDescriptor(
            name = "proguardgui",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "retrace",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "mapping-retrace",
            category = "performance",
            runsInCi = true,
            producesReport = true,
        ),
        AnalysisToolDescriptor(
            name = "dokka",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "javadoc",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "kdoc",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "mkdocs",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "docusaurus",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "hugo",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "jekyll",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "sphinx",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "typedoc",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "jsdoc",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "rustdoc",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "godoc",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "yard",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "phpdoc",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "doxygen",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "mdbook",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "gitbook",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "readthedocs",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "antora",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "asciidoctor",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
        AnalysisToolDescriptor(
            name = "pandoc",
            category = "docs",
            runsInCi = true,
            producesReport = false,
        ),
    )
}

/** Analysis tools by category: full catalog aggregated from 3 chunk(s). */
public object AnalysisToolCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<AnalysisToolDescriptor> =
        AnalysisToolChunkA.entries + AnalysisToolChunkB.entries + AnalysisToolChunkC.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of an analysis tool. */
public data class AnalysisToolDescriptor(
    public val name: String,
    public val category: String,
    public val runsInCi: Boolean,
    public val producesReport: Boolean,
) {
    init {
        require(name.isNotBlank()) { "AnalysisToolDescriptor.name must not be blank" }
    }
}

/** Lookups over the analysis-tool catalog. */
public object AnalysisTools {
    /** Descriptor by name, or null. */
    public fun byName(name: String): AnalysisToolDescriptor? =
        AnalysisToolCatalog.entries.firstOrNull { descriptor -> descriptor.name == name }

    /** Tools of one category. */
    public fun ofCategory(category: String): List<AnalysisToolDescriptor> =
        AnalysisToolCatalog.entries.filter { descriptor -> descriptor.category == category }

    /** True when [name] is known. */
    public fun isKnown(name: String): Boolean = byName(name) != null
}
