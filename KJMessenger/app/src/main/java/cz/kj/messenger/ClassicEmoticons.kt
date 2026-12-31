package cz.kj.messenger

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

data class ClassicEmoticon(val code: String, val kind: String)

object ClassicEmoticons {
    val items = listOf(
        ClassicEmoticon(":-)", "smile"),
        ClassicEmoticon(":-(", "sad"),
        ClassicEmoticon(";-)", "wink"),
        ClassicEmoticon(":-D", "biggrin"),
        ClassicEmoticon(":-P", "tongue"),
        ClassicEmoticon("=-O", "shocked"),
        ClassicEmoticon(":-$", "confused"),
        ClassicEmoticon(":-[", "embarrassed"),
        ClassicEmoticon(":-X", "sealed"),
        ClassicEmoticon(":'-(", "crying"),
        ClassicEmoticon(":-!", "sick"),
        ClassicEmoticon(":-*", "kiss"),
        ClassicEmoticon("*KISSED*", "kissed"),
        ClassicEmoticon("*KISSING*", "kissing"),
        ClassicEmoticon("]:->", "devil"),
        ClassicEmoticon("O:-)", "angel"),
        ClassicEmoticon("@}->--", "rose"),
        ClassicEmoticon("@=", "bomb"),
        ClassicEmoticon("*THUMBS UP*", "thumbs"),
        ClassicEmoticon("*STOP*", "stop"),
        ClassicEmoticon("*DRINK*", "drink"),
        ClassicEmoticon("*TIRED*", "tired"),
        ClassicEmoticon("*IN LOVE*", "inlove"),
        ClassicEmoticon("*JOKINGLY*", "joking"),
        ClassicEmoticon("8-)", "glasses"),
        ClassicEmoticon(":-/", "mad"),
        ClassicEmoticon(":-\\", "confused"),
        ClassicEmoticon(":o", "shocked"),
        ClassicEmoticon(":-o", "shocked"),
        ClassicEmoticon(":-|", "sealed"),
        ClassicEmoticon(":-S", "confused"),
        ClassicEmoticon(":-Z", "tired"),
        ClassicEmoticon(":-x", "sealed"),
        ClassicEmoticon("[:-}", "music"),
        ClassicEmoticon(">:O", "shout"),
        ClassicEmoticon("O_o", "shocked"),
        ClassicEmoticon("T_T", "crying"),
        ClassicEmoticon("xD", "biggrin")
    )

    fun findAt(text: String, start: Int): ClassicEmoticon? {
        return items.sortedByDescending { it.code.length }
            .firstOrNull { text.startsWith(it.code, start) }
    }
}

