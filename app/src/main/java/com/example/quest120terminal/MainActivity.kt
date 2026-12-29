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
            text = "Applying 120 FPS..."
            setTextColor(Color.WHITE)
            textSize = 24f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

        layout.addView(statusText)
        setContentView(layout)

        apply120HzAutomatically()
    }

    private fun apply120HzAutomatically() {
        Thread {
            try {
                val base64 = AdbBase64 { data -> Base64.encodeToString(data, Base64.NO_WRAP) }
                val privKey = File(filesDir, "adbkey")
                val pubKey = File(filesDir, "adbkey.pub")

                val crypto = if (privKey.exists() && pubKey.exists()) {
                    AdbCrypto.loadAdbKeyPair(base64, privKey, pubKey)
                } else {
                    AdbCrypto.generateAdbKeyPair(base64).also {
                        it.saveAdbKeyPair(privKey, pubKey)
                    }
                }

                val socket = Socket("127.0.0.1", 5555)
                val connection = AdbConnection.create(socket, crypto)
                connection.connect()

                val stream = connection.open("shell:setprop debug.oculus.refreshRate 120 && getprop debug.oculus.refreshRate")
                val response = StringBuilder()
                while (!stream.isClosed) {
                    try {
                        val bytes = stream.read()
                        response.append(String(bytes))
                    } catch (e: Exception) {
                        break
                    }
                }

                stream.close()
                connection.close()
                socket.close()

                val activeRate = response.toString().trim()
                updateStatus("120 FPS Active (${activeRate}Hz)\n\nTap power button off & on to lock.", Color.parseColor("#00E676"))

                Thread.sleep(2000)
                runOnUiThread { finishAndRemoveTask() }

            } catch (e: Exception) {
                updateStatus(
                    "Connection Failed\n\nEnable TCP/IP 5555 via WebADB first.\n(${e.message})",
                    Color.parseColor("#FF5252")
                )
            }
        }.start()
    }

    private fun updateStatus(message: String, color: Int) {
        runOnUiThread {
            statusText.text = message
            statusText.setTextColor(color)
        }
    }
}
