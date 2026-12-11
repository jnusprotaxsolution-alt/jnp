package com.jnuspro.kasir

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.jnuspro.kasir.ui.KasirRoot
import com.jnuspro.kasir.ui.theme.KasirTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { KasirTheme { KasirRoot() } }
    }
}
