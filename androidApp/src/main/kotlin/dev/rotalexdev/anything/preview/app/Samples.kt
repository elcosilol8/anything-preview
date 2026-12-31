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
}
