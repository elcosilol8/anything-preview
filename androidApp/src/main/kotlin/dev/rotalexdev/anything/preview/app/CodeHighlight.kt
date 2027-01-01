package dev.rotalexdev.anything.preview.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Lightweight syntax highlighting for the code pane. Regex tokeniser,
 * colours from [StudioTokens], text itself never changes (identity
 * offset mapping), so editing, selection and diagnostics stay exact.
 */
// Shared Android (Compose 1.13) / desktop (CMP 1.12) sources: this API
// is deprecated on one line only; suppress until both lines agree.
@Suppress("DEPRECATION")
public class CodeHighlightTransformation(private val frontend: StudioFrontend) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(highlightCode(text.text, frontend), OffsetMapping.Identity)
}

public fun highlightCode(source: String, frontend: StudioFrontend): AnnotatedString = buildAnnotatedString {
    append(source)
    // Low priority first; strings and comments paint last so a keyword
    // inside a literal keeps the literal colour.
    paint(source, NumberPattern, StudioTokens.CodeNumber)
    when (frontend) {
        StudioFrontend.Xml, StudioFrontend.Xaml, StudioFrontend.Html -> {
            paint(source, XmlTagPattern, StudioTokens.CodeTag)
            paint(source, XmlAttributePattern, StudioTokens.CodeAttribute)
        }

        StudioFrontend.Qml -> {
            paint(source, QmlKeywordPattern, StudioTokens.CodeKeyword)
            paint(source, QmlPropertyPattern, StudioTokens.CodeAttribute)
        }

        else -> {
            paint(source, KotlinKeywordPattern, StudioTokens.CodeKeyword)
            paint(source, AnnotationPattern, StudioTokens.CodeAttribute)
        }
    }
    paint(source, StringPattern, StudioTokens.CodeString)
    paint(source, CommentPattern, StudioTokens.CodeComment)
}

private fun AnnotatedString.Builder.paint(source: String, pattern: Regex, color: Color) {
    pattern.findAll(source).forEach { match ->
        addStyle(SpanStyle(color = color), match.range.first, match.range.last + 1)
    }
}

private val NumberPattern = Regex("""\b\d+(?:\.\d+)?(?:dp|sp|f|L)?\b""")
private val StringPattern = Regex(""""(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])'""")
private val CommentPattern = Regex("""//[^\n]*|/\*[\s\S]*?\*/|<!--[\s\S]*?-->""")
private val AnnotationPattern = Regex("""@\w+""")
private val XmlTagPattern = Regex("""</?[\w.:-]+|/?>""")
private val XmlAttributePattern = Regex("""[\w:.-]+(?=\s*=)""")
private val QmlPropertyPattern = Regex("""[\w.]+(?=\s*:)""")
private val QmlKeywordPattern = Regex(
    """\b(?:import|property|signal|function|readonly|required|default|""" +
        """true|false|null|parent|id|anchors|Layout)\b""",
)
private val KotlinKeywordPattern = Regex(
    """\b(?:fun|val|var|class|object|interface|enum|sealed|data|when|if|else|for|while|""" +
        """return|import|package|private|public|internal|override|remember|mutableStateOf|""" +
        """true|false|null|this|by|in|is|as|try|catch|throw)\b""",
)
