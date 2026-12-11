package com.example.motivational.qoutes.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.example.motivational.qoutes.R
import java.util.Random
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The words on a card. */
data class CardText(val quote: String, val author: String, val mark: String, val recap: CardRecap? = null)

/** The block above the quote on a weekly recap card. */
data class CardRecap(val title: String, val dates: String, val stats: List<Stat>) {
    data class Stat(val value: String, val label: String)
}

/**
 * Draws a quote card straight to a bitmap at exact size. Nothing is captured from the screen, so
 * the result is the same on every phone. All measures are in 1080ths of the width.
 */
class CardRenderer(context: Context) {
    private val app = context.applicationContext

    fun render(text: CardText, design: CardDesign, size: CardSize, photo: Bitmap? = null): Bitmap =
        draw(text, design, size, photo, Layer.entries.toSet())

    /** The same card in pieces that can move on their own; laid over each other they are [render]. */
    fun layers(text: CardText, design: CardDesign, size: CardSize, photo: Bitmap? = null): List<Bitmap> =
        Layer.entries.map { draw(text, design, size, photo, setOf(it)) }

    private fun draw(
        text: CardText, design: CardDesign, size: CardSize, photo: Bitmap?, layers: Set<Layer>
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        Pass(Canvas(bitmap), text, design, size, photo, layers).draw()
        return bitmap
    }

    /** From the back to the front. */
    enum class Layer { BACKDROP, QUOTE, AUTHOR }

    /** Text size that was chosen and whether everything fits; used by tests. */
    internal fun measure(text: CardText, design: CardDesign, size: CardSize): Fit =
        Pass(Canvas(), text, design, size, null, emptySet()).fit()

    internal data class Fit(val textSize: Float, val height: Float, val available: Float, val minimum: Float)

