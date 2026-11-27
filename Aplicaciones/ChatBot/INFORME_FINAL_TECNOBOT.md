# Informe final de TecnoBot — fase 7

## Estado inicial

La fase 6 registraba 130 pruebas unitarias y 19 instrumentadas aprobadas, compilación correcta y 15 advertencias de Lint. Antes de modificar el motor se fijó una evaluación de 105 turnos en 15 conversaciones con tres productos ficticios y se guardó su salida en `EVALUACION_FASE_7_INICIAL.txt`. El criterio automático se cumplió en 94 de 105 turnos; el detalle y los denominadores por categoría se conservan en ese archivo.

Se añadieron regresiones separadas para los errores de la auditoría: las seis pruebas iniciales fallaron antes de aplicar las correcciones. Posteriormente se reprodujeron también errores de límites de gasto y preguntas de capacidad de batería. La comparación intermedia mostró una atribución de precio a un producto diferente del mencionado.

## Correcciones

- El ejecutor evalúa las restricciones cuantitativas y las demás características de una consulta, manteniendo cada resultado individual y evitando repetir la característica ya evaluada.
- El planificador reconoce comparaciones relacionales con nombres u ordinales. El resolvedor conserva el orden, admite combinaciones de ambos y solicita aclarar un nombre ambiguo; el gestor retoma la comparación original mediante el motor existente.
- La comprobación de fichas comparte la interpretación del alcance de negaciones, cantidades, modalidad y ausencia de información entre consultas generales y numéricas. Las cantidades máximas, condicionadas y de RAM virtual no se tratan como memoria física instalada. Se conservó la verificación de conflictos entre fuentes.
- Se corrigió el alcance de la puntuación: una negación sobre otra característica ya no anula una cantidad de la frase anterior, y un calificativo como «no confirmada» sigue afectando al dato que califica. Las preguntas desconocidas reciben una indicación explícita de que no hay información para responderlas.
- Se corrigieron la interpretación de límites de gasto negados, la selección de un producto explícito frente a un único producto mostrado anteriormente y la identificación de preguntas por capacidad de batería. La reparación de referencias reconoce formas adicionales de corrección y conserva todas las acciones previas; también se amplió el reconocimiento de saludos en singular.
- Un snapshot inválido o incompatible ya no causa una reconstrucción silenciosa del contexto con el catálogo actual. Se conservan los mensajes y se informa de que deben indicarse nuevamente las referencias. Si falta el contexto anterior necesario para editar un turno posterior, se informa el error y se conserva la persistencia existente.
- La carga de especificaciones valida estados, características, valores positivos, tipo, fuente de datos verificados y unidades compatibles. La clave foránea elimina las especificaciones asociadas al eliminar un producto.
- Se retiraron una etiqueta redundante del manifest y siete colores sin referencias. No se actualizaron dependencias únicamente para eliminar avisos.

## Archivos

Se modificaron `conversacion/EjecutorAccionesProducto.kt`, `PlanificadorDialogo.kt`, `GestorDialogo.kt`, `ResolutorReferenciasProducto.kt`, `VerificadorCaracteristicasProducto.kt`, `pln/AnalizadorMontos.kt`, `pln/VocabularioCaracteristicas.kt`, `pln/ReconocedorIntenciones.kt`, `respuestas/GeneradorRespuestas.kt`, `ModeloVistaChat.kt`, `datos/RepositorioChat.kt`, el manifest y los colores no utilizados. Se añadieron pruebas unitarias y de Android de regresión, restauración, validación, administración y rendimiento. También se incorporaron `README.md`, `RUBRICA_EVALUACION.md`, las salidas inicial y final de la evaluación y este informe; se actualizó `ESPECIFICACIONES_CATALOGO.md`.

No se cambió la versión 5 de Room ni la versión 5 de los snapshots. El proyecto conserva sus migraciones y no se añadieron servicios ni modelos generativos.

## Evaluación conversacional

La evaluación fija contiene 105 turnos y 15 conversaciones. La salida final está en `EVALUACION_FASE_7_FINAL.txt`. Los resultados intermedios se inspeccionaron para localizar fallos y se corrigieron mecanismos generales con otras frases; **el conjunto dejó de ser una evaluación ciega reservada**. Además, el oráculo automático comprueba una propiedad concreta por turno, no todos los hechos ni toda la redacción. Los totales no son una medición general de inteligencia, naturalidad o seguridad factual.

| Criterio automático | Inicial | Final |
| --- | ---: | ---: |
| Todos los turnos evaluados | 94/105 | 105/105 |
| Cantidad y otra característica | 0/3 | 3/3 |
| Comparaciones por nombre | 2/6 | 6/6 |
| Precio y característica | 2/3 | 3/3 |
| Límite de presupuesto | 2/3 | 3/3 |
| Consultas de cantidad | 7/9 | 9/9 |
| Referencias ordinales en comparación | 3/3 | 3/3 |
| Reanudación pendiente | 3/3 | 3/3 |
| Corrección de referencia | 3/3 | 3/3 |

