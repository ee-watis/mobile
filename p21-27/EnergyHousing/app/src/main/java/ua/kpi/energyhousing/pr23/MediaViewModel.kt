package ua.kpi.energyhousing.pr23

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.energyhousing.core.geo.ComplexObjects
import ua.kpi.energyhousing.core.geo.EnergyObject
import ua.kpi.energyhousing.core.media.MediaItem
import ua.kpi.energyhousing.core.media.MediaKind
import ua.kpi.energyhousing.core.media.MediaQuery
import ua.kpi.energyhousing.core.media.MediaSort
import ua.kpi.energyhousing.data.media.ImportResult
import ua.kpi.energyhousing.data.media.MediaRepository
import ua.kpi.energyhousing.data.media.SampleMedia
import java.io.InputStream

data class MediaState(
    val target: EnergyObject = ComplexObjects.all.first(),
    val query: MediaQuery = MediaQuery(),
    val visible: List<MediaItem> = emptyList(),
    val total: Int = 0,
    val counts: Map<Int, Int> = emptyMap(),
)

/** Спільний ViewModel трьох рівнів ПР23: файли одного об'єкта, фільтр, сортування і всі операції. */
class MediaViewModel(private val repo: MediaRepository, private val clock: () -> Long) : ViewModel() {
    private val target = MutableStateFlow(ComplexObjects.all.first())
    private val query = MutableStateFlow(MediaQuery())
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _message = MutableStateFlow<Pair<String, Boolean>?>(null)
    val message = _message.asStateFlow()

    val state = combine(repo.items, target, query) { all, t, q ->
        val own = all.filter { it.objectId == t.id.toString() }
        MediaState(t, q, q.apply(own), own.size, all.groupingBy { it.objectId.toInt() }.eachCount())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MediaState())

    init { viewModelScope.launch { repo.load() } }

    fun choose(o: EnergyObject) { target.value = o }
    fun toggleKind(k: MediaKind) = query.update { it.copy(kinds = if (k in it.kinds) it.kinds - k else it.kinds + k) }
    fun sort(s: MediaSort) = query.update { it.copy(sort = s) }
    fun search(t: String) = query.update { it.copy(text = t) }

    fun add(uris: List<Uri>) { if (uris.isNotEmpty()) import { repo.importUris(uris, it) } }
    fun add(name: String, open: () -> InputStream) = import { repo.import(listOf(name to open), it) }
    fun addSamples(documents: Boolean) = import { repo.import(SampleMedia.photos() + if (documents) SampleMedia.documents(clock) else emptyList(), it) }

    fun rename(item: MediaItem, title: String, onResult: (String?) -> Unit) = viewModelScope.launch { onResult(repo.rename(item, title)) }
    fun delete(item: MediaItem) = viewModelScope.launch { repo.delete(item); _message.value = "Видалено «${item.title}»" to true }
    fun report(text: String) { _message.value = text to false }

    suspend fun thumb(i: MediaItem): Bitmap? = repo.thumbnail(i)
    suspend fun full(i: MediaItem): Bitmap? = repo.fullImage(i)
    suspend fun docx(i: MediaItem): List<String> = repo.docxText(i)
    fun file(i: MediaItem) = repo.file(i)
    fun shareUri(i: MediaItem): Uri = repo.shareUri(i)

    private fun import(block: suspend (String) -> ImportResult) = viewModelScope.launch {
        _busy.value = true
        _message.value = try {
            val r = block(target.value.id.toString())
            if (r.rejected.isEmpty()) "Додано файлів: ${r.added}" to true
            else "Додано: ${r.added}. Відхилено – ${r.rejected.joinToString("; ")}" to false
        } catch (e: CancellationException) { throw e } catch (e: Exception) { "Помилка: ${e.message}" to false } finally { _busy.value = false }
    }
}
