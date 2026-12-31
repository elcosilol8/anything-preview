package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Publish catalog: tracks, stores, signing, artifacts.
 */
/** Publish tracks, stores, signing, artifact types (chunk A, 52 entries). */
public object PublishEntryChunkA {
    /** Entries in chunk A. */
    public val entries: List<PublishEntryDescriptor> = listOf(
        PublishEntryDescriptor(
            name = "internal",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "alpha",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "beta",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "production",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "closed-testing",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "open-testing",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "pre-registration",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "managed-google-play",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "wear-os",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "android-tv",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "android-auto",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "chrome-os",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "instant-apps",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "form-factors",
            category = "store-track",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "google-play",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "galaxy-store",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "amazon-appstore",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "huawei-appgallery",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "fdroid",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "apkpure",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "uptodown",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "app-store",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "testflight",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "microsoft-store",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "steam",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "itch-io",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "github-releases",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "maven-central",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "sonatype-snapshots",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "jitpack",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "gradle-plugin-portal",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "npm",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "pypi",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "crates-io",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "nuget",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "docker-hub",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "ghcr",
            category = "store",
            requiresSigning = true,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "debug-keystore",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "release-keystore",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "upload-key",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "app-signing-key",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "play-app-signing",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "apk-signature-scheme-v1",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "apk-signature-scheme-v2",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "apk-signature-scheme-v3",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "apk-signature-scheme-v3.1",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "apk-signature-scheme-v4",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "jar-signing",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "gpg-signing",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "sigstore",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "cosign",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "notarization",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
    )
}

/** Publish tracks, stores, signing, artifact types (chunk B, 39 entries). */
public object PublishEntryChunkB {
    /** Entries in chunk B. */
    public val entries: List<PublishEntryDescriptor> = listOf(
        PublishEntryDescriptor(
            name = "codesigning",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "authenticode",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "minisign",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "age-encryption",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "ssh-signing",
            category = "signing",
            requiresSigning = false,
            isArtifact = false,
        ),
        PublishEntryDescriptor(
            name = "apk",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "aab",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "aar",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "jar",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "war",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "ear",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "ipa",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "dmg",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "pkg",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "msi",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "exe",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "deb",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "rpm",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "appimage",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "snap",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "flatpak",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "tarball",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "zip",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "docker-image",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "oci-image",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "sbom",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "provenance",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "checksum",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "signature",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "mapping-file",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "native-symbols",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "proguard-mapping",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "r8-mapping",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "baseline-profile",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "startup-profile",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "dex",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "odex",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "vdex",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
        PublishEntryDescriptor(
            name = "art-profile",
            category = "artifact-type",
            requiresSigning = false,
            isArtifact = true,
        ),
    )
}

/** Publish tracks, stores, signing, artifact types: full catalog aggregated from 2 chunk(s). */
public object PublishEntryCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<PublishEntryDescriptor> = PublishEntryChunkA.entries + PublishEntryChunkB.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a publish track, store, signing scheme, or artifact type. */
public data class PublishEntryDescriptor(
    public val name: String,
    public val category: String,
    public val requiresSigning: Boolean,
    public val isArtifact: Boolean,
) {
    init {
        require(name.isNotBlank()) { "PublishEntryDescriptor.name must not be blank" }
    }
}

/** Lookups over the publish catalog. */
public object PublishEntries {
    /** Entries of one category. */
    public fun ofCategory(category: String): List<PublishEntryDescriptor> =
        PublishEntryCatalog.entries.filter { descriptor -> descriptor.category == category }

    /** Store tracks. */
    public fun tracks(): List<PublishEntryDescriptor> = ofCategory("store-track")

    /** Artifact types. */
    public fun artifactTypes(): List<PublishEntryDescriptor> = ofCategory("artifact-type")

    /** True when [name] is known in [category]. */
    public fun isKnown(category: String, name: String): Boolean = PublishEntryCatalog.entries.any { descriptor ->
        descriptor.category == category && descriptor.name == name
    }
}