class ClassicEmoticonView(
    context: Context,
    private val kind: String,
    private val sizeDp: Float = 28f
) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun d(v: Float) = v * resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width.toFloat(), height.toFloat(), d(sizeDp)) * 0.39f

        if (kind == "bomb") {
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(45, 45, 45)
            canvas.drawCircle(cx, cy + r * 0.15f, r * 0.82f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = d(1.5f)
            paint.color = Color.DKGRAY
            canvas.drawCircle(cx, cy + r * 0.15f, r * 0.82f, paint)
            paint.color = Color.rgb(120, 75, 35)
            canvas.drawLine(cx + r * 0.55f, cy - r * 0.55f, cx + r * 0.95f, cy - r * 0.95f, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.RED
            canvas.drawCircle(cx + r * 0.98f, cy - r * 0.98f, r * 0.14f, paint)
            return
        }

        if (kind == "rose") {
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = d(2f)
            paint.color = Color.rgb(45, 145, 55)
            canvas.drawLine(cx, cy + r * 0.9f, cx - r * 0.15f, cy - r * 0.05f, paint)
            canvas.drawLine(cx - r * 0.15f, cy + r * 0.3f, cx - r * 0.65f, cy + r * 0.05f, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(220, 40, 55)
            canvas.drawCircle(cx - r * 0.25f, cy - r * 0.45f, r * 0.42f, paint)
            canvas.drawCircle(cx + r * 0.12f, cy - r * 0.5f, r * 0.35f, paint)
            return
        }

        if (kind == "drink") {
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(235, 190, 65)
            canvas.drawRect(cx - r*0.55f, cy-r*0.55f, cx+r*0.55f, cy+r*0.75f, paint)
            paint.color = Color.WHITE
            canvas.drawRect(cx-r*0.55f, cy-r*0.55f, cx+r*0.55f, cy-r*0.18f, paint)
            paint.style = Paint.Style.STROKE
            paint.color = Color.rgb(125, 90, 40)
            paint.strokeWidth = d(1.5f)
            canvas.drawRect(cx-r*0.55f, cy-r*0.55f, cx+r*0.55f, cy+r*0.75f, paint)
            canvas.drawArc(RectF(cx+r*0.45f,cy-r*0.2f,cx+r*0.95f,cy+r*0.35f),-90f,180f,false,paint)
            return
        }

        if (kind == "stop" || kind == "thumbs") {
            drawFace(canvas, cx, cy, r, Color.rgb(249, 218, 48))
            paint.shader = null
            paint.color = Color.WHITE
            paint.style = Paint.Style.FILL
            if (kind == "stop") {
                canvas.drawCircle(cx, cy+r*0.2f, r*0.34f, paint)
                canvas.drawRect(cx-r*0.14f,cy-r*0.72f,cx+r*0.14f,cy+r*0.25f,paint)
                canvas.drawRect(cx-r*0.58f,cy-r*0.08f,cx-r*0.18f,cy+r*0.2f,paint)
                canvas.drawRect(cx+r*0.18f,cy-r*0.08f,cx+r*0.58f,cy+r*0.2f,paint)
            } else {
                val p=Path()
                p.moveTo(cx,cy+r*0.65f)
                p.lineTo(cx-r*0.25f,cy+r*0.15f)
                p.lineTo(cx-r*0.18f,cy-r*0.35f)
                p.lineTo(cx+r*0.05f,cy-r*0.35f)
                p.lineTo(cx+r*0.12f,cy-r*0.75f)
                p.lineTo(cx+r*0.35f,cy-r*0.72f)
                p.lineTo(cx+r*0.35f,cy+r*0.15f)
                p.close()
                canvas.drawPath(p,paint)
            }
            return
        }

        drawFace(canvas, cx, cy, r, if (kind=="devil") Color.rgb(225, 65, 50) else Color.rgb(249, 218, 48))

        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Color.DKGRAY

        when (kind) {
            "smile" -> smile(canvas,cx,cy,r)
            "sad" -> sad(canvas,cx,cy,r)
            "wink" -> { canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.10f,paint); paint.style=Paint.Style.STROKE; paint.strokeWidth=d(2f); canvas.drawLine(cx+r*0.2f,cy-r*0.25f,cx+r*0.48f,cy-r*0.18f,paint); smile(canvas,cx,cy,r,false) }
            "biggrin","joking" -> { canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.10f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.10f,paint); paint.style=Paint.Style.FILL; canvas.drawOval(RectF(cx-r*0.48f,cy-r*0.02f,cx+r*0.48f,cy+r*0.52f),paint); paint.color=Color.WHITE; canvas.drawRect(cx-r*0.35f,cy+r*0.02f,cx+r*0.35f,cy+r*0.18f,paint) }
            "tongue" -> { canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.10f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.10f,paint); paint.style=Paint.Style.STROKE; paint.strokeWidth=d(2f); canvas.drawArc(RectF(cx-r*0.42f,cy-r*0.05f,cx+r*0.42f,cy+r*0.48f),0f,180f,false,paint); paint.style=Paint.Style.FILL; paint.color=Color.rgb(225,90,100); canvas.drawOval(RectF(cx-r*0.18f,cy+r*0.12f,cx+r*0.18f,cy+r*0.48f),paint) }
            "shocked" -> { canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.10f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.10f,paint); canvas.drawCircle(cx,cy+r*0.28f,r*0.22f,paint) }
            "confused","mad" -> { canvas.drawCircle(cx-r*0.35f,cy-r*0.2f,r*0.1f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.3f,r*0.1f,paint); paint.style=Paint.Style.STROKE; paint.strokeWidth=d(2f); canvas.drawArc(RectF(cx-r*0.42f,cy+r*0.02f,cx+r*0.42f,cy+r*0.5f),200f,140f,false,paint) }
            "embarrassed" -> { canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.1f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.1f,paint); paint.color=Color.rgb(245,120,125); canvas.drawCircle(cx-r*0.58f,cy+r*0.05f,r*0.16f,paint); canvas.drawCircle(cx+r*0.58f,cy+r*0.05f,r*0.16f,paint); paint.color=Color.DKGRAY; paint.style=Paint.Style.STROKE; paint.strokeWidth=d(1.8f); canvas.drawLine(cx-r*0.25f,cy+r*0.2f,cx+r*0.25f,cy+r*0.2f,paint) }
            "sealed" -> { canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.1f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.1f,paint); paint.style=Paint.Style.STROKE; paint.strokeWidth=d(2.2f); canvas.drawLine(cx-r*0.32f,cy+r*0.18f,cx+r*0.32f,cy+r*0.18f,paint); canvas.drawLine(cx-r*0.2f,cy+r*0.08f,cx-r*0.2f,cy+r*0.28f,paint); canvas.drawLine(cx+r*0.2f,cy+r*0.08f,cx+r*0.2f,cy+r*0.28f,paint) }
            "crying" -> { canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.1f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.1f,paint); paint.color=Color.rgb(60,150,225); canvas.drawOval(RectF(cx-r*0.58f,cy-r*0.02f,cx-r*0.38f,cy+r*0.4f),paint); canvas.drawOval(RectF(cx+r*0.38f,cy-r*0.02f,cx+r*0.58f,cy+r*0.4f),paint); paint.color=Color.DKGRAY; paint.style=Paint.Style.STROKE; paint.strokeWidth=d(2f); canvas.drawArc(RectF(cx-r*0.4f,cy+r*0.02f,cx+r*0.4f,cy+r*0.45f),20f,140f,false,paint) }
            "sick" -> { canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.1f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.1f,paint); paint.style=Paint.Style.STROKE; paint.strokeWidth=d(2f); canvas.drawLine(cx-r*0.35f,cy+r*0.22f,cx+r*0.35f,cy+r*0.22f,paint) }
            "kiss","kissed" -> { canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.1f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.1f,paint); paint.color=Color.rgb(210,55,80); paint.style=Paint.Style.FILL; canvas.drawOval(RectF(cx-r*0.22f,cy+r*0.05f,cx+r*0.22f,cy+r*0.28f),paint) }
            "kissing" -> { canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.1f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.1f,paint); paint.color=Color.rgb(225,55,75); canvas.drawCircle(cx,cy+r*0.18f,r*0.16f,paint); canvas.drawCircle(cx+r*0.3f,cy+r*0.05f,r*0.10f,paint) }
            "devil" -> { paint.color=Color.DKGRAY; canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.1f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.1f,paint); paint.color=Color.WHITE; val p=Path();p.moveTo(cx-r*0.65f,cy-r*0.65f);p.lineTo(cx-r*0.35f,cy-r*0.98f);p.lineTo(cx-r*0.1f,cy-r*0.6f);p.close();canvas.drawPath(p,paint);val q=Path();q.moveTo(cx+r*0.65f,cy-r*0.65f);q.lineTo(cx+r*0.35f,cy-r*0.98f);q.lineTo(cx+r*0.1f,cy-r*0.6f);q.close();canvas.drawPath(q,paint);paint.color=Color.DKGRAY;paint.style=Paint.Style.STROKE;paint.strokeWidth=d(2f);canvas.drawArc(RectF(cx-r*0.45f,cy, cx+r*0.45f,cy+r*0.5f),20f,140f,false,paint) }
            "angel" -> { paint.style=Paint.Style.STROKE; paint.strokeWidth=d(2f); paint.color=Color.rgb(225,175,40); canvas.drawOval(RectF(cx-r*0.45f,cy-r*0.95f,cx+r*0.45f,cy-r*0.55f),paint); paint.color=Color.DKGRAY; canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.1f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.1f,paint); smile(canvas,cx,cy,r,false) }
            "tired" -> { paint.style=Paint.Style.STROKE; paint.strokeWidth=d(2f); canvas.drawLine(cx-r*0.5f,cy-r*0.2f,cx-r*0.2f,cy-r*0.12f,paint); canvas.drawLine(cx+r*0.2f,cy-r*0.12f,cx+r*0.5f,cy-r*0.2f,paint); canvas.drawArc(RectF(cx-r*0.38f,cy+r*0.05f,cx+r*0.38f,cy+r*0.4f),20f,140f,false,paint) }
            "inlove" -> { paint.color=Color.rgb(215,45,65); canvas.drawCircle(cx-r*0.32f,cy-r*0.25f,r*0.18f,paint); canvas.drawCircle(cx+r*0.32f,cy-r*0.25f,r*0.18f,paint); val p=Path();p.moveTo(cx,cy+r*0.58f);p.lineTo(cx-r*0.62f,cy-r*0.05f);p.lineTo(cx,cy+r*0.08f);p.lineTo(cx+r*0.62f,cy-r*0.05f);p.close();canvas.drawPath(p,paint) }
            "glasses" -> { paint.color=Color.DKGRAY; paint.style=Paint.Style.STROKE; paint.strokeWidth=d(2f); canvas.drawOval(RectF(cx-r*0.7f,cy-r*0.45f,cx-r*0.05f,cy+r*0.1f),paint); canvas.drawOval(RectF(cx+r*0.05f,cy-r*0.45f,cx+r*0.7f,cy+r*0.1f),paint); canvas.drawLine(cx-r*0.05f,cy-r*0.18f,cx+r*0.05f,cy-r*0.18f,paint); smile(canvas,cx,cy,r,false) }
            "music" -> { paint.color=Color.DKGRAY; paint.style=Paint.Style.STROKE; paint.strokeWidth=d(2f); canvas.drawLine(cx+r*0.2f,cy-r*0.55f,cx+r*0.2f,cy+r*0.3f,paint); canvas.drawLine(cx+r*0.2f,cy-r*0.55f,cx+r*0.55f,cy-r*0.65f,paint); paint.style=Paint.Style.FILL; canvas.drawCircle(cx+r*0.02f,cy+r*0.3f,r*0.18f,paint); canvas.drawCircle(cx+r*0.55f,cy+r*0.18f,r*0.18f,paint) }
            "shout" -> { paint.color=Color.DKGRAY; paint.style=Paint.Style.STROKE; paint.strokeWidth=d(2f); canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.1f,paint); canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.1f,paint); canvas.drawOval(RectF(cx-r*0.42f,cy, cx+r*0.42f,cy+r*0.45f),paint) }
        }
    }

    private fun drawFace(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(cx-r*0.28f,cy-r*0.35f,r*1.35f,
            intArrayOf(Color.WHITE,color,Color.rgb(210,170,25)),
            floatArrayOf(0f,0.35f,1f),Shader.TileMode.CLAMP)
        canvas.drawCircle(cx,cy,r,paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = d(1.2f)
        paint.color = Color.rgb(145,120,35)
        canvas.drawCircle(cx,cy,r,paint)
    }

    private fun smile(canvas: Canvas,cx:Float,cy:Float,r:Float,fill:Boolean=true){
        paint.color=Color.DKGRAY
        paint.style=Paint.Style.FILL
        canvas.drawCircle(cx-r*0.35f,cy-r*0.25f,r*0.1f,paint)
        canvas.drawCircle(cx+r*0.35f,cy-r*0.25f,r*0.1f,paint)
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=d(1.8f)
        canvas.drawArc(RectF(cx-r*0.42f,cy-r*0.02f,cx+r*0.42f,cy+r*0.48f),20f,140f,false,paint)
    }

    private fun sad(canvas: Canvas,cx:Float,cy:Float,r:Float){
        paint.color=Color.DKGRAY
        paint.style=Paint.Style.FILL
        canvas.drawCircle(cx-r*0.35f,cy-r*0.2f,r*0.1f,paint)
        canvas.drawCircle(cx+r*0.35f,cy-r*0.2f,r*0.1f,paint)
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=d(1.8f)
        canvas.drawArc(RectF(cx-r*0.42f,cy+r*0.08f,cx+r*0.42f,cy+r*0.55f),200f,140f,false,paint)
    }

    override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
        val wanted=d(sizeDp*1.75f).toInt().coerceAtLeast(d(30f).toInt())
        setMeasuredDimension(resolveSize(wanted,widthMeasureSpec),resolveSize(wanted,heightMeasureSpec))
    }
}
