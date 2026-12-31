package cz.kj.messenger

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.view.View
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/** Exact ICQ 5.1 emoticon pack supplied by the user. */
data class ClassicEmoticon(val code: String, val kind: String)

object ClassicEmoticons {
    val items = listOf(
        ClassicEmoticon(":-)", "smile"), ClassicEmoticon(":)", "smile"),
        ClassicEmoticon(":-{}", "kiss"), ClassicEmoticon(":-*", "kiss"),
        ClassicEmoticon(":-$", "nothing"), ClassicEmoticon(":-|", "nothing"),
        ClassicEmoticon("*KISSING*", "kissing"),
        ClassicEmoticon(":-(", "sad"), ClassicEmoticon(":(", "sad"),
        ClassicEmoticon(":-[", "blushing"), ClassicEmoticon(":-<", "blushing"),
        ClassicEmoticon("=-O", "surprised"), ClassicEmoticon(":-O", "surprised"),
        ClassicEmoticon("]:->", "devil"),
        ClassicEmoticon(";-)", "wink"), ClassicEmoticon(";)", "wink"),
        ClassicEmoticon("O:-)", "angel"), ClassicEmoticon("O-)", "angel"),
        ClassicEmoticon("8-)", "cool"), ClassicEmoticon("8)", "cool"),
        ClassicEmoticon("@}->--", "thanks"),
        ClassicEmoticon(":-P", "tongue"), ClassicEmoticon(":P", "tongue"),
        ClassicEmoticon(":-X", "sealed"), ClassicEmoticon(":X", "sealed"),
        ClassicEmoticon("[:-}", "music"), ClassicEmoticon("@=", "bomb"),
        ClassicEmoticon("*JOKINGLY*", "joking"),
        ClassicEmoticon(":-\\", "mad"), ClassicEmoticon(":-/", "mad"),
        ClassicEmoticon("*TIRED*", "tired"),
        ClassicEmoticon("*THUMBS UP*", "thumbs"),
        ClassicEmoticon(":'-(", "crying"), ClassicEmoticon(":'(", "crying"),
        ClassicEmoticon(":-@", "scream"), ClassicEmoticon(">:O", "scream"),
        ClassicEmoticon(":-!", "gross"), ClassicEmoticon(":*)", "gross"),
        ClassicEmoticon("*DRINK*", "drink"), ClassicEmoticon("*KISSED*", "kissed"),
        ClassicEmoticon(":-D", "lol"), ClassicEmoticon(":D", "lol"),
        ClassicEmoticon("*STOP*", "stop"), ClassicEmoticon("*IN LOVE*", "inlove")
    )

    fun findAt(text: String, start: Int): ClassicEmoticon? =
        items.sortedByDescending { it.code.length }.firstOrNull { text.startsWith(it.code, start) }
}

private object Icq51GifPack {
    private val cache = HashMap<String, Movie>()
    private val fileByKind = mapOf(
        "smile" to "Smiley1.gif", "kiss" to "Smiley2.gif", "nothing" to "Smiley3.gif",
        "kissing" to "Smiley4.gif", "sad" to "Smiley5.gif", "blushing" to "Smiley6.gif",
        "surprised" to "Smiley7.gif", "devil" to "Smiley8.gif", "wink" to "Smiley9.gif",
        "angel" to "Smiley10.gif", "cool" to "Smiley11.gif", "thanks" to "Smiley12.gif",
        "tongue" to "Smiley13.gif", "sealed" to "Smiley14.gif", "music" to "Smiley15.gif",
        "bomb" to "Smiley16.gif", "joking" to "Smiley17.gif", "mad" to "Smiley18.gif",
        "tired" to "Smiley19.gif", "thumbs" to "Smiley20.gif", "crying" to "Smiley21.gif",
        "scream" to "Smiley22.gif", "gross" to "Smiley23.gif", "drink" to "Smiley24.gif",
        "kissed" to "Smiley25.gif", "lol" to "Smiley26.gif", "stop" to "Smiley27.gif",
        "inlove" to "Smiley28.gif"
    )

    @Synchronized fun movie(context: Context, kind: String): Movie? {
        cache[kind]?.let { return it }
        val file = fileByKind[kind] ?: return null
        return try {
            val encoded = context.resources.openRawResource(R.raw.icq51_emoticons_zip_b64).bufferedReader().use { it.readText() }
            val zipBytes = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name.endsWith("/$file") || entry.name == file) {
                        val bytes = zip.readBytes()
                        val movie = Movie.decodeByteArray(bytes, 0, bytes.size)
                        if (movie != null) cache[kind] = movie
                        return movie
                    }
                    entry = zip.nextEntry
                }
            }
            null
        } catch (_: Exception) { null }
    }
}

class ClassicEmoticonView(
    context: Context,
    private val kind: String,
    private val sizeDp: Float = 28f
) : View(context) {
    private val startedAt = System.currentTimeMillis()
    private var movie: Movie? = null

    private fun d(v: Float) = v * resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (movie == null) movie = Icq51GifPack.movie(context, kind)
        val m = movie ?: return
        val w = m.width().coerceAtLeast(1)
        val h = m.height().coerceAtLeast(1)
        val scale = minOf(width.toFloat() / w, height.toFloat() / h)
        val drawW = w * scale
        val drawH = h * scale
        val left = (width - drawW) / 2f
        val top = (height - drawH) / 2f
        val duration = m.duration().takeIf { it > 0 } ?: 1000
        val time = ((System.currentTimeMillis() - startedAt) % duration).toInt()
        m.setTime(time)
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        m.draw(canvas, 0f, 0f)
        canvas.restore()
        if (m.duration() > 0) postInvalidateOnAnimation()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wanted = d(sizeDp * 1.75f).toInt().coerceAtLeast(d(30f).toInt())
        setMeasuredDimension(resolveSize(wanted, widthMeasureSpec), resolveSize(wanted, heightMeasureSpec))
    }
}
