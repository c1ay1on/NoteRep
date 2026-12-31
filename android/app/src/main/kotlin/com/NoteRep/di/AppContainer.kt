package com.NoteRep.di

import android.content.Context
import com.NoteRep.BuildConfig
import com.NoteRep.data.GlyphRepository
import com.NoteRep.data.NoteRepDatabase
import com.NoteRep.data.SettingsStore
import com.NoteRep.data.WorkRepository
import com.NoteRep.engine.RuleIntentEngine
import com.NoteRep.layout.HandwritingLayouter
import com.NoteRep.model.IntentEngine
import com.NoteRep.model.PageLayouter
import com.NoteRep.net.BackendRepository
import com.NoteRep.net.Connectivity
import com.NoteRep.net.NoteRepApi
import com.NoteRep.net.RefiningIntentEngine
import com.NoteRep.pdf.InkPdfService
import com.NoteRep.pdf.PdfService
import com.NoteRep.recognition.HandwritingRecognizer
import com.NoteRep.recognition.MlKitRecognizer
import com.NoteRep.recognition.PageRecognizer
import com.NoteRep.speech.Speaker

/** Manual dependency injection: the one place that chooses implementations. */
class AppContainer(private val context: Context) {
    private val ruleEngine = RuleIntentEngine()
    private val localEngine: IntentEngine = ruleEngine
    private val layouter: PageLayouter = HandwritingLayouter()
    private val pdf: PdfService = InkPdfService

    private val database = NoteRepDatabase.create(context)
    private val api = NoteRepApi.create(BuildConfig.BACKEND_URL)
    private val handwriting: HandwritingRecognizer = MlKitRecognizer()

    val dao = database.dao()
    val settings = SettingsStore(context)
    val glyphs = GlyphRepository(dao)
    val works = WorkRepository(context, dao, layouter, pdf)
    val backend = BackendRepository(api, settings)
    val connectivity = Connectivity(context)
    val intentEngine: IntentEngine = RefiningIntentEngine(
        local = localEngine,
        api = api,
        smartHelpOn = { settings.current().smartHelp },
        isOnline = connectivity::isOnline,
        childToken = backend::childTokenOrNull,
    )
    val pageRecognizer = PageRecognizer(handwriting)
    val speaker by lazy { Speaker(context) }

    suspend fun prepareRecognizer() = handwriting.prepare()

    /** Loads the engine's word lists off the main thread, before the child presses Done. */
    suspend fun warmUpEngine() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ruleEngine.warmUp() }

    /** Deletes everything on this phone. Returns false when pages shared online could not be removed too. */
    suspend fun deleteAllData(): Boolean {
        speaker.stop()
        val remoteGone = kotlinx.coroutines.withTimeoutOrNull(8_000) { backend.deleteRemoteChild() } ?: false
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            database.clearAllTables()
            works.deleteFiles()
        }
        settings.clear()
        return remoteGone
    }
}
