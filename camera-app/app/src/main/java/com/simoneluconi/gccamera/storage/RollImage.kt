package com.simoneluconi.gccamera.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.content.ContentResolver
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.InputStream
import androidx.exifinterface.media.ExifInterface

/** Display only. Never reuse a descriptor that an EXIF parser may have advanced. */
internal object RollImage {
    fun developed(resolver:ContentResolver,uri:Uri,limit:Int):Bitmap =
        decode(limit,{ImageDecoder.createSource(resolver,uri)}) {checkNotNull(resolver.openInputStream(uri))}

    fun original(file:File,limit:Int):Bitmap =
        decode(limit,{ImageDecoder.createSource(file)}) {file.inputStream()}

    private fun decode(limit:Int,source:()->ImageDecoder.Source,open:()->InputStream):Bitmap {
        require(limit in 1..1280)
        try {
            // Android's decoder handles embedded orientation. Never rotate this bitmap again.
            return ImageDecoder.decodeBitmap(source()) {decoder,info,_ ->
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)
                decoder.setMemorySizePolicy(ImageDecoder.MEMORY_POLICY_LOW_RAM)
                val edge=maxOf(info.size.width,info.size.height)
                check(edge>0)
                decoder.setTargetSampleSize(1+(edge-1)/limit)
            }
        } catch(e:Exception) {
            Log.w("GcRoll","preview decoder=platform error=${e.javaClass.simpleName} retry=stream")
        }
        // Independently reopen at byte zero for every pass, including non-seekable providers.
        val orientation=try {
            open().use {ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,1)}
        } catch(e:Exception) {
            Log.w("GcRoll","preview EXIF error=${e.javaClass.simpleName} using stored pixels")
            1
        }
        val opts=BitmapFactory.Options().apply {inJustDecodeBounds=true}
        open().use {BitmapFactory.decodeStream(it,null,opts)}
        check(opts.outWidth>0 && opts.outHeight>0)
        var sample=1
        while(maxOf(opts.outWidth,opts.outHeight).toLong()>limit.toLong()*sample) sample*=2
        val pixels=BitmapFactory.Options().apply {
            inSampleSize=sample
            inPreferredConfig=Bitmap.Config.RGB_565
        }
        val bmp=checkNotNull(open().use {BitmapFactory.decodeStream(it,null,pixels)})
        val matrix=Matrix()
        when(orientation) {
            2->matrix.setScale(-1f,1f)
            3->matrix.setRotate(180f)
            4->matrix.setScale(1f,-1f)
            5->{matrix.setRotate(90f);matrix.postScale(-1f,1f)}
            6->matrix.setRotate(90f)
            7->{matrix.setRotate(-90f);matrix.postScale(-1f,1f)}
            8->matrix.setRotate(-90f)
        }
        if(matrix.isIdentity)return bmp
        return try {
            Bitmap.createBitmap(bmp,0,0,bmp.width,bmp.height,matrix,true).also {if(it!==bmp)bmp.recycle()}
        } catch(t:Throwable) {bmp.recycle();throw t}
    }
}

/** Geometry shared by the print sheet and its tap targets. */
internal class SheetGrid(val count:Int) {
    val columns=if(count<=12)4 else 6
    val cellWidth=192
    val cellHeight=166
    val margin=24
    val header=88
    val width=columns*cellWidth+margin*2
    val height=header+((count+columns-1)/columns)*cellHeight+margin
    fun frameAt(x:Int,y:Int):Int? {
        if(x !in margin until width-margin || y !in header until height-margin)return null
        val index=(y-header)/cellHeight*columns+(x-margin)/cellWidth
        return index.takeIf {it in 0 until count}
    }
}
