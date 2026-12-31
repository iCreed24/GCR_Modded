package com.simoneluconi.gccamera.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface

/** Consumes one seekable local file. Bounds, EXIF and pixels all refer to the same file. */
internal object RollImage {
    fun decode(file:ParcelFileDescriptor,limit:Int):Bitmap = file.use { source ->
        val fd=source.fileDescriptor
        val orientation=ExifInterface(fd).getAttributeInt(ExifInterface.TAG_ORIENTATION,1)
        val opts=BitmapFactory.Options().apply {inJustDecodeBounds=true}
        BitmapFactory.decodeFileDescriptor(fd,null,opts)
        check(opts.outWidth>0 && opts.outHeight>0 && limit>0)
        var sample=1
        while(maxOf(opts.outWidth,opts.outHeight).toLong()>limit.toLong()*sample) sample*=2
        opts.inJustDecodeBounds=false
        opts.inSampleSize=sample
        opts.inPreferredConfig=Bitmap.Config.RGB_565
        val bmp=checkNotNull(BitmapFactory.decodeFileDescriptor(fd,null,opts))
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
