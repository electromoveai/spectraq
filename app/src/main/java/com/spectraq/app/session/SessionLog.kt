package com.spectraq.app.session

import com.spectraq.app.network.DiagnosticSnapshotPayload
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class SessionLog(
    val rootDir: File,
    val jobId: String,
    val sessionId: String,
    val clock: () -> Long = { System.currentTimeMillis() },
    val device: String = ""
) : Closeable {

    val sessionDir: File = File(File(rootDir, jobId), sessionId)
    val logFile: File = File(sessionDir, "log.jsonl")
    val metaFile: File = File(sessionDir, "meta.json")

    val startedAt: Long = clock()
    private var endedAt: Long? = null
    private var isClosed = false

    private val buffer = mutableListOf<String>()
    private var linesCount = 0L
    private var bytesCount = 0L
    private var lastWriteTime = startedAt

    private var lastCodesWritten: List<String>? = null
    private var lastMilWritten: Boolean? = null

    init {
        sessionDir.mkdirs()
        writeMeta()
        // Header is the first line buffered
        appendLine("""{"k":"h","v":1,"job":"$jobId","session":"$sessionId","device":"$device","started":$startedAt}""")
    }

    @Synchronized
    fun appendLine(line: String) {
        if (isClosed) return
        buffer.add(line)
        val now = clock()
        if (now - lastWriteTime >= 1000L) {
            flush()
        }
    }

    @Synchronized
    fun writeReading(signal: String, value: Number?) {
        if (value == null) return
        val d = value.toDouble()
        if (!d.isFinite()) return
        val t = clock()
        appendLine("""{"t":$t,"k":"r","s":"$signal","v":$value}""")
    }

    @Synchronized
    fun writeEvent(eventType: String, dataJson: String) {
        val t = clock()
        appendLine("""{"t":$t,"k":"e","e":"$eventType","d":$dataJson}""")
    }

    @Synchronized
    fun writeConnect(deviceName: String, deviceAddress: String?) {
        val d = JSONObject().apply {
            put("name", deviceName)
            put("device_name", deviceName)
            if (deviceAddress != null) {
                put("address", deviceAddress)
                put("device_address", deviceAddress)
            } else {
                put("address", JSONObject.NULL)
                put("device_address", JSONObject.NULL)
            }
        }
        writeEvent("connect", d.toString())
    }

    @Synchronized
    fun writeDisconnect() {
        writeEvent("disconnect", "{}")
    }

    @Synchronized
    fun writeCodes(codes: List<String>) {
        if (lastCodesWritten != null && lastCodesWritten == codes) {
            return
        }
        lastCodesWritten = ArrayList(codes)
        val arr = JSONArray(codes)
        val d = JSONObject().apply {
            put("codes", arr)
            put("dtcs", arr)
        }
        writeEvent("codes", d.toString())
    }

    @Synchronized
    fun writeMil(milOn: Boolean) {
        if (lastMilWritten != null && lastMilWritten == milOn) {
            return
        }
        lastMilWritten = milOn
        val d = JSONObject().apply {
            put("mil_on", milOn)
            put("milOn", milOn)
            put("active", milOn)
        }
        writeEvent("mil", d.toString())
    }

    @Synchronized
    fun writeSnapshot(payload: DiagnosticSnapshotPayload) {
        writeSnapshot(payload.toJson())
    }

    @Synchronized
    fun writeSnapshot(snapshotJson: String) {
        writeEvent("snapshot", snapshotJson)
    }

    @Synchronized
    fun flush() {
        if (buffer.isEmpty()) {
            writeMeta()
            return
        }
        sessionDir.mkdirs()
        val sb = StringBuilder()
        for (line in buffer) {
            sb.append(line).append("\n")
            linesCount++
        }
        buffer.clear()
        val bytes = sb.toString().toByteArray(Charsets.UTF_8)
        FileOutputStream(logFile, true).use { fos ->
            fos.write(bytes)
            fos.flush()
            fos.fd.sync()
        }
        bytesCount = logFile.length()
        lastWriteTime = clock()
        writeMeta()
    }

    private fun writeMeta() {
        sessionDir.mkdirs()
        val tempFile = File(sessionDir, "meta.json.tmp")
        val meta = SessionMeta(
            jobId = jobId,
            sessionId = sessionId,
            startedAt = startedAt,
            endedAt = endedAt,
            lines = linesCount,
            bytes = bytesCount,
            uploaded = false
        )
        tempFile.writeText(meta.toJson(), Charsets.UTF_8)
        try {
            Files.move(
                tempFile.toPath(),
                metaFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: Exception) {
            try {
                Files.move(
                    tempFile.toPath(),
                    metaFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: Exception) {
                if (metaFile.exists()) metaFile.delete()
                tempFile.renameTo(metaFile)
            }
        }
    }

    @Synchronized
    override fun close() {
        if (isClosed) return
        isClosed = true
        endedAt = clock()
        flush()
    }

    fun readLines(): List<String> {
        return if (logFile.exists()) logFile.readLines(Charsets.UTF_8) else emptyList()
    }

    fun readMeta(): SessionMeta? {
        if (!metaFile.exists()) return null
        return try {
            SessionMeta.fromJson(metaFile.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }
}
