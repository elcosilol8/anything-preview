package dev.rota.preview.engine.corpus

import dev.rota.preview.engine.oracle.SourceKind

/**
 * Built-in Compose corpus cases: realistic composable patterns written for
 * this repo, restricted to what the existing evaluator actually runs (the
 * corpus must pass L0 today; cases for unimplemented language features
 * belong to Ola C and would mint failing evidence on purpose, which is a
 * different, explicit act).
 */
internal object ComposeCorpus {
    private fun case(
        id: String,
        title: String,
        entryIds: List<String>,
        source: String,
    ): CorpusCase = CorpusCase(
        id = id,
        kind = SourceKind.COMPOSE,
        source = source.trimIndent(),
        title = title,
        entryIds = entryIds,
        tags = setOf("compose", "builtin"),
    )

    val cases: List<CorpusCase> = listOf(
        case(
            "compose-login",
            "Login column with button",
            listOf(
                "compose-function:androidx.compose.foundation.layout.ColumnKt/Column",
                "compose-function:androidx.compose.material3.TextKt/Text",
                "compose-function:androidx.compose.material3.ButtonKt/Button",
            ),
            """
            Column(Modifier.padding(24.dp)) {
                Text("Welcome back", fontSize = 24.sp)
                Spacer(Modifier.height(16.dp))
                Text("Email")
                Spacer(Modifier.height(8.dp))
                Text("Password")
                Spacer(Modifier.height(24.dp))
                Button(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                    Text("Log in")
                }
            }
            """,
        ),
        case(
            "compose-list-item",
            "Row list item with weighted text",
            listOf("compose-function:androidx.compose.foundation.layout.RowKt/Row"),
            """
            Row(Modifier.padding(16.dp)) {
                Box(Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Ada Lovelace", fontSize = 16.sp)
                    Text("First programmer", fontSize = 14.sp)
                }
                Text("9:41")
            }
            """,
        ),
        case(
            "compose-counter",
            "Counter with remembered state",
            listOf("compose-function:androidx.compose.runtime.RememberKt/remember"),
            """
            var count by remember { mutableStateOf(0) }
            Column(Modifier.padding(16.dp)) {
                Text("Count: " + count)
                Button(onClick = { count = count + 1 }) {
                    Text("Increment")
                }
            }
            """,
        ),
        case(
            "compose-card-product",
            "Product card",
            listOf("compose-function:androidx.compose.material3.CardKt/Card"),
            """
            Card(Modifier.padding(16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Mechanical keyboard", fontSize = 18.sp)
                    Text("$ 129")
                    Button(onClick = {}) {
                        Text("Add to cart")
                    }
                }
            }
            """,
        ),
        case(
            "compose-settings-row",
            "Settings row with switch",
            listOf("compose-function:androidx.compose.material3.SwitchKt/Switch"),
            """
            Row(Modifier.padding(16.dp)) {
                Text("Notifications", modifier = Modifier.weight(1f))
                Switch(checked = true, onCheckedChange = {})
            }
            """,
        ),
        case(
            "compose-profile-header",
            "Profile header box",
            listOf("compose-function:androidx.compose.foundation.layout.BoxKt/Box"),
            """
            Box(Modifier.fillMaxWidth().height(200.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Jessica", fontSize = 20.sp)
                    Text("Mobile developer")
                }
            }
            """,
        ),
        case(
            "compose-empty-state",
            "Centered empty state",
            listOf("compose-modifier:androidx.compose.ui.Modifier/fillMaxSize"),
            """
            Column(Modifier.fillMaxSize().padding(32.dp)) {
                Text("Nothing here yet", fontSize = 18.sp)
                Spacer(Modifier.height(12.dp))
                Button(onClick = {}) {
                    Text("Create")
                }
            }
            """,
        ),
        case(
            "compose-checkout",
            "Checkout summary",
            emptyList(),
            """
            Column(Modifier.padding(16.dp)) {
                Row {
                    Text("Subtotal", modifier = Modifier.weight(1f))
                    Text("$ 42.00")
                }
                Row {
                    Text("Total", modifier = Modifier.weight(1f))
                    Text("$ 50.82")
                }
                Button(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                    Text("Pay")
                }
            }
            """,
        ),
        case(
            "compose-article",
            "Article text column",
            emptyList(),
            """
            Column(Modifier.padding(20.dp)) {
                Text("Deterministic previews", fontSize = 22.sp)
                Spacer(Modifier.height(8.dp))
                Text("A preview that renders the same on every machine is a test you can trust.")
            }
            """,
        ),
        case(
            "compose-button-row",
            "Dialog button row",
            emptyList(),
            """
            Row(Modifier.padding(12.dp)) {
                Button(onClick = {}) {
                    Text("Cancel")
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {}) {
                    Text("Delete")
                }
            }
            """,
        ),
        case(
            "compose-checkbox-row",
            "Checkbox row",
            listOf("compose-function:androidx.compose.material3.CheckboxKt/Checkbox"),
            """
            Row(Modifier.padding(16.dp)) {
                Checkbox(checked = true, onCheckedChange = {})
                Text("Email updates")
            }
            """,
        ),
        case(
            "compose-surface-banner",
            "Surface banner",
            listOf("compose-function:androidx.compose.material3.SurfaceKt/Surface"),
            """
            Surface(Modifier.fillMaxWidth()) {
                Text("New version available", modifier = Modifier.padding(16.dp))
            }
            """,
        ),
        case(
            "compose-divider-list",
            "Rows separated by dividers",
            listOf("compose-function:androidx.compose.material3.DividerKt/HorizontalDivider"),
            """
            Column {
                Text("First", modifier = Modifier.padding(16.dp))
                HorizontalDivider()
                Text("Second", modifier = Modifier.padding(16.dp))
                HorizontalDivider()
                Text("Third", modifier = Modifier.padding(16.dp))
            }
            """,
        ),
        case(
            "compose-stat-grid",
            "Two stat columns",
            emptyList(),
            """
            Row(Modifier.padding(16.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("128", fontSize = 24.sp)
                    Text("Reels")
                }
                Column(Modifier.weight(1f)) {
                    Text("42", fontSize = 24.sp)
                    Text("Days")
                }
            }
            """,
        ),
        case(
            "compose-search-row",
            "Search row",
            emptyList(),
            """
            Row(Modifier.padding(12.dp)) {
                Text("Search", modifier = Modifier.weight(1f))
                Button(onClick = {}) {
                    Text("Go")
                }
            }
            """,
        ),
        case(
            "compose-toggle-list",
            "Toggle list with state",
            emptyList(),
            """
            var wifi by remember { mutableStateOf(true) }
            Column(Modifier.padding(16.dp)) {
                Row {
                    Text("Wi-Fi", modifier = Modifier.weight(1f))
                    Switch(checked = wifi, onCheckedChange = { wifi = it })
                }
                Text(if (wifi) "Connected" else "Off")
            }
            """,
        ),
        case(
            "compose-text-styles",
            "Text style scale",
            emptyList(),
            """
            Column(Modifier.padding(16.dp)) {
                Text("Headline", fontSize = 20.sp)
                Text("Body text at the default reading size.")
                Text("Caption", fontSize = 12.sp)
            }
            """,
        ),
        case(
            "compose-nested-cards",
            "Nested cards",
            emptyList(),
            """
            Column(Modifier.padding(16.dp)) {
                Card {
                    Column(Modifier.padding(12.dp)) {
                        Text("Outer")
                        Card {
                            Text("Inner", modifier = Modifier.padding(8.dp))
                        }
                    }
                }
            }
            """,
        ),
        case(
            "compose-spacer-layout",
            "Spacer-driven layout",
            listOf("compose-function:androidx.compose.foundation.layout.SpacerKt/Spacer"),
            """
            Column(Modifier.padding(16.dp)) {
                Text("Top")
                Spacer(Modifier.height(48.dp))
                Text("Middle")
                Spacer(Modifier.height(48.dp))
                Text("Bottom")
            }
            """,
        ),
        case(
            "compose-badge-row",
            "Badge row with background",
            listOf("compose-modifier:androidx.compose.ui.Modifier/background"),
            """
            Row(Modifier.padding(16.dp)) {
                Text("Inbox", modifier = Modifier.weight(1f))
                Box(Modifier.background(Color(0xFF6200EE)).padding(4.dp)) {
                    Text("3")
                }
            }
            """,
        ),
        case(
            "compose-form-actions",
            "Form with two actions",
            emptyList(),
            """
            Column(Modifier.padding(24.dp)) {
                Text("Name")
                Text("Your name")
                Spacer(Modifier.height(16.dp))
                Row {
                    Button(onClick = {}, modifier = Modifier.weight(1f)) {
                        Text("Save")
                    }
                    Spacer(Modifier.width(12.dp))
                    Button(onClick = {}, modifier = Modifier.weight(1f)) {
                        Text("Discard")
                    }
                }
            }
            """,
        ),
        case(
            "compose-conditional-banner",
            "Conditional banner",
            emptyList(),
            """
            var showBanner by remember { mutableStateOf(true) }
            Column(Modifier.padding(16.dp)) {
                if (showBanner) {
                    Text("Banner visible")
                }
                Button(onClick = { showBanner = false }) {
                    Text("Dismiss")
                }
            }
            """,
        ),
    )
}

/** The built-in corpus shipped with Ola A. */
public object BuiltinCorpus {
    public const val VERSION: String = "builtin-1"

    public fun corpus(): Corpus = Corpus(VERSION, XmlCorpus.cases + ComposeCorpus.cases)
}
