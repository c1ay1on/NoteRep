package com.NoteRep.recognition

import com.NoteRep.model.Stroke
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import kotlinx.coroutines.tasks.await

/** Recognises one line (or word) of ink. Coordinates are relative to the top of its writing area. */
interface HandwritingRecognizer {
    /** Downloads the model if needed. Needs the internet the first time only. */
    suspend fun prepare()

    /** Candidates, best first. */
    suspend fun recognize(strokes: List<Stroke>, preContext: String, areaWidth: Float, areaHeight: Float): List<String>
}

class MlKitRecognizer : HandwritingRecognizer {
    private val model: DigitalInkRecognitionModel by lazy {
        val identifier = checkNotNull(DigitalInkRecognitionModelIdentifier.fromLanguageTag("en-US"))
        DigitalInkRecognitionModel.builder(identifier).build()
    }

    private val client: DigitalInkRecognizer by lazy {
        DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build())
    }

    override suspend fun prepare() {
        val manager = RemoteModelManager.getInstance()
        if (!manager.isModelDownloaded(model).await()) {
            manager.download(model, DownloadConditions.Builder().build()).await()
        }
    }

    override suspend fun recognize(strokes: List<Stroke>, preContext: String, areaWidth: Float, areaHeight: Float): List<String> {
        val ink = Ink.builder()
        for (stroke in strokes) {
            val builder = Ink.Stroke.builder()
            stroke.points.forEach { builder.addPoint(Ink.Point.create(it.x, it.y, it.t)) }
            ink.addStroke(builder.build())
        }
        val context = RecognitionContext.builder()
            .setPreContext(preContext)
            .setWritingArea(WritingArea(areaWidth, areaHeight))
            .build()
        return client.recognize(ink.build(), context).await().candidates.map { it.text }.take(MAX_CANDIDATES)
    }

    private companion object {
        const val MAX_CANDIDATES = 10
    }
}
