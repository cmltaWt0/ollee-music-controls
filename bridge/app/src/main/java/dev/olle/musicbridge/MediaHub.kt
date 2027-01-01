package dev.olle.musicbridge

import android.content.ComponentName
import android.content.Context
import android.icu.text.Transliterator
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper

/** Follows every media session on the phone, KDE Connect's laptop player included. */
class MediaHub(context: Context, private val onChange: () -> Unit) {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(context, BridgeService::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val toAscii = Transliterator.getInstance("Any-Latin; Latin-ASCII")
    private var controllers = emptyList<MediaController>()
    private var last: MediaSession.Token? = null
    private var pinned: MediaSession.Token? = null

    private val sessionsChanged =
        MediaSessionManager.OnActiveSessionsChangedListener { update(it.orEmpty()) }

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = changed()
        override fun onMetadataChanged(metadata: MediaMetadata?) = changed()
    }

    // Players report a track change as several events: wait for them to settle
    private val notify = Runnable { onChange() }

    private fun changed() {
        handler.removeCallbacks(notify)
        handler.postDelayed(notify, 150)
    }

    fun start() {
        manager.addOnActiveSessionsChangedListener(sessionsChanged, component, handler)
        update(manager.getActiveSessions(component))
    }

    fun stop() {
        manager.removeOnActiveSessionsChangedListener(sessionsChanged)
        handler.removeCallbacks(notify)
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = emptyList()
    }

    fun nowPlaying(): NowPlaying? = current()?.let {
        NowPlaying(isPlaying(it), it.packageName == KDE_CONNECT, title(it))
    }

    // Each of these returns false when there is nothing to control

    fun toggle() = control { if (isPlaying(it)) it.transportControls.pause() else it.transportControls.play() }

    fun next() = control { it.transportControls.skipToNext() }

    fun previous() = control { it.transportControls.skipToPrevious() }

    /** Moves to the next player and stays on it until [unpin]. */
    fun switchPlayer() {
        val now = current()
        val usable = controllers
            .filter { it == now || (it.playbackState?.state ?: PlaybackState.STATE_NONE) != PlaybackState.STATE_NONE }
            .sortedBy { it.packageName }
        pinned = nextPlayer(usable, now)?.sessionToken
        Log.add("Switched to ${current()?.packageName ?: "nothing"}")
    }

    fun unpin() {
        pinned = null
    }

    private fun control(action: (MediaController) -> Unit): Boolean {
        val player = current() ?: return false
        last = player.sessionToken
        action(player)
        return true
    }

    private fun update(new: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = new
        controllers.forEach { it.registerCallback(callback, handler) }
        Log.add("Players: ${new.joinToString { it.packageName }.ifEmpty { "none" }}")
        changed()
    }

    private fun current(): MediaController? {
        val token = pickPlayer(controllers.map { it.sessionToken }, pinned, last) { t ->
            isPlaying(controllers.first { it.sessionToken == t })
        }
        return controllers.firstOrNull { it.sessionToken == token }
    }

    private fun isPlaying(c: MediaController) = c.playbackState?.isActive == true

    private fun title(c: MediaController): String {
        val data = c.metadata ?: return ""
        val title = data.getText(MediaMetadata.METADATA_KEY_TITLE)
            ?: data.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        return toAscii.transliterate(title?.toString().orEmpty())
    }

    private companion object {
        const val KDE_CONNECT = "org.kde.kdeconnect_tp"
    }
}
