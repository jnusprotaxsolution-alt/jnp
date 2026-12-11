package com.jnuspro.kasir.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jnuspro.kasir.AppContainer
import com.jnuspro.kasir.KasirApp

@Composable
fun container(): AppContainer = (LocalContext.current.applicationContext as KasirApp).container

/** Membuat ViewModel dengan akses ke AppContainer tanpa framework DI. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: (AppContainer) -> VM): VM {
    val c = container()
    return viewModel(factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = create(c) as T
    })
}
