# Informe técnico de la fase 6

## Estado

Se corrigieron los casos reproducidos de consultas compuestas, referencias y parte de la interpretación de fichas. La fase aún no cumple todos los criterios de aceptación: el planificador y el ejecutor comparten las consultas de producto y las comparaciones, pero búsquedas, recomendaciones, explicaciones y otras intenciones siguen teniendo ramas en `DialogueManager`. La evaluación independiente es reducida y no cubre todas las dimensiones solicitadas. No debe considerarse una consolidación arquitectónica completa.

## Línea base y reproducción

Antes de modificar el motor se ejecutaron las tareas de pruebas unitarias, compilación, lint y pruebas instrumentadas. Las pruebas existentes pasaron: 111 unitarias y 15 instrumentadas. Después se añadieron nueve casos de regresión para los errores de la fase; los nueve fallaron con la implementación inicial. Esta comparación corresponde a esos casos, no representa una medición general de calidad conversacional.

Las causas observadas incluían caminos distintos para consultar un producto único o uno elegido mediante aclaración; pérdida de acciones al retomar comparaciones o corregir referencias; descarte de restricciones al completar una categoría; y verificaciones basadas en fragmentos textuales que no distinguían adecuadamente negación, incertidumbre, capacidad máxima o RAM virtual.

## Cambios

- `DialoguePlanner` construye acciones para precio, características y comparación. Las acciones de precio y características conservan restricciones, cantidad y condición de precio ya interpretadas.
- `ProductActionExecutor` ejecuta consultas de producto por el mismo camino para selección, nombre, ordinal, único producto visible y aclaración. Devuelve resultados estructurados de precio, características, detalles o comparación. Los mensajes antiguos siguen pudiendo interpretarse si sus acciones no incluyen parámetros estructurados.
- `DialogueManager` conserva resultados de segmentos compuestos, retoma comparaciones pendientes y permite corregir la referencia de la última consulta de producto. Parte de la lógica de otras intenciones sigue dentro del gestor.
- `ChatContext` conserva la última acción de producto y mantiene requisitos y presupuesto al completar una categoría desconocida. El cierre de la lista y la pregunta pendiente se hicieron coherentes.
- `ProductFeatureChecker` distingue varios casos de ausencia, información desconocida y datos condicionales, además de capacidad máxima y RAM virtual. Si dos fuentes se contradicen informa el conflicto.
- Room usa la versión 5 con una tabla de especificaciones y migración 4→5 no destructiva. `ChatRepository` carga las fichas junto a los productos. La carga programática está explicada en `ESPECIFICACIONES_CATALOGO.md`; no hay formulario para administrar estas especificaciones en la interfaz.
- Los snapshots usan la versión 5 y aceptan las versiones 1 a 4. Guardan las acciones y sus parámetros, además de las especificaciones de productos. La restauración conserva los textos históricos; si no se puede leer un snapshot, el ViewModel todavía reconstruye el contexto a partir de los turnos con el catálogo actual, lo que puede producir un contexto diferente.

## Archivos principales

Nuevo: `app/src/main/java/com/example/chatbot/conversacion/EjecutorAccionesProducto.kt`, `app/src/test/java/com/example/chatbot/RegresionFaseSeisTest.kt`, `app/src/test/java/com/example/chatbot/EvaluacionFaseSeisTest.kt`, `ESPECIFICACIONES_CATALOGO.md` y este informe.

Modificados: `conversacion/ContextoChat.kt`, `InstantaneaContextoChat.kt`, `PlanificadorDialogo.kt`, `GestorDialogo.kt`, `VerificadorCaracteristicasProducto.kt`; `respuestas/GeneradorRespuestas.kt`; `dominio/ModelosConversacion.kt`; `datos/BaseDatosChatBot.kt`, `RepositorioChat.kt`; `ModeloVistaChat.kt`; y `app/src/androidTest/java/com/example/chatbot/ConsistenciaConversacionTest.kt`.

## Evaluación y límites

Los casos nuevos comprueban, entre otros, consultas compuestas por varios caminos de resolución, reparación de precio y de característica, comparación relacional y pendiente, conservación de restricciones, calificadores de las fichas, conflictos y separación de RAM física y virtual. Las pruebas instrumentadas abarcan persistencia, migraciones de Room, snapshots y restauración.

Se añadió una evaluación con expresiones y catálogo distintos a los de regresión. Comprueba consultas por nombre y selección, conservación de presupuesto y una característica desconocida. Es una muestra pequeña preparada durante esta implementación: no constituye un conjunto reservado antes de modificar el motor, ni mide todas las dimensiones solicitadas. No hay una comparación anterior y posterior independiente, una evaluación humana de naturalidad ni métricas representativas de aclaraciones innecesarias. La prueba de tiempo informa el promedio de 100 consultas en la JVM del equipo de desarrollo; no es una medición en un teléfono ni garantiza un tiempo máximo.

Quedan pendientes la generalización de acciones para búsqueda, recomendación, conocimiento, cancelación y reparación de comparaciones; una representación completa de resultados y estados de error para todas las acciones; y una evaluación independiente más amplia, incluyendo conversaciones prolongadas, concurrencia y rendimiento en dispositivos. Las pruebas actuales no garantizan comprensión de cualquier formulación ni equivalencia semántica para todas las operaciones.

## Verificación final

El 26 de noviembre de 2026 se ejecutó desde el directorio del proyecto:

```text
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug :app:connectedDebugAndroidTest --rerun-tasks
```

Resultado: compilación correcta; 130 pruebas unitarias y 19 instrumentadas aprobadas, sin pruebas omitidas ni fallos registrados. Las instrumentadas se ejecutaron en el emulador Medium Phone API 37. El análisis `lintDebug` terminó correctamente y reportó 15 advertencias; terminar correctamente no significa que no existan alertas. La ejecución registró además avisos de compatibilidad del JDK y de bibliotecas de Gradle.

La prueba de rendimiento de la evaluación registró 328,70 ms para 100 consultas, aproximadamente 3,29 ms por consulta en la JVM local de esa ejecución. El valor depende del entorno y no tiene una línea base comparable.
