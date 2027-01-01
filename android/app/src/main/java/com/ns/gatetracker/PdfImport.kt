package com.ns.gatetracker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Turns the pages of a PDF into pictures in the notes photo folder. Works without internet. */
object PdfImport {
    private const val MAX_PAGES = 60
    private const val WIDTH = 1400
    private const val MAX_HEIGHT = 2600

    fun name(c: Context, uri: Uri): String {
        var n = ""
        try {
            c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) n = it.getString(0) ?: ""
            }
        } catch (e: Exception) {}
        return n.ifEmpty { "Notes.pdf" }.replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "").take(80)
    }

    /** {name, pages:[{name,url}], total, cut} or {err}. */
    fun read(c: Context, uri: Uri, dir: File, progress: (String) -> Unit): JSONObject {
        val tmp = File.createTempFile("import", ".pdf", c.cacheDir)
        val made = ArrayList<File>()
        try {
            val input = c.contentResolver.openInputStream(uri) ?: return err("Could not open this file")
            input.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            val pages = JSONArray()
            val id = "pdf_" + java.lang.Long.toString(System.currentTimeMillis(), 36) + Integer.toString((0..1295).random(), 36)
            ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { pdf ->
                    val total = pdf.pageCount
                    val n = minOf(total, MAX_PAGES)
                    for (k in 0 until n) {
                        progress("Reading page " + (k + 1) + " of " + n)
                        pdf.openPage(k).use { pg ->
                            val scale = minOf(WIDTH.toFloat() / pg.width, MAX_HEIGHT.toFloat() / pg.height)
                            val bmp = Bitmap.createBitmap(maxOf(1, (pg.width * scale).toInt()), maxOf(1, (pg.height * scale).toInt()), Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val f = File(dir, id + "_" + k + ".jpg")
                            made.add(f)
                            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                            bmp.recycle()
                            pages.put(JSONObject().put("name", f.name).put("url", "file://" + f.absolutePath))
                        }
                    }
                    if (n == 0) return err("This PDF has no pages")
                    return JSONObject().put("name", name(c, uri)).put("pages", pages).put("total", total).put("cut", total > n)
                }
            }
        } catch (e: SecurityException) {
            made.forEach { it.delete() }
            return err("This PDF has a password. Remove the password first.")
        } catch (e: Throwable) {
            made.forEach { it.delete() }
            return err(if (e is OutOfMemoryError) "This PDF is too big" else "This file could not be read as a PDF")
        } finally { tmp.delete() }
    }

    private fun err(m: String) = JSONObject().put("err", m)
}
