package ar.com.psg.video

import android.media.browse.MediaBrowser
import android.os.Bundle
import android.service.media.MediaBrowserService

class MediaService : MediaBrowserService() {
    override fun onCreate() {
        super.onCreate()
        sessionToken = mediaSession(this).sessionToken
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot {
        if (notifyInstall(clientPackageName, installWarningNow())) notifyWrongInstall()
        return BrowserRoot("root", null)
    }

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        result.sendResult(mutableListOf())
    }
}
