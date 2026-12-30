package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.ApkStudioApp
import com.example.viewmodel.ApkStudioViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: ApkStudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ApkStudioApp(viewModel = viewModel)
        }
    }
}
