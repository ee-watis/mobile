package ua.kpi.energyhousing

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ua.kpi.energyhousing.core.files.SampleConsumption
import ua.kpi.energyhousing.data.files.FileFormat
import ua.kpi.energyhousing.data.files.RecordFileStore
import ua.kpi.energyhousing.data.media.MediaRepository
import ua.kpi.energyhousing.data.media.SampleMedia
import ua.kpi.energyhousing.data.settings.Accent
import ua.kpi.energyhousing.data.settings.ThemeMode
import ua.kpi.energyhousing.data.settings.ThemeSettings
import java.io.ByteArrayOutputStream

/** ПР25: інтеграційні тести – справжні файли, Bitmap і DataStore замість фейків. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class DataLayerTest {
    @get:Rule val tmp = TemporaryFolder()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val container get() = (app as EcoDimApplication).container
    private lateinit var files: RecordFileStore
    private val data = SampleConsumption.generate(2, 1_798_000_000_000L)

    @Before fun setUp() { files = RecordFileStore(tmp.root) }

    @Test fun `відсутній файл - це не помилка`() = runBlocking {
        val c = files.read(FileFormat.CSV); assertNull(c.raw); assertTrue(c.result.records.isEmpty() && c.result.errors.isEmpty())
    }

    @Test fun `одночасні записи не губляться`() = runBlocking {
        for (f in FileFormat.entries) {
            data.map { r -> async { files.append(f, r) } }.awaitAll()
            assertEquals(f.title, data.map { it.time to it.section }.toSet(), files.read(f).result.records.map { it.time to it.section }.toSet())
        }
    }

    @Test fun `пошкоджений JSON не перезаписується`() = runBlocking {
        files.save(FileFormat.JSON, data); files.appendRaw(FileFormat.JSON, "}{")
        val before = files.file(FileFormat.JSON).readText()
        assertTrue(runCatching { files.append(FileFormat.JSON, data[0]) }.exceptionOrNull() is IllegalStateException)
        assertEquals(before, files.file(FileFormat.JSON).readText())
    }

    @Test fun `велике фото зменшується, документ копіюється без змін`() = runBlocking {
        val repo = MediaRepository(app, "test1") { 5L }
        val r = repo.import(SampleMedia.photos().take(1) + SampleMedia.documents { 1_798_000_000_000L }.takeLast(1), "1")
        assertEquals(r.rejected.toString(), 2, r.added)
        val (photo, doc) = repo.items.value
        val b = BitmapFactory.decodeFile(repo.file(photo).path)
        assertEquals(1600 to 1200, b.width to b.height); assertTrue(photo.sizeBytes < photo.originalBytes)
        assertEquals(5, repo.docxText(doc).size); assertNotNull(repo.thumbnail(photo))
    }

    @Test fun `непідтримуваний файл відхиляється, решта додається`() = runBlocking {
        val repo = MediaRepository(app, "test2") { 5L }
        val png = ByteArrayOutputStream().also { Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val r = repo.import(listOf("virus.jpg" to { "MZ…".byteInputStream() }, "a.png" to { png.inputStream() }, "a.png" to { png.inputStream() }), "1")
        assertEquals(2, r.added); assertTrue(r.rejected.single().startsWith("virus.jpg"))
        assertEquals(listOf("a", "a (2)"), repo.items.value.map { it.title })
    }

    @Test fun `перейменування і видалення переживають перезапуск`() = runBlocking {
        val repo = MediaRepository(app, "test3") { 5L }
        repo.import(SampleMedia.photos().take(2), "1")
        val (a, b) = repo.items.value
        assertNull(repo.rename(a, "Дах")); assertNotNull(repo.rename(b, "дах")); repo.delete(b)
        assertFalse(repo.file(b).exists())
        val again = MediaRepository(app, "test3") { 5L }.apply { load() }
        assertEquals(listOf("Дах"), again.items.value.map { it.title })
    }

    @Test fun `тема зберігається у DataStore`() = runBlocking {
        val t = ThemeSettings(ThemeMode.DARK, Accent.BLUE); container.themeStore.save(t)
        assertEquals(t, container.themeStore.settings.first())
    }
}
