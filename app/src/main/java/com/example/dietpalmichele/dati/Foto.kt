/*
   COSA FA QUESTO FILE
   Prepara la foto prima di mandarla al server: la raddrizza e la rimpicciolisce.
   Una foto più piccola parte prima e consuma meno internet.
   I limiti sono gli stessi del server, quindi non si perde niente.

   PAROLE NUOVE
      Bitmap     un'immagine aperta nella memoria del telefono
      JPEG       il formato normale delle foto, che occupa poco spazio
      ByteArray  il contenuto di un file, pronto da spedire
      EXIF       informazioni nascoste nella foto, per esempio com'era girato il telefono
   Le parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.dati

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File

// Le misure massime, in pixel (i puntini che formano la foto).
// Una foto in formato 4:3 diventa 960x720, una in 16:9 diventa 1280x720
private const val LATO_LUNGO_MAX = 1280
private const val LATO_CORTO_MAX = 720

// Di quanto rimpicciolire la foto: 0.5 = la metà, 1 = resta com'è.
// minOf prende il numero più piccolo, quindi la foto non viene mai ingrandita
private fun calcolaScala(larghezza: Int, altezza: Int): Float {
    val lungo = maxOf(larghezza, altezza)
    val corto = minOf(larghezza, altezza)
    return minOf(1f, LATO_LUNGO_MAX.toFloat() / lungo, LATO_CORTO_MAX.toFloat() / corto)
}

// Apre la foto, la raddrizza, la riduce e restituisce il contenuto pronto da spedire.
// Se il file non si riesce a leggere restituisce null (niente).
// Restituisce null se il file non si riesce a leggere.
fun preparaFotoPerServer(file: File): ByteArray? {
    // 1) Leggo solo larghezza e altezza, senza aprire tutta l'immagine
    val misure = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, misure)
    if (misure.outWidth <= 0 || misure.outHeight <= 0) return null

    // 2) Apro l'immagine già ridotta (a metà, a un quarto...) per non riempire la memoria.
    // "while" ripete il raddoppio finché serve
    val riduzione = 1f / calcolaScala(misure.outWidth, misure.outHeight)
    var campione = 1
    while (campione * 2 <= riduzione) {
        campione *= 2
    }
    val opzioni = BitmapFactory.Options().apply { inSampleSize = campione }
    val originale = BitmapFactory.decodeFile(file.absolutePath, opzioni) ?: return null

    // 3) Guardo com'era girato il telefono e preparo rotazione e riduzione finale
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

    // 4) Trasformo l'immagine in JPEG (qualità 85 su 100) e la restituisco.
    // recycle() libera la memoria occupata dalla foto originale
    val uscita = ByteArrayOutputStream()
    finale.compress(Bitmap.CompressFormat.JPEG, 85, uscita)
    if (finale !== originale) originale.recycle()
    return uscita.toByteArray()
}