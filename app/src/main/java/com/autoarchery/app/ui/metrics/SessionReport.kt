package com.autoarchery.app.ui.metrics

import android.graphics.*
import com.autoarchery.app.data.repository.SessionDetailBundle
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*

enum class ExportFormat(val mime:String, val ext:String) {
    CSV("text/csv","csv"), PNG("image/png","png"), PDF("application/pdf","pdf")
}

/** A snapshot of the reviewed ledger. Never silently promote a provisional row. */
class SessionReport(private val detail: SessionDetailBundle, private val zh: Boolean) {
    private val session = detail.session
    private val ends = detail.ends.filter { it.detectedArrowCount > 0 }
    private val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(session.startedAt))
    private fun text(en:String, tw:String) = if (zh) tw else en
    private fun entries(id:String) = detail.arrowsByEnd[id].orEmpty().filter {
        !it.isDeleted && it.resultStatus in listOf("CONFIRMED","CORRECTED")
    }
    private fun csv(value:Any?): String {
        val raw = value?.toString().orEmpty()
        val safe = if (value is String && raw.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$raw" else raw
        return "\"" + safe.replace("\"","\"\"") + "\""
    }
    fun write(format: ExportFormat, stream: OutputStream) {
        when (format) {
            ExportFormat.CSV -> {
                val writer = stream.bufferedWriter(Charsets.UTF_8)
                writer.write("\uFEFFsession_id,athlete,date,distance_m,face,location,goal,end,index,score,x,status,source,x_mm,y_mm,end_score,session_score\r\n")
                for (end in ends) for (r in entries(end.id)) {
                    val fields = listOf(session.id,session.athleteName,date,session.distanceM,session.targetFaceCode,
                        session.locationName,session.trainingGoal,end.endIndex,r.arrowIndex,r.correctedScoreValue ?: r.scoreValue,
                        r.correctedIsX ?: r.isX,r.resultStatus,r.inputMethod,r.correctedXMm ?: r.xMm,
                        r.correctedYMm ?: r.yMm,end.subtotalScore,session.totalScore)
                    writer.write(fields.joinToString(","){csv(it)}+"\r\n")
                }
                writer.flush()
            }
            ExportFormat.PNG -> {
                val image = Bitmap.createBitmap(1200,1600,Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(image)
                    canvas.scale(2f,2f)
                    page(canvas,0,true)
                    check(image.compress(Bitmap.CompressFormat.PNG,100,stream))
                } finally { image.recycle() }
            }
            ExportFormat.PDF -> ReportPdf(stream).write(pages) { canvas, index ->
                page(canvas, index, false)
            }
        }
    }

    private val pages get() = maxOf(1,(ends.size+9)/10)
    private fun page(c:Canvas, index:Int, summary:Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val navy = Color.rgb(9,53,73)
        val mint = Color.rgb(120,224,204)
        fun line(str:String,x:Int,y:Int,size:Int,color:Int=navy,bold:Boolean=false,width:Int=520) {
            p.textSize=size.toFloat()
            p.color=color
            p.typeface=if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            val clean=str.replace('\n',' ').replace('\r',' ')
            val n=p.breakText(clean,true,width.toFloat(),null)
            c.drawText(if(n<clean.length) clean.take((n-1).coerceAtLeast(0))+"…" else clean,x.toFloat(),y.toFloat(),p)
        }
        c.drawColor(Color.WHITE)
        p.color=navy
        c.drawRect(0f,0f,600f,210f,p)
        line("AUTO ARCHERY    /    "+text("SESSION REPORT","訓練報表"),36,37,13,mint,true)
        line(session.title,36,81,28,Color.WHITE,true)
        line(date+"     ·     "+com.autoarchery.app.domain.targetFaceLabel(session.targetFaceCode),36,108,14,Color.WHITE)
        val values = listOf(text("Score","確認總分") to session.totalScore.toString(),
            text("Entries","已確認筆數") to session.totalArrows.toString(),
            text("Average","平均分") to String.format(Locale.US,"%.2f",session.avgScore))
        values.forEachIndexed { i,(title,value) ->
            line(title,36+i*182,148,13,mint)
            line(value,36+i*182,187,28,Color.WHITE,true)
        }
        line(text("Round","局"),36,246,13,navy,true)
        line(text("Confirmed entries","逐筆分數"),115,246,13,navy,true)
        line(text("Score","小計"),500,246,13,navy,true)
        val rows = if (summary) ends.takeLast(10) else ends.drop(index*10).take(10)
        rows.forEachIndexed { i,e ->
            val y=283+i*44
            line("#"+e.endIndex,36,y,15)
            line(entries(e.id).joinToString("   ") { if (it.correctedIsX ?: it.isX) "X" else (it.correctedScoreValue ?: it.scoreValue).toString() },115,y,16)
            line(e.subtotalScore.toString(),500,y,17,navy,true)
            p.color=Color.rgb(226,236,240)
            c.drawRect(115f,y+8f,462f,y+12f,p)
            p.color=Color.rgb(9,147,131)
            c.drawRect(115f,y+8f,115f+347f*e.subtotalScore/(10f*e.expectedArrowCount),y+12f,p)
        }
        line(if(summary && ends.size>10) text("Last 10 rounds shown. Totals include all confirmed entries.","僅列最近 10 局，總分包含所有確認紀錄。")
            else text("Confirmed entries only","僅包含已確認及已修正紀錄"),36,746,13)
        line(if(summary) "AUTO ARCHERY" else "${index+1} / $pages",36,775,12)
    }
}
