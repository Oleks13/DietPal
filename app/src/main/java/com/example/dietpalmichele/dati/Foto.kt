package com.example.dietpalmichele.dati

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File

private const val LATO_MAX = 1024

// Apre la foto, la raddrizza, la riduce a 1024 px sul lato lungo e restituisce i byte JPEG.
// Restituisce null se il file non si riesce a leggere.
fun preparaFotoPerServer(file: File): ByteArray? {
    // 1) Leggo solo le dimensioni, senza caricare tutta l'immagine in memoria
    val misure = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, misure)
    if (misure.outWidth <= 0 || misure.outHeight <= 0) return null

    // 2) Carico l'immagine già un po' rimpicciolita (a metà, a un quarto...) per risparmiare memoria
    var campione = 1
    while (maxOf(misure.outWidth, misure.outHeight) / (campione * 2) >= LATO_MAX) {
        campione *= 2
    }
    val opzioni = BitmapFactory.Options().apply { inSampleSize = campione }
    val originale = BitmapFactory.decodeFile(file.absolutePath, opzioni) ?: return null

    // 3) Calcolo rotazione (dall'etichetta EXIF) e riduzione finale a 1024 px
    val gradi = when (
        ExifInterface(file.absolutePath)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    ) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    val scala = minOf(1f, LATO_MAX.toFloat() / maxOf(originale.width, originale.height))
    val matrice = Matrix().apply {
        postRotate(gradi)
        postScale(scala, scala)
    }
    val finale = Bitmap.createBitmap(originale, 0, 0, originale.width, originale.height, matrice, true)

    // 4) Salvo in JPEG (qualità 85) e restituisco i byte
    val uscita = ByteArrayOutputStream()
    finale.compress(Bitmap.CompressFormat.JPEG, 85, uscita)
    if (finale !== originale) originale.recycle()
    return uscita.toByteArray()
}

