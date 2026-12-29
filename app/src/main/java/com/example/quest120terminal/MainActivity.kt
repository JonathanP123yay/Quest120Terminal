
package com.example.quest120terminal

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.Base64
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.tananaev.adblib.AdbBase64
import com.tananaev.adblib.AdbConnection
import com.tananaev.adblib.AdbCrypto
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0D0D0D"))
            setPadding(48, 48, 48, 48)
        }

        statusText = TextView(this).apply {
            text = "Discovering ADB..."
            setTextColor(Color.WHITE)
            textSize = 24f
            gravity = Gravity.CENTER
            typeface = Typeface.create(
                "sans-serif-medium",
                Typeface.NORMAL
            )
        }

        layout.addView(statusText)
        setContentView(layout)

        apply120HzAutomatically()
    }

    private fun apply120HzAutomatically() {
        Thread {
            try {
                updateStatus("Discovering ADB port...", Color.WHITE)

                val port = discoverAdbPort()
                    ?: throw Exception(
                        "No active ADB TCP port found.\nEnable wireless ADB first."
                    )

                updateStatus(
                    "ADB found on port $port\nConnecting...",
                    Color.WHITE
                )

                val base64 = AdbBase64 { data ->
                    Base64.encodeToString(data, Base64.NO_WRAP)
                }

                val privateKey = File(filesDir, "adbkey")
                val publicKey = File(filesDir, "adbkey.pub")

                val crypto = if (
                    privateKey.exists() && publicKey.exists()
                ) {
                    AdbCrypto.loadAdbKeyPair(
                        base64,
                        privateKey,
                        publicKey
                    )
                } else {
                    AdbCrypto.generateAdbKeyPair(base64).also {
                        it.saveAdbKeyPair(privateKey, publicKey)
                    }
                }

                val socket = Socket()

                socket.connect(
                    InetSocketAddress("127.0.0.1", port),
                    3000
                )

                val connection = AdbConnection.create(socket, crypto)
                connection.connect()

                updateStatus(
                    "Connected!\nApplying 120 Hz...",
                    Color.WHITE
                )

                val stream = connection.open(
                    "shell:setprop debug.oculus.refreshRate 120; " +
                    "getprop debug.oculus.refreshRate"
                )

                val response = StringBuilder()

                try {
                    while (true) {
                        val data = try {
                            stream.read()
                        } catch (_: IOException) {
                            // The remote shell closed the stream.
                            break
                        }

                        response.append(
                            String(data, Charsets.UTF_8)
                        )
                    }
                } finally {
                    try {
                        stream.close()
                    } catch (_: Exception) {
                    }

                    connection.close()
                    socket.close()
                }

                val result = response.toString().trim()

                if (result.contains("120")) {
                    updateStatus(
                        "120 Hz command verified!\n\n" +
                        "ADB port: $port\n" +
                        "Reported value: $result\n\n" +
                        "The headset may still need a refresh-rate " +
                        "setting change or restart.",
                        Color.parseColor("#00E676")
                    )

                    Thread.sleep(4000)

                    runOnUiThread {
                        finishAndRemoveTask()
                    }
                } else {
                    throw Exception(
                        "The command returned an unexpected result: $result"
                    )
                }

            } catch (e: Exception) {
                updateStatus(
                    "Could not apply 120 Hz\n\n${e.message}",
                    Color.parseColor("#FF5252")
                )
            }
        }.start()
    }

    private fun discoverAdbPort(): Int? {
        val properties = listOf(
            "service.adb.tcp.port",
            "persist.adb.tcp.port",
            "service.adb.listen_addrs"
        )

        val ports = mutableSetOf<Int>()

        for (property in properties) {
            try {
                val process = Runtime.getRuntime().exec(
                    arrayOf("getprop", property)
                )

                val value = process.inputStream
                    .bufferedReader()
                    .use { it.readText().trim() }

                process.waitFor()

                Regex("\\d+")
                    .findAll(value)
                    .forEach {
                        val port = it.value.toIntOrNull()

                        if (port != null && port in 1..65535) {
                            ports.add(port)
                        }
                    }
            } catch (_: Exception) {
                // Continue checking other properties.
            }
        }

        ports.add(5555)

        for (port in ports) {
            if (isPortOpen(port)) {
                return port
            }
        }

        return null
    }

    private fun isPortOpen(port: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(
                    InetSocketAddress("127.0.0.1", port),
                    1000
                )
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun updateStatus(message: String, color: Int) {
        runOnUiThread {
            statusText.text = message
            statusText.setTextColor(color)
        }
    }
}
