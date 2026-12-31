package dev.rotalexdev.anything.preview.xml.expansion

public object XmlPresetsChunk01 {
    public val entries: List<XmlPresetSpec> = listOf(
        XmlPresetSpec(
            name = "login_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Login screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Login\" app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Login\" " +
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
            name = "login_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Login screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Login\" " +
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
            name = "login_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Login screen scrolling form content above a fixed action",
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
                "android:text=\"Login\"/><com.google.android.material.tex" +
                "tfield.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Login\"><com.google.android.material.textfiel" +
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
            name = "register_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Register screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Register\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Register\" " +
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
            name = "register_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Register screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Register\" android:textSize=\"24sp\"/><Space " +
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
            name = "register_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Register screen scrolling form content above a fixed action",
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
                "android:text=\"Register\"/><com.google.android.material." +
                "textfield.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Register\"><com.google.android.material.textf" +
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
            name = "profile_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Profile screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Profile\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Profile\" " +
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
            name = "profile_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Profile screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Profile\" " +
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
            name = "profile_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Profile screen scrolling form content above a fixed action",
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
                "android:text=\"Profile\"/><com.google.android.material.t" +
                "extfield.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Profile\"><com.google.android.material.textfi" +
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
            name = "settings_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Settings screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Settings\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Settings\" " +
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
            name = "settings_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Settings screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Settings\" android:textSize=\"24sp\"/><Space " +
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
            name = "settings_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Settings screen scrolling form content above a fixed action",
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
                "android:text=\"Settings\"/><com.google.android.material." +
                "textfield.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Settings\"><com.google.android.material.textf" +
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
            name = "search_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Search screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Search\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Search\" " +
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
            name = "search_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Search screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Search\" " +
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
            name = "search_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Search screen scrolling form content above a fixed action",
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
                "android:text=\"Search\"/><com.google.android.material.te" +
                "xtfield.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Search\"><com.google.android.material.textfie" +
                "ld.TextInputEditText android:layout_width=\"match_parent\" " +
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
            name = "detail_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Detail screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Detail\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Detail\" " +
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
            name = "detail_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Detail screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Detail\" " +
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
            name = "detail_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Detail screen scrolling form content above a fixed action",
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
                "android:text=\"Detail\"/><com.google.android.material.te" +
                "xtfield.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Detail\"><com.google.android.material.textfie" +
                "ld.TextInputEditText android:layout_width=\"match_parent\" " +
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
            name = "checkout_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Checkout screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Checkout\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Checkout\" " +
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
            name = "checkout_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Checkout screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Checkout\" android:textSize=\"24sp\"/><Space " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"0dp\" " +
                "android:layout_weight=\"1\"/><Button " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Continue\"/></LinearLayout>",
            nodeCount = 4,
            usesResources = listOf(),
        ),
    )
}
