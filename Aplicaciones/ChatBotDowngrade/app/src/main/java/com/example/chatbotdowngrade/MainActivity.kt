package com.example.chatbotdowngrade

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chatbotdowngrade.datos.EntidadConsulta
import com.example.chatbotdowngrade.datos.PreguntaConRespuestas
import com.example.chatbotdowngrade.interfaz.tema.TemaChatBot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

private val CATEGORIAS = listOf(
    "Celulares", "Computadores", "Accesorios", "Pagos y envíos", "Garantía", "Soporte técnico", "Productos"
)

private enum class Seccion(val titulo: String, val etiqueta: String, val icono: String) {
    INICIO("Tu tienda tecnológica", "Inicio", "⌂"),
    CHAT("Asesoría tecnológica", "Chat", "✦"),
    HISTORIAL("Tus consultas", "Historial", "◷"),
    ADMIN("Base de conocimiento", "Admin", "≡"),
    AJUSTES("Información de la app", "Ajustes", "⚙")
}

private fun iconoCategoria(categoria: String): String = when (categoria) {
    "Celulares" -> "▣"
    "Computadores" -> "▤"
    "Accesorios" -> "⌁"
    "Pagos y envíos" -> "↗"
    "Garantía" -> "✓"
    else -> "⚙"
}

private data class PreguntaFrecuenteUi(
    val id: Long,
    val categoria: String,
    val pregunta: String,
    val respuesta: String,
    val palabrasClave: String
)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TemaChatBot {
                val modeloVistaChat: ModeloVistaChat = androidx.lifecycle.viewmodel.compose.viewModel()
                PantallaDeCarga { AplicacionTienda(modeloVistaChat) }
            }
        }
    }
}

@Composable
private fun PantallaDeCarga(contenido: @Composable () -> Unit) {
    var cargando by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(700.milliseconds)
        cargando = false
    }
    if (cargando) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF101D35)) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Surface(shape = RoundedCornerShape(24.dp), color = Color(0xFF1D7BF2), modifier = Modifier.size(76.dp)) {
                    BoxMarca()
                }
                Spacer(Modifier.height(18.dp))
                Text("TECNO PUNTO", color = Color.White, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                Text("Tu asesoría empieza aquí", color = Color(0xFFB6C7E1), style = MaterialTheme.typography.bodyMedium)
            }
        }
    } else contenido()
}