Las búsquedas, agradecimientos, referencias a información desconocida y los demás criterios figuran con sus denominadores en los archivos de salida. El criterio de consultas fuera del dominio solo comprueba que se clasifiquen como desconocidas y no generen resultados de producto; no valida que el mensaje explique el límite con claridad. El criterio de comparación comprueba los productos, sin verificar todas las relaciones posibles, y algunas pruebas numéricas comprueban la presencia de una cantidad sin verificar el valor exacto. Las regresiones específicas sí comprueban valores y estados para los casos incluidos.

Por estas limitaciones no se puede afirmar que se hayan alcanzado, mediante una evaluación independiente, los objetivos del 90 % ni el objetivo de cero afirmaciones incorrectas o recomendaciones incompatibles. La separación entre conversaciones y la preservación de datos se comprobaron en pruebas instrumentadas para los casos implementados, no para todos los escenarios posibles. No hubo evaluación humana de naturalidad; `RUBRICA_EVALUACION.md` contiene una guía para hacerla.

### Evaluación adicional y muestra reservada

Tras la primera versión de este informe se preparó otra evaluación de 112 turnos en 16 conversaciones, con cinco productos distintos. Su salida anterior a las últimas correcciones está en `EVALUACION_INDEPENDIENTE_ANTES_CORRECCION.txt`. Dos comparaciones y cuatro respuestas fuera del dominio resultaron parciales; estos hallazgos motivaron correcciones generales y sus propias regresiones. El evaluador también se corrigió para que una comparación sin datos no se contabilizara como afirmación falsa. Se conservaron sus salidas anteriores en los archivos `EVALUACION_INDEPENDIENTE_ORACULO_INICIAL.txt` y `EVALUACION_INDEPENDIENTE_ORACULO_REVISION_1.txt`. Por haberse utilizado para investigar errores, este conjunto no se presenta como prueba ciega final.

Después de esas correcciones se fijó una muestra adicional en `ReservedConversationEvaluationTest`, con otros cinco productos y 112 turnos en 16 conversaciones. El detalle de la primera ejecución está en `EVALUACION_RESERVADA_TECNOBOT.txt`. Los resultados automáticos iniciales fueron:

| Indicador de la muestra reservada | Resultado |
| --- | ---: |
| Turnos que cumplieron su criterio automático | 106/112 |
| Solicitudes dentro del dominio, excluidos saludos, agradecimientos y preguntas fuera del dominio | 78/80 |
| Referencias inequívocas verificadas por nombre u ordinal, incluidas las correcciones | 42/44 |
| Consultas compuestas verificadas, incluidas las reanudadas | 8/8 |
| Correcciones de referencia verificadas | 2/4 |
| Afirmaciones erróneas detectadas por el oráculo estructurado | 0 |

En la primera ejecución, los dos fallos de corrección fueron «No, quería el primero» y «No, me refiero al primer producto»; «Buen día» falló en cuatro saludos. Posteriormente estos resultados motivaron una corrección general con regresiones adicionales: por ello esa muestra dejó de ser ciega. Su medición anterior se conserva en `EVALUACION_RESERVADA_ANTES_CORRECCION.txt` y la posterior en `EVALUACION_RESERVADA_DESPUES_CORRECCION.txt`; esta última cumplió los criterios automáticos en 112/112 turnos. El resultado anterior de 42/44 referencias incluye consultas por nombre, ordinales, reanudaciones y correcciones; la reparación aislada pasó de 2/4 a 4/4 en esa misma muestra.

El oráculo reservado verifica precios, RAM, NFC y relaciones de precio o RAM en los resultados estructurados, además de los criterios de cada turno. No analiza exhaustivamente cada afirmación de texto libre, todas las características ni todas las recomendaciones posibles; cero errores detectados no demuestra ausencia general de errores. Los casos son sintéticos y usan cuatro familias de conversaciones, por lo que sus porcentajes no predicen la precisión con usuarios reales. Esta muestra se construyó después de las correcciones iniciales y no tiene medición de la versión anterior a la fase 7.

### Muestra final posterior a las correcciones

`FinalBlindEvaluationTest` fijó otra muestra de 112 turnos en 16 conversaciones y cinco productos; no se modificó el motor después de ejecutarla. Su salida íntegra está en `EVALUACION_FINAL_CIEGA.txt`. El oráculo dio 111/112 turnos correctos, con 0 errores factuales detectados entre los precios, estados de RAM y NFC y relaciones estructuradas que comprueba. Las consultas compuestas fueron 8/8 y las referencias verificadas 16/16; también aprobaron las 16 consultas clasificadas como identificación de producto. La única comprobación no resuelta fue una pregunta fuera del dominio, «¿Qué es un volcán?»: el agente pidió más contexto sin explicar expresamente que no tenía la respuesta.

