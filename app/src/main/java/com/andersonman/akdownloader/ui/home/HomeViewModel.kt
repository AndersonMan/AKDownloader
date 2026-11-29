package com.andersonman.akdownloader.ui.home

import android.app.Application
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.andersonman.akdownloader.AKDownloaderApp
import com.andersonman.akdownloader.data.model.MediaItem
import com.andersonman.akdownloader.service.DownloadService
import kotlinx.coroutines.launch

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = (app as AKDownloaderApp).downloadRepository

    val url = mutableStateOf("")
    val analyzing = mutableStateOf(false)
    val results = mutableStateListOf<MediaItem>()
    val message = mutableStateOf<String?>(null)

    /**
     * Télécharge intelligemment :
     * - fichier direct (.mp3, .mp4…) → téléchargement immédiat ;
     * - page web (lecteur, article…) → analyse automatique et liste des médias trouvés,
     *   au lieu d'enregistrer le HTML de la page par erreur.
     */
    fun downloadDirect(onQueued: () -> Unit = {}) {
        val target = url.value.trim()
        if (!target.startsWith("http")) {
            message.value = "Entrez une URL valide (http/https)."
            return
        }
        analyzing.value = true
        message.value = null
        viewModelScope.launch {
            runCatching { repository.analyze(target) }
                .onSuccess { items ->
                    val direct = items.firstOrNull()?.takeIf { it.source == "direct" && items.size == 1 }
                    if (direct != null) {
                        runCatching {
                            val id = repository.enqueue(direct.url, direct.displayName, direct.mimeType)
                            DownloadService.start(getApplication(), longArrayOf(id))
                        }.onSuccess { onQueued() }
                            .onFailure { message.value = "Erreur : ${it.message}" }
                    } else {
                        results.clear()
                        results.addAll(items)
                        message.value = when {
                            items.isEmpty() ->
                                "Ceci est une page web sans média directement exposé. " +
                                    "Ouvrez-la dans l'onglet Navigateur : les médias y seront détectés pendant la lecture."
                            else -> "Page web détectée : ${items.size} média(s) trouvé(s) — choisissez ci-dessous."
                        }
                    }
                }
                .onFailure { message.value = "Erreur : ${it.message}" }
            analyzing.value = false
        }
    }

    fun startDownload(item: MediaItem) {
        viewModelScope.launch {
            runCatching {
                val id = repository.enqueue(item.url, item.displayName, item.mimeType)
                DownloadService.start(getApplication(), longArrayOf(id))
            }.onFailure { message.value = "Erreur : ${it.message}" }
        }
    }

    fun analyze() {
        val target = url.value.trim()
        if (!target.startsWith("http")) {
            message.value = "Entrez une URL valide (http/https)."
            return
        }
        analyzing.value = true
        message.value = null
        viewModelScope.launch {
            runCatching { repository.analyze(target) }
                .onSuccess { items ->
                    results.clear()
                    results.addAll(items)
                    message.value = if (items.isEmpty()) "Aucun média détecté sur cette page." else null
                }
                .onFailure { message.value = "Erreur : ${it.message}" }
            analyzing.value = false
        }
    }
}
