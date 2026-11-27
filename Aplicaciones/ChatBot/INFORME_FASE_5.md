# Fase 5: informe de avance

## Línea base

Antes de modificar el código se ejecutaron `testDebugUnitTest`, `assembleDebug`, `lintDebug` y `connectedDebugAndroidTest` con `--rerun-tasks`. Las 93 pruebas unitarias y 14 instrumentadas pasaron. El emulador utilizado fue Medium Phone API 37.

Se añadieron pruebas que reprodujeron fallos en negaciones posteriores, incertidumbre y compatibilidad condicionada; cantidades con separador de miles o unidades binarias; límites y rangos; una pregunta de peso; solicitudes compuestas; referencias y contexto comercial. La primera ejecución de 13 casos nuevos tuvo 12 fallos. Posteriormente se agregaron más casos y se corrigieron regresiones detectadas durante el trabajo.

## Cambios

- `VerificadorCaracteristicasProducto.kt` reconoce varias formas de ausencia y de incertidumbre, evita confirmar como integradas características ligadas a accesorios opcionales y lee cantidades con separadores de miles. Para cámara y batería separa la mención de una especificación de la confirmación de calidad o autonomía.
- `NormalizadorUnidades.kt` concentra la lectura de números y convierte unidades decimales y binarias a una escala común con `BigDecimal`. `ExtractorEntidades.kt` reconoce GiB, gramos y operadores como «no menos de», y marca rangos invertidos para que el diálogo solicite una corrección.
- `VocabularioCaracteristicas.kt` reúne las definiciones ya existentes de términos de consulta, términos de evidencia, nombres y unidades; el extractor, el verificador y el comparador consultan este registro compartido. No cubre todavía todo el vocabulario solicitado.
- `ResolutorReferenciasProducto.kt` resuelve algunos conjuntos ordenados de productos visibles: ordinales, primeros o últimos N, intervalos, exclusiones, números de opción y extremos de precio. El comparador utiliza esos conjuntos para los casos cubiertos. El extractor da prioridad a nombres completos encontrados de forma independiente.
- `SegmentadorMensajes.kt`, `PlanificadorDialogo.kt` y `GestorDialogo.kt` separan algunas consultas combinadas, crean acciones de precio y características y las reanudan al identificar un producto. Una aclaración por referencia inválida conserva la consulta original. Las preguntas conceptuales y comerciales ya no borran por sí solas la búsqueda activa.
- `ContextoChat.kt` conserva listas acotadas de acciones pendientes y `InstantaneaContextoChat.kt` escribe la versión 2, manteniendo lectura de la versión 1. No se modificó el esquema Room ni se agregó una migración.
- `ClasificadorProductos.kt` distingue las preferencias verificadas de indicios parciales; las respuestas advierten que la capacidad de batería y los megapíxeles no demuestran por sí solos autonomía o calidad fotográfica. Se diferencia una marca ausente de un catálogo sin fabricantes registrados.

Archivos nuevos: `VocabularioCaracteristicas.kt`, `ResolutorReferenciasProducto.kt`, `RegresionFaseCincoTest.kt` y este informe. También se modificaron `ExtractorEntidades.kt`, `NormalizadorUnidades.kt`, `SegmentadorMensajes.kt`, `ContextoChat.kt`, `InstantaneaContextoChat.kt`, `PlanificadorDialogo.kt`, `GestorDialogo.kt`, `VerificadorCaracteristicasProducto.kt`, `MotorComparacionProductos.kt`, `ClasificadorProductos.kt`, `ModelosConversacion.kt`, `GeneradorRespuestas.kt` y `ConsistenciaConversacionTest.kt`.

## Verificación final

La última ejecución de `testDebugUnitTest`, `assembleDebug`, `lintDebug` y `connectedDebugAndroidTest` terminó correctamente: 111 pruebas unitarias y 15 instrumentadas, sin fallos. La instrumentación incluyó las pruebas existentes de migración de Room y una nueva prueba de lectura del snapshot anterior y reanudación de dos acciones pendientes. Lint informó 0 errores y 15 advertencias.

Los casos comprobados incluyen, entre otros, «NFC no incluido», «No se especifica NFC», compatibilidad mediante accesorio opcional, «3.000 mAh», mínimos equivalentes, rango invertido, GiB, peso, búsqueda con consulta de envíos, precio y NFC pendientes, precio y RAM pendientes, referencias inválidas, primero y último y selección de los dos primeros. Las pruebas de comparación de conjuntos inspeccionan los índices resueltos, además de comprobar respuestas de integración.

La evaluación existente del clasificador híbrido acertó 31 de 32 frases de su conjunto de evaluación, tanto en la línea base como al final. Ese conjunto pequeño no mide toda la calidad conversacional. La prueba de rendimiento JVM registró en la línea base una mediana de 4,84 ms y p95 de 8,85 ms; en la última ejecución registró 11,16 ms y 47,19 ms. Son mediciones individuales en el equipo de desarrollo, susceptibles a carga y calentamiento; la diferencia requiere investigación y no demuestra por sí sola una tendencia de rendimiento en dispositivos.

## Requisitos pendientes y límites

La fase 5 no está completa. No se implementó todavía un catálogo Room de especificaciones verificadas ni su administración; siguen utilizándose fichas de texto libre. El vocabulario centralizado requiere ampliar sus conceptos y separar de forma exhaustiva capacidad, autonomía, calidad, variantes y tipos de almacenamiento. La interpretación aún usa reglas y el planificador solo representa explícitamente una parte de las acciones; no existe todavía un resultado estructurado completo para todas las operaciones. La resolución de referencias, interrupciones y mensajes compuestos no cubre todas las combinaciones del documento.

Tampoco se ha persistido el razonamiento original de las recomendaciones, completado la trazabilidad a partir de acciones reales, revisado íntegramente la coherencia entre preguntas y estados, ni creado la evaluación independiente de conversaciones completas. No se han evaluado mejoras nuevas de BM25 o del clasificador, ni se ha medido naturalidad cualitativa. La medición de rendimiento requiere repetición controlada. Estos puntos no deben considerarse verificados por las pruebas que pasaron.
