package io.github.zaryob.fumiha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.min

/** The profile photo lives in the app's own files, never in a folder other apps can read. */
internal const val PROFILE_PHOTO_DIR = "profile"
internal const val PROFILE_PHOTO_NAME = "photo.jpg"
internal const val PROFILE_PHOTO_DRAFT = "photo.draft.jpg"
internal const val PROFILE_PHOTO_SIZE = 512
private const val PROFILE_PHOTO_QUALITY = 85

/** The square taken from the middle of an image; plain numbers so a JVM test can check it. */
internal data class SquareCrop(val left: Int, val top: Int, val side: Int)

internal fun centerSquare(width: Int, height: Int): SquareCrop? {
    if (width <= 0 || height <= 0) return null
    val side = min(width, height)
    return SquareCrop((width - side) / 2, (height - side) / 2, side)
}

/**
 * Reads the picked image the right way up, squares it in the middle, shrinks it and writes it as a
 * JPEG. The write goes to a part file that is then renamed, so a half-written photo is never seen.
 */
internal fun writeProfilePhoto(context: Context, uri: Uri, target: File): Boolean {
    val resolver = context.contentResolver
    val orientation = runCatching {
        resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    // Read the size first, so a large camera photo is sampled down instead of filling the heap.
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight) }
    val decoded = runCatching {
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }.getOrNull() ?: return false

    val upright = runCatching { turnedUpright(decoded, orientation) }.getOrDefault(decoded)
    if (upright !== decoded) decoded.recycle()

    val crop = centerSquare(upright.width, upright.height)
    if (crop == null) {
        upright.recycle()
        return false
    }
    val square = if (crop.side == upright.width && crop.side == upright.height) {
        upright
    } else {
        runCatching { Bitmap.createBitmap(upright, crop.left, crop.top, crop.side, crop.side) }
            .getOrNull()?.also { upright.recycle() }
    }
    if (square == null) {
        if (!upright.isRecycled) upright.recycle()
        return false
    }

    val scaled = if (square.width == PROFILE_PHOTO_SIZE && square.height == PROFILE_PHOTO_SIZE) {
        square
    } else {
        Bitmap.createScaledBitmap(square, PROFILE_PHOTO_SIZE, PROFILE_PHOTO_SIZE, true)
    }
    if (scaled !== square) square.recycle()

    val dir = target.parentFile ?: run {
        scaled.recycle()
        return false
    }
    if (!dir.exists() && !dir.mkdirs()) {
        scaled.recycle()
        return false
    }
    val part = File(dir, target.name + ".part")
    val written = runCatching {
        FileOutputStream(part).use { out ->
            val encoded = scaled.compress(Bitmap.CompressFormat.JPEG, PROFILE_PHOTO_QUALITY, out)
            out.fd.sync()
            encoded
        }
    }.getOrDefault(false)
    scaled.recycle()
    if (!written) {
        part.delete()
        return false
    }
    // Same folder, so the rename puts the new photo in place in one step.
    if (part.renameTo(target)) return true
    part.delete()
    return false
}

/** The photo's SHA-256 in lower-case hex; the iOS build writes the same, so the two can compare. */
internal fun profilePhotoHash(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

/**
 * Puts a photo a sync brought in the profile folder as photo.jpg, in one step, unless the file
 * already holds those bytes. Returns the revision the profile should now carry: unchanged when
 * the saved photo was already this one, one higher when it was written, and 0 when the other
 * device removed it. Null when it could not be written, so the profile is left as it was.
 */
internal fun applySyncedProfilePhoto(dir: File, bytes: ByteArray?, hash: String, currentRev: Int): Int? {
    val target = File(dir, PROFILE_PHOTO_NAME)
    if (bytes == null || bytes.isEmpty()) {
        target.delete()
        File(dir, PROFILE_PHOTO_DRAFT).delete()
        return 0
    }
    val wanted = hash.ifEmpty { profilePhotoHash(bytes) }
    val present = target.takeIf { it.isFile }?.let { runCatching { profilePhotoHash(it.readBytes()) }.getOrNull() }
    if (present == wanted) return currentRev
    if (!dir.exists() && !dir.mkdirs()) return null
    val part = File(dir, target.name + ".part")
    val written = runCatching {
        FileOutputStream(part).use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        true
    }.getOrDefault(false)
    if (!written || !part.renameTo(target)) {
        part.delete()
        return null
    }
    return currentRev + 1
}

/** Keeps at least twice the final side, so the square stays sharp after cropping. */
private fun sampleSize(width: Int, height: Int): Int {
    val shortest = min(width, height)
    var sample = 1
    while (shortest / (sample * 2) >= PROFILE_PHOTO_SIZE * 2) sample *= 2
    return sample
}

/** Phone cameras write the pixels sideways and note the turn in EXIF; draw them the right way up. */
private fun turnedUpright(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        else -> return bitmap
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
