package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * CI catalog: actions, runners, triggers, steps.
 */
/** CI actions, runners, triggers, steps (chunk A, 52 entries). */
public object CiEntryChunkA {
    /** Entries in chunk A. */
    public val entries: List<CiEntryDescriptor> = listOf(
        CiEntryDescriptor(
            name = "actions/checkout",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/checkout@v4",
        ),
        CiEntryDescriptor(
            name = "actions/setup-java",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/setup-java@v4",
        ),
        CiEntryDescriptor(
            name = "actions/setup-node",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/setup-node@v4",
        ),
        CiEntryDescriptor(
            name = "actions/setup-python",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/setup-python@v4",
        ),
        CiEntryDescriptor(
            name = "actions/setup-go",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/setup-go@v4",
        ),
        CiEntryDescriptor(
            name = "actions/cache",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/cache@v4",
        ),
        CiEntryDescriptor(
            name = "actions/upload-artifact",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/upload-artifact@v4",
        ),
        CiEntryDescriptor(
            name = "actions/download-artifact",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/download-artifact@v4",
        ),
        CiEntryDescriptor(
            name = "actions/labeler",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/labeler@v4",
        ),
        CiEntryDescriptor(
            name = "actions/stale",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/stale@v4",
        ),
        CiEntryDescriptor(
            name = "actions/first-interaction",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/first-interaction@v4",
        ),
        CiEntryDescriptor(
            name = "gradle/actions/setup-gradle",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: gradle/actions/setup-gradle@v4",
        ),
        CiEntryDescriptor(
            name = "gradle/actions/wrapper-validation",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: gradle/actions/wrapper-validation@v4",
        ),
        CiEntryDescriptor(
            name = "android-actions/setup-android",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: android-actions/setup-android@v4",
        ),
        CiEntryDescriptor(
            name = "reactivecircus/android-emulator-runner",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: reactivecircus/android-emulator-runner@v4",
        ),
        CiEntryDescriptor(
            name = "codecov/codecov-action",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: codecov/codecov-action@v4",
        ),
        CiEntryDescriptor(
            name = "github/codeql-action/init",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: github/codeql-action/init@v4",
        ),
        CiEntryDescriptor(
            name = "github/codeql-action/analyze",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: github/codeql-action/analyze@v4",
        ),
        CiEntryDescriptor(
            name = "docker/build-push-action",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: docker/build-push-action@v4",
        ),
        CiEntryDescriptor(
            name = "docker/login-action",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: docker/login-action@v4",
        ),
        CiEntryDescriptor(
            name = "docker/setup-buildx-action",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: docker/setup-buildx-action@v4",
        ),
        CiEntryDescriptor(
            name = "actions/github-script",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/github-script@v4",
        ),
        CiEntryDescriptor(
            name = "actions/create-release",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/create-release@v4",
        ),
        CiEntryDescriptor(
            name = "softprops/action-gh-release",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: softprops/action-gh-release@v4",
        ),
        CiEntryDescriptor(
            name = "peter-evans/create-pull-request",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: peter-evans/create-pull-request@v4",
        ),
        CiEntryDescriptor(
            name = "dependabot/fetch-metadata",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: dependabot/fetch-metadata@v4",
        ),
        CiEntryDescriptor(
            name = "actions/dependency-review-action",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/dependency-review-action@v4",
        ),
        CiEntryDescriptor(
            name = "ossf/scorecard-action",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: ossf/scorecard-action@v4",
        ),
        CiEntryDescriptor(
            name = "step-security/harden-runner",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: step-security/harden-runner@v4",
        ),
        CiEntryDescriptor(
            name = "actions/configure-pages",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/configure-pages@v4",
        ),
        CiEntryDescriptor(
            name = "actions/deploy-pages",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/deploy-pages@v4",
        ),
        CiEntryDescriptor(
            name = "actions/jekyll-build-pages",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/jekyll-build-pages@v4",
        ),
        CiEntryDescriptor(
            name = "actions/upload-pages-artifact",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/upload-pages-artifact@v4",
        ),
        CiEntryDescriptor(
            name = "ruby/setup-ruby",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: ruby/setup-ruby@v4",
        ),
        CiEntryDescriptor(
            name = "actions/setup-dotnet",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/setup-dotnet@v4",
        ),
        CiEntryDescriptor(
            name = "actions/setup-haskell",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/setup-haskell@v4",
        ),
        CiEntryDescriptor(
            name = "actions/setup-elixir",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/setup-elixir@v4",
        ),
        CiEntryDescriptor(
            name = "actions/setup-r",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/setup-r@v4",
        ),
        CiEntryDescriptor(
            name = "actions/setup-ruby",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/setup-ruby@v4",
        ),
        CiEntryDescriptor(
            name = "actions/attest-build-provenance",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/attest-build-provenance@v4",
        ),
        CiEntryDescriptor(
            name = "actions/attest-sbom",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: actions/attest-sbom@v4",
        ),
        CiEntryDescriptor(
            name = "sigstore/gh-action-sigstore-python",
            category = "github-action",
            isAction = true,
            usesSyntax = "uses: sigstore/gh-action-sigstore-python@v4",
        ),
        CiEntryDescriptor(
            name = "ubuntu-latest",
            category = "runner",
            isAction = false,
            usesSyntax = "ubuntu-latest",
        ),
        CiEntryDescriptor(
            name = "ubuntu-24.04",
            category = "runner",
            isAction = false,
            usesSyntax = "ubuntu-24.04",
        ),
        CiEntryDescriptor(
            name = "ubuntu-22.04",
            category = "runner",
            isAction = false,
            usesSyntax = "ubuntu-22.04",
        ),
        CiEntryDescriptor(
            name = "ubuntu-20.04",
            category = "runner",
            isAction = false,
            usesSyntax = "ubuntu-20.04",
        ),
        CiEntryDescriptor(
            name = "windows-latest",
            category = "runner",
            isAction = false,
            usesSyntax = "windows-latest",
        ),
        CiEntryDescriptor(
            name = "windows-2022",
            category = "runner",
            isAction = false,
            usesSyntax = "windows-2022",
        ),
        CiEntryDescriptor(
            name = "windows-2019",
            category = "runner",
            isAction = false,
            usesSyntax = "windows-2019",
        ),
        CiEntryDescriptor(
            name = "macos-latest",
            category = "runner",
            isAction = false,
            usesSyntax = "macos-latest",
        ),
        CiEntryDescriptor(
            name = "macos-14",
            category = "runner",
            isAction = false,
            usesSyntax = "macos-14",
        ),
        CiEntryDescriptor(
            name = "macos-13",
            category = "runner",
            isAction = false,
            usesSyntax = "macos-13",
        ),
    )
}

