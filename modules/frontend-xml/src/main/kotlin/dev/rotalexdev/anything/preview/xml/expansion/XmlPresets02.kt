package dev.rotalexdev.anything.preview.xml.expansion

public object XmlPresetsChunk02 {
    public val entries: List<XmlPresetSpec> = listOf(
        XmlPresetSpec(
            name = "checkout_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Checkout screen scrolling form content above a fixed action",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><androidx.core.wi" +
                "dget.NestedScrollView android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"><LinearLayout " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Checkout\"/><com.google.android.material." +
                "textfield.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Checkout\"><com.google.android.material.textf" +
                "ield.TextInputEditText android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:inputType=\"text\"/></com.google.android.materia" +
                "l.textfield.TextInputLayout></LinearLayout></androidx.co" +
                "re.widget.NestedScrollView><com.google.android.material." +
                "button.MaterialButton android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" " +
                "android:text=\"Save\"/></LinearLayout>",
            nodeCount = 7,
            usesResources = listOf("@style/Widget.Material3.TextInputLayout.OutlinedBox"),
        ),
        XmlPresetSpec(
            name = "onboarding_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Onboarding screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Onboarding\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Onboarding\" " +
                "android:textAppearance=\"?attr/textAppearanceHeadlineSmall\" " +
                "app:layout_constraintTop_toBottomOf=\"@id/toolbar\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><com.google" +
                ".android.material.button.MaterialButton " +
                "android:id=\"@+id/primary\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Continue\" " +
                "app:layout_constraintBottom_toBottomOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/></androidx." +
                "constraintlayout.widget.ConstraintLayout>",
            nodeCount = 4,
            usesResources = listOf("@+id/toolbar", "@+id/title", "@+id/primary"),
        ),
        XmlPresetSpec(
            name = "onboarding_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Onboarding screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Onboarding\" android:textSize=\"24sp\"/><Space " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"/><Button " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Continue\"/></LinearLayout>",
            nodeCount = 4,
            usesResources = listOf(),
        ),
        XmlPresetSpec(
            name = "onboarding_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Onboarding screen scrolling form content above a fixed action",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><androidx.core.wi" +
                "dget.NestedScrollView android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"><LinearLayout " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Onboarding\"/><com.google.android.materia" +
                "l.textfield.TextInputLayout " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Onboarding\"><com.google.android.material.tex" +
                "tfield.TextInputEditText android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:inputType=\"text\"/></com.google.android.materia" +
                "l.textfield.TextInputLayout></LinearLayout></androidx.co" +
                "re.widget.NestedScrollView><com.google.android.material." +
                "button.MaterialButton android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" " +
                "android:text=\"Save\"/></LinearLayout>",
            nodeCount = 7,
            usesResources = listOf("@style/Widget.Material3.TextInputLayout.OutlinedBox"),
        ),
        XmlPresetSpec(
            name = "dashboard_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Dashboard screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Dashboard\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Dashboard\" " +
                "android:textAppearance=\"?attr/textAppearanceHeadlineSmall\" " +
                "app:layout_constraintTop_toBottomOf=\"@id/toolbar\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><com.google" +
                ".android.material.button.MaterialButton " +
                "android:id=\"@+id/primary\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Continue\" " +
                "app:layout_constraintBottom_toBottomOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/></androidx." +
                "constraintlayout.widget.ConstraintLayout>",
            nodeCount = 4,
            usesResources = listOf("@+id/toolbar", "@+id/title", "@+id/primary"),
        ),
        XmlPresetSpec(
            name = "dashboard_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Dashboard screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Dashboard\" android:textSize=\"24sp\"/><Space " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"/><Button " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Continue\"/></LinearLayout>",
            nodeCount = 4,
            usesResources = listOf(),
        ),
        XmlPresetSpec(
            name = "dashboard_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Dashboard screen scrolling form content above a fixed action",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><androidx.core.wi" +
                "dget.NestedScrollView android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"><LinearLayout " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Dashboard\"/><com.google.android.material" +
                ".textfield.TextInputLayout " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Dashboard\"><com.google.android.material.text" +
                "field.TextInputEditText android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:inputType=\"text\"/></com.google.android.materia" +
                "l.textfield.TextInputLayout></LinearLayout></androidx.co" +
                "re.widget.NestedScrollView><com.google.android.material." +
                "button.MaterialButton android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" " +
                "android:text=\"Save\"/></LinearLayout>",
            nodeCount = 7,
            usesResources = listOf("@style/Widget.Material3.TextInputLayout.OutlinedBox"),
        ),
        XmlPresetSpec(
            name = "inbox_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Inbox screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Inbox\" app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Inbox\" " +
                "android:textAppearance=\"?attr/textAppearanceHeadlineSmall\" " +
                "app:layout_constraintTop_toBottomOf=\"@id/toolbar\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><com.google" +
                ".android.material.button.MaterialButton " +
                "android:id=\"@+id/primary\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Continue\" " +
                "app:layout_constraintBottom_toBottomOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/></androidx." +
                "constraintlayout.widget.ConstraintLayout>",
            nodeCount = 4,
            usesResources = listOf("@+id/toolbar", "@+id/title", "@+id/primary"),
        ),
        XmlPresetSpec(
            name = "inbox_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Inbox screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Inbox\" " +
                "android:textSize=\"24sp\"/><Space " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"/><Button " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Continue\"/></LinearLayout>",
            nodeCount = 4,
            usesResources = listOf(),
        ),
        XmlPresetSpec(
            name = "inbox_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Inbox screen scrolling form content above a fixed action",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><androidx.core.wi" +
                "dget.NestedScrollView android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"><LinearLayout " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Inbox\"/><com.google.android.material.tex" +
                "tfield.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Inbox\"><com.google.android.material.textfiel" +
                "d.TextInputEditText android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:inputType=\"text\"/></com.google.android.materia" +
                "l.textfield.TextInputLayout></LinearLayout></androidx.co" +
                "re.widget.NestedScrollView><com.google.android.material." +
                "button.MaterialButton android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" " +
                "android:text=\"Save\"/></LinearLayout>",
            nodeCount = 7,
            usesResources = listOf("@style/Widget.Material3.TextInputLayout.OutlinedBox"),
        ),
        XmlPresetSpec(
            name = "chat_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Chat screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Chat\" app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Chat\" " +
                "android:textAppearance=\"?attr/textAppearanceHeadlineSmall\" " +
                "app:layout_constraintTop_toBottomOf=\"@id/toolbar\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><com.google" +
                ".android.material.button.MaterialButton " +
                "android:id=\"@+id/primary\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Continue\" " +
                "app:layout_constraintBottom_toBottomOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/></androidx." +
                "constraintlayout.widget.ConstraintLayout>",
            nodeCount = 4,
            usesResources = listOf("@+id/toolbar", "@+id/title", "@+id/primary"),
        ),
        XmlPresetSpec(
            name = "chat_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Chat screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Chat\" " +
                "android:textSize=\"24sp\"/><Space " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"/><Button " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Continue\"/></LinearLayout>",
            nodeCount = 4,
            usesResources = listOf(),
        ),
        XmlPresetSpec(
            name = "chat_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Chat screen scrolling form content above a fixed action",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><androidx.core.wi" +
                "dget.NestedScrollView android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"><LinearLayout " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Chat\"/><com.google.android.material.text" +
                "field.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Chat\"><com.google.android.material.textfield" +
                ".TextInputEditText android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:inputType=\"text\"/></com.google.android.materia" +
                "l.textfield.TextInputLayout></LinearLayout></androidx.co" +
                "re.widget.NestedScrollView><com.google.android.material." +
                "button.MaterialButton android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" " +
                "android:text=\"Save\"/></LinearLayout>",
            nodeCount = 7,
            usesResources = listOf("@style/Widget.Material3.TextInputLayout.OutlinedBox"),
        ),
        XmlPresetSpec(
            name = "gallery_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Gallery screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Gallery\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Gallery\" " +
                "android:textAppearance=\"?attr/textAppearanceHeadlineSmall\" " +
                "app:layout_constraintTop_toBottomOf=\"@id/toolbar\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><com.google" +
                ".android.material.button.MaterialButton " +
                "android:id=\"@+id/primary\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Continue\" " +
                "app:layout_constraintBottom_toBottomOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/></androidx." +
                "constraintlayout.widget.ConstraintLayout>",
            nodeCount = 4,
            usesResources = listOf("@+id/toolbar", "@+id/title", "@+id/primary"),
        ),
        XmlPresetSpec(
            name = "gallery_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Gallery screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Gallery\" " +
                "android:textSize=\"24sp\"/><Space " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"/><Button " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Continue\"/></LinearLayout>",
            nodeCount = 4,
            usesResources = listOf(),
        ),
        XmlPresetSpec(
            name = "gallery_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Gallery screen scrolling form content above a fixed action",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><androidx.core.wi" +
                "dget.NestedScrollView android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"><LinearLayout " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Gallery\"/><com.google.android.material.t" +
                "extfield.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Gallery\"><com.google.android.material.textfi" +
                "eld.TextInputEditText android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:inputType=\"text\"/></com.google.android.materia" +
                "l.textfield.TextInputLayout></LinearLayout></androidx.co" +
                "re.widget.NestedScrollView><com.google.android.material." +
                "button.MaterialButton android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" " +
                "android:text=\"Save\"/></LinearLayout>",
            nodeCount = 7,
            usesResources = listOf("@style/Widget.Material3.TextInputLayout.OutlinedBox"),
        ),
        XmlPresetSpec(
            name = "product_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Product screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Product\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Product\" " +
                "android:textAppearance=\"?attr/textAppearanceHeadlineSmall\" " +
                "app:layout_constraintTop_toBottomOf=\"@id/toolbar\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><com.google" +
                ".android.material.button.MaterialButton " +
                "android:id=\"@+id/primary\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Continue\" " +
                "app:layout_constraintBottom_toBottomOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/></androidx." +
                "constraintlayout.widget.ConstraintLayout>",
            nodeCount = 4,
            usesResources = listOf("@+id/toolbar", "@+id/title", "@+id/primary"),
        ),
        XmlPresetSpec(
            name = "product_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Product screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Product\" " +
                "android:textSize=\"24sp\"/><Space " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"/><Button " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Continue\"/></LinearLayout>",
            nodeCount = 4,
            usesResources = listOf(),
        ),
        XmlPresetSpec(
            name = "product_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Product screen scrolling form content above a fixed action",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><androidx.core.wi" +
                "dget.NestedScrollView android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"><LinearLayout " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Product\"/><com.google.android.material.t" +
                "extfield.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Product\"><com.google.android.material.textfi" +
                "eld.TextInputEditText android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:inputType=\"text\"/></com.google.android.materia" +
                "l.textfield.TextInputLayout></LinearLayout></androidx.co" +
                "re.widget.NestedScrollView><com.google.android.material." +
                "button.MaterialButton android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" " +
                "android:text=\"Save\"/></LinearLayout>",
            nodeCount = 7,
            usesResources = listOf("@style/Widget.Material3.TextInputLayout.OutlinedBox"),
        ),
        XmlPresetSpec(
            name = "cart_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Cart screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Cart\" app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Cart\" " +
                "android:textAppearance=\"?attr/textAppearanceHeadlineSmall\" " +
                "app:layout_constraintTop_toBottomOf=\"@id/toolbar\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><com.google" +
                ".android.material.button.MaterialButton " +
                "android:id=\"@+id/primary\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Continue\" " +
                "app:layout_constraintBottom_toBottomOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/></androidx." +
                "constraintlayout.widget.ConstraintLayout>",
            nodeCount = 4,
            usesResources = listOf("@+id/toolbar", "@+id/title", "@+id/primary"),
        ),
    )
}
