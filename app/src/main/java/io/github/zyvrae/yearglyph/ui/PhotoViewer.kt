package io.github.zyvrae.yearglyph.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun PhotoViewer(id: String, canReplace: Boolean, onReplace: () -> Unit, onRemove: () -> Unit, onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PhotoViewerContent(id, canReplace, onReplace, onRemove, onClose)
    }
}

@Composable
fun PhotoViewerContent(id: String, canReplace: Boolean, onReplace: () -> Unit, onRemove: () -> Unit, onClose: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Black).safeDrawingPadding()) {
        PillButton("Close", onClose, filled = false)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (val picture = picture(id, 1600)) {
                is Picture.Ready -> Image(picture.bitmap.asImageBitmap(), "Photo", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                Picture.Missing -> BasicText("This photo is not on this phone. Import a backup to bring it back.", Modifier.padding(32.dp), style = Type.quiet)
                Picture.Loading -> Unit
            }
        }
        if (asking) BasicText(
            "Remove this photo from yearglyph?", Modifier.padding(start = 22.dp, end = 22.dp, top = 12.dp), style = Type.label,
        )
        Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.SpaceBetween) {
            if (asking) {
                PillButton("Keep", { asking = false }, filled = false)
                PillButton("Remove", onRemove)
            } else {
                PillButton("Remove", { asking = true }, filled = false)
                PillButton("Replace", onReplace, enabled = canReplace)
            }
        }
    }
}