/** CI actions, runners, triggers, steps (chunk B, 52 entries). */
public object CiEntryChunkB {
    /** Entries in chunk B. */
    public val entries: List<CiEntryDescriptor> = listOf(
        CiEntryDescriptor(
            name = "macos-12",
            category = "runner",
            isAction = false,
            usesSyntax = "macos-12",
        ),
        CiEntryDescriptor(
            name = "ubuntu-latest-4-cores",
            category = "runner",
            isAction = false,
            usesSyntax = "ubuntu-latest-4-cores",
        ),
        CiEntryDescriptor(
            name = "ubuntu-latest-8-cores",
            category = "runner",
            isAction = false,
            usesSyntax = "ubuntu-latest-8-cores",
        ),
        CiEntryDescriptor(
            name = "ubuntu-latest-16-cores",
            category = "runner",
            isAction = false,
            usesSyntax = "ubuntu-latest-16-cores",
        ),
        CiEntryDescriptor(
            name = "windows-latest-8-cores",
            category = "runner",
            isAction = false,
            usesSyntax = "windows-latest-8-cores",
        ),
        CiEntryDescriptor(
            name = "macos-latest-xlarge",
            category = "runner",
            isAction = false,
            usesSyntax = "macos-latest-xlarge",
        ),
        CiEntryDescriptor(
            name = "self-hosted",
            category = "runner",
            isAction = false,
            usesSyntax = "self-hosted",
        ),
        CiEntryDescriptor(
            name = "linux",
            category = "runner",
            isAction = false,
            usesSyntax = "linux",
        ),
        CiEntryDescriptor(
            name = "x64",
            category = "runner",
            isAction = false,
            usesSyntax = "x64",
        ),
        CiEntryDescriptor(
            name = "arm64",
            category = "runner",
            isAction = false,
            usesSyntax = "arm64",
        ),
        CiEntryDescriptor(
            name = "push",
            category = "trigger",
            isAction = false,
            usesSyntax = "push",
        ),
        CiEntryDescriptor(
            name = "pull_request",
            category = "trigger",
            isAction = false,
            usesSyntax = "pull_request",
        ),
        CiEntryDescriptor(
            name = "pull_request_target",
            category = "trigger",
            isAction = false,
            usesSyntax = "pull_request_target",
        ),
        CiEntryDescriptor(
            name = "workflow_dispatch",
            category = "trigger",
            isAction = false,
            usesSyntax = "workflow_dispatch",
        ),
        CiEntryDescriptor(
            name = "workflow_call",
            category = "trigger",
            isAction = false,
            usesSyntax = "workflow_call",
        ),
        CiEntryDescriptor(
            name = "schedule",
            category = "trigger",
            isAction = false,
            usesSyntax = "schedule",
        ),
        CiEntryDescriptor(
            name = "release",
            category = "trigger",
            isAction = false,
            usesSyntax = "release",
        ),
        CiEntryDescriptor(
            name = "issues",
            category = "trigger",
            isAction = false,
            usesSyntax = "issues",
        ),
        CiEntryDescriptor(
            name = "issue_comment",
            category = "trigger",
            isAction = false,
            usesSyntax = "issue_comment",
        ),
        CiEntryDescriptor(
            name = "create",
            category = "trigger",
            isAction = false,
            usesSyntax = "create",
        ),
        CiEntryDescriptor(
            name = "delete",
            category = "trigger",
            isAction = false,
            usesSyntax = "delete",
        ),
        CiEntryDescriptor(
            name = "deployment",
            category = "trigger",
            isAction = false,
            usesSyntax = "deployment",
        ),
        CiEntryDescriptor(
            name = "deployment_status",
            category = "trigger",
            isAction = false,
            usesSyntax = "deployment_status",
        ),
        CiEntryDescriptor(
            name = "fork",
            category = "trigger",
            isAction = false,
            usesSyntax = "fork",
        ),
        CiEntryDescriptor(
            name = "gollum",
            category = "trigger",
            isAction = false,
            usesSyntax = "gollum",
        ),
        CiEntryDescriptor(
            name = "label",
            category = "trigger",
            isAction = false,
            usesSyntax = "label",
        ),
        CiEntryDescriptor(
            name = "milestone",
            category = "trigger",
            isAction = false,
            usesSyntax = "milestone",
        ),
        CiEntryDescriptor(
            name = "page_build",
            category = "trigger",
            isAction = false,
            usesSyntax = "page_build",
        ),
        CiEntryDescriptor(
            name = "project",
            category = "trigger",
            isAction = false,
            usesSyntax = "project",
        ),
        CiEntryDescriptor(
            name = "project_card",
            category = "trigger",
            isAction = false,
            usesSyntax = "project_card",
        ),
        CiEntryDescriptor(
            name = "project_column",
            category = "trigger",
            isAction = false,
            usesSyntax = "project_column",
        ),
        CiEntryDescriptor(
            name = "public",
            category = "trigger",
            isAction = false,
            usesSyntax = "public",
        ),
        CiEntryDescriptor(
            name = "registry_package",
            category = "trigger",
            isAction = false,
            usesSyntax = "registry_package",
        ),
        CiEntryDescriptor(
            name = "status",
            category = "trigger",
            isAction = false,
            usesSyntax = "status",
        ),
        CiEntryDescriptor(
            name = "watch",
            category = "trigger",
            isAction = false,
            usesSyntax = "watch",
        ),
        CiEntryDescriptor(
            name = "workflow_run",
            category = "trigger",
            isAction = false,
            usesSyntax = "workflow_run",
        ),
        CiEntryDescriptor(
            name = "merge_group",
            category = "trigger",
            isAction = false,
            usesSyntax = "merge_group",
        ),
        CiEntryDescriptor(
            name = "discussion",
            category = "trigger",
            isAction = false,
            usesSyntax = "discussion",
        ),
        CiEntryDescriptor(
            name = "discussion_comment",
            category = "trigger",
            isAction = false,
            usesSyntax = "discussion_comment",
        ),
        CiEntryDescriptor(
            name = "checkout",
            category = "step",
            isAction = false,
            usesSyntax = "checkout",
        ),
        CiEntryDescriptor(
            name = "setup-java",
            category = "step",
            isAction = false,
            usesSyntax = "setup-java",
        ),
        CiEntryDescriptor(
            name = "setup-gradle",
            category = "step",
            isAction = false,
            usesSyntax = "setup-gradle",
        ),
        CiEntryDescriptor(
            name = "cache-gradle",
            category = "step",
            isAction = false,
            usesSyntax = "cache-gradle",
        ),
        CiEntryDescriptor(
            name = "build",
            category = "step",
            isAction = false,
            usesSyntax = "build",
        ),
        CiEntryDescriptor(
            name = "test",
            category = "step",
            isAction = false,
            usesSyntax = "test",
        ),
        CiEntryDescriptor(
            name = "lint",
            category = "step",
            isAction = false,
            usesSyntax = "lint",
        ),
        CiEntryDescriptor(
            name = "detekt",
            category = "step",
            isAction = false,
            usesSyntax = "detekt",
        ),
        CiEntryDescriptor(
            name = "ktlint",
            category = "step",
            isAction = false,
            usesSyntax = "ktlint",
        ),
        CiEntryDescriptor(
            name = "assemble-debug",
            category = "step",
            isAction = false,
            usesSyntax = "assemble-debug",
        ),
        CiEntryDescriptor(
            name = "assemble-release",
            category = "step",
            isAction = false,
            usesSyntax = "assemble-release",
        ),
        CiEntryDescriptor(
            name = "bundle-release",
            category = "step",
            isAction = false,
            usesSyntax = "bundle-release",
        ),
        CiEntryDescriptor(
            name = "upload-apk",
            category = "step",
            isAction = false,
            usesSyntax = "upload-apk",
        ),
    )
}

