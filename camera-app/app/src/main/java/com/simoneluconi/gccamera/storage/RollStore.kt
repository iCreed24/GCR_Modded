package com.simoneluconi.gccamera.storage

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One loaded roll, immutable film identity; exposed rolls can wait in the lab. */
data class FilmRoll(
    val id: String, val name: String, val loadedFilm: String, val profile: String,
    val recipe: String?, val recipeId: String?, val manualAdvance: Boolean,
    val needsAdvance: Boolean, val startedAt: Long, val finishedAt: Long?,
    val count: Int, val pending: Boolean, val developed: Int, val dateImprint: Boolean, val capacity: Int = 36, val printOptions: Int = 0,
) {
    val canExpose get() = finishedAt==null && count<capacity && !needsAdvance && !pending
    val ready get() = finishedAt!=null && !pending && count in 1..capacity && count==developed
}
data class RollCapture(val rollId: String, val rollName: String, val captureId: String)
data class RollFrame(val id: String, val rollId: String, val number: Int, val path: String,
    val volume: String, val folder: String, val takenAt: Long, val style: Int,
    val recipe: String?, val quality: Int, val bytes: Long, val committed: Boolean,
    val output: String?, val outputBytes: Long, val discarded: Boolean, val imprintDate: String?)

class RollStore private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "film_rolls.db", null, 3) {
    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE rolls (
            id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, loaded_film TEXT NOT NULL,
            profile TEXT NOT NULL, recipe TEXT, recipe_id TEXT,
            manual_advance INTEGER NOT NULL CHECK(manual_advance IN (0,1)),
            print_options INTEGER NOT NULL DEFAULT 0 CHECK(print_options BETWEEN 0 AND 1023),
            capacity INTEGER NOT NULL DEFAULT 36 CHECK(capacity IN (12,24,36)),
            date_imprint INTEGER NOT NULL DEFAULT 0 CHECK(date_imprint IN (0,1)),
            needs_advance INTEGER NOT NULL DEFAULT 0 CHECK(needs_advance IN (0,1)),
            started_at INTEGER NOT NULL, finished_at INTEGER, active_key INTEGER UNIQUE,
            CHECK(active_key IS NULL OR active_key=1),
            CHECK((active_key IS NOT NULL AND finished_at IS NULL) OR
                  (active_key IS NULL AND finished_at IS NOT NULL))
        )""")
        db.execSQL("""CREATE TABLE frames (
            id TEXT PRIMARY KEY NOT NULL, roll_id TEXT NOT NULL REFERENCES rolls(id),
            frame_no INTEGER NOT NULL CHECK(frame_no BETWEEN 1 AND 36),
            path TEXT NOT NULL, volume TEXT NOT NULL, folder TEXT NOT NULL,
            taken_at INTEGER NOT NULL, style INTEGER NOT NULL, recipe TEXT,
            quality INTEGER NOT NULL, bytes INTEGER NOT NULL DEFAULT 0,
            committed INTEGER NOT NULL DEFAULT 0 CHECK(committed IN (0,1)),
            output TEXT, output_bytes INTEGER NOT NULL DEFAULT 0,
            imprint_date TEXT,
            discarded INTEGER NOT NULL DEFAULT 0 CHECK(discarded IN (0,1)),
            CHECK(committed=0 OR bytes>0),
            CHECK((output IS NULL AND output_bytes=0) OR
                  (committed=1 AND output IS NOT NULL AND output_bytes>0)),
            CHECK(discarded=0 OR output IS NOT NULL),
            UNIQUE(roll_id,frame_no)
        )""")
        guardLength(db)
    }
    private fun guardLength(db:SQLiteDatabase) {
        db.execSQL("""CREATE TRIGGER roll_length BEFORE INSERT ON frames
            WHEN NEW.frame_no > (SELECT capacity FROM rolls WHERE id=NEW.roll_id)
            BEGIN SELECT RAISE(ABORT, 'Roll is full'); END""")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion in 1..2 && newVersion==3) {"Unsupported film roll migration: $oldVersion -> $newVersion"}
        if(oldVersion==1) {
            db.execSQL("ALTER TABLE rolls ADD COLUMN date_imprint INTEGER NOT NULL DEFAULT 0 CHECK(date_imprint IN (0,1))")
            db.execSQL("ALTER TABLE frames ADD COLUMN imprint_date TEXT")
        }
        db.execSQL("ALTER TABLE rolls ADD COLUMN print_options INTEGER NOT NULL DEFAULT 0 CHECK(print_options BETWEEN 0 AND 1023)")
        db.execSQL("ALTER TABLE rolls ADD COLUMN capacity INTEGER NOT NULL DEFAULT 36 CHECK(capacity IN (12,24,36))")
        guardLength(db)
    }
    private val columns = """r.id,r.name,r.loaded_film,r.profile,r.recipe,r.recipe_id,
        r.manual_advance,r.needs_advance,r.started_at,r.finished_at,
        (SELECT COUNT(*) FROM frames f WHERE f.roll_id=r.id AND f.committed=1),
        EXISTS(SELECT 1 FROM frames f WHERE f.roll_id=r.id AND f.committed=0),
        (SELECT COUNT(*) FROM frames f WHERE f.roll_id=r.id AND f.output IS NOT NULL AND f.output_bytes>0),r.date_imprint,r.capacity,r.print_options"""
    private fun Cursor.roll() = FilmRoll(getString(0),getString(1),getString(2),getString(3),
        getString(4),getString(5),getInt(6)==1,getInt(7)==1,getLong(8),
        if(isNull(9)) null else getLong(9),getInt(10),getInt(11)==1,getInt(12),getInt(13)==1,getInt(14),getInt(15))
    private fun query(where:String,args:Array<String>?=null) = readableDatabase.rawQuery(
        "SELECT $columns FROM rolls r $where",args).use { c -> buildList { while(c.moveToNext()) add(c.roll()) } }
    fun active() = query("WHERE r.active_key=1").firstOrNull()
    fun get(id:String) = query("WHERE r.id=?",arrayOf(id)).firstOrNull()
    fun archive(offset:Int=0) = query("WHERE r.finished_at IS NOT NULL ORDER BY r.started_at DESC LIMIT 40 OFFSET ?",arrayOf(offset.toString()))
    fun start(name:String, film:String, profile:String, recipe:String?, recipeId:String?, manual:Boolean, dateImprint:Boolean=false, capacity:Int=36, printOptions:Int=0): FilmRoll {
        val clean=name.trim()
        require(clean.isNotEmpty() && clean.length<=40 && clean.none { it.isISOControl() })
        val id=UUID.randomUUID().toString()
        writableDatabase.insertOrThrow("rolls",null,ContentValues().apply {
            put("print_options",printOptions); put("capacity",capacity); put("id",id); put("name",clean); put("loaded_film",film.take(80)); put("profile",profile)
            put("recipe",recipe); put("recipe_id",recipeId); put("manual_advance",if(manual) 1 else 0); put("date_imprint",if(dateImprint) 1 else 0)
            put("started_at",System.currentTimeMillis()); put("active_key",1)
        })
        return get(id)!!
    }
    /** Restore only new, finished rolls. All verified file references appear atomically. */
    internal fun restore(roll:FilmRoll,frames:List<RollFrame>) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            check(roll.finishedAt!=null && frames.size in 1..roll.capacity && get(roll.id)==null)
            db.insertOrThrow("rolls",null,ContentValues().apply {
                put("print_options",roll.printOptions);put("capacity",roll.capacity);put("id",roll.id);put("name",roll.name);put("loaded_film",roll.loadedFilm)
                put("profile",roll.profile);put("recipe",roll.recipe);put("recipe_id",roll.recipeId)
                put("manual_advance",if(roll.manualAdvance)1 else 0);put("date_imprint",if(roll.dateImprint)1 else 0)
                put("started_at",roll.startedAt);put("finished_at",checkNotNull(roll.finishedAt));putNull("active_key")
            })
            for(f in frames) {
                check(f.rollId==roll.id && f.number in 1..roll.capacity && f.committed && f.bytes>0)
                db.insertOrThrow("frames",null,ContentValues().apply {
                    put("id",f.id);put("roll_id",f.rollId);put("frame_no",f.number)
                    put("path",f.path);put("volume",f.volume);put("folder",f.folder)
                    put("taken_at",f.takenAt);put("style",f.style);put("recipe",f.recipe)
                    put("quality",f.quality);put("bytes",f.bytes);put("committed",1)
                    put("output",f.output);put("output_bytes",f.outputBytes);put("discarded",if(f.discarded)1 else 0)
                    put("imprint_date",f.imprintDate)
                })
            }
            db.setTransactionSuccessful()
        } finally {db.endTransaction()}
    }
    internal fun containsFrame(id:String):Boolean=readableDatabase.rawQuery(
        "SELECT 1 FROM frames WHERE id=?",arrayOf(id)).use {it.moveToFirst()}
    fun finish(id:String):Boolean = writableDatabase.update("rolls",ContentValues().apply {
        putNull("active_key"); put("finished_at",System.currentTimeMillis()); put("needs_advance",0)
    },"id=? AND active_key=1 AND NOT EXISTS(SELECT 1 FROM frames WHERE roll_id=? AND committed=0)",arrayOf(id,id))==1
    fun advance(id:String):Boolean = writableDatabase.update("rolls",ContentValues().apply {
        put("needs_advance",0)
    },"id=? AND active_key=1 AND needs_advance=1",arrayOf(id))==1
    fun frames(id:String):List<RollFrame> = readFrames("roll_id=?",arrayOf(id))
    fun frame(rollId:String,frameId:String):RollFrame =
        readFrames("roll_id=? AND id=?",arrayOf(rollId,frameId)).single()
    private fun readFrames(where:String,args:Array<String>):List<RollFrame> = readableDatabase.rawQuery("""SELECT id,roll_id,frame_no,path,
        volume,folder,taken_at,style,recipe,quality,bytes,committed,output,output_bytes,discarded,imprint_date
        FROM frames WHERE $where ORDER BY frame_no""",args).use { c ->
        buildList { while(c.moveToNext()) add(RollFrame(c.getString(0),c.getString(1),c.getInt(2),
            c.getString(3),c.getString(4),c.getString(5),c.getLong(6),c.getInt(7),c.getString(8),
            c.getInt(9),c.getLong(10),c.getInt(11)==1,c.getString(12),c.getLong(13),c.getInt(14)==1,c.getString(15))) }
    }
    /** Private filename reservation precedes the atomic rename. Pending rows block new captures. */
    fun reserve(c:RollCapture,path:String,volume:String,folder:String,takenAt:Long,style:Int,recipe:String?,quality:Int) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            val roll=get(c.rollId) ?: error("Unknown roll")
            check(roll.canExpose)
            db.insertOrThrow("frames",null,ContentValues().apply {
                put("id",c.captureId); put("roll_id",c.rollId); put("frame_no",roll.count+1)
                put("path",path); put("volume",volume); put("folder",folder); put("taken_at",takenAt)
                put("style",style); put("recipe",recipe); put("quality",quality)
                if(roll.dateImprint) put("imprint_date",SimpleDateFormat("yy.MM.dd",Locale.US).format(Date(takenAt)))
            })
            db.setTransactionSuccessful()
        } finally {db.endTransaction()}
    }
    fun prepared(id:String,bytes:Long) {
        check(bytes>0 && writableDatabase.update("frames",ContentValues().apply { put("bytes",bytes) },
            "id=? AND committed=0",arrayOf(id))==1)
    }
    fun commit(frame:RollFrame) {
        val db=writableDatabase
        db.beginTransaction()
        try {
            check(File(frame.path).length()==frame.bytes && frame.bytes>0)
            if(db.update("frames",ContentValues().apply {put("committed",1)},
                    "id=? AND committed=0",arrayOf(frame.id))==1) {
                val roll=checkNotNull(active())
                check(!roll.pending)
                check(roll.id==frame.rollId && frame.number==roll.count && roll.count<=roll.capacity)
                if(frame.number==roll.capacity) {
                    db.update("rolls",ContentValues().apply {
                        putNull("active_key"); put("finished_at",System.currentTimeMillis()); put("needs_advance",0)
                    },"id=? AND active_key=1",arrayOf(frame.rollId))
                } else db.update("rolls",ContentValues().apply {put("needs_advance",1)},
                    "id=? AND active_key=1 AND manual_advance=1",arrayOf(frame.rollId))
            }
            db.setTransactionSuccessful()
        } finally {db.endTransaction()}
    }
    fun abortPending(id:String) { writableDatabase.delete("frames","id=? AND committed=0",arrayOf(id)) }
    fun markDeveloped(id:String,uri:String,bytes:Long) {
        check(bytes>0 && writableDatabase.update("frames",ContentValues().apply {put("output",uri);put("output_bytes",bytes)},
            "id=? AND committed=1 AND output IS NULL AND output_bytes=0",arrayOf(id))==1)
    }
    fun markDiscarded(id:String) {
        check(writableDatabase.update("frames",ContentValues().apply {put("discarded",1)},
            "id=? AND output IS NOT NULL AND output_bytes>0",arrayOf(id))==1)
    }
    companion object {
        @Volatile private var instance:RollStore?=null
        fun get(context:Context):RollStore=instance ?: synchronized(this) {
            instance ?: RollStore(context).also {instance=it}
        }
    }
}
