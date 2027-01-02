package io.github.zyvrae.yearglyph

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Draws the launcher icon at 48 dp the three ways a phone may show it: circle, squircle, themed. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "xxhdpi")
class LogoTest {
    @Test fun icon() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val icon = context.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable
        val side = 144
        val sheet = Bitmap.createBitmap(side * 3 + 160, side + 80, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(0xFF5F6B7A.toInt()) }
        repeat(3) { i ->
            canvas.save()
            canvas.translate(40f + i * (side + 40), 40f)
            val box = RectF(0f, 0f, side.toFloat(), side.toFloat())
            canvas.clipPath(Path().apply { if (i == 1) addRoundRect(box, 46f, 46f, Path.Direction.CW) else addOval(box, Path.Direction.CW) })
            // The outer sixth of each layer is for the launcher's own effects.
            val out = side / 4
            canvas.drawColor(if (i == 2) 0xFFD7E3FF.toInt() else Color.BLACK)
            val layer = if (i == 2) icon.monochrome!!.mutate().apply { setTint(0xFF1F3A6E.toInt()) } else icon.foreground
            layer.setBounds(-out, -out, side + out, side + out)
            layer.draw(canvas)
            canvas.restore()
        }
        File("screenshots/logo.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The logo as the README shows it: a rounded square on a clear ground. */
    @Test fun readme() {
        val icon = ApplicationProvider.getApplicationContext<Context>().getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable
        val side = 480
        val picture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, side.toFloat(), side.toFloat()), 120f, 120f, Path.Direction.CW) })
        canvas.drawColor(Color.BLACK)
        icon.foreground.setBounds(-side / 4, -side / 4, side + side / 4, side + side / 4)
        icon.foreground.draw(canvas)
        File("screenshots/readme-logo.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
