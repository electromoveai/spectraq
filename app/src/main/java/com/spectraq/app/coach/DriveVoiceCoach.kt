package com.spectraq.app.coach

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.spectraq.app.network.NetworkConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID

/**
 * Single comment emitted by the drive coach engine.
 */
data class CoachComment(
    val id: String,
    val t: Double,
    val rule: String,
    val text: String,
    val urgent: Boolean,
    val logId: String? = null
)

/**
 * Controller abstraction for transient audio focus with ducking.
 */
interface AudioFocusController {
    fun requestDuckingFocus(): Boolean
    fun abandonFocus(): Boolean
}

/**
 * Standard Android AudioManager implementation of transient ducking audio focus.
 */
class AndroidAudioFocusController(private val context: Context) : AudioFocusController {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: Any? = null

    override fun requestDuckingFocus(): Boolean {
        val am = audioManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val playbackAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(playbackAttributes)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { }
                .build()
            focusRequest = req
            am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                null,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    override fun abandonFocus(): Boolean {
        val am = audioManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = focusRequest as? AudioFocusRequest
            if (req != null) {
                val res = am.abandonAudioFocusRequest(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                focusRequest = null
                res
            } else {
                false
            }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(null) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }
}

/**
 * Abstraction for text-to-speech output.
 */
interface VoiceSpeaker {
    fun speak(text: String, urgent: Boolean = false, onDone: (() -> Unit)? = null)
    fun stop()
    fun shutdown()
    val isSpeaking: Boolean
}

/**
 * Android TextToSpeech implementation using Locale("en", "IN") with fallback Locale.US.
 */
class AndroidVoiceSpeaker(
    context: Context,
    private val onInitCallback: ((Boolean) -> Unit)? = null
) : VoiceSpeaker, TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var isReady = false
    private val lock = Any()
    private val pendingQueue = mutableListOf<Pair<String, (() -> Unit)?>>()
    override var isSpeaking: Boolean = false
        private set

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val ttsRef = tts
            if (ttsRef != null) {
                @Suppress("DEPRECATION")
                val localeIn = Locale("en", "IN")
                val res = ttsRef.setLanguage(localeIn)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    ttsRef.setLanguage(Locale.US)
                }
                setupProgressListener()
                synchronized(lock) {
                    isReady = true
                    drainPendingLocked()
                }
                onInitCallback?.invoke(true)
                return
            }
        }
        onInitCallback?.invoke(false)
    }

    private var activeCallback: (() -> Unit)? = null

    private fun setupProgressListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                synchronized(lock) {
                    isSpeaking = true
                }
            }

            override fun onDone(utteranceId: String?) {
                handleFinished()
            }

            @Deprecated("Deprecated in Java", ReplaceWith("handleFinished()"))
            override fun onError(utteranceId: String?) {
                handleFinished()
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                handleFinished()
            }
        })
    }

    private fun handleFinished() {
        var cb: (() -> Unit)? = null
        synchronized(lock) {
            isSpeaking = false
            cb = activeCallback
            activeCallback = null
            drainPendingLocked()
        }
        cb?.invoke()
    }

    private fun drainPendingLocked() {
        if (!isReady || isSpeaking || pendingQueue.isEmpty()) return
        val (text, onDone) = pendingQueue.removeAt(0)
        speakImmediateLocked(text, onDone)
    }

    private fun speakImmediateLocked(text: String, onDone: (() -> Unit)?) {
        isSpeaking = true
        activeCallback = onDone
        val utteranceId = UUID.randomUUID().toString()
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }
        tts?.speak(text, TextToSpeech.QUEUE_ADD, params, utteranceId)
    }

    override fun speak(text: String, urgent: Boolean, onDone: (() -> Unit)?) {
        synchronized(lock) {
            if (!isReady || isSpeaking) {
                if (urgent) {
                    pendingQueue.add(0, Pair(text, onDone))
                } else {
                    pendingQueue.add(Pair(text, onDone))
                }
                if (isReady && !isSpeaking) {
                    drainPendingLocked()
                }
            } else {
                speakImmediateLocked(text, onDone)
            }
        }
    }

    override fun stop() {
        synchronized(lock) {
            pendingQueue.clear()
            activeCallback = null
            tts?.stop()
            isSpeaking = false
        }
    }

    override fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
    }
}

