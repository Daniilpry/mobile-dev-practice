package ua.kpi.substation.pw06.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import ua.kpi.substation.pw06.logic.AttachmentLogic
import java.io.File

/** Завантаження зображень зі стисненням під потрібний розмір (економія пам'яті — «базова оптимізація»). */
object BitmapLoader {
    /** Двофазне декодування: спочатку лише розміри (inJustDecodeBounds), потім із inSampleSize. */
    fun decodeSampled(file: File, reqW: Int, reqH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = AttachmentLogic.inSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH)
        }
        return BitmapFactory.decodeFile(file.path, opts)
    }

    /** Рендер першої сторінки PDF у Bitmap (PdfRenderer) для попереднього перегляду всередині застосунку. */
    fun renderPdfFirstPage(file: File, width: Int): Bitmap? = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                if (r.pageCount == 0) null else r.openPage(0).use { page ->
                    val h = width * page.height / page.width
                    Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888).also { bmp ->
                        bmp.eraseColor(Color.WHITE)   // сторінка PDF прозора — підкладаємо білий фон
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }
    } catch (e: Exception) { null }
}
