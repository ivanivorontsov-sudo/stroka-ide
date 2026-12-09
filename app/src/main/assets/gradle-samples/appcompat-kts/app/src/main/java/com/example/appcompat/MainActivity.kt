package com.example.appcompat

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.appcompat.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private var count = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.subtitle = "versionName " + BuildConfig.VERSION_NAME
        binding.plusButton.setOnClickListener {
            count++
            binding.counterText.text = "AppCompat: $count"
        }
    }
}
