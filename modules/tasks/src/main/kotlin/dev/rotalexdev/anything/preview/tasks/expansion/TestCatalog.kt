package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Test catalog: frameworks, reporters, devices, coverage.
 */
/** Test frameworks, reporters, devices, coverage (chunk A, 52 entries). */
public object TestEntryChunkA {
    /** Entries in chunk A. */
    public val entries: List<TestEntryDescriptor> = listOf(
        TestEntryDescriptor(
            name = "junit4",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "junit5",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "junit-jupiter",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "junit-vintage",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "kotest",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "mockk",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "mockito",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "mockito-kotlin",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "turbine",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "truth",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "assertj",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "hamcrest",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "robolectric",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "espresso",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "compose-ui-test",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "compose-ui-test-junit4",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "uiautomator",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "maestro",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "appium",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "detox",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "playwright",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "selenium",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "cypress",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "jest",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "vitest",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "pytest",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "rspec",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "minitest",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "xctest",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "swift-testing",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "gtest",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "catch2",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "doctest",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "benchmark",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "androidx-benchmark",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "macrobenchmark",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "microbenchmark",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "jmh",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "kotlinx-benchmark",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "paparazzi",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "roborazzi",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "shot",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "dropshots",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "screenshot-tests-for-android",
            category = "framework",
            isFramework = true,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "junit-xml",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "html",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "console",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "tap",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "json",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "github-actions",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "teamcity",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "allure",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
    )
}

/** Test frameworks, reporters, devices, coverage (chunk B, 39 entries). */
public object TestEntryChunkB {
    /** Entries in chunk B. */
    public val entries: List<TestEntryDescriptor> = listOf(
        TestEntryDescriptor(
            name = "extent-reports",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "cucumber-json",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "lcov",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "cobertura",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "jacoco-xml",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "kover-xml",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "kover-html",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "sonarqube",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "codecov",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "coveralls",
            category = "reporter",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "emulator-pixel-6-api-34",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "emulator-pixel-7-api-35",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "emulator-nexus-5-api-30",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "managed-device-pixel-2-api-31",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "managed-device-pixel-6-api-33",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "managed-device-pixel-7-api-34",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "firebase-test-lab",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "aws-device-farm",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "browserstack",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "sauce-labs",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "physical-galaxy-a05",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "physical-pixel-8",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "wear-os-emulator",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "android-tv-emulator",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "automotive-emulator",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "foldable-emulator",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "tablet-emulator",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "chrome-os-emulator",
            category = "device",
            isFramework = false,
            producesReport = false,
        ),
        TestEntryDescriptor(
            name = "jacoco",
            category = "coverage",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "kover",
            category = "coverage",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "gcov",
            category = "coverage",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "llvm-cov",
            category = "coverage",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "istanbul",
            category = "coverage",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "nyc",
            category = "coverage",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "coverage-py",
            category = "coverage",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "simplecov",
            category = "coverage",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "tarpaulin",
            category = "coverage",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "grcov",
            category = "coverage",
            isFramework = false,
            producesReport = true,
        ),
        TestEntryDescriptor(
            name = "qodana",
            category = "coverage",
            isFramework = false,
            producesReport = true,
        ),
    )
}

/** Test frameworks, reporters, devices, coverage: full catalog aggregated from 2 chunk(s). */
public object TestEntryCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<TestEntryDescriptor> = TestEntryChunkA.entries + TestEntryChunkB.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a test framework, reporter, device, or coverage tool. */
public data class TestEntryDescriptor(
    public val name: String,
    public val category: String,
    public val isFramework: Boolean,
    public val producesReport: Boolean,
) {
    init {
        require(name.isNotBlank()) { "TestEntryDescriptor.name must not be blank" }
    }
}

/** Lookups over the test catalog. */
public object TestEntries {
    /** Entries of one category. */
    public fun ofCategory(category: String): List<TestEntryDescriptor> =
        TestEntryCatalog.entries.filter { descriptor -> descriptor.category == category }

    /** Test frameworks. */
    public fun frameworks(): List<TestEntryDescriptor> = ofCategory("framework")

    /** True when [name] is known in [category]. */
    public fun isKnown(category: String, name: String): Boolean =
        TestEntryCatalog.entries.any { descriptor -> descriptor.category == category && descriptor.name == name }
}
