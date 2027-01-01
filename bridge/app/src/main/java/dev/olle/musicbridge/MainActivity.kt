package dev.olle.musicbridge

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Setup steps, a test button and the event log. */
class MainActivity : Activity() {
    private lateinit var log: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        log = TextView(this).apply { setTextIsSelectable(true) }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addButton("1. Allow Bluetooth") {
                requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
            }
            addButton("2. Allow media control") {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            addButton("3. Choose watch") { chooseWatch() }
            addButton("Test play/pause") {
                BridgeService.instance?.toggle() ?: Log.add("Bridge is not running: do step 2")
            }
            addView(log)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(content)
        })
    }

    private fun LinearLayout.addButton(label: String, onClick: () -> Unit) =
        addView(Button(context).apply {
            text = label
            setOnClickListener { onClick() }
        })

    override fun onStart() {
        super.onStart()
        Log.onChange = { log.text = Log.text() }
        log.text = Log.text()
    }

    override fun onStop() {
        Log.onChange = null
        super.onStop()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            Log.add("Bluetooth allowed")
            BridgeService.instance?.connectWatch()
        } else {
            Log.add("Bluetooth was not allowed")
        }
    }

    @SuppressLint("MissingPermission") // checked first
    private fun chooseWatch() {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            Log.add("Do step 1 first")
            return
        }
        val manager = getSystemService(BluetoothManager::class.java)
        // The watch stops advertising while the Ollee app holds it, so a scan
        // wouldn't find it: list connected and paired devices instead
        val devices = (manager.getConnectedDevices(BluetoothProfile.GATT) + manager.adapter.bondedDevices.orEmpty())
            .distinctBy { it.address }
            .sortedByDescending { it.name.orEmpty().contains("olle", ignoreCase = true) }
        if (devices.isEmpty()) {
            Log.add("No devices: open the Ollee app, let it connect to the watch, then try again")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Choose watch")
            .setItems(devices.map { "${it.name ?: "Unnamed"}\n${it.address}" }.toTypedArray()) { _, i ->
                WatchChoice.save(this, devices[i])
                BridgeService.instance?.connectWatch() ?: Log.add("Watch saved. Do step 2 to start the bridge")
            }
            .show()
    }
}
