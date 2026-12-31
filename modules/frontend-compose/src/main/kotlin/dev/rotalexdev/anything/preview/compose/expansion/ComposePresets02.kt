package dev.rotalexdev.anything.preview.compose.expansion

public object ComposePresetsChunk02 {
    public val entries: List<ComposePresetSpec> = listOf(
        ComposePresetSpec(
            name = "product_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Product lazy list preset with title header and list items",
            source = "@Composable\nfun ProductList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Product\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "cart_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Cart screen preset with top bar, headline and primary action",
            source = "@Composable\nfun CartScreen() {\n    Scaffold(\n        topBar " +
                "= { TopAppBar(title = { Text(\"Cart\") }) },\n    ) { padding " +
                "->\n        Column(Modifier.padding(padding).padding(16.dp)) " +
                "{\n            Text(\"Cart\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "cart_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Cart lazy list preset with title header and list items",
            source = "@Composable\nfun CartList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Cart\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "payment_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Payment screen preset with top bar, headline and primary action",
            source = "@Composable\nfun PaymentScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Payment\") }) },\n    ) { " +
                "padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Payment\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "payment_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Payment lazy list preset with title header and list items",
            source = "@Composable\nfun PaymentList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Payment\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "otp_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "One time code screen preset with top bar, headline and primary action",
            source = "@Composable\nfun OnetimecodeScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"One time code\") }) },\n  " +
                "  ) { padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"One time code\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "otp_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "One time code lazy list preset with title header and list items",
            source = "@Composable\nfun OnetimecodeList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"One time code\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "notifications_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Notifications screen preset with top bar, headline and primary action",
            source = "@Composable\nfun NotificationsScreen() {\n    Scaffold(\n       " +
                " topBar = { TopAppBar(title = { Text(\"Notifications\") }) },\n " +
                "   ) { padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Notifications\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "notifications_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Notifications lazy list preset with title header and list items",
            source = "@Composable\nfun NotificationsList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Notifications\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "help_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Help screen preset with top bar, headline and primary action",
            source = "@Composable\nfun HelpScreen() {\n    Scaffold(\n        topBar " +
                "= { TopAppBar(title = { Text(\"Help\") }) },\n    ) { padding " +
                "->\n        Column(Modifier.padding(padding).padding(16.dp)) " +
                "{\n            Text(\"Help\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "help_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Help lazy list preset with title header and list items",
            source = "@Composable\nfun HelpList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Help\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "home_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Home screen preset with top bar, headline and primary action",
            source = "@Composable\nfun HomeScreen() {\n    Scaffold(\n        topBar " +
                "= { TopAppBar(title = { Text(\"Home\") }) },\n    ) { padding " +
                "->\n        Column(Modifier.padding(padding).padding(16.dp)) " +
                "{\n            Text(\"Home\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "home_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Home lazy list preset with title header and list items",
            source = "@Composable\nfun HomeList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Home\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "favorites_screen",
            rootComponent = "Scaffold",
            category = "screen",
            summary = "Favorites screen preset with top bar, headline and primary action",
            source = "@Composable\nfun FavoritesScreen() {\n    Scaffold(\n        " +
                "topBar = { TopAppBar(title = { Text(\"Favorites\") }) },\n    ) " +
                "{ padding ->\n        " +
                "Column(Modifier.padding(padding).padding(16.dp)) {\n            " +
                "Text(\"Favorites\", style = " +
                "MaterialTheme.typography.headlineSmall)\n            " +
                "Spacer(Modifier.height(16.dp))\n            Button(onClick = " +
                "{}, modifier = Modifier.fillMaxWidth()) { Text(\"Continue\") " +
                "}\n        }\n    }\n}",
            nodeEstimate = 7,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "favorites_list",
            rootComponent = "LazyColumn",
            category = "list",
            summary = "Favorites lazy list preset with title header and list items",
            source = "@Composable\nfun FavoritesList(items: List<String>) {\n    " +
                "LazyColumn(contentPadding = PaddingValues(16.dp), " +
                "verticalArrangement = Arrangement.spacedBy(8.dp)) {\n        " +
                "item { Text(\"Favorites\", style = " +
                "MaterialTheme.typography.titleLarge) }\n        items(items) { " +
                "item ->\n            ListItem(headlineContent = { Text(item) " +
                "})\n        }\n    }\n}",
            nodeEstimate = 5,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "counter",
            rootComponent = "mutableIntStateOf",
            category = "component",
            summary = "Counter with state component preset for previews",
            source = "@Composable\nfun CounterPreview() {\nvar count by remember { " +
                "mutableIntStateOf(0) }\nButton(onClick = { count++ }) { " +
                "Text(\"Count: \$count\") }\n}",
            nodeEstimate = 4,
            usesState = true,
        ),
        ComposePresetSpec(
            name = "toggle_row",
            rootComponent = "mutableStateOf",
            category = "component",
            summary = "Switch row component preset for previews",
            source = "@Composable\nfun ToggleRowPreview() {\nvar checked by remember " +
                "{ mutableStateOf(false) }\nRow(Modifier.fillMaxWidth(), " +
                "verticalAlignment = Alignment.CenterVertically) {\n    " +
                "Text(\"Enabled\", Modifier.weight(1f))\n    Switch(checked, { " +
                "checked = it })\n}\n}",
            nodeEstimate = 4,
            usesState = true,
        ),
        ComposePresetSpec(
            name = "text_field_form",
            rootComponent = "mutableStateOf",
            category = "component",
            summary = "Text field form component preset for previews",
            source = "@Composable\nfun TextFieldFormPreview() {\nvar name by remember " +
                "{ mutableStateOf(\"\") }\nOutlinedTextField(name, { name = it " +
                "}, label = { Text(\"Name\") })\n}",
            nodeEstimate = 4,
            usesState = true,
        ),
        ComposePresetSpec(
            name = "chip_filter",
            rootComponent = "mutableStateOf",
            category = "component",
            summary = "Filter chip row component preset for previews",
            source = "@Composable\nfun ChipFilterPreview() {\nvar selected by " +
                "remember { mutableStateOf(0) }\nRow(horizontalArrangement = " +
                "Arrangement.spacedBy(8.dp)) {\n    listOf(\"All\", \"New\", " +
                "\"Done\").forEachIndexed { index, label ->\n        " +
                "FilterChip(selected == index, { selected = index }, label = { " +
                "Text(label) })\n    }\n}\n}",
            nodeEstimate = 4,
            usesState = true,
        ),
        ComposePresetSpec(
            name = "card_media",
            rootComponent = "Card",
            category = "component",
            summary = "Media card component preset for previews",
            source = "@Composable\nfun CardMediaPreview() " +
                "{\nCard(Modifier.fillMaxWidth()) {\n    " +
                "Column(Modifier.padding(16.dp)) {\n        Text(\"Title\", " +
                "style = MaterialTheme.typography.titleMedium)\n        " +
                "Text(\"Supporting text\", style = " +
                "MaterialTheme.typography.bodyMedium)\n    }\n}\n}",
            nodeEstimate = 4,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "empty_state",
            rootComponent = "Column",
            category = "component",
            summary = "Empty state component preset for previews",
            source = "@Composable\nfun EmptyStatePreview() " +
                "{\nColumn(Modifier.fillMaxSize(), horizontalAlignment = " +
                "Alignment.CenterHorizontally, verticalArrangement = " +
                "Arrangement.Center) {\n    Icon(Icons.Outlined.Inbox, " +
                "contentDescription = null)\n    Text(\"Nothing here yet\")\n}\n}",
            nodeEstimate = 4,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "loading_state",
            rootComponent = "Box",
            category = "component",
            summary = "Loading state component preset for previews",
            source = "@Composable\nfun LoadingStatePreview() " +
                "{\nBox(Modifier.fillMaxSize(), contentAlignment = " +
                "Alignment.Center) {\n    CircularProgressIndicator()\n}\n}",
            nodeEstimate = 4,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "error_state",
            rootComponent = "Column",
            category = "component",
            summary = "Error state component preset for previews",
            source = "@Composable\nfun ErrorStatePreview() " +
                "{\nColumn(horizontalAlignment = Alignment.CenterHorizontally) " +
                "{\n    Text(\"Something went wrong\", color = " +
                "MaterialTheme.colorScheme.error)\n    TextButton(onClick = {}) " +
                "{ Text(\"Retry\") }\n}\n}",
            nodeEstimate = 4,
            usesState = false,
        ),
        ComposePresetSpec(
            name = "bottom_nav",
            rootComponent = "mutableIntStateOf",
            category = "component",
            summary = "Bottom navigation component preset for previews",
            source = "@Composable\nfun BottomNavPreview() {\nvar selected by remember " +
                "{ mutableIntStateOf(0) }\nNavigationBar {\n    " +
                "NavigationBarItem(selected == 0, { selected = 0 }, icon = { " +
                "Icon(Icons.Filled.Home, null) }, label = { Text(\"Home\") })\n  " +
                "  NavigationBarItem(selected == 1, { selected = 1 }, icon = { " +
                "Icon(Icons.Filled.Settings, null) }, label = { " +
                "Text(\"Settings\") })\n}\n}",
            nodeEstimate = 4,
            usesState = true,
        ),
        ComposePresetSpec(
            name = "tabs",
            rootComponent = "mutableIntStateOf",
            category = "component",
            summary = "Tab row component preset for previews",
            source = "@Composable\nfun TabsPreview() {\nvar selected by remember { " +
                "mutableIntStateOf(0) }\nTabRow(selected) {\n    Tab(selected == " +
                "0, { selected = 0 }, text = { Text(\"First\") })\n    " +
                "Tab(selected == 1, { selected = 1 }, text = { Text(\"Second\") " +
                "})\n}\n}",
            nodeEstimate = 4,
            usesState = true,
        ),
    )
}
