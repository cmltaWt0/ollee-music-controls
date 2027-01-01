package dev.olle.musicbridge

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.UUID

/**
 * Our own GATT client to the watch's Forge service. Android shares one radio
 * link between apps, so this runs next to the official app's connection.
 * All callbacks arrive on the main thread.
 */
@SuppressLint("MissingPermission") // BridgeService checks BLUETOOTH_CONNECT first
class WatchLink(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onLost: () -> Unit,
    private val onMessage: (String) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var gatt: BluetoothGatt? = null
    private var rx: BluetoothGattCharacteristic? = null
    private val queue = ArrayDeque<String>()
    private var writing = false
    private var refreshed = false

    fun connect(device: BluetoothDevice) {
        close()
        Log.add("Waiting for watch ${device.name ?: device.address}")
        // autoConnect: joins an existing link, and reconnects by itself later
        gatt = device.connectGatt(
            context, true, callback, BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK, handler,
        )
    }

    fun close() {
        reset()
        gatt?.disconnect()
        gatt?.close()
        gatt = null
    }

    fun send(message: String) {
        if (rx == null) return
        queue.addLast(message)
        writeNext()
    }

    private fun reset() {
        rx = null
        queue.clear()
        writing = false
    }

    private fun writeNext() {
        val g = gatt ?: return
        val target = rx ?: return
        if (writing) return
        val message = queue.removeFirstOrNull() ?: return
        val type = if (target.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        }
        val result = g.writeCharacteristic(target, message.toByteArray(Charsets.ISO_8859_1), type)
        writing = result == BluetoothStatusCodes.SUCCESS
        Log.add(if (writing) "→ watch: $message" else "Write of $message refused ($result)")
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (g != gatt) return
            reset()
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                Log.add("Watch connected")
                refreshed = false
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                Log.add("Watch disconnected (status $status)")
                onLost()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (g != gatt) return
            val service = g.getService(SERVICE)
            val tx = service?.getCharacteristic(TX)
            val descriptor = tx?.getDescriptor(CCCD)
            if (service == null || tx == null || descriptor == null) {
                if (!refreshed && refreshCache(g)) {
                    refreshed = true
                    Log.add("Forge service not listed, refreshing the cached services")
                    handler.postDelayed({ if (g == gatt) g.discoverServices() }, 1000)
                } else {
                    Log.add("This watch has no Forge Bluetooth service (status $status). Check the firmware.")
                }
                return
            }
            g.setCharacteristicNotification(tx, true)
            val result = g.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            if (result != BluetoothStatusCodes.SUCCESS) Log.add("Could not ask for notifications ($result)")
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (g != gatt || d.uuid != CCCD) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.add("Watch refused notifications (status $status)")
                return
            }
            rx = g.getService(SERVICE)?.getCharacteristic(RX)
            Log.add(if (rx != null) "Forge link ready" else "Forge service has no RX characteristic")
            if (rx != null) onReady()
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (g != gatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) Log.add("Write failed (status $status)")
            writing = false
            writeNext()
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (g != gatt || c.uuid != TX) return
            val message = value.toString(Charsets.ISO_8859_1)
            Log.add("← watch: $message")
            onMessage(message)
        }
    }

    /** Android caches a device's services, and may miss one added by a firmware update. */
    private fun refreshCache(g: BluetoothGatt): Boolean =
        runCatching { g.javaClass.getMethod("refresh").invoke(g) as Boolean }.getOrDefault(false)

    private companion object {
        val SERVICE: UUID = UUID.fromString("c6fb0001-a37d-40ac-89be-887d25e1f5b3")
        val RX: UUID = UUID.fromString("c6fb0002-a37d-40ac-89be-887d25e1f5b3")
        val TX: UUID = UUID.fromString("c6fb0003-a37d-40ac-89be-887d25e1f5b3")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
