package dev.rotalexdev.anything.preview.app

/** Editable starting points shown as chips in the studio. */
public data class Sample(public val title: String, public val source: String)

public object Samples {
    public val compose: List<Sample> = listOf(
        Sample(
            "Contador",
            """
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                var count by remember { mutableStateOf(0) }
                Text("Count: " + count, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Tocá el botón: la sesión re-evalúa con remember preservado.")
                Button(onClick = { count = count + 1 }) { Text("Incrementar") }
            }
            """.trimIndent(),
        ),
        Sample(
            "Tarjeta",
            """
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("anything-preview", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("Intérprete Compose propio, determinista y sin dependencias.")
                        HorizontalDivider()
                        Row(horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Kotlin 2.5.0")
                            Text("AGP 9.5.3")
                        }
                    }
                }
                OutlinedButton(onClick = {}) { Text("Acción secundaria") }
            }
            """.trimIndent(),
        ),
        Sample(
            "Flow + chips",
            """
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                var visible by remember { mutableStateOf(true) }
                Text("Siguiente nivel", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = {}, label = { Text("FlowRow") })
                    FilterChip(selected = true, onClick = {}, label = { Text("Chips") })
                    SuggestionChip(onClick = {}, label = { Text("M3") })
                }
                AnimatedVisibility(visible = visible) {
                    Text("AnimatedVisibility: tocá para ocultar y mostrar.")
                }
                Button(onClick = { visible = !visible }) { Text("Alternar") }
            }
            """.trimIndent(),
        ),
        Sample(
            "Canvas + reloj",
            """
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Canvas real + TimePicker", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Canvas(Modifier.size(240.dp, 120.dp)) {
                    drawRect(Color(0xFFE8EEF7), size = size)
                    drawCircle(Color(0xFFFFC300), radius = 36f, center = center)
                    drawLine(
                        Color(0xFF0A1128),
                        start = Offset(0f, size.height),
                        end = Offset(size.width, 0f),
                        strokeWidth = 4f,
                    )
                }
                TimePicker(state = rememberTimePickerState(initialHour = 9, initialMinute = 30))
            }
            """.trimIndent(),
        ),
        Sample(
            "Lista",
            """
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("APIs", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                for (name in listOf("XML layout", "Compose", "Incremental", "QuickFix")) {
                    Surface(color = Color(0xFFE8EEF7)) {
                        Text(name, Modifier.padding(12.dp))
                    }
                }
            }
            """.trimIndent(),
        ),
    )

    public val xml: List<Sample> = listOf(
        Sample(
            "Lineal",
            """
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="vertical"
                android:padding="16dp">
                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="anything-preview XML"
                    android:textSize="20sp"
                    android:textStyle="bold" />
                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="Layout interpretado y renderizado en Compose." />
                <Button
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="Aceptar" />
            </LinearLayout>
            """.trimIndent(),
        ),
        Sample(
            "Material",
            """
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                xmlns:app="http://schemas.android.com/apk/res-auto"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="vertical"
                android:padding="16dp">
                <com.google.android.material.card.MaterialCardView
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    app:cardCornerRadius="16dp">
                    <LinearLayout
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:orientation="vertical"
                        android:padding="16dp">
                        <TextView
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:text="MaterialCardView + ChipGroup"
                            android:textSize="18sp"
                            android:textStyle="bold" />
                        <com.google.android.material.chip.ChipGroup
                            android:layout_width="match_parent"
                            android:layout_height="wrap_content">
                            <com.google.android.material.chip.Chip
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:text="XML" />
                            <com.google.android.material.chip.Chip
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:text="Compose" />
                            <com.google.android.material.chip.Chip
                                android:layout_width="wrap_content"
                                android:layout_height="wrap_content"
                                android:text="CI verde" />
                        </com.google.android.material.chip.ChipGroup>
                    </LinearLayout>
                </com.google.android.material.card.MaterialCardView>
                <androidx.recyclerview.widget.RecyclerView
                    android:layout_width="match_parent"
                    android:layout_height="160dp"
                    app:layoutManager="androidx.recyclerview.widget.LinearLayoutManager" />
            </LinearLayout>
            """.trimIndent(),
        ),
        Sample(
            "Relative + pickers",
            """
            <RelativeLayout xmlns:android="http://schemas.android.com/apk/res/android"
                xmlns:tools="http://schemas.android.com/tools"
                android:layout_width="match_parent"
                android:layout_height="match_parent"
                android:padding="16dp">
                <TextView
                    android:id="@+id/title"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="RelativeLayout real"
                    android:textSize="20sp"
                    android:textStyle="bold" />
                <DatePicker
                    android:id="@+id/date"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_below="@id/title"
                    tools:date="2026-12-31" />
                <TimePicker
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_below="@id/date"
                    tools:time="09:30" />
            </RelativeLayout>
            """.trimIndent(),
        ),
        Sample(
            "Formulario",
            """
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="vertical"
                android:padding="16dp">
                <EditText
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:hint="Nombre" />
                <CheckBox
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="Recordarme"
                    android:checked="true" />
                <Switch
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="Notificaciones" />
                <ProgressBar
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    style="?android:attr/progressBarStyleHorizontal"
                    android:progress="60"
                    android:max="100" />
            </LinearLayout>
            """.trimIndent(),
        ),
    )

