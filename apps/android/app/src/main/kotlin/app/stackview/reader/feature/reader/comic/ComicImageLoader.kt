package app.stackview.reader.feature.reader.comic

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import android.util.LruCache
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class PageBounds(val width: Int, val height: Int) {
    val aspectRatio: Float get() = if (width > 0) height.toFloat() / width.toFloat() else 1.4f
    val isTall: Boolean get() = height > TALL_SOURCE_THRESHOLD_PX

    companion object {
        const val TALL_SOURCE_THRESHOLD_PX = 4096
    }
}

data class BitmapWindow(
    val bitmap: Bitmap,
    val srcTop: Int,
    val srcHeight: Int,
    val srcWidth: Int,
)

/**
 * Sampled page loader + windowed slice loader for very tall strip images.
 * - Bitmap LRU is sized by allocation bytes (budget 64 MiB).
 * - Never calls recycle() on cached bitmaps (UI may still draw them); GC reclaims.
 * - Tall strip windows decode at most 2048 source px per window via
 *   BitmapRegionDecoder (JPEG/PNG) or ImageDecoder crop (WebP/BMP on API 28+).
 */
class ComicImageLoader(private val cacheBudgetBytes: Int = 64 * 1024 * 1024) {
    companion object {
        const val WINDOW_SRC_PX = 2048
        private const val GPU_MAX_BITMAP_DIM = 4096
    }

    private val bitmapCache = object : LruCache<String, Bitmap>(cacheBudgetBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private val windowMetaCache = object : LruCache<String, BitmapWindow>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: BitmapWindow): Int = value.bitmap.allocationByteCount
    }

    private val boundsCache = ConcurrentHashMap<String, PageBounds?>()
    private val decodeSemaphore = Semaphore(2)

    suspend fun getBounds(path: String): PageBounds? = withContext(Dispatchers.IO) {
        boundsCache[path]?.let { return@withContext it }
        val meta = decodeBoundsSync(path)
        boundsCache[path] = meta
        meta
    }

    fun cachedBounds(path: String): PageBounds? = boundsCache[path]

    private fun decodeBoundsSync(path: String): PageBounds? {
        if (path.isEmpty() || !File(path).isFile) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        return PageBounds(opts.outWidth, opts.outHeight)
    }

    /** Estimate source dimensions via reader-provided value or bounds. */
    suspend fun loadPageBitmap(path: String, targetWidthPx: Int): Bitmap? {
        if (path.isEmpty()) return null
        val key = "page:" + path + "@" + targetWidthPx
        bitmapCache.get(key)?.let { if (!it.isRecycled) return it }
        return decodeSemaphore.withPermit {
            withContext(Dispatchers.IO) {
                bitmapCache.get(key)?.let { if (!it.isRecycled) return@withContext it }
                val bmp = decodeFullSampledSync(path, targetWidthPx)
                if (bmp != null) bitmapCache.put(key, bmp)
                bmp
            }
        }
    }

    private fun decodeFullSampledSync(path: String, targetWidthPx: Int): Bitmap? {
        val b = decodeBoundsSync(path) ?: return null
        // ARGB_8888 preserves color fidelity on color manhwa / webtoon gradients;
        // memory stays bounded by window slicing (<=2048px height) and byte LRU.
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeSampleSize(b.width, b.height, targetWidthPx, GPU_MAX_BITMAP_DIM)
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    /**
     * Decode one aligned source window of <= WINDOW_SRC_PX height. At most 2 windows
     * overlap a phone viewport, so strip memory stays tiny even on 20000px images.
     */
    suspend fun loadWindow(path: String, windowIndex: Int, targetWidthPx: Int): BitmapWindow? {
        if (path.isEmpty() || windowIndex < 0) return null
        val meta = getBounds(path) ?: return null
        val srcTop = windowIndex * WINDOW_SRC_PX
        if (srcTop >= meta.height) return null
        val srcBottom = minOf(meta.height, srcTop + WINDOW_SRC_PX)
        val key = "win:" + path + ":" + windowIndex + ":" + targetWidthPx
        windowMetaCache.get(key)?.let { if (!it.bitmap.isRecycled) return it }

        return decodeSemaphore.withPermit {
            withContext(Dispatchers.IO) {
                windowMetaCache.get(key)?.let { if (!it.bitmap.isRecycled) return@withContext it }
                val decoded = decodeWindowSync(path, meta.width, srcTop, srcBottom, targetWidthPx)
                if (decoded != null) windowMetaCache.put(key, decoded)
                decoded
            }
        }
    }

    private fun decodeWindowSync(
        path: String,
        srcWidth: Int,
        srcTop: Int,
        srcBottom: Int,
        targetWidthPx: Int,
    ): BitmapWindow? {
        val sample = computeSampleSize(srcWidth, srcBottom - srcTop, targetWidthPx, GPU_MAX_BITMAP_DIM)
        val ext = path.substringAfterLast('.', "").lowercase()
        val region = Rect(0, srcTop, srcWidth, srcBottom)
        val bmp: Bitmap? = if (ext == "jpg" || ext == "jpeg" || ext == "png") {
            decodeRegionJpegPng(path, region, sample)
        } else if (Build.VERSION.SDK_INT >= 28) {
            decodeRegionImageDecoder(path, region, sample)
        } else {
            null
        }

        return bmp?.let {
            BitmapWindow(bitmap = it, srcTop = srcTop, srcHeight = srcBottom - srcTop, srcWidth = srcWidth)
        }
    }

    private fun decodeRegionJpegPng(path: String, region: Rect, sample: Int): Bitmap? {
        var decoder: BitmapRegionDecoder? = null
        return try {
            decoder = BitmapRegionDecoder.newInstance(path, false)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
            }
            decoder?.decodeRegion(region, opts)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { decoder?.recycle() }
        }
    }

    @androidx.annotation.RequiresApi(28)
    private fun decodeRegionImageDecoder(path: String, region: Rect, sample: Int): Bitmap? {
        return try {
            val source = android.graphics.ImageDecoder.createSource(File(path))
            android.graphics.ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.setCrop(region)
                decoder.setTargetSampleSize(sample)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun computeSampleSize(width: Int, height: Int, targetWidthPx: Int, maxDecodedDim: Int): Int {
        if (width <= 0 || height <= 0) return 1
        val target = targetWidthPx.coerceAtLeast(1)
        var sample = 1
        while (sample < 128 && width / (sample * 2) >= target) sample *= 2
        while (sample < 512 && (height / sample > maxDecodedDim || width / sample > maxDecodedDim * 4)) {
            sample *= 2
        }
        return sample
    }

    fun cacheStats(): Pair<Int, Int> {
        var bytes = bitmapCache.size() + windowMetaCache.size()
        return Pair(bitmapCache.size() + windowMetaCache.size(), bytes)
    }
}
