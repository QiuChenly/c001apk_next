package com.example.c001apk.util

import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View

/**
 * API19 移植：View.setForeground(Drawable) 是 API23 新增的方法，
 * 在 Android 4.4.4 上直接调用会抛 NoSuchMethodError。
 * 这里统一包一层：API23+ 正常设置前景（ripple / selector 点击反馈），
 * API<23 直接忽略（调用方视图均已单独设置 background，4.4 上不设前景不影响可用性）。
 */
fun View.setCompatForeground(drawable: Drawable?) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        foreground = drawable
    }
}
