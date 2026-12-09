package com.ytmusic.fork

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.ytmusic.fork.data.MusicRepository
import com.ytmusic.fork.data.api.InnerTubeClient
import com.ytmusic.fork.data.api.LyricsRepository
import com.ytmusic.fork.data.api.StreamResolver
import com.ytmusic.fork.data.auth.AuthManager
import com.ytmusic.fork.data.local.LocalMusicDb
import com.ytmusic.fork.data.local.TrackDownloadManager
import com.ytmusic.fork.data.prefs.ThemeManager
import com.ytmusic.fork.data.wave.MyWaveEngine
import com.ytmusic.fork.playback.AudioCacheProvider
import com.ytmusic.fork.playback.LiveAudioAnalyzer
import com.ytmusic.fork.playback.PlayerController
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

class YtmApplication : Application(), SingletonImageLoader.Factory {

    lateinit var okHttpClient: OkHttpClient
        private set
    lateinit var authManager: AuthManager
        private set
    lateinit var themeManager: ThemeManager
        private set
    lateinit var localDb: LocalMusicDb
        private set
    lateinit var innerTubeClient: InnerTubeClient
        private set
    lateinit var streamResolver: StreamResolver
        private set
    lateinit var lyricsRepository: LyricsRepository
        private set
    lateinit var downloadManager: TrackDownloadManager
        private set
    lateinit var audioCacheProvider: AudioCacheProvider
        private set
    lateinit var liveAudioAnalyzer: LiveAudioAnalyzer
        private set
    lateinit var repository: MusicRepository
        private set
    lateinit var myWaveEngine: MyWaveEngine
        private set
    lateinit var playerController: PlayerController
        private set
    lateinit var appImageLoader: ImageLoader
        private set

    override fun onCreate() {
        super.onCreate()

        // Prefer IPv4 first to avoid broken mobile/VPN IPv6 stalls while keeping IPv6 fallback.
        val ipv4PreferredDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                val all = Dns.SYSTEM.lookup(hostname)
                return all.sortedBy { if (it is Inet4Address) 0 else 1 }
            }
        }

        okHttpClient = OkHttpClient.Builder()
            .dns(ipv4PreferredDns)
            .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        authManager = AuthManager(this)
        themeManager = ThemeManager(this)
        localDb = LocalMusicDb(this)
        innerTubeClient = InnerTubeClient(okHttpClient, authManager)
        streamResolver = StreamResolver(okHttpClient, innerTubeClient, authManager, localDb)
        lyricsRepository = LyricsRepository(okHttpClient, innerTubeClient)
        downloadManager = TrackDownloadManager(this, okHttpClient, streamResolver, localDb)
        audioCacheProvider = AudioCacheProvider(this, okHttpClient, streamResolver)
        liveAudioAnalyzer = LiveAudioAnalyzer()

        repository = MusicRepository(
            innerTubeClient = innerTubeClient,
            streamResolver = streamResolver,
            lyricsRepository = lyricsRepository,
            authManager = authManager,
            localDb = localDb,
            downloadManager = downloadManager
        )

        myWaveEngine = MyWaveEngine(this, repository)
        appImageLoader = newImageLoader(this)
        playerController = PlayerController(
            context = this,
            repository = repository,
            myWaveEngine = myWaveEngine,
            themeManager = themeManager,
            imageLoader = appImageLoader
        )
    }

    override fun newImageLoader(context: android.content.Context): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
            }
            .build()
    }
}
