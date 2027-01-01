package dev.rotalexdev.anything.preview.unified.coverage.measure

/**
 * Minimal assertion helpers so the lane compiles and runs standalone with
 * kotlinc + JRE 21 (no JUnit jar on this VM). Test bodies are plain
 * functions listed in [MeasureTestMain]; converting to JUnit 5 in-repo is
 * mechanical (annotate + swap these helpers for Assertions).
 */
internal class TestFailure(message: String) : AssertionError(message)

internal fun check(condition: Boolean, message: String) {
    if (!condition) throw TestFailure(message)
}

internal fun checkEquals(expected: Any?, actual: Any?, message: String = "") {
    if (expected != actual) {
        throw TestFailure("expected <$expected> but was <$actual>. $message")
    }
}

internal fun checkClose(expected: Double, actual: Double, tolerance: Double = 1e-9, message: String = "") {
    if (kotlin.math.abs(expected - actual) > tolerance) {
        throw TestFailure("expected <$expected> but was <$actual> (tol $tolerance). $message")
    }
}

/** A tiny extracted XML surface, as lane 5 would produce from artifacts. */
internal fun fakeXmlSurface(): ExtractedSurface = ExtractedSurface(
    artifact = ApiArtifact(
        coordinate = "android-framework",
        version = "api-36",
        origin = ArtifactOrigin.BINARY_JAR,
        library = "android-framework",
    ),
    declarations = listOf(
        ApiDeclaration("android.view.View", DeclarationKind.CLASS),
        ApiDeclaration(
            "android.view.ViewGroup",
            DeclarationKind.CLASS,
            supertypes = listOf("android.view.View"),
        ),
        ApiDeclaration(
            "android.widget.TextView",
            DeclarationKind.CLASS,
            supertypes = listOf("android.view.View"),
        ),
        ApiDeclaration(
            "android.widget.Button",
            DeclarationKind.CLASS,
            supertypes = listOf("android.widget.TextView"),
        ),
        ApiDeclaration(
            "android.widget.LinearLayout",
            DeclarationKind.CLASS,
            supertypes = listOf("android.view.ViewGroup"),
        ),
        ApiDeclaration(
            "android.widget.EditText",
            DeclarationKind.CLASS,
            supertypes = listOf("android.widget.TextView"),
        ),
        // Not a View: must not become a tag.
        ApiDeclaration("android.graphics.Canvas", DeclarationKind.CLASS),
        // Unknown supertype: degrade with diagnostic, not a tag, not a crash.
        ApiDeclaration(
            "com.example.MysteryView",
            DeclarationKind.CLASS,
            supertypes = listOf("com.example.NotExtracted"),
        ),
        // Non-public: never denominator.
        ApiDeclaration(
            "android.widget.InternalWidget",
            DeclarationKind.CLASS,
            supertypes = listOf("android.view.View"),
            isPublic = false,
        ),
        ApiDeclaration(
            "textSize",
            DeclarationKind.ATTRIBUTE,
            owner = "android.widget.TextView",
        ),
        ApiDeclaration(
            "orientation",
            DeclarationKind.ATTRIBUTE,
            owner = "android.widget.LinearLayout",
        ),
        ApiDeclaration("visibility", DeclarationKind.ATTRIBUTE),
        ApiDeclaration("gone", DeclarationKind.ENUM_VALUE, owner = "visibility"),
        ApiDeclaration("visible", DeclarationKind.ENUM_VALUE, owner = "visibility"),
    ),
)

/** A tiny extracted Compose surface, as lane 5 would produce from sources jars. */
internal fun fakeComposeSurface(): ExtractedSurface = ExtractedSurface(
    artifact = ApiArtifact(
        coordinate = "androidx.compose.material3:material3-android",
        version = "1.3.1",
        origin = ArtifactOrigin.SOURCES_JAR,
        library = "compose-material3",
    ),
    declarations = listOf(
        ApiDeclaration(
            "androidx.compose.material3.Button",
            DeclarationKind.FUNCTION,
            annotations = listOf("androidx.compose.runtime.Composable"),
            parameters = listOf(
                ApiParameter("onClick", "() -> Unit"),
                ApiParameter("enabled", "Boolean", hasDefault = true),
                ApiParameter("content", "@Composable () -> Unit"),
                ApiParameter("\$changed", "Int", isSynthetic = true),
                ApiParameter("composer", "androidx.compose.runtime.Composer"),
            ),
        ),
        ApiDeclaration(
            "androidx.compose.material3.Text",
            DeclarationKind.FUNCTION,
            annotations = listOf("androidx.compose.runtime.Composable"),
            parameters = listOf(ApiParameter("text", "String")),
        ),
        ApiDeclaration(
            "androidx.compose.foundation.layout.Column",
            DeclarationKind.FUNCTION,
            annotations = listOf("androidx.compose.runtime.Composable"),
            parameters = listOf(ApiParameter("content", "@Composable () -> Unit")),
        ),
        ApiDeclaration(
            "androidx.compose.foundation.layout.padding",
            DeclarationKind.FUNCTION,
            receiverType = "androidx.compose.ui.Modifier",
            parameters = listOf(ApiParameter("all", "Dp")),
        ),
        ApiDeclaration(
            "androidx.compose.foundation.layout.fillMaxWidth",
            DeclarationKind.FUNCTION,
            receiverType = "androidx.compose.ui.Modifier",
        ),
        // Plain helper: not preview surface.
        ApiDeclaration("androidx.compose.material3.helper", DeclarationKind.FUNCTION),
        ApiDeclaration(
            "value",
            DeclarationKind.PROPERTY,
            owner = "androidx.compose.foundation.ScrollState",
        ),
    ),
)
