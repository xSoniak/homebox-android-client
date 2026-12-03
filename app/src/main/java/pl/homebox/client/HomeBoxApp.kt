// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import pl.homebox.client.util.Texts
import javax.inject.Inject

@HiltAndroidApp
class HomeBoxApp : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        Texts.init(this)
    }

    @Inject
    lateinit var imageLoader: Lazy<ImageLoader>

    /** Wszystkie AsyncImage w aplikacji używają ImageLoadera z NetworkModule. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = imageLoader.get()
}
