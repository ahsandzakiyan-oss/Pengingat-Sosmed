package id.asjelita.lessaddiction.ui.common

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import id.asjelita.lessaddiction.AppContainer
import id.asjelita.lessaddiction.LessAddictionApp

/** Mengambil AppContainer di dalam factory ViewModel. */
fun CreationExtras.container(): AppContainer = (this[APPLICATION_KEY] as LessAddictionApp).container

fun CreationExtras.app(): LessAddictionApp = this[APPLICATION_KEY] as LessAddictionApp
