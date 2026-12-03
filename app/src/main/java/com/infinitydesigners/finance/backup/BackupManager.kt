package com.infinitydesigners.finance.backup

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.core.TxnType
import com.infinitydesigners.finance.data.AccountEntity
import com.infinitydesigners.finance.data.AppDatabase
import com.infinitydesigners.finance.data.CategoryEntity
import com.infinitydesigners.finance.data.InvestmentView
import com.infinitydesigners.finance.data.TxnEntity
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupManager {
    private val MAGIC = "IFBK1".toByteArray()
    private val SQLITE = "SQLite format 3".toByteArray()

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = f.generateSecret(PBEKeySpec(password.toCharArray(), salt, 120_000, 256)).encoded
        return SecretKeySpec(bytes, "AES")
    }

    /** Full database backup to a user-chosen location (Storage Access Framework / Google Drive). */
    fun backup(context: Context, uri: Uri, password: String?) {
        val db = AppDatabase.get(context)
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        val raw = context.getDatabasePath(AppDatabase.NAME).readBytes()
        val out = if (password.isNullOrEmpty()) raw else {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
            MAGIC + salt + iv + c.doFinal(raw)
        }
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(out) } ?: error("Cannot write to the selected file")
    }

    fun isEncrypted(context: Context, uri: Uri): Boolean {
        val head = context.contentResolver.openInputStream(uri)?.use { s -> ByteArray(5).also { s.read(it) } } ?: return false
        return head.contentEquals(MAGIC)
    }

    /**
     * Replaces the whole database with the backup (no merging, so no duplicate records).
     * The caller must restart the app afterwards.
     */
    fun restore(context: Context, uri: Uri, password: String?) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot read the selected file")
        val plain = if (bytes.size > 33 && bytes.copyOfRange(0, 5).contentEquals(MAGIC)) {
            if (password.isNullOrEmpty()) error("This backup is encrypted. Enter its password.")
            val salt = bytes.copyOfRange(5, 21); val iv = bytes.copyOfRange(21, 33)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
            try { c.doFinal(bytes, 33, bytes.size - 33) } catch (e: Exception) { error("Wrong password or damaged backup.") }
        } else bytes
        if (plain.size < 100 || !plain.copyOfRange(0, SQLITE.size).contentEquals(SQLITE)) error("This file is not an Infinity Finance backup.")
        AppDatabase.closeInstance()
        val path = context.getDatabasePath(AppDatabase.NAME)
        File(path.path + "-wal").delete(); File(path.path + "-shm").delete()
        path.writeBytes(plain)
    }

    fun csvEscape(s: String): String = if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s

    fun transactionsCsv(txns: List<TxnEntity>, cats: Map<Long, CategoryEntity>, accounts: Map<Long, AccountEntity>): String {
        val sb = StringBuilder("Date,Type,Amount LKR,Currency,Original amount,FX rate,Fee,Category,Account,To account,Merchant,Notes,Business,Essential,Emergency\n")
        for (t in txns.sortedBy { it.dateTime }) {
            sb.append(listOf(
                Dates.fmtMillis(t.dateTime), TxnType.label(t.type), Money.plain(t.amount), t.currency, Money.plain(t.originalAmount),
                Money.rateToString(t.fxRate), Money.plain(t.feeAmount), t.categoryId?.let { cats[it]?.name } ?: "",
                t.accountId?.let { accounts[it]?.name } ?: "", t.toAccountId?.let { accounts[it]?.name } ?: "",
                t.merchant, t.notes, t.isBusiness.toString(), t.isEssential.toString(), t.isEmergency.toString(),
            ).joinToString(",") { csvEscape(it) }).append('\n')
        }
        return sb.toString()
    }

    fun investmentsCsv(v: List<InvestmentView>): String {
        val sb = StringBuilder("Name,Bank,Type,Status,Current value,Rate %,Start,Days,Maturity date,Expected gross,Expected net,Expected maturity,Interest received\n")
        for (i in v) sb.append(listOf(
            i.inv.name, i.inv.bank, i.inv.type, i.inv.status, Money.plain(i.currentValue), Money.rateToString(i.currentRate),
            Dates.fmtDay(i.inv.startEpochDay), i.inv.durationDays.toString(), i.maturityDate?.let { Dates.fmt(it) } ?: "",
            Money.plain(i.expectedGross), Money.plain(i.expectedNet), Money.plain(i.expectedMaturity), Money.plain(i.interestCredited),
        ).joinToString(",") { csvEscape(it) }).append('\n')
        return sb.toString()
    }

    fun writeShareFile(context: Context, name: String, content: ByteArray): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        return File(dir, name).apply { writeBytes(content) }
    }

    fun share(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(i, "Share ${file.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Simple A4 PDF report made of titled sections of label/value rows. */
    fun pdf(context: Context, fileName: String, title: String, sections: List<Pair<String, List<Pair<String, String>>>>): File {
        val doc = PdfDocument()
        val w = 595; val h = 842; val margin = 40f
        val titleP = Paint().apply { textSize = 20f; isFakeBoldText = true; color = Color.rgb(10, 25, 47) }
        val headP = Paint().apply { textSize = 13f; isFakeBoldText = true; color = Color.rgb(16, 150, 110) }
        val textP = Paint().apply { textSize = 10.5f; color = Color.DKGRAY }
        val valP = Paint().apply { textSize = 10.5f; color = Color.BLACK; textAlign = Paint.Align.RIGHT }
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
        var y = margin + 10
        page.canvas.drawText(title, margin, y, titleP); y += 18
        page.canvas.drawText("Infinity Finance · generated ${Dates.fmt(Dates.today())}", margin, y, textP); y += 24
        for ((head, rows) in sections) {
            if (y > h - 80) { doc.finishPage(page); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create()); y = margin + 10 }
            page.canvas.drawText(head, margin, y, headP); y += 16
            for ((k, v) in rows) {
                if (y > h - margin) { doc.finishPage(page); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create()); y = margin + 10 }
                page.canvas.drawText(k.take(70), margin + 6, y, textP)
                page.canvas.drawText(v, w - margin, y, valP)
                y += 14
            }
            y += 12
        }
        doc.finishPage(page)
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val f = File(dir, fileName)
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }
}

/** Minimal RFC-4180 CSV parser for bank statements. */
object Csv {
    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { cell.append('"'); i++ } else quoted = false
                } else cell.append(ch)
            } else when (ch) {
                '"' -> quoted = true
                ',' -> { row.add(cell.toString().trim()); cell.setLength(0) }
                '\n', '\r' -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    row.add(cell.toString().trim()); cell.setLength(0)
                    if (row.any { it.isNotEmpty() }) rows.add(row)
                    row = mutableListOf()
                }
                else -> cell.append(ch)
            }
            i++
        }
        row.add(cell.toString().trim())
        if (row.any { it.isNotEmpty() }) rows.add(row)
        return rows
    }
}
