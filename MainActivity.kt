package com.memorablephotos.app

import androidx.activity.ComponentActivity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min

class MainActivity : ComponentActivity() {
    private lateinit var root: LinearLayout
    private lateinit var preview: ImageView
    private lateinit var status: TextView
    private var original: Bitmap? = null
    private var edited: Bitmap? = null
    private var pdfPage: Bitmap? = null
    private var pdfMode = false
    private var drawingMode = false
    private val strokes = mutableListOf<Pair<Float, Float>>()

    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { openImage(it) }
    }
    private val pdfPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { openPdf(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 18, 18, 18)
            setBackgroundColor(Color.rgb(247, 246, 252))
        }
        val header = TextView(this).apply {
            text = "Memorable Photos"
            textSize = 25f
            setTextColor(Color.rgb(37, 32, 67))
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        root.addView(header)
        root.addView(TextView(this).apply {
            text = "Your Photos, Your Memories"
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, 2, 0, 14)
        })
        val pickRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pickRow.addView(makeButton("Open Photo") { imagePicker.launch("image/*") }, weighted())
        pickRow.addView(makeButton("Open PDF") { pdfPicker.launch(arrayOf("application/pdf")) }, weighted())
        root.addView(pickRow)

        preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.WHITE)
            minimumHeight = 260
        }
        root.addView(preview, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = 14; bottomMargin = 12
        })
        status = TextView(this).apply {
            text = "Choose a photo or PDF to begin."
            textSize = 12f
            setTextColor(Color.DKGRAY)
        }
        root.addView(status)

        val scroll = ScrollView(this)
        val tools = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tools.addView(section("PHOTO TOOLS"))
        addToolRow(tools, listOf(
            "Crop" to { cropCenter() }, "Rotate" to { rotatePhoto() },
            "B&W" to { grayscale() }, "Warm" to { warmFilter() }
        ))
        addToolRow(tools, listOf(
            "Bright +" to { adjustBrightness(22) }, "Bright -" to { adjustBrightness(-22) },
            "Contrast" to { contrast() }, "Reset" to { resetPhoto() }
        ))
        addToolRow(tools, listOf(
            "Add Text" to { addText() }, "Draw" to { toggleDraw() },
            "Clear Draw" to { clearDraw() }, "Save Photo" to { savePhoto() }
        ))
        tools.addView(section("PDF TOOLS"))
        addToolRow(tools, listOf(
            "PDF Text" to { addPdfText() }, "PDF Draw" to { toggleDraw() },
            "Save PDF" to { savePdf() }
        ))
        scroll.addView(tools)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 220))
        setContentView(root)
    }

    private fun weighted() = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = 6 }
    private fun section(s: String) = TextView(this).apply {
        text = s; textSize = 12f; setTextColor(Color.rgb(115, 87, 246))
        typeface = Typeface.DEFAULT_BOLD; setPadding(0, 14, 0, 6)
    }
    private fun makeButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 11f; isAllCaps = false
        setTextColor(Color.WHITE); backgroundTintList =
            android.content.res.ColorStateList.valueOf(Color.rgb(115, 87, 246))
        setOnClickListener { action() }
    }
    private fun addToolRow(parent: LinearLayout, items: List<Pair<String, () -> Unit>>) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEach { (label, action) -> row.addView(makeButton(label, action), weighted()) }
        parent.addView(row)
    }
    private fun openImage(uri: Uri) {
        try {
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            if (bmp != null) {
                original = bmp.copy(Bitmap.Config.ARGB_8888, true)
                edited = bmp.copy(Bitmap.Config.ARGB_8888, true)
                pdfMode = false; pdfPage = null; strokes.clear()
                preview.setImageBitmap(edited)
                status.text = "Photo ready. Choose an editing tool."
            }
        } catch (e: Exception) { message("Could not open this image.") }
    }
    private fun openPdf(uri: Uri) {
        try {
            val pfd = contentResolver.openFileDescriptor(uri, "r") ?: return
            val renderer = PdfRenderer(pfd)
            if (renderer.pageCount == 0) { renderer.close(); pfd.close(); return }
            val page = renderer.openPage(0)
            val scale = min(1600f / page.width, 1600f / page.height).coerceAtLeast(1f)
            val bmp = Bitmap.createBitmap((page.width * scale).toInt(), (page.height * scale).toInt(), Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close(); renderer.close(); pfd.close()
            pdfPage = bmp; pdfMode = true; edited = null; original = null; strokes.clear()
            preview.setImageBitmap(bmp)
            status.text = "PDF opened (page 1 preview). Add notes or drawings, then Save PDF."
        } catch (e: Exception) { message("Could not open this PDF.") }
    }
    private fun requirePhoto(): Bitmap? {
        if (pdfMode) { message("This is a PDF. Use the PDF tools below."); return null }
        return edited ?: run { message("Open a photo first."); null }
    }
    private fun showPhoto(b: Bitmap) { edited = b; preview.setImageBitmap(b); status.text = "Photo edited. Save when ready." }
    private fun cropCenter() {
        val b = requirePhoto() ?: return
        val w = (b.width * .82f).toInt().coerceAtLeast(1); val h = (b.height * .82f).toInt().coerceAtLeast(1)
        showPhoto(Bitmap.createBitmap(b, (b.width-w)/2, (b.height-h)/2, w, h))
    }
    private fun rotatePhoto() {
        val b = requirePhoto() ?: return
        val m = Matrix().apply { postRotate(90f) }
        showPhoto(Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true))
    }
    private fun grayscale() {
        val b = requirePhoto() ?: return
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); val p = Paint()
        p.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        c.drawBitmap(b, 0f, 0f, p); showPhoto(out)
    }
    private fun warmFilter() {
        val b = requirePhoto() ?: return
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val p = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            1.08f,0f,0f,0f,10f, 0f,1.02f,0f,0f,3f, 0f,0f,.92f,0f,-5f, 0f,0f,0f,1f,0f
        ))) }
        Canvas(out).drawBitmap(b, 0f, 0f, p); showPhoto(out)
    }
    private fun adjustBrightness(delta: Int) {
        val b = requirePhoto() ?: return
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val p = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
            set(floatArrayOf(1f,0f,0f,0f,delta.toFloat(), 0f,1f,0f,0f,delta.toFloat(),
                0f,0f,1f,0f,delta.toFloat(), 0f,0f,0f,1f,0f))
        }) }
        Canvas(out).drawBitmap(b, 0f, 0f, p); showPhoto(out)
    }
    private fun contrast() {
        val b = requirePhoto() ?: return
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val p = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
            val s = 1.25f; val t = 128f * (1f-s)
            set(floatArrayOf(s,0f,0f,0f,t, 0f,s,0f,0f,t, 0f,0f,s,0f,t, 0f,0f,0f,1f,0f))
        }) }
        Canvas(out).drawBitmap(b, 0f, 0f, p); showPhoto(out)
    }
    private fun resetPhoto() { original?.let { showPhoto(it.copy(Bitmap.Config.ARGB_8888, true)) } }
    private fun addText() {
        val b = requirePhoto() ?: return
        val input = EditText(this).apply { hint = "Write your text" }
        AlertDialog.Builder(this).setTitle("Add text").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Add") { _, _ ->
                val text = input.text.toString()
                if (text.isNotBlank()) {
                    val out = b.copy(Bitmap.Config.ARGB_8888, true)
                    Canvas(out).drawText(text, 30f, (out.height * .85f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE; textSize = max(28f, out.width / 18f); setShadowLayer(4f, 2f, 2f, Color.BLACK)
                    })
                    showPhoto(out)
                }
            }.show()
    }
    private fun toggleDraw() {
        drawingMode = !drawingMode
        status.text = if (drawingMode) "Draw mode ON: touch and drag on the preview." else "Draw mode OFF."
        if (drawingMode) {
            preview.setOnTouchListener { _, event ->
                if (event.action == android.view.MotionEvent.ACTION_UP) {
                    val b = if (pdfMode) pdfPage else edited
                    if (b != null) {
                        val out = b.copy(Bitmap.Config.ARGB_8888, true)
                        val x = event.x / preview.width * out.width
                        val y = event.y / preview.height * out.height
                        Canvas(out).drawCircle(x, y, max(5f, out.width / 100f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.RED; style = Paint.Style.STROKE; strokeWidth = max(4f, out.width/250f) })
                        if (pdfMode) { pdfPage = out; preview.setImageBitmap(out) } else showPhoto(out)
                    }
                }
                true
            }
        } else preview.setOnTouchListener(null)
    }
    private fun clearDraw() { strokes.clear(); status.text = "Use Reset to restore the original photo." }
    private fun addPdfText() {
        if (!pdfMode || pdfPage == null) { message("Open a PDF first."); return }
        val input = EditText(this).apply { hint = "Note to add on page 1" }
        AlertDialog.Builder(this).setTitle("Add PDF note").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Add") { _, _ ->
                val out = pdfPage!!.copy(Bitmap.Config.ARGB_8888, true)
                Canvas(out).drawText(input.text.toString(), 35f, out.height * .85f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.RED; textSize = max(24f, out.width/35f); typeface = Typeface.DEFAULT_BOLD })
                pdfPage = out; preview.setImageBitmap(out)
            }.show()
    }
    private fun savePhoto() {
        val b = requirePhoto() ?: return
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Memorable_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MemorablePhotos")
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri != null) {
            contentResolver.openOutputStream(uri)?.use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            message("Photo saved in Pictures/MemorablePhotos.")
        } else message("Could not save photo.")
    }
    private fun savePdf() {
        val b = pdfPage
        if (!pdfMode || b == null) { message("Open a PDF first."); return }
        val doc = PdfDocument()
        val info = PdfDocument.PageInfo.Builder(b.width, b.height, 1).create()
        val page = doc.startPage(info); page.canvas.drawBitmap(b, 0f, 0f, null); doc.finishPage(page)
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "Memorable_${System.currentTimeMillis()}.pdf")
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download")
        }
        try {
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) contentResolver.openOutputStream(uri)?.use { doc.writeTo(it) }
            message("Edited first-page PDF saved in Downloads. Original multi-page structure is not retained in this starter version.")
        } catch (e: Exception) { message("Could not save PDF.") }
        finally { doc.close() }
    }
    private fun message(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
