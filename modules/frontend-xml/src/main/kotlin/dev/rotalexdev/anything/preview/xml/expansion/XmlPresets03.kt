package dev.rotalexdev.anything.preview.xml.expansion

public object XmlPresetsChunk03 {
    public val entries: List<XmlPresetSpec> = listOf(
        XmlPresetSpec(
            name = "cart_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Cart screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Cart\" " +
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
            name = "cart_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Cart screen scrolling form content above a fixed action",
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
                "android:text=\"Cart\"/><com.google.android.material.text" +
                "field.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Cart\"><com.google.android.material.textfield" +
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
            name = "payment_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Payment screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Payment\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Payment\" " +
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
            name = "payment_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Payment screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Payment\" " +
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
            name = "payment_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Payment screen scrolling form content above a fixed action",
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
                "android:text=\"Payment\"/><com.google.android.material.t" +
                "extfield.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Payment\"><com.google.android.material.textfi" +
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
            name = "otp_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "One time code screen skeleton with toolbar, content and primary " +
                "action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" app:title=\"One " +
                "time code\" app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"One time code\" " +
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
            name = "otp_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "One time code screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"One time " +
                "code\" android:textSize=\"24sp\"/><Space " +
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
            name = "otp_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "One time code screen scrolling form content above a fixed action",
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
                "android:layout_height=\"wrap_content\" android:text=\"One time " +
                "code\"/><com.google.android.material.textfield.TextInputLayout " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" app:hint=\"One time " +
                "code\"><com.google.android.material.textfield.TextInputEditText " +
                "android:layout_width=\"match_parent\" " +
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
            name = "forgot_password_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Forgot password screen skeleton with toolbar, content and " +
                "primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Forgot password\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Forgot password\" " +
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
            name = "forgot_password_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Forgot password screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Forgot " +
                "password\" android:textSize=\"24sp\"/><Space " +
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
            name = "forgot_password_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Forgot password screen scrolling form content above a fixed action",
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
                "android:layout_height=\"wrap_content\" android:text=\"Forgot " +
                "password\"/><com.google.android.material.textfield.TextI" +
                "nputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" app:hint=\"Forgot " +
                "password\"><com.google.android.material.textfield.TextIn" +
                "putEditText android:layout_width=\"match_parent\" " +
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
            name = "edit_profile_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Edit profile screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" app:title=\"Edit " +
                "profile\" app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Edit profile\" " +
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
            name = "edit_profile_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Edit profile screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Edit " +
                "profile\" android:textSize=\"24sp\"/><Space " +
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
            name = "edit_profile_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Edit profile screen scrolling form content above a fixed action",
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
                "android:layout_height=\"wrap_content\" android:text=\"Edit " +
                "profile\"/><com.google.android.material.textfield.TextIn" +
                "putLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" app:hint=\"Edit " +
                "profile\"><com.google.android.material.textfield.TextInp" +
                "utEditText android:layout_width=\"match_parent\" " +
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
            name = "notifications_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Notifications screen skeleton with toolbar, content and primary " +
                "action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Notifications\" " +
                "app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Notifications\" " +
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
            name = "notifications_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Notifications screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:text=\"Notifications\" " +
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
            name = "notifications_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Notifications screen scrolling form content above a fixed action",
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
                "android:text=\"Notifications\"/><com.google.android.mate" +
                "rial.textfield.TextInputLayout " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Notifications\"><com.google.android.material." +
                "textfield.TextInputEditText " +
                "android:layout_width=\"match_parent\" " +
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
            name = "help_constraint",
            rootTag = "androidx.constraintlayout.widget.ConstraintLayout",
            category = "screen",
            summary = "Help screen skeleton with toolbar, content and primary action constrained to the parent",
            xml = "<androidx.constraintlayout.widget.ConstraintLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "xmlns:app=\"http://schemas.android.com/apk/res-auto\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\"><com.google.andro" +
                "id.material.appbar.MaterialToolbar android:id=\"@+id/toolbar\" " +
                "android:layout_width=\"0dp\" " +
                "android:layout_height=\"?attr/actionBarSize\" " +
                "app:title=\"Help\" app:layout_constraintTop_toTopOf=\"parent\" " +
                "app:layout_constraintStart_toStartOf=\"parent\" " +
                "app:layout_constraintEnd_toEndOf=\"parent\"/><TextView " +
                "android:id=\"@+id/title\" android:layout_width=\"0dp\" " +
                "android:layout_height=\"wrap_content\" " +
                "android:layout_margin=\"16dp\" android:text=\"Help\" " +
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
            name = "help_linear",
            rootTag = "LinearLayout",
            category = "screen",
            summary = "Help screen as a vertical linear stack with weighted content area",
            xml = "<LinearLayout " +
                "xmlns:android=\"http://schemas.android.com/apk/res/android\" " +
                "android:orientation=\"vertical\" " +
                "android:layout_width=\"match_parent\" " +
                "android:layout_height=\"match_parent\" " +
                "android:padding=\"16dp\"><TextView " +
                "android:layout_width=\"wrap_content\" " +
                "android:layout_height=\"wrap_content\" android:text=\"Help\" " +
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
            name = "help_scroll",
            rootTag = "androidx.core.widget.NestedScrollView",
            category = "screen",
            summary = "Help screen scrolling form content above a fixed action",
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
                "android:text=\"Help\"/><com.google.android.material.text" +
                "field.TextInputLayout android:layout_width=\"match_parent\" " +
                "android:layout_height=\"wrap_content\" " +
                "app:hint=\"Help\"><com.google.android.material.textfield" +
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
    )
}
