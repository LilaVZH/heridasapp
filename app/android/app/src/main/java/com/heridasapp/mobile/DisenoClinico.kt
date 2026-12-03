package com.heridasapp.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.heridasapp.mobile.ui.theme.*

internal enum class Simbolo { Persona, Hospital, Herida, Camara, Foto, Calendario, Grafica, Flecha, Mas, Buscar, Candado, Historial, Inicio }

@Composable
internal fun Icono(simbolo: Simbolo, color: Color = Azul, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            fun linea(x: Float, y: Float, a: Float, b: Float) =
                drawLine(color, Offset(x, y), Offset(a, b), 1.75f, StrokeCap.Round)
            fun caja(x: Float, y: Float, w: Float, h: Float, r: Float = 2f) =
                drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r), style = Stroke(1.65f))
            fun circulo(x: Float, y: Float, r: Float) =
                drawCircle(color, r, Offset(x, y), style = Stroke(1.65f))
            when (simbolo) {
                Simbolo.Persona -> {
                    circulo(12f, 7f, 3.2f)
                    drawArc(color, 180f, 180f, false, Offset(4.5f, 13f), Size(15f, 12f), style = Stroke(1.75f, cap = StrokeCap.Round))
                }
                Simbolo.Hospital -> {
                    caja(5f, 4f, 14f, 16f)
                    linea(9f, 10f, 15f, 10f); linea(12f, 7f, 12f, 13f)
                    linea(10f, 20f, 10f, 16f); linea(14f, 20f, 14f, 16f)
                }
                Simbolo.Herida -> rotate(-42f, Offset(12f, 12f)) {
                    caja(3f, 8f, 18f, 8f, 3f)
                    linea(9f, 8f, 9f, 16f); linea(15f, 8f, 15f, 16f)
                    drawCircle(color, 1f, Offset(12f, 12f))
                }
                Simbolo.Camara -> {
                    caja(3f, 7f, 18f, 13f); circulo(12f, 13f, 3.2f)
                    linea(8f, 4.5f, 16f, 4.5f)
                }
                Simbolo.Foto -> {
                    caja(3f, 4f, 18f, 16f); circulo(15.8f, 9f, 1.5f)
                    linea(5f, 17f, 10f, 12f); linea(10f, 12f, 15f, 17f)
                }
                Simbolo.Calendario -> {
                    caja(4f, 5f, 16f, 15f); linea(4f, 10f, 20f, 10f)
                    linea(8f, 3f, 8f, 7f); linea(16f, 3f, 16f, 7f)
                }
                Simbolo.Grafica -> {
                    linea(4f, 4f, 4f, 20f); linea(4f, 20f, 21f, 20f)
                    linea(7f, 15f, 11f, 10f); linea(11f, 10f, 15f, 13f); linea(15f, 13f, 20f, 6f)
                }
                Simbolo.Flecha -> { linea(9f, 6f, 15f, 12f); linea(15f, 12f, 9f, 18f) }
                Simbolo.Mas -> { linea(5f, 12f, 19f, 12f); linea(12f, 5f, 12f, 19f) }
                Simbolo.Buscar -> { circulo(10f, 10f, 5.6f); linea(14f, 14f, 20f, 20f) }
                Simbolo.Candado -> {
                    caja(5f, 10f, 14f, 10f)
                    drawArc(color, 180f, 180f, false, Offset(8f, 3f), Size(8f, 10f), style = Stroke(1.65f))
                    linea(8f, 8f, 8f, 10f); linea(16f, 8f, 16f, 10f)
                    drawCircle(color, 1.2f, Offset(12f, 15f))
                }
                Simbolo.Historial -> {
                    caja(5f, 3f, 14f, 18f); linea(8f, 8f, 16f, 8f)
                    linea(8f, 12f, 16f, 12f); linea(8f, 16f, 14f, 16f)
                }
                Simbolo.Inicio -> {
                    linea(3f, 11f, 12f, 4f); linea(12f, 4f, 21f, 11f)
                    caja(6f, 10f, 12f, 10f, 1f)
                }
            }
        }
    }
}

@Composable
internal fun MarcaHeridas(grande: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(color = Rosa, shape = RoundedCornerShape(if (grande) 18.dp else 12.dp)) {
            Canvas(Modifier.size(if (grande) 56.dp else 40.dp)) {
                val u = size.width / 48f
                scale(u, u, pivot = Offset.Zero) {
                    rotate(45f, Offset(24f, 24f)) {
                        drawRoundRect(Color(0xFFE77986), Offset(8f, 18f), Size(32f, 12f), CornerRadius(5f))
                    }
                    rotate(-45f, Offset(24f, 24f)) {
                        drawRoundRect(Coral, Offset(7f, 18f), Size(34f, 12f), CornerRadius(5f))
                        for (x in listOf(13f, 20f, 27f, 34f)) {
                            drawCircle(Color.White, 1.25f, Offset(x, 22f))
                            drawCircle(Color.White, 1.25f, Offset(x, 26f))
                        }
                    }
                }
            }
        }
        Column {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Tinta)) { append("Heridas") }
                    withStyle(SpanStyle(color = Coral)) { append("App") }
                },
                style = if (grande) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
            )
            if (grande) Text("Cuidado que avanza", color = Pizarra, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun CabeceraMarca(accion: @Composable () -> Unit = {}) {
    Surface(color = Color.White, tonalElevation = 0.dp) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            MarcaHeridas()
            accion()
        }
    }
}

@Composable
internal fun Volver(texto: String, onVolver: () -> Unit) {
    TextButton(onClick = onVolver) {
        Text("‹", modifier = Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleLarge)
        Text(texto)
    }
}

@Composable
internal fun Insignia(texto: String, fondo: Color = AzulClaro, color: Color = Azul) {
    Surface(color = fondo, shape = RoundedCornerShape(20.dp)) {
        Text(texto, Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
internal fun Azulejo(simbolo: Simbolo, fondo: Color = AzulClaro, color: Color = Azul) {
    Surface(color = fondo, shape = RoundedCornerShape(13.dp)) {
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { Icono(simbolo, color) }
    }
}

@Composable
internal fun PanelClinico(
    modifier: Modifier = Modifier,
    fondo: Color = Color.White,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = fondo,
        border = androidx.compose.foundation.BorderStroke(1.dp, Linea),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = contenido)
    }
}

@Composable
internal fun FilaClinica(
    titulo: String,
    subtitulo: String,
    simbolo: Simbolo,
    onClick: () -> Unit,
    fondoIcono: Color = AzulClaro,
    colorIcono: Color = Azul,
    inferior: @Composable ColumnScope.() -> Unit = {},
) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(),
        colors = androidx.compose.material3.CardDefaults.outlinedCardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, Linea)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Azulejo(simbolo, fondoIcono, colorIcono)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(titulo, style = MaterialTheme.typography.titleMedium)
                if (subtitulo.isNotBlank()) Text(subtitulo, color = Pizarra,
                    style = MaterialTheme.typography.bodySmall)
                inferior()
            }
            Icono(Simbolo.Flecha, Pizarra, Modifier.size(16.dp))
        }
    }
}

@Composable
internal fun AvisoExperimental() {
    PanelClinico(fondo = Color(0xFFFFF5D9)) {
        Text("Indicador experimental, no diagnóstico",
            color = Color(0xFF6E4811), style = MaterialTheme.typography.titleSmall)
    }
}
