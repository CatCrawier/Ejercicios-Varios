# Carga de especificaciones del catálogo

La base de datos local (Room, versión 5) permite registrar hechos asociados a cada producto. La migración desde la versión 4 crea la tabla `especificaciones_producto` sin borrar los productos ni las conversaciones existentes. Las descripciones anteriores se conservan; no se convierten automáticamente en hechos verificados.

La carga se realiza desde código Kotlin de la aplicación mediante `RepositorioChat`. Por ejemplo, dentro de una corrutina y usando una instancia existente de la base de datos:

```kotlin
val repositorio = RepositorioChat(baseDatos.daoChatBot())
val idRam = repositorio.guardarEspecificacion(
    EntidadEspecificacionProducto(
        productoId = idProductoExistente,
        caracteristica = "ram",
        valorNumerico = "8",
        unidad = "GB",
        estado = "VERIFIED",
        fuente = "Ficha técnica del fabricante"
    )
)
repositorio.guardarEspecificacion(
    EntidadEspecificacionProducto(
        productoId = idProductoExistente,
        caracteristica = "ram_virtual",
        valorNumerico = "8",
        unidad = "GB",
        estado = "VERIFIED",
        fuente = "Ficha técnica del fabricante"
    )
)
repositorio.guardarEspecificacion(
    EntidadEspecificacionProducto(
        productoId = idProductoExistente,
        caracteristica = "nfc",
        valorBooleano = false,
        estado = "VERIFIED",
        fuente = "Ficha técnica del fabricante"
    )
)
// Para retirar una entrada concreta: repositorio.eliminarEspecificacion(idRam)
```

Importa `RepositorioChat` y `EntidadEspecificacionProducto` desde `com.example.chatbot.datos`. El identificador debe corresponder a un producto existente. Los nombres de características deben coincidir con los del vocabulario del motor; por ejemplo, `ram`, `ram_virtual` y `nfc` son características distintas. Los números se guardan como cadenas decimales con punto, sin separadores de miles. Usa `VERIFIED`, `UNKNOWN` o `CONDITIONAL` según la fuente y proporciona `condicion` o `variante` cuando corresponda. Una especificación condicionada o de variante desconocida no se presenta como confirmada para el producto.

La inserción devuelve el identificador de la especificación; para actualizarla, vuelve a guardar la entidad con ese identificador. La eliminación del producto elimina sus especificaciones asociadas. El repositorio exige una característica reconocida, un estado válido, una unidad compatible y un número positivo. No admite valores booleanos y numéricos simultáneos ni un valor numérico para NFC; un dato `UNKNOWN` no puede contener un valor numérico o booleano. Una especificación `VERIFIED` debe incluir valor y fuente. Las unidades se convierten mediante `NormalizadorUnidades`; por ejemplo, para RAM se admiten GB y GiB, y para batería mAh. Si hay datos contradictorios entre la ficha estructurada y la descripción, el verificador conserva la contradicción en lugar de presentar uno de ellos como seguro.

Para incorporar un producto desde código, crea un `EntidadProducto` con nombre, categoría, descripción, precio en pesos y palabras clave, y llama a `baseDatos.daoChatBot().insertarProducto(producto)` dentro de una corrutina. El método ignora conflictos; comprueba que el identificador no exista antes de usarlo y recupera el producto mediante `repositorio.observarProductos()` para obtener su `id`. Usa ese identificador al cargar las especificaciones. No sustituyas los datos de demostración por cantidades supuestas: registra únicamente datos respaldados por una fuente.

Esta carga está disponible para el código de la aplicación; la pantalla de administración todavía no incluye un formulario para editar estas entradas.