/** CI actions, runners, triggers, steps (chunk C, 19 entries). */
public object CiEntryChunkC {
    /** Entries in chunk C. */
    public val entries: List<CiEntryDescriptor> = listOf(
        CiEntryDescriptor(
            name = "upload-aab",
            category = "step",
            isAction = false,
            usesSyntax = "upload-aab",
        ),
        CiEntryDescriptor(
            name = "upload-reports",
            category = "step",
            isAction = false,
            usesSyntax = "upload-reports",
        ),
        CiEntryDescriptor(
            name = "publish-maven",
            category = "step",
            isAction = false,
            usesSyntax = "publish-maven",
        ),
        CiEntryDescriptor(
            name = "sign-artifacts",
            category = "step",
            isAction = false,
            usesSyntax = "sign-artifacts",
        ),
        CiEntryDescriptor(
            name = "create-release",
            category = "step",
            isAction = false,
            usesSyntax = "create-release",
        ),
        CiEntryDescriptor(
            name = "notify-slack",
            category = "step",
            isAction = false,
            usesSyntax = "notify-slack",
        ),
        CiEntryDescriptor(
            name = "notify-discord",
            category = "step",
            isAction = false,
            usesSyntax = "notify-discord",
        ),
        CiEntryDescriptor(
            name = "deploy-pages",
            category = "step",
            isAction = false,
            usesSyntax = "deploy-pages",
        ),
        CiEntryDescriptor(
            name = "codeql",
            category = "step",
            isAction = false,
            usesSyntax = "codeql",
        ),
        CiEntryDescriptor(
            name = "dependency-review",
            category = "step",
            isAction = false,
            usesSyntax = "dependency-review",
        ),
        CiEntryDescriptor(
            name = "scorecard",
            category = "step",
            isAction = false,
            usesSyntax = "scorecard",
        ),
        CiEntryDescriptor(
            name = "emulator-tests",
            category = "step",
            isAction = false,
            usesSyntax = "emulator-tests",
        ),
        CiEntryDescriptor(
            name = "screenshot-tests",
            category = "step",
            isAction = false,
            usesSyntax = "screenshot-tests",
        ),
        CiEntryDescriptor(
            name = "benchmark",
            category = "step",
            isAction = false,
            usesSyntax = "benchmark",
        ),
        CiEntryDescriptor(
            name = "coverage",
            category = "step",
            isAction = false,
            usesSyntax = "coverage",
        ),
        CiEntryDescriptor(
            name = "sonar",
            category = "step",
            isAction = false,
            usesSyntax = "sonar",
        ),
        CiEntryDescriptor(
            name = "codecov",
            category = "step",
            isAction = false,
            usesSyntax = "codecov",
        ),
        CiEntryDescriptor(
            name = "docker-build",
            category = "step",
            isAction = false,
            usesSyntax = "docker-build",
        ),
        CiEntryDescriptor(
            name = "docker-push",
            category = "step",
            isAction = false,
            usesSyntax = "docker-push",
        ),
    )
}

/** CI actions, runners, triggers, steps: full catalog aggregated from 3 chunk(s). */
public object CiEntryCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<CiEntryDescriptor> = CiEntryChunkA.entries + CiEntryChunkB.entries + CiEntryChunkC.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a CI action, runner, trigger, or step. */
public data class CiEntryDescriptor(
    public val name: String,
    public val category: String,
    public val isAction: Boolean,
    public val usesSyntax: String,
) {
    init {
        require(name.isNotBlank()) { "CiEntryDescriptor.name must not be blank" }
    }
}

/** Lookups over the CI catalog. */
public object CiEntries {
    /** Entries of one category. */
    public fun ofCategory(category: String): List<CiEntryDescriptor> =
        CiEntryCatalog.entries.filter { descriptor -> descriptor.category == category }

    /** GitHub Actions. */
    public fun actions(): List<CiEntryDescriptor> = ofCategory("github-action")

    /** Runners. */
    public fun runners(): List<CiEntryDescriptor> = ofCategory("runner")

    /** True when [name] is known in [category]. */
    public fun isKnown(category: String, name: String): Boolean =
        CiEntryCatalog.entries.any { descriptor -> descriptor.category == category && descriptor.name == name }
}