/**
 * Drive Mode voice coach: polls /coach/comments every 10 s during active recording,
 * speaks new comments out loud (urgent ones first), requests transient audio focus
 * with ducking, and silences/retries network failures.
 */
class DriveVoiceCoach(
    val speaker: VoiceSpeaker,
    val audioFocusController: AudioFocusController? = null,
    private val commentsFetcher: suspend (since: Double) -> List<CoachComment>? = { since ->
        fetchCommentsFromHttp(getCoachBaseUrl(), since)
    },
    var enabled: Boolean = true,
    var onSpoken: ((String) -> Unit)? = null
) {
    constructor(context: Context) : this(
        speaker = AndroidVoiceSpeaker(context.applicationContext),
        audioFocusController = AndroidAudioFocusController(context.applicationContext)
    )

    var lastSpokenText: String? = null
        private set

    private var pollingJob: Job? = null
    var lastSeenT: Double = 0.0
        private set
    val seenCommentIds = mutableSetOf<String>()

    fun start(scope: CoroutineScope) {
        if (pollingJob?.isActive == true) return
        // Only speak comments made after this drive started, never old history
        if (lastSeenT == 0.0) lastSeenT = System.currentTimeMillis() / 1000.0 - 5.0
        pollingJob = scope.launch {
            while (isActive) {
                pollOnce()
                delay(10_000L) // Polls every 10 s
            }
        }
    }

    fun stop() {
        pollingJob?.cancel()
        pollingJob = null
        speaker.stop()
        audioFocusController?.abandonFocus()
    }

    suspend fun pollOnce() {
        val comments = try {
            commentsFetcher(lastSeenT)
        } catch (_: Exception) {
            // Network errors are silent and retried
            null
        } ?: return

        val newComments = comments.filter { it.id !in seenCommentIds }
        if (newComments.isEmpty()) {
            comments.forEach { c ->
                if (c.t > lastSeenT) lastSeenT = c.t
            }
            return
        }

        // Remember ids to avoid repeats
        for (c in newComments) {
            seenCommentIds.add(c.id)
            if (c.t > lastSeenT) {
                lastSeenT = c.t
            }
        }

        // Speaks each new comment's text; urgent ones first
        val sortedComments = newComments.sortedWith(
            compareByDescending<CoachComment> { it.urgent }.thenBy { it.t }
        )

        for (c in sortedComments) {
            if (enabled) {
                speak(c.text, urgent = c.urgent)
            }
        }
    }

    fun testVoice() {
        speak("Voice coach ready", urgent = false)
    }

    fun speak(text: String, urgent: Boolean = false) {
        lastSpokenText = text
        onSpoken?.invoke(text)
        audioFocusController?.requestDuckingFocus()
        speaker.speak(text, urgent = urgent) {
            audioFocusController?.abandonFocus()
        }
    }

    companion object {
        fun getCoachBaseUrl(): String {
            val base = NetworkConfig.getBaseUrl()
            val uriHost = try {
                val host = java.net.URI(base).host
                if (!host.isNullOrEmpty()) host else "127.0.0.1"
            } catch (_: Exception) {
                "127.0.0.1"
            }
            return "http://$uriHost:8160"
        }

        suspend fun fetchCommentsFromHttp(coachBaseUrl: String, since: Double): List<CoachComment>? =
            withContext(Dispatchers.IO) {
                try {
                    val url = URL("${coachBaseUrl.trimEnd('/')}/coach/comments?since=$since")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 5000
                        readTimeout = 5000
                        setRequestProperty("Accept", "application/json")
                    }
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        conn.disconnect()
                        return@withContext null
                    }
                    val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                    conn.disconnect()
                    parseCommentsJson(body)
                } catch (_: Exception) {
                    null // Network errors are silent and retried
                }
            }

        fun parseCommentsJson(jsonStr: String): List<CoachComment> {
            val json = JSONObject(jsonStr)
            val arr = json.optJSONArray("comments") ?: return emptyList()
            val list = mutableListOf<CoachComment>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    CoachComment(
                        id = obj.getString("id"),
                        t = obj.getDouble("t"),
                        rule = obj.optString("rule", ""),
                        text = obj.getString("text"),
                        urgent = obj.optBoolean("urgent", false),
                        logId = if (obj.has("log_id") && !obj.isNull("log_id")) obj.optString("log_id") else null
                    )
                )
            }
            return list
        }
    }
}
