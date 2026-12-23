package com.suna.speaker.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.suna.speaker.core.Direction
import org.json.JSONArray
import org.json.JSONObject

/** Payment history. Lives only in this app's private storage on this phone. */
class Store(c: Context) : SQLiteOpenHelper(c, "suna.db", null, 3) {
    /** Goes up with every change, so the screen can tell when nothing needs redrawing. */
    @Volatile var revision = 0
        private set

    init { setWriteAheadLoggingEnabled(true) } // faster saves, and reads never wait for them

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE tx(id INTEGER PRIMARY KEY AUTOINCREMENT, pkg TEXT NOT NULL, label TEXT NOT NULL, brand TEXT,
            received INTEGER NOT NULL, paisa INTEGER NOT NULL, party TEXT, txn TEXT, at INTEGER NOT NULL,
            spoken INTEGER NOT NULL DEFAULT 0, delay INTEGER, print TEXT NOT NULL UNIQUE,
            deleted INTEGER NOT NULL DEFAULT 0)""")
        db.execSQL(INDEX)
        db.execSQL("CREATE TABLE unread(id INTEGER PRIMARY KEY AUTOINCREMENT, label TEXT NOT NULL, body TEXT NOT NULL, at INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) db.execSQL("ALTER TABLE tx ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
        if (old < 3) { db.execSQL("DROP INDEX IF EXISTS tx_at"); db.execSQL(INDEX) }
    }

    fun add(pkg: String, label: String, brand: String?, dir: Direction, paisa: Long, party: String?, txn: String?, at: Long, print: String): Long =
        writableDatabase.insertWithOnConflict("tx", null, ContentValues().apply {
            put("pkg", pkg); put("label", label); put("brand", brand); put("received", if (dir == Direction.RECEIVED) 1 else 0)
            put("paisa", paisa); put("party", party); put("txn", txn); put("at", at); put("print", print)
        }, SQLiteDatabase.CONFLICT_IGNORE).also { revision++ }

    fun markSpoken(id: Long, delayMs: Long) {
        writableDatabase.update("tx", ContentValues().apply { put("spoken", 1); put("delay", delayMs) }, "id=?", arrayOf("$id")); revision++
    }

    fun recentPrints(): List<String> =
        readableDatabase.rawQuery("SELECT print FROM tx ORDER BY id DESC LIMIT 200", null).use { c ->
            generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList()
        }.reversed()

    fun get(id: Long): JSONObject? = query("id=?", arrayOf("$id"), 1).optJSONObject(0)

    /** Payments from [from] up to, but not including, [to]. A [to] of 0 means no end. */
    fun list(from: Long, to: Long, dir: String, q: String, limit: Int, skip: Int, wallet: String): JSONArray {
        val where = StringBuilder("deleted=0 AND at>=?"); val args = mutableListOf("$from")
        if (to > 0) { where.append(" AND at<?"); args += "$to" }
        if (wallet.isNotEmpty()) { where.append(" AND label=?"); args += wallet }
        if (dir == "in") where.append(" AND received=1")
        if (dir == "out") where.append(" AND received=0")
        if (q.isNotBlank()) {
            val like = "%" + q.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            where.append(" AND (party LIKE ? ESCAPE '\\' OR txn LIKE ? ESCAPE '\\' OR label LIKE ? ESCAPE '\\'")
            args += listOf(like, like, like)
            q.trim().replace(",", "").toLongOrNull()?.let { where.append(" OR paisa/100=$it") }
            where.append(")")
        }
        return query(where.toString(), args.toTypedArray(), limit, skip)
    }

    private fun query(where: String, args: Array<String>, limit: Int, skip: Int = 0, order: String = "at DESC, id DESC"): JSONArray {
        val out = JSONArray()
        readableDatabase.rawQuery("SELECT id,label,brand,received,paisa,party,txn,at,spoken,delay FROM tx WHERE $where ORDER BY $order LIMIT $limit OFFSET $skip", args).use { c ->
            while (c.moveToNext()) out.put(JSONObject()
                .put("id", c.getLong(0)).put("label", c.getString(1)).put("brand", c.getString(2) ?: "")
                .put("received", c.getInt(3) == 1).put("paisa", c.getLong(4)).put("party", c.getString(5) ?: "")
                .put("txn", c.getString(6) ?: "").put("at", c.getLong(7)).put("spoken", c.getInt(8) == 1)
                .put("delay", if (c.isNull(9)) -1 else c.getLong(9)))
        }
        return out
    }

    fun totals(from: Long): JSONObject =
        readableDatabase.rawQuery("SELECT IFNULL(SUM(received*paisa),0), IFNULL(SUM(received),0), IFNULL(SUM((1-received)*paisa),0), IFNULL(SUM(1-received),0) FROM tx WHERE deleted=0 AND at>=?", arrayOf("$from")).use {
            it.moveToFirst()
            JSONObject().put("in", it.getLong(0)).put("inCount", it.getInt(1)).put("out", it.getLong(2)).put("outCount", it.getInt(3))
        }

    /** Totals between two times for one wallet, or for every wallet when the name is empty. A [to] of 0 means no end. */
    fun walletTotals(wallet: String, from: Long, to: Long): JSONObject =
        readableDatabase.rawQuery("SELECT IFNULL(SUM(received*paisa),0), IFNULL(SUM((1-received)*paisa),0), COUNT(*), IFNULL(MIN(at),0), IFNULL(MAX(at),0) FROM tx WHERE deleted=0 AND at>=?" +
            (if (to > 0) " AND at<?" else "") + (if (wallet.isEmpty()) "" else " AND label=?"),
            listOfNotNull("$from", if (to > 0) "$to" else null, wallet.ifEmpty { null }).toTypedArray()).use {
            it.moveToFirst()
            JSONObject().put("in", it.getLong(0)).put("out", it.getLong(1)).put("n", it.getInt(2)).put("first", it.getLong(3)).put("last", it.getLong(4))
        }

    /** Hands over payments one by one, newest first, for a file. */
    inline fun each(from: Long, to: Long, wallet: String, limit: Int, use: (at: Long, received: Boolean, paisa: Long, party: String, label: String, txn: String) -> Unit) =
        readableDatabase.rawQuery("SELECT at,received,paisa,party,label,txn FROM tx WHERE deleted=0 AND at>=? AND at<?" +
            (if (wallet.isEmpty()) "" else " AND label=?") + " ORDER BY at DESC, id DESC LIMIT $limit",
            listOfNotNull("$from", "$to", wallet.ifEmpty { null }).toTypedArray()).use { c ->
            while (c.moveToNext()) use(c.getLong(0), c.getInt(1) == 1, c.getLong(2), c.getString(3) ?: "", c.getString(4), c.getString(5) ?: "")
        }

    /** Every wallet that has payments in history. */
    fun wallets(): JSONArray =
        readableDatabase.rawQuery("SELECT DISTINCT label FROM tx WHERE deleted=0 ORDER BY label", null).use { c ->
            JSONArray().also { while (c.moveToNext()) it.put(c.getString(0)) }
        }

    /** Each wallet name in the database with the app it came from. */
    fun walletApps(): Map<String, String> =
        readableDatabase.rawQuery("SELECT label, MAX(pkg) FROM tx GROUP BY label", null).use { c ->
            HashMap<String, String>().also { while (c.moveToNext()) it[c.getString(0)] = c.getString(1) }
        }

    // Deleting is two steps. "deleted" holds the time a payment was removed from history, or 0.
    // In all three calls an empty list means every payment. Any number of payments is one statement.
    fun delete(ids: List<Long>) = mark(System.currentTimeMillis(), "deleted=0" + pick(ids))
    fun restore(ids: List<Long>) = mark(0, "deleted>0" + pick(ids))
    /** Gone for good. Only payments in deleted history, and only from before [before]: newer ones are skipped, whatever the screen asks for. */
    fun erase(ids: List<Long>, before: Long) { writableDatabase.delete("tx", "deleted>0 AND at<$before" + pick(ids), null); revision++ }
    /** Gone for good, from history and deleted history. */
    fun eraseOld(before: Long) { writableDatabase.delete("tx", "at<$before", null); revision++ }
    /** How many payments in deleted history are from before this time, with the first and last of them. */
    fun deletedBefore(before: Long): Triple<Int, Long, Long> =
        readableDatabase.rawQuery("SELECT COUNT(*), IFNULL(MIN(at),0), IFNULL(MAX(at),0) FROM tx WHERE deleted>0 AND at<$before", null).use {
            it.moveToFirst(); Triple(it.getInt(0), it.getLong(1), it.getLong(2))
        }
    fun deleted(): JSONArray = query("deleted>0", emptyArray(), 1000, 0, "deleted DESC, at DESC")
    fun deletedCount(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM tx WHERE deleted>0", null).use { it.moveToFirst(); it.getInt(0) }

    private fun pick(ids: List<Long>) = if (ids.isEmpty()) "" else " AND id IN (${ids.joinToString(",")})"
    private fun mark(time: Long, where: String) {
        writableDatabase.update("tx", ContentValues().apply { put("deleted", time) }, where, null); revision++
    }

    fun addUnread(label: String, body: String, at: Long) {
        writableDatabase.insert("unread", null, ContentValues().apply { put("label", label); put("body", body.take(400)); put("at", at) })
        writableDatabase.execSQL("DELETE FROM unread WHERE id NOT IN (SELECT id FROM unread ORDER BY id DESC LIMIT 20)"); revision++
    }

    fun unread(): JSONArray {
        val out = JSONArray()
        readableDatabase.rawQuery("SELECT label,body,at FROM unread ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) out.put(JSONObject().put("label", c.getString(0)).put("body", c.getString(1)).put("at", c.getLong(2)))
        }
        return out
    }

    fun clearUnread() { writableDatabase.delete("unread", null, null); revision++ }

    private companion object { const val INDEX = "CREATE INDEX tx_live ON tx(deleted, at)" }
}
