package com.heridasapp.mobile

import androidx.compose.ui.graphics.Path
import com.heridasapp.mobile.ui.theme.*

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.util.Locale

private data class PuntoEvolucion(val fecha: String, val valor: Double)

private fun puntosComparables(
    evaluaciones: List<Evaluacion>,
    tipo: String,
    clave: String,
    maximoPermitido: Double = Double.MAX_VALUE,
): List<PuntoEvolucion> =
    evaluaciones.mapNotNull { evaluacion ->
        val metricas = when (evaluacion.tipo) {
            "clinica" -> evaluacion.metricas.optJSONObject(tipo)
            tipo -> evaluacion.metricas
            else -> null
        } ?: return@mapNotNull null

        // Solo incluye fotos con una decisión de comparabilidad registrada.
        if (metricas.opt("no_comparable") != false) return@mapNotNull null

        val valor = metricas.optDouble(clave, Double.NaN)
        if (!valor.isFinite() || valor !in 0.0..maximoPermitido) {
            return@mapNotNull null
        }

        PuntoEvolucion(evaluacion.fecha, valor)
    }.sortedBy { it.fecha }

private fun formatearValor(valor: Double): String =
    String.format(Locale.forLanguageTag("es-CO"), "%.2f", valor)

@Composable
internal fun PantallaSeguimiento(
    ubicacion: String,
    evaluaciones: List<Evaluacion>,
    onVolver: () -> Unit,
) {
    val area = remember(evaluaciones) {
        puntosComparables(evaluaciones, "rgb", "area_cm2")
    }
    val rojo = remember(evaluaciones) {
        puntosComparables(evaluaciones, "uv", "porcentaje_rojo", 100.0)
    }
    val cian = remember(evaluaciones) {
        puntosComparables(evaluaciones, "uv", "porcentaje_cian", 100.0)
    }

    BackHandler(onBack = onVolver)

    Scaffold(topBar = { CabeceraMarca() }) { espacio ->
        Column(
            modifier = Modifier.fillMaxSize().padding(espacio)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Volver("Historial", onVolver)
            Text("Evolución de la herida", style = MaterialTheme.typography.headlineMedium)
            Insignia(ubicacion)
            Text(
                "Cada punto representa una evaluación comparable.",
                color = Pizarra,
            )

            GraficaEvolucion(
                "Área RGB", "cm²", area, MaterialTheme.colorScheme.primary
            )
            GraficaEvolucion("Cobertura roja", "%", rojo, Color(0xFFB3261E), 100.0)
            GraficaEvolucion("Cobertura cian", "%", cian, Color(0xFF006B75), 100.0)
            AvisoExperimental()
        }
    }
}

@Composable
private fun GraficaEvolucion(
    titulo: String,
    unidad: String,
    puntos: List<PuntoEvolucion>,
    color: Color,
    escalaFija: Double? = null,
) {
    PanelClinico {
        Text(titulo, style = MaterialTheme.typography.titleMedium)

        if (puntos.isEmpty()) {
            Text("Todavía no hay mediciones comparables para esta gráfica.")
            return@PanelClinico
        }

        val maximo = escalaFija ?: puntos.maxOf { it.valor }.coerceAtLeast(1.0)
        val colorEjes = MaterialTheme.colorScheme.outline

        Text("Escala de 0 a ${formatearValor(maximo)} $unidad",
            color = Pizarra, style = MaterialTheme.typography.bodySmall)

        Canvas(modifier = Modifier.fillMaxWidth().height(142.dp)) {
            val margen = 8.dp.toPx()
            val ancho = size.width - 2 * margen
            val alto = size.height - 2 * margen
            val base = margen + alto

            drawLine(colorEjes, Offset(margen, margen), Offset(margen, base))
            drawLine(colorEjes, Offset(margen, base), Offset(margen + ancho, base))
            for (division in 1..4) {
                val y = base - alto * division / 4f
                drawLine(Linea, Offset(margen, y), Offset(margen + ancho, y))
            }

            val posiciones = puntos.mapIndexed { indice, punto ->
                val proporcion = if (puntos.size == 1) 0.5f
                else indice.toFloat() / (puntos.size - 1)
                Offset(
                    x = margen + ancho * proporcion,
                    y = base - alto * (punto.valor / maximo).toFloat(),
                )
            }

            if (posiciones.size > 1) {
                val relleno = Path().apply {
                    moveTo(posiciones.first().x, base)
                    posiciones.forEach { lineTo(it.x, it.y) }
                    lineTo(posiciones.last().x, base)
                    close()
                }
                drawPath(relleno, color.copy(alpha = 0.12f))
            }
            posiciones.zipWithNext().forEach { (inicio, fin) ->
                drawLine(color, inicio, fin, strokeWidth = 2.dp.toPx())
            }
            posiciones.forEach { posicion ->
                drawCircle(color, radius = 4.dp.toPx(), center = posicion)
            }
        }

        puntos.forEach { punto ->
            Text(
                "${mostrarFechaColombia(punto.fecha)} — " +
                        "${formatearValor(punto.valor)} $unidad",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (puntos.size == 1) {
            Text("Se necesitan dos evaluaciones comparables para ver una tendencia.")
        }
    }
}
