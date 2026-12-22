package com.example.c001apk.ui.others

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import com.example.c001apk.util.NetWorkUtil.openLink
import rikka.material.app.MaterialActivity

class AppLinkActivity : MaterialActivity() {

    /**
     * 功能说明：安装自定义 LayoutInflater 工厂。
     * API19 移植：rikka 的 LayoutInflaterFactory 注册的 WindowInsetsHelper 会在每个 View 创建时
     * 调用 TypedArray.getType（API21 才有），4.4 上必抛 NoSuchMethodError；4.4 下跳过安装，
     * 交给 AppCompatDelegate 使用自带 Factory（仅失去 rikka 的伪字重/标题对齐等视觉增强）。
     */
    override fun onInstallViewFactory(layoutInflater: LayoutInflater) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return
        super.onInstallViewFactory(layoutInflater)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val data = intent.data

        openLink(this, data.toString(), null)

        finish()

    }

}