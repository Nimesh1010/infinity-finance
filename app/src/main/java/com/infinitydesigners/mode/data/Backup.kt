package com.infinitydesigners.mode.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.infinitydesigners.mode.security.BackupCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Full export / import of every table as JSON. Optionally encrypted with a password
 * (PBKDF2 + AES-256-GCM). Import replaces all current data.
 */
object Backup {
    private val TABLES = listOf(
        "settings", "assessments", "programs", "tasks", "habits", "habit_logs", "checkins",
        "emotion_entries", "thought_records", "journal", "sessions", "weekly_reviews", "goals",
    )
    private const val FORMAT = "mode-backup"

    class WrongPassword : Exception("Incorrect password")
    class NeedsPassword : Exception("This backup is encrypted. Enter its password.")
    class InvalidFile(msg: String) : Exception(msg)

    suspend fun export(context: Context, repo: Repository, uri: Uri, password: String?) = withContext(Dispatchers.IO) {
        val db = repo.db.openHelper.readableDatabase
        val tables = JSONObject()
        for (t in TABLES) {
            val rows = JSONArray()
            db.query("SELECT * FROM `$t`").use { c ->
                while (c.moveToNext()) {
                    val o = JSONObject()
                    for (i in 0 until c.columnCount) {
                        val name = c.getColumnName(i)
                        // Device-specific secrets never leave the device.
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> o.put(name, JSONObject.NULL)
                            Cursor.FIELD_TYPE_INTEGER -> o.put(name, c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> o.put(name, c.getDouble(i))
                            else -> o.put(name, c.getString(i))
                        }
                    }
                    rows.put(o)
                }
            }
            tables.put(t, rows)
        }
        val payload = JSONObject().put("tables", tables).toString()
        val out = JSONObject().put("format", FORMAT).put("version", 1).put("createdAt", System.currentTimeMillis())
        if (!password.isNullOrEmpty()) {
            val (salt, iv, data) = BackupCrypto.encrypt(password, payload)
            out.put("encrypted", true).put("salt", salt).put("iv", iv).put("data", data)
        } else {
            out.put("encrypted", false).put("data", JSONObject(payload))
        }
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(out.toString().toByteArray(Charsets.UTF_8)) }
            ?: throw InvalidFile("Could not write to the chosen file.")
    }

    /** Returns true when the file is an encrypted backup. */
    suspend fun isEncrypted(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        read(context, uri).optBoolean("encrypted", false)
    }

    private fun read(context: Context, uri: Uri): JSONObject {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw InvalidFile("Could not open the file.")
        val o = try { JSONObject(text) } catch (e: Exception) { throw InvalidFile("This is not a MODE backup file.") }
        if (o.optString("format") != FORMAT) throw InvalidFile("This is not a MODE backup file.")
        return o
    }

    suspend fun import(context: Context, repo: Repository, uri: Uri, password: String?) = withContext(Dispatchers.IO) {
        val o = read(context, uri)
        val payload: JSONObject = if (o.optBoolean("encrypted")) {
            if (password.isNullOrEmpty()) throw NeedsPassword()
            val plain = try { BackupCrypto.decrypt(password, o.getString("salt"), o.getString("iv"), o.getString("data")) } catch (e: Exception) { throw WrongPassword() }
            JSONObject(plain)
        } else o.getJSONObject("data")
        val tables = payload.getJSONObject("tables")
        val db = repo.db.openHelper.writableDatabase
        db.beginTransaction()
        try {
            for (t in TABLES) db.execSQL("DELETE FROM `$t`")
            for (t in TABLES) {
                val rows = tables.optJSONArray(t) ?: continue
                for (r in 0 until rows.length()) {
                    val row = rows.getJSONObject(r)
                    val cv = ContentValues()
                    for (k in row.keys()) {
                        when (val v = row.get(k)) {
                            JSONObject.NULL -> cv.putNull(k)
                            is Int -> cv.put(k, v.toLong())
                            is Long -> cv.put(k, v)
                            is Double -> cv.put(k, v)
                            is Boolean -> cv.put(k, if (v) 1L else 0L)
                            else -> cv.put(k, v.toString())
                        }
                    }
                    db.insert(t, SQLiteDatabase.CONFLICT_REPLACE, cv)
                }
            }
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            throw InvalidFile("The backup could not be restored: ${e.message}")
        } finally {
            db.endTransaction()
        }
        // Room's flows observe its own invalidation tracker; notify it of the raw writes.
        repo.db.invalidationTracker.refreshVersionsAsync()
    }
}
