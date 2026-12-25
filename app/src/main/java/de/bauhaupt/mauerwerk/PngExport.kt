package de.bauhaupt.mauerwerk

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Wand-Skizze als PNG (Phase 3), mit denselben Farben und Beschriftungen
 * wie die exportierte SVG (SvgExport) und die App-Skizze (WandSkizzeView):
 * halbsteiniger Verband, Masslinie mit Masshilfslinien links,
 * Schichtnummern rechts, Masszahlen nur als Wert + cm.
 * Bewusst per Hand mit Android-Canvas gezeichnet (kein SVG-Rasterizer
 * als neue Abhaengigkeit). Schematisch, nicht massstaeblich.
 */
object PngExport {

    fun generiere(eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis): ByteArray {
        require(ergebnis.schichten.isNotEmpty())
        var kumuliert = 0.0
        val zeilen = ergebnis.schichten.map { schicht ->
            kumuliert += schicht.steinhoeheMm + schicht.fugendickeMm
            schicht to kumuliert
        }.asReversed()
        val obereFuge = if (eingabe.hoehenart == Hoehenart.OEFFNUNG) ergebnis.obereFugeMm else 0
        val gesamthoehe = kumuliert + obereFuge
        require(gesamthoehe.isFinite() && gesamthoehe > 0)

        val width = 1200
        val cardX = 48f
        val cardY = 168f
        val cardW = 1104f
        val wallX = 290f
        val wallW = 630f
        val dimX = 190f
        val labelX = wallX + wallW + 20f
        val brickW = wallW / 3f
        val obereH = if (eingabe.hoehenart == Hoehenart.OEFFNUNG) 48f else 0f
        val steinH = 76f
        val lagerH = 12f
        val wallY = cardY + 64f
        val groundY = wallY + obereH + zeilen.size * (steinH + lagerH)
        val cardH = groundY - cardY + 56f + 64f
        val legendY = cardY + cardH + 96f
        val height = (legendY + 140f).toInt()

        fun cm(mm: Double, stellen: Int = 1) = String.format(Locale.GERMANY, "%.${stellen}f cm", mm / 10.0)
        fun farbe(hex: String): Int = android.graphics.Color.parseColor(hex)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val fuellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val konturPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = farbe("#444f58")
        }
        val massPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = farbe("#444f58")
        }
        val hilfsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = farbe("#8a9199")
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = farbe("#17212a") }
        val fettPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            color = farbe("#17212a")
        }

        canvas.drawColor(farbe("#ffffff"))
        fettPaint.color = farbe("#8b5c00")
        fettPaint.textSize = 36f
        canvas.drawText("Wand-Querschnitt", 64f, 64f, fettPaint)
        textPaint.textSize = 24f
        fettPaint.color = farbe("#17212a")
        canvas.drawText("Gesamth\u00f6he: ${cm(gesamthoehe)}", 64f, 108f, textPaint)

        fuellPaint.color = farbe("#f4f6f8")
        canvas.drawRoundRect(RectF(cardX, cardY, cardX + cardW, cardY + cardH), 24f, 24f, fuellPaint)

        var y = wallY
        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
            fuellPaint.color = farbe("#376748")
            canvas.drawRect(RectF(wallX, y, wallX + wallW, y + obereH), fuellPaint)
            canvas.drawRect(RectF(wallX, y, wallX + wallW, y + obereH), konturPaint)
            fettPaint.color = farbe("#ffffff")
            fettPaint.textSize = 22f
            fettPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("Obere Fuge", wallX + 16f, y + 32f, fettPaint)
            fettPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(cm(obereFuge.toDouble(), 2), wallX + wallW - 16f, y + 32f, fettPaint)
            fettPaint.textAlign = Paint.Align.LEFT
            fettPaint.color = farbe("#17212a")
            y += obereH
        }

        // Masslinie links mit Masshilfslinien zu OK jeder Schicht
        canvas.drawLine(dimX, wallY, dimX, groundY, massPaint)
        fun massZuLinie(yy: Float, wertMm: Double, segmentHoehe: Float) {
            canvas.drawLine(dimX - 12f, yy, dimX + 12f, yy, massPaint)
            canvas.drawLine(dimX + 16f, yy, wallX - 10f, yy, hilfsPaint)
            textPaint.textSize = 22f
            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.color = farbe("#444f58")
            canvas.drawText(cm(wertMm), dimX - 20f, yy + segmentHoehe / 2f + 8f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = farbe("#17212a")
        }
        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) massZuLinie(wallY, gesamthoehe, obereH)

        zeilen.forEach { (schicht, kumHoehe) ->
            massZuLinie(y, kumHoehe, steinH + lagerH)
            val fuellung = if (schicht.geschnitten) "#ffc66d" else "#c6cdd3"
            fuellPaint.color = farbe(fuellung)
            canvas.drawRect(RectF(wallX, y, wallX + wallW, y + steinH), fuellPaint)
            canvas.drawRect(RectF(wallX, y, wallX + wallW, y + steinH), konturPaint)
            val grenzen = if (schicht.nummer % 2 == 0) listOf(0.5f, 1.5f, 2.5f) else listOf(1f, 2f)
            grenzen.forEach { anteil ->
                val gx = wallX + brickW * anteil
                canvas.drawLine(gx, y, gx, y + steinH, konturPaint)
            }
            val nummer = String.format(Locale.ROOT, "%02d", schicht.nummer)
            textPaint.textSize = 24f
            textPaint.color = farbe("#17212a")
            canvas.drawText("${schicht.nummer}. Schicht", labelX, y + 40f, textPaint)
            if (schicht.geschnitten) {
                textPaint.textSize = 20f
                textPaint.color = farbe("#8b5c00")
                canvas.drawText("(Geschnitten)", labelX, y + 68f, textPaint)
                textPaint.color = farbe("#17212a")
            }
            y += steinH
            fuellPaint.color = farbe("#8b5c00")
            canvas.drawRect(RectF(wallX, y, wallX + wallW, y + lagerH), fuellPaint)
            canvas.drawRect(RectF(wallX, y, wallX + wallW, y + lagerH), konturPaint)
            y += lagerH
        }
        massZuLinie(groundY, 0.0, 56f)

        fuellPaint.color = farbe("#17212a")
        canvas.drawRect(RectF(wallX - 40f, groundY, wallX + wallW + 40f, groundY + 56f), fuellPaint)
        fettPaint.color = farbe("#ffffff")
        fettPaint.textSize = 20f
        fettPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("OK Rohfu\u00dfboden (0,0 cm)", wallX + wallW / 2f, groundY + 38f, fettPaint)
        fettPaint.textAlign = Paint.Align.LEFT
        fettPaint.color = farbe("#17212a")

        fun legende(x: Float, ly: Float, hex: String, text: String) {
            fuellPaint.color = farbe(hex)
            canvas.drawRoundRect(RectF(x, ly - 20f, x + 24f, ly + 4f), 4f, 4f, fuellPaint)
            textPaint.textSize = 22f
            canvas.drawText(text, x + 36f, ly, textPaint)
        }
        legende(80f, legendY, "#c6cdd3", "Voller Stein")
        legende(600f, legendY, "#ffc66d", "Geschnittener Stein")
        legende(80f, legendY + 48f, "#8b5c00", "Lagerfuge")
        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
            legende(600f, legendY + 48f, "#376748", "Obere Fuge")
        }

        val ausgabe = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, ausgabe)
        return ausgabe.toByteArray()
    }
}
