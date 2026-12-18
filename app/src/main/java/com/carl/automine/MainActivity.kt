package com.carl.automine

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val title = TextView(this).apply {
            text = "Closed Mine AutoRepeat"
            textSize = 22f
        }

        val ask = TextView(this).apply {
            text = "\nWhich stage (floor) should I keep repeating?"
            textSize = 16f
        }

        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "e.g. 160"
            setText(prefs.getInt("stage", 160).toString())
        }

        val save = Button(this).apply {
            text = "Save stage"
            setOnClickListener {
                val s = input.text.toString().toIntOrNull()
                if (s != null && s > 0) {
                    prefs.edit().putInt("stage", s).apply()
                    Toast.makeText(context, "Stage $s saved (Area 5, max feathers)", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Enter a valid stage number", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val acc = Button(this).apply {
            text = "1) Turn on accessibility service"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }

        val how = TextView(this).apply {
            textSize = 14f
            text = "\nHow to use:\n" +
                "1. Save your stage above.\n" +
                "2. Tap the button above, find 'Closed Mine AutoRepeat' and turn it on.\n" +
                "3. Open the game and go to the Closed Mine floor list.\n" +
                "4. Tap the floating START button (you can drag it). Tap again to STOP.\n\n" +
                "It loops: pick your stage -> Area 5 -> max feathers (3, or 2/1 if you have fewer) -> " +
                "tap Confirm the moment it shows up -> repeat.\n\n" +
                "The stage can be changed while it is running."
        }

        root.addView(title)
        root.addView(ask)
        root.addView(input)
        root.addView(save)
        root.addView(acc)
        root.addView(how)

        setContentView(ScrollView(this).apply { addView(root) })
    }
}
