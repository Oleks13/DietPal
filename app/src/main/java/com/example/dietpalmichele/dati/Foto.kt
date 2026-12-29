package com.example.dietpalmichele.dati

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File

// Stessi limiti del server: una foto in 4:3 diventa 960x720, una in 16:9 diventa 1280x720
private const val LATO_LUNGO_MAX = 1280
private const val LATO_CORTO_MAX = 720

// Di quanto rimpicciolire la foto per stare nei due limiti (1 = resta com'è, mai ingrandita)
private fun calcolaScala(larghezza: Int, altezza: Int): Float {
    val lungo = maxOf(larghezza, altezza)
    val corto = minOf(larghezza, altezza)
    return minOf(1f, LATO_LUNGO_MAX.toFloat() / lungo, LATO_CORTO_MAX.toFloat() / corto)
}

// Apre la foto, la raddrizza, la riduce e restituisce i byte JPEG.
// Restituisce null se il file non si riesce a leggere.
fun preparaFotoPerServer(file: File): ByteArray? {
    // 1) Leggo solo le dimensioni, senza caricare tutta l'immagine in memoria
    val misure = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, misure)
    if (misure.outWidth <= 0 || misure.outHeight <= 0) return null

    // 2) Carico l'immagine già un po' rimpicciolita (a metà, a un quarto...) per risparmiare memoria
    val riduzione = 1f / calcolaScala(misure.outWidth, misure.outHeight)
    var campione = 1
    while (campione * 2 <= riduzione) {
        campione *= 2
    }
    val opzioni = BitmapFactory.Options().apply { inSampleSize = campione }
    val originale = BitmapFactory.decodeFile(file.absolutePath, opzioni) ?: return null

    // 3) Calcolo la rotazione (dall'etichetta EXIF) e la riduzione finale
    val gradi = when (
        ExifInterface(file.absolutePath)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    ) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    val scala = calcolaScala(originale.width, originale.height)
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