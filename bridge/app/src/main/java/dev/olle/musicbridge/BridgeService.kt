package dev.olle.musicbridge

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService

/** Ties the watch to the media sessions. Android keeps it running while access is granted. */
class BridgeService : NotificationListenerService() {
    private var running = false
    private var watchOpen = false
    private var lastState: String? = null
    private var lastTitle: String? = null
    private lateinit var media: MediaHub
    private lateinit var link: WatchLink

    private val bluetoothState = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                BluetoothAdapter.STATE_ON -> connectWatch()
                BluetoothAdapter.STATE_TURNING_OFF -> link.close()
            }
        }
    }

    override fun onListenerConnected() {
        if (running) return
        running = true
        media = MediaHub(this) { if (watchOpen) sendChanges() }
        link = WatchLink(
            this,
            onReady = { link.send(Protocol.HELLO) }, // an open watch app answers with OPEN
            onLost = ::watchClosed,
            onMessage = ::onWatchMessage,
        )
        instance = this
        Log.add("Bridge started")
        registerReceiver(bluetoothState, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        media.start()
        connectWatch()
    }

    override fun onListenerDisconnected() = shutDown()

    override fun onDestroy() {
        shutDown()
        super.onDestroy()
    }

    private fun shutDown() {
        if (!running) return
        running = false
        instance = null
        unregisterReceiver(bluetoothState)
        media.stop()
        link.close()
        Log.add("Bridge stopped")
    }

    private fun watchClosed() {
        watchOpen = false
        media.unpin()
    }

    fun connectWatch() {
        watchClosed()
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            Log.add("Bluetooth permission missing")
            return
        }
        val adapter = getSystemService(BluetoothManager::class.java).adapter
        val device = WatchChoice.load(this, adapter)
        when {
            device == null -> Log.add("No watch chosen yet")
            !adapter.isEnabled -> Log.add("Bluetooth is off")
            else -> link.connect(device)
        }
    }

    fun toggle() {
        if (!media.toggle()) Log.add("No player to control")
    }

    private fun onWatchMessage(message: String) {
        when (message) {
            Protocol.OPEN -> sendAll()
            Protocol.TOGGLE -> acknowledge(media.toggle())
            Protocol.NEXT -> acknowledge(media.next())
            Protocol.PREVIOUS -> acknowledge(media.previous())
            Protocol.SWITCH -> {
                media.switchPlayer()
                sendAll()
            }
            Protocol.CLOSE -> watchClosed()
        }
    }

    /** The result of a press follows by itself once the player reports it. */
    private fun acknowledge(controlled: Boolean) {
        watchOpen = true
        if (controlled) link.send(Protocol.ACK) else sendAll()
    }

    private fun sendAll() {
        watchOpen = true
        lastState = null
        lastTitle = null
        sendChanges()
    }

    private fun sendChanges() {
        val now = media.nowPlaying()
        val state = Protocol.state(now)
        if (state != lastState) {
            lastState = state
            link.send(state)
        }
        val title = now?.title.orEmpty()
        if (title != lastTitle) {
            lastTitle = title
            Protocol.title(title).forEach(link::send)
        }
    }

    companion object {
        /** The running bridge, for MainActivity. Main thread only. */
        var instance: BridgeService? = null
            private set
    }
}

/** The chosen watch. The address type matters: an unpaired watch can't be reached without it. */
object WatchChoice {
    private fun prefs(context: Context) = context.getSharedPreferences("watch", Context.MODE_PRIVATE)

    fun save(context: Context, device: BluetoothDevice) {
        val type = if (Build.VERSION.SDK_INT >= 35) device.addressType else BluetoothDevice.ADDRESS_TYPE_UNKNOWN
        prefs(context).edit().putString("address", device.address).putInt("type", type).apply()
    }

    fun load(context: Context, adapter: BluetoothAdapter): BluetoothDevice? {
        val address = prefs(context).getString("address", null) ?: return null
        return when (val type = prefs(context).getInt("type", BluetoothDevice.ADDRESS_TYPE_UNKNOWN)) {
            BluetoothDevice.ADDRESS_TYPE_PUBLIC, BluetoothDevice.ADDRESS_TYPE_RANDOM ->
                adapter.getRemoteLeDevice(address, type)
            else -> adapter.getRemoteDevice(address)
        }
    }
}
