package `in`.karthik.sitepulse.creative

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import `in`.karthik.sitepulse.data.Slide
import java.io.File

/** Turns slides into a silent MP4 for reels, stories and status. Everything happens on the phone. */
object VideoMaker {
    const val WIDTH = 720
    const val HEIGHT = 1280
    private const val FPS = 15
    private const val SECONDS_PER_SLIDE = 3
    private const val FADE = 6
    private const val WAIT_US = 10_000L

    class Failed(message: String) : Exception(message)

    data class Info(val seconds: Int, val width: Int, val height: Int, val bytes: Long)

    /** [progress] gets values from 0 to 1. Blocks, so never call it on the main thread. */
    fun create(slides: List<Slide>, brand: String, template: AdTemplate, file: File, progress: (Float) -> Unit = {}): Info {
        val pictures = slides.map { slide ->
            val full = SlideRenderer.image(slide, brand, template, AdSize.STORY)
            Bitmap.createScaledBitmap(full, WIDTH, HEIGHT, true).also { if (it !== full) full.recycle() }
        }
        try {
            encode(pictures, file, progress)
        } catch (e: IllegalStateException) { // also covers MediaCodec.CodecException
            file.delete()
            throw Failed("This phone could not make the video.")
        } finally {
            pictures.forEach { it.recycle() }
        }
        return inspect(file, slides.size)
    }

    /** Reads the finished file again, so a broken video is never offered. */
    private fun inspect(file: File, slides: Int): Info {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(file.path)
            fun number(key: Int) = reader.extractMetadata(key)?.toLongOrNull() ?: 0
            val info = Info((number(MediaMetadataRetriever.METADATA_KEY_DURATION) / 1000.0).let { Math.round(it).toInt() },
                number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt(), number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt(), file.length())
            if (info.width != WIDTH || info.height != HEIGHT || info.seconds < slides * SECONDS_PER_SLIDE - 1) throw Failed("The video is incomplete.")
            return info
        } catch (e: RuntimeException) {
            throw Failed("The video could not be read again.")
        } finally {
            reader.release()
        }
    }

    private fun encode(pictures: List<Bitmap>, file: File, progress: (Float) -> Unit) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 3_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val frame = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val pixels = IntArray(WIDTH * HEIGHT)
        val perSlide = FPS * SECONDS_PER_SLIDE
        val total = pictures.size * perSlide
        var sent = 0; var track = -1; var ended = false
        val info = MediaCodec.BufferInfo()
        var idle = 0
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            while (!ended) {
                if (sent <= total) {
                    val index = codec.dequeueInputBuffer(WAIT_US)
                    if (index >= 0) {
                        val time = sent * 1_000_000L / FPS
                        if (sent == total) codec.queueInputBuffer(index, 0, 0, time, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        else {
                            draw(canvas, paint, pictures, sent / perSlide, sent % perSlide, perSlide)
                            frame.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
                            val image = codec.getInputImage(index) ?: throw IllegalStateException("no input image")
                            fill(image, pixels)
                            codec.queueInputBuffer(index, 0, WIDTH * HEIGHT * 3 / 2, time, 0)
                            progress((sent + 1f) / total)
                        }
                        sent++
                    }
                }
                when (val out = codec.dequeueOutputBuffer(info, WAIT_US)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> if (sent > total && ++idle > 1000) throw IllegalStateException("the encoder stopped")
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer.addTrack(codec.outputFormat); muxer.start() }
                    else -> if (out >= 0) {
                        idle = 0
                        val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (info.size > 0 && !config && track >= 0) muxer.writeSampleData(track, codec.getOutputBuffer(out)!!, info)
                        codec.releaseOutputBuffer(out, false)
                        ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    }
                }
            }
            codec.stop()
            muxer.stop()
        } finally {
            codec.release()
            runCatching { muxer.release() }
            frame.recycle()
        }
    }

    /** A slow zoom, and a short fade into the next slide. */
    private fun draw(canvas: Canvas, paint: Paint, pictures: List<Bitmap>, slide: Int, step: Int, perSlide: Int) {
        fun put(picture: Bitmap, at: Float, alpha: Int) {
            val zoom = 1f + 0.04f * at
            paint.alpha = alpha
            canvas.drawBitmap(picture, Matrix().apply { setScale(zoom, zoom, WIDTH / 2f, HEIGHT / 2f) }, paint)
        }
        put(pictures[slide], step.toFloat() / perSlide, 255)
        val left = perSlide - step
        if (left <= FADE && slide + 1 < pictures.size) put(pictures[slide + 1], 0f, 255 * (FADE - left + 1) / (FADE + 1))
    }

    /** Converts to the encoder's colours (BT.601, limited range) in whatever layout this phone uses. */
    private fun fill(image: android.media.Image, pixels: IntArray) {
        val (yPlane, uPlane, vPlane) = image.planes
        val y = yPlane.buffer; val u = uPlane.buffer; val v = vPlane.buffer
        for (row in 0 until HEIGHT) {
            var at = row * yPlane.rowStride
            val from = row * WIDTH
            for (x in 0 until WIDTH) {
                val p = pixels[from + x]
                val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
                y.put(at, ((66 * r + 129 * g + 25 * b + 128 shr 8) + 16).toByte())
                at += yPlane.pixelStride
            }
        }
        for (row in 0 until HEIGHT / 2) for (x in 0 until WIDTH / 2) {
            val p = pixels[row * 2 * WIDTH + x * 2]
            val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
            u.put(row * uPlane.rowStride + x * uPlane.pixelStride, ((-38 * r - 74 * g + 112 * b + 128 shr 8) + 128).toByte())
            v.put(row * vPlane.rowStride + x * vPlane.pixelStride, ((112 * r - 94 * g - 18 * b + 128 shr 8) + 128).toByte())
        }
    }
}

/** Two pictures next to each other with labels, to show a customer what changed. */
object BeforeAfter {
    fun render(before: Bitmap, after: Bitmap, brand: String): Bitmap {
        val w = 1080; val h = 1080; val gap = 16f; val top = 96f; val bottom = 72f
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(android.graphics.Color.parseColor("#0E2236"))
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 48f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
        val half = (w - gap * 3) / 2
        listOf("Before" to before, "After" to after).forEachIndexed { i, (label, picture) ->
            val cell = android.graphics.RectF(gap + i * (half + gap), top, gap + i * (half + gap) + half, h - bottom)
            canvas.drawText(label, cell.centerX(), 64f, text)
            val scale = minOf(cell.width() / picture.width, cell.height() / picture.height)
            val pw = picture.width * scale; val ph = picture.height * scale
            canvas.drawBitmap(picture, null, android.graphics.RectF(cell.centerX() - pw / 2, cell.top, cell.centerX() + pw / 2, cell.top + ph), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        canvas.drawText(brand, w / 2f, h - 24f, text.apply { textSize = 34f; isFakeBoldText = false })
        return out
    }
}