    // XAML samples use the common WPF vocabulary (StackPanel/Grid,
    // TextBlock/Button/Border); the XAML frontend evaluates them into
    // the unified IR, so they only render in IR / DisplayList mode.
    public val xaml: List<Sample> = listOf(
        Sample(
            "StackPanel",
            """
            <StackPanel xmlns="http://schemas.microsoft.com/winfx/2006/xaml/presentation"
                Margin="16">
                <TextBlock Text="anything-preview XAML" FontSize="20" FontWeight="Bold" />
                <TextBlock Text="Fuente XAML evaluada al IR único y pintada como DisplayList."
                    TextWrapping="Wrap" Margin="0,8,0,0" />
                <Button Content="Aceptar" Margin="0,16,0,0" Padding="12,6" />
            </StackPanel>
            """.trimIndent(),
        ),
        Sample(
            "Tarjeta",
            """
            <Grid xmlns="http://schemas.microsoft.com/winfx/2006/xaml/presentation"
                Margin="16">
                <Border Background="#FFE8EEF7" CornerRadius="16" Padding="16">
                    <StackPanel>
                        <TextBlock Text="Tarjeta XAML" FontSize="18" FontWeight="Bold" />
                        <TextBlock Text="Border + StackPanel sobre el mismo IR que Compose y XML."
                            TextWrapping="Wrap" Margin="0,8,0,0" />
                        <StackPanel Orientation="Horizontal" Margin="0,12,0,0">
                            <Button Content="Primaria" Padding="12,6" />
                            <Button Content="Secundaria" Padding="12,6" Margin="8,0,0,0" />
                        </StackPanel>
                    </StackPanel>
                </Border>
            </Grid>
            """.trimIndent(),
        ),
        Sample(
            "Formulario",
            """
            <StackPanel xmlns="http://schemas.microsoft.com/winfx/2006/xaml/presentation"
                Margin="16">
                <TextBlock Text="Formulario" FontSize="20" FontWeight="Bold" />
                <TextBox Text="Nombre" Margin="0,12,0,0" Padding="8" />
                <CheckBox Content="Recordarme" IsChecked="True" Margin="0,12,0,0" />
                <ProgressBar Value="60" Maximum="100" Height="8" Margin="0,16,0,0" />
            </StackPanel>
            """.trimIndent(),
        ),
    )

    // HTML/CSS samples: own parser + cascade into the unified IR,
    // IR / DisplayList mode only, scripts never executed.
    public val html: List<Sample> = listOf(
        Sample(
            "Tarjeta flex",
            """
            <style>
              .card { display: flex; flex-direction: column; gap: 8px;
                      padding: 16px; background: #e8eef7; border-radius: 16px; }
              h1 { font-size: 20px; }
              button { padding: 12px; }
            </style>
            <div class="card">
              <h1>anything-preview HTML</h1>
              <p>HTML y CSS evaluados al IR único, sin ejecutar scripts.</p>
              <button id="ok">Aceptar</button>
            </div>
            """.trimIndent(),
        ),
        Sample(
            "Formulario",
            """
            <form>
              <label>Nombre <input type="text" value="Jessica"></label>
              <label><input type="checkbox" checked> Recordarme</label>
              <button type="submit">Guardar</button>
            </form>
            """.trimIndent(),
        ),
    )

    // QML samples use the bounded Qt Quick subset (Item/Rectangle/Text/
    // Button/Row/Column/RowLayout/ColumnLayout); the QML frontend
    // evaluates them into the unified IR, IR / DisplayList mode only,
    // scripts never executed.
    public val qml: List<Sample> = listOf(
        Sample(
            "ColumnLayout",
            """
            import QtQuick
            import QtQuick.Controls
            import QtQuick.Layouts

            ColumnLayout {
                spacing: 12

                Text {
                    text: "anything-preview QML"
                    font.pixelSize: 20
                    font.bold: true
                }
                Text {
                    text: "Fuente QML evaluada al IR único y pintada como DisplayList."
                }
                Button {
                    text: "Aceptar"
                    onClicked: { console.log("aceptar") }
                }
            }
            """.trimIndent(),
        ),
        Sample(
            "Tarjeta",
            """
            import QtQuick
            import QtQuick.Layouts

            Rectangle {
                width: 320
                height: 180
                color: "#e8eef7"
                radius: 16

                ColumnLayout {
                    anchors.fill: parent
                    anchors.margins: 16
                    spacing: 8

                    Text {
                        text: "Tarjeta QML"
                        font.pixelSize: 18
                        font.bold: true
                    }
                    Text {
                        text: "Rectangle + ColumnLayout sobre el mismo IR que Compose y XML."
                    }
                    RowLayout {
                        spacing: 8
                        Rectangle { width: 48; height: 48; radius: 12; color: "#4cc9f0" }
                        Rectangle { width: 48; height: 48; radius: 12; color: "#ffc300" }
                    }
                }
            }
            """.trimIndent(),
        ),
        Sample(
            "Contador",
            """
            import QtQuick
            import QtQuick.Controls
            import QtQuick.Layouts

            ColumnLayout {
                spacing: 12
                property int count: 0

                Text {
                    text: "Contador QML (el script se declara, no se ejecuta)"
                }
                Button {
                    id: counterButton
                    text: "Sumar"
                    checkable: true
                    checked: false
                    onClicked: { count++ }
                }
            }
            """.trimIndent(),
        ),
    )
}