    private inner class Pass(
        private val canvas: Canvas,
        private val text: CardText,
        private val design: CardDesign,
        private val size: CardSize,
        private val photo: Bitmap?,
        private val layers: Set<Layer>,
    ) {
        private val w = size.width.toFloat()
        private val h = size.height.toFloat()
        private val u = w / 1080f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        private val onPhoto = design.background is Background.Photo

        private val side = when {
            Decor.FRAME in design.decor -> 170 * u
            Decor.SIDE_BAR in design.decor -> 130 * u
            Decor.RULED in design.decor -> 190 * u
            else -> 112 * u
        }
        private val right = if (Decor.RULED in design.decor) 80 * u else if (design.centered) side else 96 * u
        private val markHeight = 34 * u
        private val edge = max(
            size.safeTop.toFloat(),
            when {
                Decor.FRAME in design.decor -> 200
                Decor.MOON in design.decor -> 190 // keeps the words below the moon
                else -> 120
            } * u
        )
        private val bottom = h - max(size.safeBottom.toFloat(), (if (Decor.FRAME in design.decor) 150 else 84) * u)
        private val contentWidth = (w - side - right).toInt()
        private val header = text.recap?.let { Header(it) }

        /** Where the quote may begin. */
        private val top = edge + (header?.height ?: 0f)
        private val bigMark = if (Decor.BIG_QUOTE in design.decor && header == null) 150 * u else 0f
        private val quoteText = if (design.capitals) text.quote.uppercase() else text.quote
        private val shownQuote =
            if (design.quoteMarks || header != null && !design.capitals) "“$quoteText”" else quoteText
        private val alignment =
            if (design.centered) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL

        fun draw() {
            if (Layer.BACKDROP in layers) {
                drawBackground()
                drawDecorBehind()
            }
            if (Layer.QUOTE in layers) header?.draw()
            drawText()
            if (Layer.AUTHOR in layers) drawMark()
        }

        // --- text -------------------------------------------------------------------------

        private inner class Header(private val recap: CardRecap) {
            private val column = contentWidth / recap.stats.size.toFloat()
            private val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = typefaceOf(design.face)
                color = design.ink
                textSize = shrunk(64 * u, listOf(recap.title), contentWidth.toFloat())
                shade()
            }
            private val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                color = design.accent
                textSize = shrunk(30 * u, recap.stats.map { it.label }, column * 0.94f)
                shade()
            }
            private val number = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                color = design.ink
                textSize = shrunk(88 * u, recap.stats.map { it.value }, column * 0.9f)
                shade()
            }
            private val titleLine = title.textSize * 1.1f
            private val datesLine = small.textSize * 1.6f
            private val gap = 30 * u
            private val numberLine = number.textSize * 1.05f
            private val labelLine = small.textSize * 1.35f
            val height = titleLine + datesLine + gap + numberLine + labelLine + 46 * u

            private fun TextPaint.shade() {
                if (onPhoto) setShadowLayer(6 * u, 0f, 2 * u, 0xB3000000.toInt())
            }

            private fun TextPaint.shrunk(wanted: Float, words: List<String>, room: Float): Float {
                textSize = wanted
                val widest = words.maxOf { measureText(it) }
                return if (widest <= room) wanted else wanted * room / widest
            }

            fun draw() {
                val align = if (design.centered) Paint.Align.CENTER else Paint.Align.LEFT
                for (paint in listOf(title, small, number)) paint.textAlign = align
                fun x(left: Float, width: Float) = if (design.centered) left + width / 2 else left

                var y = edge + titleLine
                canvas.drawText(recap.title, x(side, contentWidth.toFloat()), y - titleLine * 0.22f, title)
                canvas.drawText(recap.dates, x(side, contentWidth.toFloat()), y + datesLine * 0.65f, small)
                y += datesLine + gap
                recap.stats.forEachIndexed { i, stat ->
                    val at = x(side + column * i, column)
                    canvas.drawText(stat.value, at, y + numberLine * 0.82f, number)
                    canvas.drawText(stat.label, at, y + numberLine + labelLine * 0.62f, small)
                }
            }
        }

        private inner class Block(val textSize: Float) {
            val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = typefaceOf(design.face)
                color = design.ink
                textSize = this@Block.textSize
                if (design.capitals) letterSpacing = 0.01f
                if (onPhoto) setShadowLayer(8 * u, 0f, 3 * u, 0xB3000000.toInt())
            }
            val authorPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                color = design.accent
                textSize = (this@Block.textSize * 0.46f).coerceIn(30 * u, 44 * u)
                letterSpacing = 0.02f
                if (onPhoto) setShadowLayer(6 * u, 0f, 2 * u, 0xB3000000.toInt())
            }
            val quote = layout(shownQuote, quotePaint, if (design.capitals) 1.06f else 1.2f)
            val author = text.author.takeIf { it.isNotBlank() }?.let { layout("— $it", authorPaint, 1.1f) }
            val ruleGap = if (Decor.RULE in design.decor && author != null) 66 * u else 0f
            val gap = if (author == null) 0f else max(36 * u, textSize * 0.55f)
            val height = bigMark + quote.height + gap + ruleGap + (author?.height ?: 0)

            fun fits(available: Float): Boolean =
                height <= available && longestWord() <= contentWidth

            private fun longestWord(): Float =
                shownQuote.split(' ').maxOf { quotePaint.measureText(it) }
        }

        private fun layout(value: String, paint: TextPaint, spacing: Float): StaticLayout =
            StaticLayout.Builder.obtain(value, 0, value.length, paint, contentWidth)
                .setAlignment(alignment)
                .setLineSpacing(0f, spacing)
                .setIncludePad(false)
                // Balanced lines read better on a card than one full line and one stray word.
                .setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED)
                .build()

        private val available get() = bottom - markHeight - 48 * u - top
        private val smallest get() = 26 * u

        /** The largest size that fits, found by halving the range. */
        private fun bestBlock(): Block {
            var low = smallest
            var high = (if (design.capitals) 132 else 100) * u
            var best = Block(low)
            repeat(9) {
                val middle = (low + high) / 2
                val candidate = Block(middle)
                if (candidate.fits(available)) {
                    best = candidate
                    low = middle
                } else {
                    high = middle
                }
            }
            return best
        }

        fun fit(): Fit = bestBlock().let { Fit(it.textSize, it.height, available, smallest) }

        private fun drawText() {
            val block = bestBlock()
            var y = top + (available - block.height) / 2
            if (Decor.RULED in design.decor && Layer.BACKDROP in layers) ruled(y, block.quote)
            val words = Layer.QUOTE in layers
            if (bigMark > 0) {
                val markSize = 110 * u
                val x = if (design.centered) (w - markSize) / 2 else side
                if (words) drawQuoteMark(x, y, markSize, design.accent)
                y += bigMark
            }
            if (Decor.SIDE_BAR in design.decor && words) {
                paint.reset(design.accent)
                canvas.drawRect(side - 46 * u, y, side - 36 * u, y + block.quote.height, paint)
            }
            if (words) drawLayout(block.quote, y)
            y += block.quote.height + block.gap
            if (block.author == null || Layer.AUTHOR !in layers) return
            if (block.ruleGap > 0) {
                paint.reset(design.accent)
                val ruleWidth = 96 * u
                val x = if (design.centered) (w - ruleWidth) / 2 else side
                canvas.drawRect(x, y, x + ruleWidth, y + 4 * u, paint)
                y += block.ruleGap - 24 * u
            }
            drawLayout(block.author, y)
        }

        private fun drawLayout(layout: StaticLayout, y: Float) {
            canvas.save()
            canvas.translate(side, y)
            layout.draw(canvas)
            canvas.restore()
        }

        private fun drawMark() {
            val label = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                color = ColorUtils.setAlphaComponent(design.accent, 225)
                textSize = 27 * u
                if (onPhoto) setShadowLayer(6 * u, 0f, 2 * u, 0xB3000000.toInt())
            }
            val glyph = 34 * u
            val gap = 10 * u
            val total = glyph + gap + label.measureText(text.mark)
            val x = if (design.centered) (w - total) / 2 else side
            val y = bottom - markHeight
            drawQuoteMark(x, y, glyph, design.accent)
            canvas.drawText(text.mark, x + glyph + gap, y + markHeight * 0.76f, label)
        }

        private fun drawQuoteMark(x: Float, y: Float, markSize: Float, color: Int) {
            val mark = ContextCompat.getDrawable(app, R.drawable.ic_quote_mark)!!.mutate()
            mark.setTint(color)
            mark.setBounds(x.toInt(), y.toInt(), (x + markSize).toInt(), (y + markSize).toInt())
            mark.draw(canvas)
        }

        // --- background -------------------------------------------------------------------

        private fun drawBackground() {
            when (val background = design.background) {
                is Background.Solid -> canvas.drawColor(background.color)
                is Background.Gradient -> {
                    paint.reset(Color.BLACK)
                    paint.shader = LinearGradient(
                        0f, 0f, if (background.vertical) 0f else w, h,
                        background.colors.toIntArray(), null, Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, 0f, w, h, paint)
                    paint.shader = null
                }

                is Background.Photo -> {
                    canvas.drawColor(0xFF202020.toInt())
                    val image = if (background.image == null) photo
                    else BitmapFactory.decodeResource(app.resources, background.image)
                    if (image != null) drawCropped(image)
                    // Even, then stronger towards the edges where the author and mark sit.
                    canvas.drawColor(0x73000000)
                    paint.reset(Color.BLACK)
                    paint.shader = LinearGradient(
                        0f, h * 0.55f, 0f, h, 0x00000000, 0x8C000000.toInt(), Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, h * 0.55f, w, h, paint)
                    paint.shader = null
                }
            }
        }

        private fun drawCropped(image: Bitmap) {
            val scale = max(w / image.width, h / image.height)
            val cropW = min(image.width, (w / scale).toInt())
            val cropH = min(image.height, (h / scale).toInt())
            val left = (image.width - cropW) / 2
            val topEdge = (image.height - cropH) / 2
            paint.reset(Color.BLACK)
            canvas.drawBitmap(
                image, Rect(left, topEdge, left + cropW, topEdge + cropH), RectF(0f, 0f, w, h), paint
            )
        }

        // --- decoration -------------------------------------------------------------------

        private fun drawDecorBehind() {
            // Fixed seed: the same design always has the same stars and grain.
            val random = Random(7)
            if (Decor.GRAIN in design.decor) grain(random)
            if (Decor.GRID in design.decor) grid()
            if (Decor.CIRCLES in design.decor) circles()
            if (Decor.SUNBURST in design.decor) sunburst()
            if (Decor.AURORA in design.decor) aurora()
            if (Decor.STARS in design.decor) stars(random)
            if (Decor.MOON in design.decor) moon()
            if (Decor.HILLS in design.decor) hills()
            if (Decor.BLOCK in design.decor) block()
            if (Decor.FRAME in design.decor) frame()
            if (Decor.BORDER in design.decor) border(52 * u, 3 * u)
            if (Decor.DOUBLE_BORDER in design.decor) {
                border(44 * u, 5 * u)
                border(60 * u, 2 * u)
            }
            if (Decor.CORNERS in design.decor) corners()
        }

        private fun stroke(width: Float, color: Int, alpha: Int = 255) {
            paint.reset(ColorUtils.setAlphaComponent(color, alpha))
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = width
        }

        private fun border(inset: Float, width: Float) {
            stroke(width, design.accent, 200)
            canvas.drawRect(inset, inset, w - inset, h - inset, paint)
        }

        private fun corners() {
            stroke(6 * u, design.accent)
            val inset = 60 * u
            val length = 120 * u
            for (cx in listOf(inset, w - inset)) for (cy in listOf(inset, h - inset)) {
                val dx = if (cx < w / 2) length else -length
                val dy = if (cy < h / 2) length else -length
                canvas.drawLine(cx, cy, cx + dx, cy, paint)
                canvas.drawLine(cx, cy, cx, cy + dy, paint)
            }
        }

        private fun circles() {
            paint.reset(ColorUtils.setAlphaComponent(design.accent, 26))
            canvas.drawCircle(w * 0.92f, h * 0.10f, 330 * u, paint)
            canvas.drawCircle(w * 0.06f, h * 0.90f, 420 * u, paint)
            canvas.drawCircle(w * 0.85f, h * 0.80f, 150 * u, paint)
        }

        private fun sunburst() {
            paint.reset(ColorUtils.setAlphaComponent(Color.WHITE, 16))
            val cx = w / 2
            val cy = h * 1.02f
            val reach = h * 1.4f
            val rays = 22
            for (i in 0 until rays step 2) {
                val a = Math.PI + Math.PI * i / rays
                val b = Math.PI + Math.PI * (i + 1) / rays
                val path = Path().apply {
                    moveTo(cx, cy)
                    lineTo(cx + (reach * cos(a)).toFloat(), cy + (reach * sin(a)).toFloat())
                    lineTo(cx + (reach * cos(b)).toFloat(), cy + (reach * sin(b)).toFloat())
                    close()
                }
                canvas.drawPath(path, paint)
            }
        }

        private fun grain(random: Random) {
            paint.reset(Color.BLACK)
            repeat(2600) {
                paint.color = if (random.nextBoolean()) 0x14000000 else 0x1FFFFFFF
                canvas.drawCircle(
                    random.nextFloat() * w, random.nextFloat() * h, (0.8f + random.nextFloat() * 2f) * u, paint
                )
            }
        }

        /** Notebook lines, spaced and placed so every line of the quote sits on one. */
        private fun ruled(textTop: Float, quote: StaticLayout) {
            val step = if (quote.lineCount > 1) (quote.getLineBaseline(1) - quote.getLineBaseline(0)).toFloat()
            else quote.height * 1.25f
            val first = textTop + quote.getLineBaseline(0) + step * 0.10f
            stroke(2 * u, 0xFF9CC3E6.toInt(), 170)
            var y = first - step * floor((first - 150 * u) / step)
            while (y < h) {
                canvas.drawLine(0f, y, w, y, paint)
                y += step
            }
            stroke(3 * u, 0xFFE08A8A.toInt(), 190)
            canvas.drawLine(140 * u, 0f, 140 * u, h, paint)
        }

        private fun grid() {
            stroke(1.5f * u, 0xFF8FBFAE.toInt(), 90)
            val step = 54 * u
            var x = step
            while (x < w) {
                canvas.drawLine(x, 0f, x, h, paint)
                x += step
            }
            var y = step
            while (y < h) {
                canvas.drawLine(0f, y, w, y, paint)
                y += step
            }
        }

        private fun frame() {
            val inset = 84 * u
            paint.reset(0x33000000)
            canvas.drawRoundRect(
                inset + 8 * u, inset + 16 * u, w - inset + 8 * u, h - inset + 16 * u, 18 * u, 18 * u, paint
            )
            paint.reset(0xFFFFFCF6.toInt())
            canvas.drawRoundRect(inset, inset, w - inset, h - inset, 18 * u, 18 * u, paint)
            stroke(2 * u, design.accent, 110)
            val inner = inset + 28 * u
            canvas.drawRoundRect(inner, inner, w - inner, h - inner, 8 * u, 8 * u, paint)
        }

        private fun stars(random: Random) {
            paint.reset(Color.WHITE)
            repeat(170) {
                val bright = random.nextInt(14) == 0
                paint.alpha = if (bright) 235 else 60 + random.nextInt(120)
                canvas.drawCircle(
                    random.nextFloat() * w, random.nextFloat() * h,
                    (if (bright) 3.4f else 0.9f + random.nextFloat() * 1.3f) * u, paint
                )
            }
        }

        private fun moon() {
            val r = (if (size.safeTop > 0) 74 else 54) * u
            val cx = w * 0.84f
            val cy = edge - r - 34 * u
            paint.reset(Color.WHITE)
            paint.shader = RadialGradient(
                cx, cy, r * 3, 0x55F2EBD0, 0x00F2EBD0, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r * 3, paint)
            paint.shader = RadialGradient(
                cx - r * 0.3f, cy - r * 0.3f, r * 1.5f, 0xFFFDF8E4.toInt(), 0xFFD9CFA8.toInt(), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r, paint)
            paint.shader = null
        }

        private fun aurora() {
            val bands = listOf(
                Triple(0.20f, 0.22f, 0x5534D399), Triple(0.62f, 0.30f, 0x4422D3EE), Triple(0.90f, 0.16f, 0x44A78BFA)
            )
            for ((x, y, color) in bands) {
                paint.reset(Color.WHITE)
                paint.shader = RadialGradient(
                    w * x, h * y, w * 0.62f, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, paint)
            }
            paint.shader = null
        }

        private fun hills() {
            for ((level, color) in listOf(0.80f to 0xFF2B1838, 0.87f to 0xFF1D112B, 0.94f to 0xFF120A1D)) {
                paint.reset(color.toInt())
                val path = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, h * level)
                    var x = 0f
                    while (x <= w) {
                        val wave = sin(x / w * 5.2 + level * 40) * 46 + sin(x / w * 11.0 + level * 17) * 14
                        lineTo(x, h * level + (wave * u).toFloat())
                        x += 12 * u
                    }
                    lineTo(w, h)
                    close()
                }
                canvas.drawPath(path, paint)
            }
        }

        private fun block() {
            paint.reset(ColorUtils.setAlphaComponent(design.ink, 255))
            canvas.drawRect(0f, 0f, w, 28 * u, paint)
            canvas.drawRect(0f, h - 28 * u, w, h, paint)
        }

        private fun Paint.reset(color: Int) {
            shader = null
            style = Paint.Style.FILL
            this.color = color
        }
    }

    private fun typefaceOf(face: Face): Typeface {
        val base = if (face.family == null) ResourcesCompat.getFont(app, R.font.raleway)
        else Typeface.create(face.family, Typeface.NORMAL)
        return Typeface.create(base, face.style)
    }
}
