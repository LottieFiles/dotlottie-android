package com.lottiefiles.dotlottie.core.loader

import android.content.Context

class DotLottieLoader(private val context: Context) {
    fun fromAsset(assetPath: String) = AssetLoader(context, assetPath)
    fun fromUrl(url: String) = NetworkLoader(context, url)
    fun fromRes(resourceId: Int) = ResLoader(context, resourceId)

    companion object {

        /**
         * Factory method to get an instance of the loader
         * @param context context for this instantiation
         */
        @JvmStatic
        fun with(context: Context): DotLottieLoader {
            return DotLottieLoader(context)
        }
    }
}
