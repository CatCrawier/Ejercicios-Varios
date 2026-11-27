# TecnoBot

TecnoBot es una aplicación Android de demostración para orientar consultas sobre una tienda tecnológica. Ofrece un catálogo local de celulares, computadores y accesorios, preguntas frecuentes, conversaciones, historial y administración de preguntas y respuestas. Los productos y precios incluidos son de muestra; su disponibilidad debe confirmarse con la tienda.

El agente es **híbrido, no generativo y de dominio específico**. No utiliza modelos de lenguaje generativos ni servicios externos para interpretar mensajes o responder. El procesamiento de conversaciones y los datos de la tienda funcionan localmente. Las dependencias de compilación pueden necesitar conexión la primera vez que Gradle las descarga.

## Tecnologías y arquitectura

- Kotlin, Jetpack Compose y Material 3 para la interfaz.
- `ModeloVistaChat`, `StateFlow` y corrutinas para el estado y las operaciones; las consultas del motor se ejecutan en `Dispatchers.Default`.
- Room y SQLite para el catálogo, las preguntas frecuentes, el historial y las conversaciones. La base usa la versión 5 y contiene migraciones desde versiones anteriores.
- Normalización de texto, extracción de entidades y restricciones, reglas y clasificación estadística Naive Bayes para identificar intenciones. La recuperación de preguntas frecuentes utiliza BM25.
- El gestor mantiene categoría, presupuesto, preferencias, referencias, acciones pendientes y productos mostrados. El planificador y el ejecutor resuelven consultas de precio, características y comparaciones mediante resultados estructurados; otras intenciones se atienden en el gestor.
- El verificador utiliza especificaciones estructuradas y descripciones de producto para distinguir datos confirmados, ausentes, desconocidos y contradictorios. La comparación y la recomendación se basan en la información disponible, sin generar datos técnicos.
- Los snapshots guardan el contexto de cada turno y admiten formatos 1 a 5. Si no se puede leer el contexto, se conservan los mensajes y se solicita volver a indicar los datos necesarios.

## Compilar e instalar

Abre esta carpeta como proyecto en Android Studio. Instala el SDK de Android requerido por la configuración (`compileSdk 37`). El proyecto configura el daemon de Gradle para usar JDK 25 mediante `gradle/gradle-daemon-jvm.properties`; el wrapper puede descargarlo si no está disponible. Android Studio puede configurar el SDK localmente; no es necesario compartir `local.properties`.

En Windows, desde esta carpeta:

```powershell
.\gradlew.bat :app:assembleDebug
```

El APK de depuración se genera en `app/build/outputs/apk/debug/app-debug.apk`. Puedes ejecutarlo directamente desde Android Studio o instalarlo en un dispositivo conectado mediante `adb install -r app/build/outputs/apk/debug/app-debug.apk`. En otros sistemas usa `./gradlew`.

## Pruebas

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest
```

La última orden requiere un emulador o dispositivo conectado. Las pruebas incluyen regresiones del motor, migraciones, restauración y persistencia. `PhaseSevenHoldoutEvaluationTest` ejecuta el conjunto fijo de 105 turnos utilizado durante las correcciones; `ReservedConversationEvaluationTest` evalúa una muestra posterior de 112 turnos. Sus resultados y limitaciones están en el informe final. La medición de rendimiento en emulador está en `PhaseSevenPerformanceTest`.

## Administración de contenido

La sección **Admin** permite crear, editar y eliminar preguntas frecuentes con su categoría, respuesta y palabras clave. Las preguntas y respuestas guardadas se recuperan desde la base local.

Los productos de demostración se cargan al inicializar una base sin productos. La aplicación no incluye una pantalla para administrar productos ni sus especificaciones técnicas. El procedimiento de carga desde código, el significado de las unidades y estados, y las validaciones se describen en [ESPECIFICACIONES_CATALOGO.md](ESPECIFICACIONES_CATALOGO.md).

## Limitaciones

El motor reconoce un conjunto finito de formulaciones y puede necesitar aclaraciones o no resolver preguntas fuera de su dominio. La muestra final detectó una pregunta fuera del dominio para la que pidió aclaración sin explicar expresamente que no tenía la respuesta. Las descripciones libres ambiguas pueden no bastar para verificar una característica. Los precios no se consultan en tiempo real y no se debe asumir disponibilidad. La restauración de un snapshot ilegible mantiene los mensajes, pero no recupera sus referencias; editar turnos posteriores a un contexto ausente puede quedar bloqueado para evitar regenerar información histórica con datos actuales. La evaluación automática y sus limitaciones se detallan en [INFORME_FINAL_TECNOBOT.md](INFORME_FINAL_TECNOBOT.md).