@Composable
private fun BoxMarca() {
    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
        Text("T", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun AplicacionTienda(modeloVista: ModeloVistaChat) {
    val chat by modeloVista.estado.collectAsState()
    var seccion by remember { mutableStateOf(Seccion.INICIO) }
    val conocimiento = chat.conocimiento
    val historial = chat.historial
    val conversaciones = chat.conversaciones
    val categoriaChat = chat.categoria
    val contextoChat = chat.contexto
    val textoChat = chat.texto
    val turnoEnEdicion = chat.turnoEnEdicion
    val mensajes = chat.mensajes
    val faqs = conocimiento.mapNotNull { elemento ->
        val respuesta = elemento.respuestas.firstOrNull()?.texto ?: return@mapNotNull null
        PreguntaFrecuenteUi(elemento.pregunta.id, elemento.pregunta.categoria, elemento.pregunta.texto, respuesta, elemento.pregunta.palabrasClave)
    }
    fun cambiarCategoria(categoria: String) = modeloVista.categoria(categoria)
    chat.error?.let { error ->
        AlertDialog(onDismissRequest = modeloVista::cerrarError, title = { Text("No se pudo completar la operación") },
            text = { Text(error) }, confirmButton = { TextButton(onClick = modeloVista::cerrarError) { Text("Aceptar") } })
    }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Seccion.entries.forEach { destino ->
                    NavigationBarItem(
                        selected = seccion == destino,
                        onClick = { seccion = destino },
                        icon = { Text(destino.icono, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
                        label = { Text(destino.etiqueta, maxLines = 1, fontSize = 10.sp) }
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            Encabezado(seccion)
            when (seccion) {
                Seccion.INICIO -> InicioTienda(
                    totalFaqs = faqs.size,
                    consultas = historial.size,
                    alAbrirChat = { categoria -> cambiarCategoria(categoria); seccion = Seccion.CHAT }
                )
                Seccion.CHAT -> Conversacion(
                    mensajes = mensajes,
                    habilitado = chat.cargado && !chat.procesando,
                    texto = textoChat,
                    categoria = categoriaChat,
                    faqs = faqs,
                    alCambiarTexto = modeloVista::texto,
                    alCambiarCategoria = { cambiarCategoria(it) },
                    alEnviar = modeloVista::enviar,
                    turnoEnEdicion = turnoEnEdicion,
                    alEditarMensaje = modeloVista::editar,
                    alCancelarEdicion = modeloVista::cancelarEdicion,
                    alBorrarMensaje = modeloVista::borrarTurno,
                    alNuevaConversacion = modeloVista::nuevaConversacion,
                    conversaciones = conversaciones,
                    conversacionId = contextoChat.conversacionId,
                    alAbrirConversacion = modeloVista::abrirConversacion,
                    alBorrarConversacion = modeloVista::borrarConversacion
                )
                Seccion.HISTORIAL -> HistorialConsultas(historial)
                Seccion.ADMIN -> Administracion(
                    preguntas = conocimiento,
                    alGuardar = { id, categoria, pregunta, respuesta, palabrasClave ->
                        modeloVista.guardarFaq(id, categoria, pregunta, respuesta, palabrasClave)
                    },
                    alEliminar = { id -> modeloVista.eliminarFaq(id) }
                )
                Seccion.AJUSTES -> Ajustes(
                    consultas = historial.size,
                    alVaciarHistorial = modeloVista::vaciarHistorial
                )
            }
        }
    }
}

@Composable
private fun Encabezado(seccion: Seccion) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 19.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(42.dp)) {
            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                Text("T", color = Color.White, fontWeight = FontWeight.Black, fontSize = 23.sp)
            }
        }
        Column(Modifier.weight(1f).padding(start = 11.dp)) {
            Text("TECNO PUNTO", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp)
            Text(seccion.titulo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Surface(shape = CircleShape, color = Color(0xFFE5F5EF)) {
            Text("EN LÍNEA", Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = Color(0xFF17744C), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun InicioTienda(totalFaqs: Int, consultas: Int, alAbrirChat: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF101D35)),
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(22.dp)) {
                Surface(color = Color(0xFF263A5C), shape = CircleShape) {
                    Text("ASESORÍA PERSONALIZADA", Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = Color(0xFFBCE8FF), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(16.dp))
                Text("Tecnología que\nencaja contigo.", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
                Spacer(Modifier.height(8.dp))
                Text("Cuéntanos qué necesitas y encuentra el equipo ideal para tu día a día.", color = Color(0xFFCAD5E5), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { alAbrirChat("Celulares") },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF46D7BC), contentColor = Color(0xFF062B37)),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Hablar con TecnoBot  →", fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("¿En qué te ayudamos?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Elige una categoría para empezar", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)) {
            items(CATEGORIAS.take(6)) { categoria ->
                Card(
                    onClick = { alAbrirChat(categoria) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.width(150.dp)
                ) {
                    Column(Modifier.padding(15.dp)) {
                        Text(iconoCategoria(categoria), fontSize = 24.sp)
                        Spacer(Modifier.height(10.dp))
                        Text(categoria, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Ver opciones  →", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Atención a tu medida", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Indicador("$totalFaqs", "respuestas listas", Modifier.weight(1f))
            Indicador("$consultas", "consultas guardadas", Modifier.weight(1f))
        }
        Spacer(Modifier.height(18.dp))
        Text("Tu asesoría se adapta a ti", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text("Puedes pedir recomendaciones, resolver dudas de compatibilidad, consultar garantías o recibir una guía inicial de soporte.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
    }
}

@Composable
private fun Indicador(valor: String, texto: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(valor, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Conversacion(
    mensajes: List<Mensaje>,
    habilitado: Boolean,
    texto: String,
    categoria: String,
    faqs: List<PreguntaFrecuenteUi>,
    turnoEnEdicion: String?,
    alCambiarTexto: (String) -> Unit,
    alCambiarCategoria: (String) -> Unit,
    alEnviar: (String) -> Unit,
    alEditarMensaje: (Mensaje) -> Unit,
    alCancelarEdicion: () -> Unit,
    alBorrarMensaje: (String) -> Unit,
    alNuevaConversacion: () -> Unit,
    conversaciones: List<com.example.chatbotdowngrade.datos.EntidadConversacion>,
    conversacionId: String,
    alAbrirConversacion: (String) -> Unit,
    alBorrarConversacion: (String) -> Unit
) {
    val lista = androidx.compose.foundation.lazy.rememberLazyListState()
    val turnoPorBorrar = remember { mutableStateOf<String?>(null) }
    val mostrarConversaciones = remember { mutableStateOf(false) }
    val conversacionPorBorrar = remember { mutableStateOf<com.example.chatbotdowngrade.datos.EntidadConversacion?>(null) }
    LaunchedEffect(mensajes.size) {
        if (mensajes.isNotEmpty()) lista.animateScrollToItem(mensajes.lastIndex)
    }
    val preguntasSugeridas = faqs.filter { it.categoria == categoria }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Catálogo y precios de demostración · confirma disponibilidad con la tienda",
                Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(onClick = alNuevaConversacion) { Text("Nueva") }
            TextButton(onClick = { mostrarConversaciones.value = true }) { Text("Conversaciones (${conversaciones.size})") }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 5.dp, bottom = 8.dp)) {
            items(CATEGORIAS) { elemento ->
                FilterChip(selected = categoria == elemento, onClick = { alCambiarCategoria(elemento) }, label = { Text(elemento, maxLines = 1) })
            }
        }
        LazyColumn(state = lista, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
            items(mensajes) { mensaje ->
                BurbujaChat(
                    mensaje = mensaje,
                    alEditar = { alEditarMensaje(mensaje) },
                    alBorrar = { turnoPorBorrar.value = mensaje.turnoId }
                )
            }
        }
        if (preguntasSugeridas.isNotEmpty() && turnoEnEdicion == null) {
            Text("PREGUNTAS FRECUENTES", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                items(preguntasSugeridas) { elemento ->
                    OutlinedButton(onClick = { alEnviar(elemento.pregunta) }, enabled = habilitado) {
                        Text(elemento.pregunta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (turnoEnEdicion != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Editando tu mensaje", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = alCancelarEdicion) { Text("Cancelar") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            OutlinedTextField(
                value = texto,
                enabled = habilitado,
                onValueChange = alCambiarTexto,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Escribe tu mensaje") },
                shape = RoundedCornerShape(18.dp),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                singleLine = false
            )
            Button(onClick = { alEnviar(texto) }, enabled = habilitado && texto.isNotBlank(), shape = CircleShape, modifier = Modifier.size(52.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text(if (turnoEnEdicion == null) "↑" else "✓", fontSize = 25.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    turnoPorBorrar.value?.let { turnoId ->
        AlertDialog(
            onDismissRequest = { turnoPorBorrar.value = null },
            title = { Text("Borrar mensaje") },
            text = { Text("Se borrarán tu mensaje y la respuesta asociada. También se quitarán del historial.") },
            confirmButton = {
                TextButton(onClick = { alBorrarMensaje(turnoId); turnoPorBorrar.value = null }) {
                    Text("Borrar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { turnoPorBorrar.value = null }) { Text("Cancelar") } }
        )
    }
    if (mostrarConversaciones.value) {
        AlertDialog(
            onDismissRequest = { mostrarConversaciones.value = false },
            title = { Text("Conversaciones guardadas") },
            text = {
                if (conversaciones.isEmpty()) {
                    Text("Todavía no hay conversaciones guardadas.")
                } else {
                    LazyColumn {
                        items(conversaciones, key = { it.id }) { conversacion ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        mostrarConversaciones.value = false
                                        alAbrirConversacion(conversacion.id)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = (if (conversacion.id == conversacionId) "• " else "") + conversacion.titulo,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(onClick = { conversacionPorBorrar.value = conversacion }) { Text("Borrar") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { mostrarConversaciones.value = false }) { Text("Cerrar") } }
        )
    }
    conversacionPorBorrar.value?.let { conversacion ->
        AlertDialog(
            onDismissRequest = { conversacionPorBorrar.value = null },
            title = { Text("Borrar conversación") },
            text = { Text("Se borrará esta conversación y sus consultas asociadas del historial.") },
            confirmButton = {
                TextButton(onClick = {
                    alBorrarConversacion(conversacion.id)
                    conversacionPorBorrar.value = null
                    if (conversacion.id == conversacionId) mostrarConversaciones.value = false
                }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { conversacionPorBorrar.value = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun BurbujaChat(mensaje: Mensaje, alEditar: () -> Unit, alBorrar: () -> Unit) {
    if (mensaje.esUsuario) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(0.88f)
            ) {
                Text(mensaje.texto, Modifier.padding(horizontal = 14.dp, vertical = 11.dp), color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
            Row {
                TextButton(onClick = alEditar, enabled = mensaje.consultaId != null) { Text("Editar") }
                TextButton(onClick = alBorrar) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(0.88f)
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                    Text("TECNO BOT", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text(mensaje.texto, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun HistorialConsultas(historial: List<EntidadConsulta>) {
    if (historial.isEmpty()) {
        EstadoVacio("Aquí aparecerán tus conversaciones. Haz una consulta a TecnoBot para comenzar.", "Aún no hay consultas")
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Text("Tus preguntas y las recomendaciones del asesor quedan guardadas en este dispositivo.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)) {
            items(historial, key = { it.id }) { consulta ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(15.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(consulta.categoria.uppercase(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(formatearFecha(consulta.fecha), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(consulta.preguntaUsuario, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 7.dp))
                        Text(consulta.respuestaBot, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Administracion(
    preguntas: List<PreguntaConRespuestas>,
    alGuardar: (Long?, String, String, String, String) -> Unit,
    alEliminar: (Long) -> Unit
) {
    var mostrarEditor by remember { mutableStateOf(false) }
    var preguntaEditada by remember { mutableStateOf<PreguntaConRespuestas?>(null) }
    val eliminar = remember { mutableStateOf<PreguntaConRespuestas?>(null) }
    var versionEditor by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Text("Administra las respuestas que usa TecnoBot para orientar a tus clientes.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { preguntaEditada = null; versionEditor++; mostrarEditor = !mostrarEditor },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)
        ) { Text(if (mostrarEditor && preguntaEditada == null) "Cerrar formulario" else "ï¼‹  Agregar pregunta y respuesta") }
        if (mostrarEditor) {
            Spacer(Modifier.height(10.dp))
            key(versionEditor) {
                EditorFaq(
                    inicial = preguntaEditada,
                    alCancelar = { mostrarEditor = false; preguntaEditada = null },
                    alGuardar = { categoria, pregunta, respuesta, palabrasClave ->
                        alGuardar(preguntaEditada?.pregunta?.id, categoria, pregunta, respuesta, palabrasClave)
                        mostrarEditor = false
                        preguntaEditada = null
                    }
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        Text("Preguntas registradas · ${preguntas.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        if (preguntas.isEmpty()) EstadoVacio("Agrega preguntas y respuestas para que el agente pueda atender consultas.")
        preguntas.forEach { registro ->
            val respuesta = registro.respuestas.firstOrNull()?.texto.orEmpty()
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text(registro.pregunta.categoria.uppercase(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text(registro.pregunta.texto, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                    Text(respuesta, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { preguntaEditada = registro; mostrarEditor = true; versionEditor++ }) { Text("Editar") }
                        TextButton(onClick = { eliminar.value = registro }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
    eliminar.value?.let { seleccionado ->
        AlertDialog(
            onDismissRequest = { eliminar.value = null },
            title = { Text("Eliminar pregunta") },
            text = { Text("La pregunta y su respuesta se quitarán de la base de conocimiento.") },
            confirmButton = {
                TextButton(onClick = { alEliminar(seleccionado.pregunta.id); eliminar.value = null }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { eliminar.value = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun EditorFaq(
    inicial: PreguntaConRespuestas?,
    alCancelar: () -> Unit,
    alGuardar: (String, String, String, String) -> Unit
) {
    var categoria by remember { mutableStateOf(inicial?.pregunta?.categoria ?: CATEGORIAS.first()) }
    var pregunta by remember { mutableStateOf(inicial?.pregunta?.texto.orEmpty()) }
    var respuesta by remember { mutableStateOf(inicial?.respuestas?.firstOrNull()?.texto.orEmpty()) }
    var palabrasClave by remember { mutableStateOf(inicial?.pregunta?.palabrasClave.orEmpty()) }
    var menuCategorias by remember { mutableStateOf(false) }
    var intentoGuardar by remember { mutableStateOf(false) }
    val categoriaOpciones = (CATEGORIAS + categoria).distinct()
    val formularioValido = categoria.isNotBlank() && pregunta.isNotBlank() && respuesta.isNotBlank()

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(if (inicial == null) "Nueva respuesta" else "Editar respuesta", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { menuCategorias = true }, modifier = Modifier.fillMaxWidth()) { Text("Categoría: $categoria") }
            DropdownMenu(expanded = menuCategorias, onDismissRequest = { menuCategorias = false }) {
                categoriaOpciones.forEach { opcion -> DropdownMenuItem(text = { Text(opcion) }, onClick = { categoria = opcion; menuCategorias = false }) }
            }
            OutlinedTextField(
                value = pregunta, onValueChange = { pregunta = it }, label = { Text("Pregunta o intención *") },
                modifier = Modifier.fillMaxWidth(), singleLine = false, minLines = 2, maxLines = 3,
                isError = intentoGuardar && pregunta.isBlank(),
                supportingText = if (intentoGuardar && pregunta.isBlank()) ({ Text("Escribe la pregunta que podría hacer un cliente.") }) else null
            )
            OutlinedTextField(
                value = respuesta, onValueChange = { respuesta = it }, label = { Text("Respuesta del agente *") },
                modifier = Modifier.fillMaxWidth(), singleLine = false, minLines = 3, maxLines = 6,
                isError = intentoGuardar && respuesta.isBlank(),
                supportingText = if (intentoGuardar && respuesta.isBlank()) ({ Text("La respuesta no puede quedar vacía.") }) else null
            )
            OutlinedTextField(
                value = palabrasClave, onValueChange = { palabrasClave = it }, label = { Text("Palabras clave (separadas por coma)") },
                modifier = Modifier.fillMaxWidth(), singleLine = false, minLines = 1, maxLines = 2
            )
            Text("Las palabras clave mejoran la búsqueda automática de esta respuesta.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = alCancelar, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                Button(onClick = { intentoGuardar = true; if (formularioValido) alGuardar(categoria.trim(), pregunta.trim(), respuesta.trim(), palabrasClave.trim()) }, modifier = Modifier.weight(1f)) { Text("Guardar") }
            }
        }
    }
}

@Composable
private fun Ajustes(consultas: Int, alVaciarHistorial: () -> Unit) {
    val confirmarLimpieza = remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101D35)), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Text("TECNO PUNTO", color = Color(0xFF8DE8D5), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Tu tienda de tecnología", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 7.dp))
                Text("Asesoría de productos, compatibilidad y soporte inicial con TecnoBot.", color = Color(0xFFCAD5E5), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 5.dp))
            }
        }
        Spacer(Modifier.height(17.dp))
        Text("Preferencias y datos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FilaInfo("Respuestas del agente", "Guardadas en una base de datos Room")
                FilaInfo("Historial", "$consultas consultas almacenadas en este dispositivo")
                FilaInfo("Conexión", "La atención funciona sin conexión a internet")
            }
        }
        Text("Privacidad", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp))
        Text("Las preguntas y la base de conocimiento se guardan localmente en el dispositivo. Evita escribir contraseñas o datos de pago en el chat.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 5.dp))
        OutlinedButton(onClick = { confirmarLimpieza.value = true }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Borrar historial de consultas") }
        Text("El catálogo y sus precios son de demostración. Actualízalos con los productos y precios reales de la tienda.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
    }
    if (confirmarLimpieza.value) {
        AlertDialog(
            onDismissRequest = { confirmarLimpieza.value = false },
            title = { Text("Borrar historial") },
            text = { Text("Se eliminarán las consultas guardadas. Esta acción no cambia las preguntas de la tienda.") },
            confirmButton = { TextButton(onClick = { alVaciarHistorial(); confirmarLimpieza.value = false }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { confirmarLimpieza.value = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun FilaInfo(titulo: String, detalle: String) {
    Column {
        Text(titulo, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(detalle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun EstadoVacio(mensaje: String, titulo: String = "Todo listo para comenzar") {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("✦", color = MaterialTheme.colorScheme.primary, fontSize = 32.sp)
        Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        Text(mensaje, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 5.dp))
    }
}

private fun formatearFecha(fecha: Long): String = try {
    SimpleDateFormat("dd MMM · HH:mm", Locale.forLanguageTag("es-CO")).format(Date(fecha))
} catch (_: Exception) {
    ""
}
