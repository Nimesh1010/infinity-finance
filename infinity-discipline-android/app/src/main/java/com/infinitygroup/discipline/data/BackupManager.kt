package com.infinitygroup.discipline.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import com.infinitygroup.discipline.security.PasswordCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.crypto.AEADBadTagException

enum class RestoreError { NOT_A_BACKUP, WRONG_PASSWORD, NEWER_VERSION, UNREADABLE }
class RestoreException(val reason: RestoreError) : Exception()

/** Writes and reads password-protected copies of every table. Nothing is written unencrypted. */
class BackupManager(private val context: Context, private val db: InfinityDatabase, private val settings: SettingsStore) {

    suspend fun export(target: Uri, password: String) = withContext(Dispatchers.IO) {
        val encrypted = PasswordCrypto.encrypt(dump().toString().toByteArray(), password)
        context.contentResolver.openOutputStream(target, "wt")?.use { it.write(encrypted) } ?: throw IOException("No output")
    }

    suspend fun restore(source: Uri, password: String) = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(source)?.use { it.readBytes() } ?: throw RestoreException(RestoreError.UNREADABLE)
        val json = try {
            JSONObject(String(PasswordCrypto.decrypt(bytes, password)))
        } catch (_: PasswordCrypto.NotABackup) {
            throw RestoreException(RestoreError.NOT_A_BACKUP)
        } catch (_: AEADBadTagException) {
            throw RestoreException(RestoreError.WRONG_PASSWORD)
        }
        load(json)
    }

    suspend fun dump(): JSONObject = db.withTransaction {
        val sql = db.openHelper.writableDatabase
        val tables = JSONObject()
        for (table in InfinityDatabase.TABLES) {
            val rows = JSONArray()
            sql.query("SELECT * FROM `$table`").use { c ->
                while (c.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until c.columnCount) row.put(
                        c.getColumnName(i),
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                            Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                            Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                            else -> c.getString(i)
                        },
                    )
                    rows.put(row)
                }
            }
            tables.put(table, rows)
        }
        JSONObject().put("schema", InfinityDatabase.VERSION).put("tables", tables)
    }

    /** Replaces everything in one transaction, so a failure leaves the current data untouched. */
    suspend fun load(json: JSONObject) {
        if (json.getInt("schema") > InfinityDatabase.VERSION) throw RestoreException(RestoreError.NEWER_VERSION)
        val tables = json.getJSONObject("tables")
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            InfinityDatabase.TABLES.asReversed().forEach { sql.execSQL("DELETE FROM `$it`") }
            for (table in InfinityDatabase.TABLES) {
                val rows = tables.optJSONArray(table) ?: continue
                for (r in 0 until rows.length()) {
                    val row = rows.getJSONObject(r)
                    val values = ContentValues()
                    for (key in row.keys()) when (val v = row.get(key)) {
                        JSONObject.NULL -> values.putNull(key)
                        is Int -> values.put(key, v.toLong())
                        is Long -> values.put(key, v)
                        is Number -> values.put(key, v.toDouble())
                        else -> values.put(key, v.toString())
                    }
                    sql.insert(table, SQLiteDatabase.CONFLICT_ABORT, values)
                }
            }
        }
        settings.setOnboarded(true)
    }
}
