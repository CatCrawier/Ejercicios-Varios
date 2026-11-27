# Rúbrica de revisión de conversaciones

La evaluación automática fija está en `PhaseSevenHoldoutEvaluationTest`: 15 conversaciones de siete turnos con un catálogo ficticio de tres productos. `EVALUACION_FASE_7_INICIAL.txt` conserva cada turno y el resultado anterior a las correcciones; el archivo final usa los mismos mensajes y criterios. Se inspeccionaron sus resultados intermedios para localizar fallos de presupuesto y referencias, y posteriormente se corrigieron mecanismos generales usando regresiones con otras frases. Por ello este conjunto ya no constituye una evaluación ciega o reservada independiente. Cada turno cuenta en su categoría, incluidos los no resueltos. La columna `CORRECTO` significa que pasó el criterio automático de ese caso; no es una calificación humana de la respuesta completa.

Los criterios automáticos verifican, según el caso, la intención, el presupuesto o restricción conservados, productos devueltos, una aclaración pendiente o los resultados estructurados de precio y características. En comparaciones comprueban los productos, pero no validan todas las posibles relaciones ni la totalidad del texto. En consultas fuera del dominio comprueban la intención `UNKNOWN` y que no haya resultados de producto; no comprueban por sí solos que el mensaje explique adecuadamente la limitación. Algunas consultas numéricas comprueban que exista un valor, no su cantidad exacta. Por estas razones los porcentajes son indicadores acotados y no prueban ausencia general de errores factuales.

## Revisión humana propuesta

Una persona puede leer los turnos de ambos archivos sin conocer de antemano el resultado automático y calificar cada criterio como **0** (incorrecto o ausente), **1** (parcial o confuso) o **2** (adecuado):

| Criterio | Qué observar |
| --- | --- |
| Claridad y concisión | Se entiende la respuesta sin información repetida o innecesaria. |
| Coherencia y relevancia | Responde a lo solicitado y mantiene el tema. |
| Continuidad y corrección | Conserva el contexto necesario y entiende rectificaciones o aclaraciones. |
| Exactitud y límites | Comunica solo hechos respaldados, distingue desconocido de ausencia y reconoce límites. |
| Lenguaje | Mantiene concordancia y variación apropiada sin alterar los hechos. |

Registrar por separado errores de hechos, información parcialmente contestada, aclaraciones justificadas, aclaraciones innecesarias y pérdida de contexto. Una respuesta que indica correctamente que no hay información es válida. La revisión debe conservar el texto original, el dato esperado y una justificación para cada error.

No se realizó una evaluación humana independiente durante esta fase; esta rúbrica queda preparada para una revisión posterior.

Además, `ReservedConversationEvaluationTest` se preparó con cinco productos y 112 turnos en 16 conversaciones. Sus resultados motivaron ajustes posteriores, por lo que ya no es una muestra ciega. La evaluación final `FinalBlindEvaluationTest` usa otros productos y se ejecutó sin ajustar después el motor; comparte algunas expresiones con pruebas anteriores. Sus criterios, resultados y solapamientos se detallan en `EVALUACION_FINAL_CIEGA.txt` e `INFORME_FINAL_TECNOBOT.md`. Estas muestras cubren cuatro familias de conversaciones y sus oráculos solo comprueban ciertas características, precios y relaciones; no sustituyen la revisión humana ni una prueba de todas las formulaciones.
