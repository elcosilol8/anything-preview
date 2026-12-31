# Prompt de integración
Integrá anything-preview en el repo destino sin copiar código GPL de CodeAssist.
Rama nueva desde la destino, PR encadenados sobre rama de integración y un PR
final. Sin diferidos ni @Ignore nuevos; no borrar/renombrar tests nombrados.
Verificá con Gradle/CI reales del repo. Este repo ya compila con Gradle
9.9.4 + Kotlin 2.5.0 + AGP 9.5.3 (`:core` JVM + `:androidApp` Compose,
ktlint + detekt, CI pública con artifact APK): usalo como referencia de
versiones, no el viejo build sin Gradle.
Orden: 05 extension points, 03 incremental, 04 quickfix, 01/02 preview.
