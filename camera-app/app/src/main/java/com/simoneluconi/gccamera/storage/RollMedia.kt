package com.simoneluconi.gccamera.storage

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.FileOutputStream

/** Exact stable-name lookup, including the app's unpublished MediaStore entries. */
internal class RollMedia(private val context:Context) {
    private val resolver=context.contentResolver
    data class Existing(val uri:Uri,val pending:Boolean,val owner:String?,val path:String?)
    @Suppress("DEPRECATION")
    fun find(name:String):List<Existing> {
        val result=ArrayList<Existing>()
        for(volume in MediaStore.getExternalVolumeNames(context)) {
            val collection=MediaStore.Images.Media.getContentUri(volume)
            resolver.query(MediaStore.setIncludePending(collection),
                arrayOf(MediaStore.Images.Media._ID,MediaStore.MediaColumns.IS_PENDING,
                    MediaStore.MediaColumns.OWNER_PACKAGE_NAME,MediaStore.MediaColumns.RELATIVE_PATH),
                "${MediaStore.MediaColumns.DISPLAY_NAME}=?",arrayOf(name),null)?.use {c->
                while(c.moveToNext())result.add(Existing(ContentUris.withAppendedId(collection,c.getLong(0)),c.getInt(1)==1,c.getString(2),c.getString(3)))
            } ?: error("Cannot check existing media")
        }
        return result
    }
    fun name(f:RollFrame)="GC_ROLL_${f.rollId.replace("-","")}_${"%02d".format(java.util.Locale.US,f.number)}.jpg"
    fun actualName(uri:Uri):String?=resolver.query(uri,arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),null,null,null)?.use {
        if(it.moveToFirst())it.getString(0) else null
    }
    fun publish(uri:Uri) {
        check(resolver.update(uri,ContentValues().apply {put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)==1)
    }
    /** Never delete a published row, including one whose publication call threw after success. */
    fun deleteOwnPending(uri:Uri):Boolean {
        val isOwnPending=resolver.query(uri,arrayOf(MediaStore.MediaColumns.IS_PENDING,MediaStore.MediaColumns.OWNER_PACKAGE_NAME),
            null,null,null)?.use {it.moveToFirst() && it.getInt(0)==1 && it.getString(1)==context.packageName}==true
        return isOwnPending && resolver.delete(uri,null,null)==1
    }
    /** Explicit fsync before visibility; close the descriptor before validation. */
    fun writeSynced(uri:Uri,write:(FileOutputStream)->Unit) {
        val p=checkNotNull(resolver.openFileDescriptor(uri,"w"))
        ParcelFileDescriptor.AutoCloseOutputStream(p).use {out->write(out);out.fd.sync()}
    }
}
