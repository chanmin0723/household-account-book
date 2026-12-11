package com.chanmin.nabiledger.club

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File

/** 결산보고 PDF(A4)·CSV 만들기와 공유 (네트워크 없이 기기 안에서만) */
object ClubExport {
    private fun dir(ctx: Context) = File(ctx.cacheDir, "club_export").apply {
        mkdirs()
        // 예전에 만든 파일은 지움 (공유가 끝난 임시 파일)
        listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 24 * 3600_000L }?.forEach { it.delete() }
    }

    private fun safe(name: String) = name.replace(Regex("""[\\/:*?"<>|]"""), "_")

    fun csvFile(ctx: Context, r: ClubMonthReport): File =
        File(dir(ctx), safe(r.title) + ".csv").apply { writeText(ClubReport.csv(r), Charsets.UTF_8) }

    /** A4 세로. 종이 양식과 같은 6칸 표, 쪽이 넘치면 다음 쪽에 머리줄을 다시 그림 */
    fun pdfFile(ctx: Context, r: ClubMonthReport): File {
        val pageW = 595; val pageH = 842
        val left = 28f; val right = pageW - 28f
        val cols = floatArrayOf(68f, 215f, 70f, 70f, 76f, 40f) // 년월일 | 성명 및 내역 | 수입 | 지출 | 잔액 | 비고
        val scale = (right - left) / cols.sum()
        val w = cols.map { it * scale }
        val rowH = 22f

        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9.5f; color = Color.BLACK }
        val bold = Paint(text).apply { typeface = Typeface.DEFAULT_BOLD }
        val titleP = Paint(bold).apply { textSize = 15f }
        val line = Paint().apply { color = Color.BLACK; strokeWidth = 0.7f; style = Paint.Style.STROKE }
        val headBg = Paint().apply { color = Color.rgb(0xEE, 0xEE, 0xEE) }
        val totalBg = Paint().apply { color = Color.rgb(0xFF, 0xF2, 0x9E) }
        val checkBg = Paint().apply { color = Color.rgb(0xFD, 0xE0, 0xE0) }

        val doc = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun fit(s: String, p: Paint, width: Float): String {
            if (p.measureText(s) <= width - 6) return s
            var t = s
            while (t.isNotEmpty() && p.measureText("$t…") > width - 6) t = t.dropLast(1)
            return "$t…"
        }

        fun drawRow(cells: List<String>, p: Paint, bg: Paint?, alignRight: Set<Int>) {
            val c = page!!.canvas
            if (bg != null) c.drawRect(left, y, right, y + rowH, bg)
            var x = left
            cells.forEachIndexed { i, s ->
                c.drawRect(x, y, x + w[i], y + rowH, line)
                val t = fit(s, p, w[i])
                val tx = if (i in alignRight) x + w[i] - 4 - p.measureText(t) else x + 4
                c.drawText(t, tx, y + rowH / 2 + p.textSize / 3, p)
                x += w[i]
            }
            y += rowH
        }

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
            y = 40f
            if (pageNo == 1) {
                val c = page!!.canvas
                c.drawText(r.title, (pageW - titleP.measureText(r.title)) / 2, y, titleP)
                y += 22f
            }
            drawRow(listOf("년월일", "성명 및 내역", "수입", "지출", "잔액", "비고"), bold, headBg, emptySet())
        }

        newPage()
        val nums = setOf(2, 3, 4)
        for (row in r.rows) {
            if (y + rowH > pageH - 36) newPage()
            val cells = listOf(
                row.date, row.label,
                row.income?.let { ClubReport.won(it) } ?: "",
                row.expense?.let { ClubReport.won(it) } ?: "",
                row.balance?.let { ClubReport.won(it) } ?: "",
                row.note,
            )
            when (row.kind) {
                ReportRow.Kind.GRAND_TOTAL -> drawRow(cells, bold, totalBg, nums)
                ReportRow.Kind.MONTH_TOTAL, ReportRow.Kind.CARRY -> drawRow(cells, bold, null, nums)
                ReportRow.Kind.TXN -> drawRow(cells, text, if (row.needsCheck) checkBg else null, nums)
            }
        }
        page?.let { doc.finishPage(it) }
        val f = File(dir(ctx), safe(r.title) + ".pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    /** 카톡 등으로 보내기 */
    fun share(ctx: Context, f: File, mime: String, title: String) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "결산보고 보내기").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
