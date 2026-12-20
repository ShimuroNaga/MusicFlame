package com.music.musicflame.wrapped

import com.music.musicflame.R
import androidx.compose.ui.res.stringResource
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Cada página del pager es Compose (no un View suelto), así que View.drawToBitmap() capturaría el
 * pager entero. El equivalente correcto es GraphicsLayer: graba SOLO el contenido de la página
 * (sin el botón "Guardar") y lo guarda con MediaStore en Pictures/MusicFlame.
 */
@Composable
fun ExportablePage(fileName: String, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.wr_saved)
    val failedMsg = stringResource(R.string.wr_save_failed)

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            }
        ) { content() }

        Surface(
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp).height(34.dp)
                .clickable {
                    scope.launch {
                        val bmp = layer.toImageBitmap().asAndroidBitmap()
                        val ok = saveToGallery(context, bmp, fileName)
                        Toast.makeText(context, if (ok) savedMsg else failedMsg, Toast.LENGTH_SHORT).show()
                    }
                },
            shape = RoundedCornerShape(50), color = wText.copy(alpha = 0.14f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.wr_save), color = wText, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

private suspend fun saveToGallery(context: Context, bitmap: Bitmap, name: String): Boolean =
    withContext(Dispatchers.IO) {
        // Android 10+ (MediaStore sin permisos). En 9 o menos haría falta WRITE_EXTERNAL_STORAGE.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext false
        com.music.musicflame.data.runLogged {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MusicFlame")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runLogged false
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.getOrDefault(false)
    }