La separación de esta muestra es **parcial**: cinco de sus 112 turnos repiten exactamente mensajes presentes en las regresiones de la fase 7, y 30 repiten mensajes de la muestra anterior, principalmente saludos y referencias comunes. Se mantienen todos en los denominadores. Además, el oráculo no inspecciona exhaustivamente todo el texto, las especificaciones ni las recomendaciones; la evaluación se preparó después de corregir el motor, por lo que no tiene línea base comparable. Los porcentajes obtenidos solo describen estas comprobaciones y no constituyen una prueba de precisión general ni de ausencia total de errores.

## Pruebas y rendimiento

Antes de las últimas correcciones de referencias y saludos, `gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug :app:connectedDebugAndroidTest --rerun-tasks` terminó correctamente con 148 pruebas unitarias y 24 instrumentadas. Después de esas correcciones se ejecutó `gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug --rerun-tasks`: aprobaron 152 pruebas unitarias, se generaron los APK de aplicación y pruebas y Lint conservó siete advertencias. Con esos APK se ejecutaron las 24 pruebas instrumentadas mediante `adb shell am instrument -w`; todas aprobaron. Se usó la instalación con `adb install -r` para conservar los datos de la aplicación instalada en el emulador. La tarea `connectedDebugAndroidTest` no se volvió a ejecutar desde Gradle tras estas últimas correcciones; se ejecutó directamente el mismo conjunto de pruebas instrumentadas.

La prueba de rendimiento del conjunto de conversaciones mide 105 llamadas en la JVM del entorno de desarrollo, con un catálogo de tres productos. La prueba instrumentada mide 100 consultas en el emulador con un producto y registra media, mediana y percentil 95. El marcador del hilo principal comprueba que se pueda despachar una tarea mientras se inicia una operación; no mide todos los fotogramas ni demuestra que jamás haya bloqueos.

En la última ejecución instrumentada, el emulador Medium Phone API 37 registró para 100 consultas y un producto: media 14,24 ms, mediana 12,84 ms y percentil 95 de 25,69 ms; el marcador del hilo principal tardó 7,01 ms. La muestra final registró en la JVM del equipo, con cinco productos y 112 turnos, media 4,31 ms, mediana 2,66 ms y percentil 95 de 15,01 ms. Son mediciones de esas ejecuciones, no garantías para otros dispositivos o catálogos.

Con Wi‑Fi y datos móviles del emulador desactivados, el APK actualizado abrió `MainActivity` y pasaron tres pruebas instrumentadas de `ChatViewModelTest`, que incluyen envío, edición, eliminación, preguntas frecuentes y restauración. El arranque en frío registrado tardó 3,81 s. La configuración de red original se restauró después. No se realizó una revisión manual exhaustiva de todas las pantallas ni una evaluación humana de naturalidad.

## Lint y preparación

Las 15 advertencias iniciales se clasificaron como una etiqueta redundante, siete recursos sin uso y siete avisos de versiones disponibles. Se corrigieron las ocho primeras. Las siete restantes son avisos de mantenimiento y actualización: Android Gradle Plugin, tres dependencias de Lifecycle, Compose BOM, KSP y el plugin Compose de Kotlin. No implican por sí solas un error demostrado de funcionamiento y se dejan para una actualización de dependencias probada por separado.

Los archivos `.gitignore` existentes excluyen `build`, `.gradle`, `local.properties` y archivos habituales del IDE. No se modificó `local.properties`. La aplicación no declara permiso de Internet en su manifest; Gradle puede necesitar conexión para descargar herramientas y dependencias durante la compilación.

## Limitaciones y cierre

El motor es local, basado en reglas, recuperación y clasificación tradicionales; no comprende todas las formulaciones. El catálogo y los precios son demostrativos. La carga de productos y especificaciones está disponible mediante código, sin formulario de administración. Las descripciones ambiguas pueden producir una respuesta conservadora y todavía existen ramas de intención dentro del gestor de diálogo.

**LISTO CON LIMITACIONES DOCUMENTADAS.** Las regresiones reproducidas aprobaron y la muestra final no detectó errores en los hechos estructurados que examinó. Quedan una respuesta fuera del dominio que solicitó aclaración, solapamientos entre muestras y la falta de una evaluación humana. No se ha demostrado exhaustivamente que todas las respuestas y recomendaciones estén libres de errores factuales; los porcentajes deben interpretarse dentro de sus denominadores y criterios limitados.
