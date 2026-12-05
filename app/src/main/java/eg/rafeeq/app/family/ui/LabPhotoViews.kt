package eg.rafeeq.app.family.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import eg.rafeeq.app.family.LabPhoto

/** The system photo picker. No app permission is involved: it hands back one image, which becomes a data URL. */
@Composable
fun rememberLabPhotoPicker(onPicked: (String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) runCatching { LabPhoto.dataUrl(ctx, uri) }.getOrNull()?.let(onPicked)
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** A stored data URL decoded once per record; null when the bytes are not a readable image. */
@Composable
fun rememberLabPhotoBitmap(dataUrl: String): ImageBitmap? = remember(dataUrl) {
    val comma = dataUrl.indexOf(',')
    if (comma < 0) return@remember null
    runCatching {
        val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}

/** The row thumbnail legacy draws at h-12 w-12 with a rounded border, tappable to open the report photo. */
@Composable
fun LabPhotoThumb(dataUrl: String, line: Color, surface: Color, size: Int = 48, onClick: () -> Unit) {
    val bmp = rememberLabPhotoBitmap(dataUrl) ?: return
    Image(
        bitmap = bmp,
        contentDescription = "صورة التقرير",
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(surface)
            .border(1.dp, line, RoundedCornerShape(12.dp)).clickable(onClick = onClick)
    )
}

/** The report photo at full size, which is what legacy's link to the data URL shows. */
@Composable
fun LabPhotoDialog(dataUrl: String, onClose: () -> Unit) {
    val bmp = rememberLabPhotoBitmap(dataUrl) ?: return
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF0B1517)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(bitmap = bmp, contentDescription = "صورة التقرير", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth())
            Text(
                "إغلاق",
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClose).padding(horizontal = 16.dp, vertical = 8.dp),
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE2E8F0)
            )
        }
    }
}
