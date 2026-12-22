package com.spongycode.hum

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.spongycode.hum.data.OkHttpDownloader

class HumApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(OkHttpDownloader.sharedHttpClient)
            .build()
}
