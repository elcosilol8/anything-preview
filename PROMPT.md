# Prompt de integración
Integrá preview-apis en el repo destino sin copiar código GPL de CodeAssist.
Rama nueva desde la destino, PR encadenados sobre rama de integración y un PR
final. Sin diferidos ni @Ignore nuevos; no borrar/renombrar tests nombrados.
Verificá con Gradle/CI reales del repo (acá se verificó con kotlinc + ktlint
1.5.0 + detekt 1.23.8 locales vía build.main.kts, sin Gradle).
Orden: 05 extension points, 03 incremental, 04 quickfix, 01/02 preview.
