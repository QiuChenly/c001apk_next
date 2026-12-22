package com.example.c001apk.view

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import java.security.MessageDigest

/**
 * 给位图叠加一层纯色滤镜（以 SRC_ATOP 混合）。
 *
 * API19 移植：原来用第三方 jp.wasabeef:glide-transformations 的 ColorFilterTransformation，
 * 该库 4.3.0 的 AAR minSdk=21，无法在 Android 4.4 上安装；这里按同样的语义在本应用内实现。
 */
class ColorFilterTransformation(private val color: Int) : BitmapTransformation() {
    /**
     * 功能说明：在透明/原图之上以 SRC_ATOP 混合一层 color 色，返回新位图（不改原图）。
     * @param pool Glide 位图池
     * @param toTransform 原始位图
     * @param outWidth 目标宽度（不使用，保持原尺寸）
     * @param outHeight 目标高度（不使用，保持原尺寸）
     * @return 叠加滤镜后的位图
     */
    override fun transform(
        pool: BitmapPool,
        toTransform: Bitmap,
        outWidth: Int,
        outHeight: Int
    ): Bitmap {
        // 与 Glide 常见的 BitmapTransformation 约定一致：保持原图宽高与 config
        val config = toTransform.config ?: Bitmap.Config.ARGB_8888
        val result = pool.get(toTransform.width, toTransform.height, config)
        // 用 SRC_ATOP 把纯色叠到非透明像素上
        val canvas = Canvas(result)
        val paint = Paint()
        paint.isAntiAlias = true
        paint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_ATOP)
        canvas.drawBitmap(toTransform, 0f, 0f, paint)
        return result
    }

    /**
     * 功能说明：把颜色值写入缓存 key，保证不同颜色不共用缓存。
     * @param messageDigest Glide 的摘要对象
     */
    override fun updateDiskCacheKey(messageDigest: MessageDigest) {
        messageDigest.update(("ColorFilterTransformation($color)").toByteArray(CHARSET))
    }

    /**
     * 功能说明：按颜色判断两个 Transformation 是否相等（Glide 缓存去重）。
     */
    override fun equals(other: Any?): Boolean =
        other is ColorFilterTransformation && other.color == color

    /**
     * 功能说明：与 equals 一致的 hashCode。
     */
    override fun hashCode(): Int = color.hashCode()
}
