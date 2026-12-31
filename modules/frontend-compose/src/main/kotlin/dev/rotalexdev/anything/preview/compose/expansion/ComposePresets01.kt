package dev.rotalexdev.anything.preview.compose.expansion

public object ComposePresetsChunk01 {
    public val entries: List<ComposePresetSpec> = listOf(
        ComposePresetSpec(
            name = "login_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Login screen preset with top bar, headline and primary action",
            source = "@Composable\nfun LoginScreen() {\n    Scaffold(\n        topBar " +
                "= { TopAppBar(title = { Text(\"Login\") }) },\n    ) { padding " +
                "->\n        Column(Modifier.padding(padding).padding(16.dp)) " +
                "{\n            Text(\"Login\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "login_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Login lazy list preset with title header and list items",
            source = "@Composable\nfun LoginList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Login\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "register_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Register screen preset with top bar, headline and primary action",
            source = "@Composable\nfun RegisterScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Register\") }) },\n    ) " +
                "{ padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Register\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "register_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Register lazy list preset with title header and list items",
            source = "@Composable\nfun RegisterList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Register\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "profile_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Profile screen preset with top bar, headline and primary action",
            source = "@Composable\nfun ProfileScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Profile\") }) },\n    ) { " +
                "padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Profile\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "profile_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Profile lazy list preset with title header and list items",
            source = "@Composable\nfun ProfileList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Profile\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "settings_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Settings screen preset with top bar, headline and primary action",
            source = "@Composable\nfun SettingsScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Settings\") }) },\n    ) " +
                "{ padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Settings\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "settings_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Settings lazy list preset with title header and list items",
            source = "@Composable\nfun SettingsList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Settings\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "search_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Search screen preset with top bar, headline and primary action",
            source = "@Composable\nfun SearchScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Search\") }) },\n    ) { " +
                "padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Search\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "search_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Search lazy list preset with title header and list items",
            source = "@Composable\nfun SearchList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Search\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "detail_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Detail screen preset with top bar, headline and primary action",
            source = "@Composable\nfun DetailScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Detail\") }) },\n    ) { " +
                "padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Detail\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "detail_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Detail lazy list preset with title header and list items",
            source = "@Composable\nfun DetailList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Detail\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "checkout_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Checkout screen preset with top bar, headline and primary action",
            source = "@Composable\nfun CheckoutScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Checkout\") }) },\n    ) " +
                "{ padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Checkout\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "checkout_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Checkout lazy list preset with title header and list items",
            source = "@Composable\nfun CheckoutList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Checkout\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "onboarding_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Onboarding screen preset with top bar, headline and primary action",
            source = "@Composable\nfun OnboardingScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Onboarding\") }) },\n    " +
                ") { padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Onboarding\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "onboarding_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Onboarding lazy list preset with title header and list items",
            source = "@Composable\nfun OnboardingList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Onboarding\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "dashboard_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Dashboard screen preset with top bar, headline and primary action",
            source = "@Composable\nfun DashboardScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Dashboard\") }) },\n    ) " +
                "{ padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Dashboard\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "dashboard_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Dashboard lazy list preset with title header and list items",
            source = "@Composable\nfun DashboardList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Dashboard\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "inbox_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Inbox screen preset with top bar, headline and primary action",
            source = "@Composable\nfun InboxScreen() {\n    Scaffold(\n        topBar " +
                "= { TopAppBar(title = { Text(\"Inbox\") }) },\n    ) { padding " +
                "->\n        Column(Modifier.padding(padding).padding(16.dp)) " +
                "{\n            Text(\"Inbox\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "inbox_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Inbox lazy list preset with title header and list items",
            source = "@Composable\nfun InboxList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Inbox\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "chat_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Chat screen preset with top bar, headline and primary action",
            source = "@Composable\nfun ChatScreen() {\n    Scaffold(\n        topBar " +
                "= { TopAppBar(title = { Text(\"Chat\") }) },\n    ) { padding " +
                "->\n        Column(Modifier.padding(padding).padding(16.dp)) " +
                "{\n            Text(\"Chat\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "chat_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Chat lazy list preset with title header and list items",
            source = "@Composable\nfun ChatList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Chat\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "gallery_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Gallery screen preset with top bar, headline and primary action",
            source = "@Composable\nfun GalleryScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Gallery\") }) },\n    ) { " +
                "padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Gallery\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "gallery_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Gallery lazy list preset with title header and list items",
            source = "@Composable\nfun GalleryList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Gallery\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "product_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Product screen preset with top bar, headline and primary action",
            source = "@Composable\nfun ProductScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Product\") }) },\n    ) { " +
                "padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Product\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
    )
}
