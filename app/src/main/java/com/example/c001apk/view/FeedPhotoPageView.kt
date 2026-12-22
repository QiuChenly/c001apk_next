package com.example.c001apk.view

import android.content.Context
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.content.ContextCompat
import com.example.c001apk.R

/** Reuses the feed grid's image and badge painter; no separate detail badge style. */
internal class FeedPhotoPageView(context: Context) : FrameLayout(context) {
    val image = BadgedImageView(context).apply {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        scaleType = ImageView.ScaleType.FIT_CENTER
        // API19 移植：Context.getColor 需 API23，改 ContextCompat.getColor
        setBackgroundColor(ContextCompat.getColor(context, R.color.cover))
    }

    init { addView(image) }

    fun bindSource(url: String?) {
        val label = FeedPhotoBadge.label(url)
        if (label == null) image.clearBadge() else image.setBadge(label)
    }

    fun clearBadge() = image.clearBadge()
}
