package com.example.hellokotlin

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private var count = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val label = TextView(this).apply { textSize = 24f; text = "Kotlin из Gradle: 0" }
        val button = Button(this).apply {
            text = "+1"
            setOnClickListener { count++; label.text = "Kotlin из Gradle: $count" }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            addView(label); addView(button)
        }
        // targetSdk 35: окно рисуется под строкой состояния — сдвигаем содержимое на размер системных панелей.
        root.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(48, 48 + insets.systemWindowInsetTop, 48, 48 + insets.systemWindowInsetBottom)
            insets
        }
        setContentView(root)
    }
}
