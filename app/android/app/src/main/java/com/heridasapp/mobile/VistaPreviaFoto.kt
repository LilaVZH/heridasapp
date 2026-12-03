package com.heridasapp.mobile

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

private fun leerMiniatura(archivos: ContentResolver, uri: Uri): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val origen = ImageDecoder.createSource(archivos, uri)
        return ImageDecoder.decodeBitmap(origen) { decoder, info, _ ->
            val ladoMayor = maxOf(info.size.width, info.size.height)
            val muestra = ceil(ladoMayor / 1024.0).toInt().coerceAtLeast(1)
            decoder.setTargetSampleSize(muestra)
        }
    }

    val dimensiones = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    archivos.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, dimensiones)
    }

    var muestra = 1
    val ladoMayor = maxOf(dimensiones.outWidth, dimensiones.outHeight)
    while (ladoMayor / muestra > 1024) muestra *= 2

    val opciones = BitmapFactory.Options().apply { inSampleSize = muestra }
    return archivos.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, opciones)
    }
}

@Composable
internal fun VistaPreviaFoto(uri: Uri, etiqueta: String) {
    val archivos = LocalContext.current.contentResolver
    var imagen by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var fallo by remember(uri) { mutableStateOf(false) }

    LaunchedEffect(uri) {
        try {
            imagen = withContext(Dispatchers.IO) { leerMiniatura(archivos, uri) }
            fallo = imagen == null
        } catch (_: IOException) {
            fallo = true
        } catch (_: SecurityException) {
            fallo = true
        }
    }

    val miniatura = imagen
    when {
        miniatura != null -> Image(
            bitmap = miniatura.asImageBitmap(),
            contentDescription = "Vista previa de la foto $etiqueta",
            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
            contentScale = ContentScale.Fit,
        )
        fallo -> Text(
            "No se pudo mostrar la foto $etiqueta. Puedes elegirla otra vez o repetirla.",
            color = MaterialTheme.colorScheme.error,
        )
        else -> Text("Cargando vista previa…")
    }
}