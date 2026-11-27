package com.spectraq.app.report

import android.content.res.AssetManager
import java.io.File
import java.io.FileNotFoundException

interface KnowledgeSource {
    fun read(path: String): String
}

class AssetKnowledgeSource(private val assetManager: AssetManager) : KnowledgeSource {
    override fun read(path: String): String {
        val cleanPath = path.removePrefix("knowledge/").removePrefix("/")
        return assetManager.open("knowledge/$cleanPath").bufferedReader(Charsets.UTF_8).use {
            it.readText()
        }
    }
}

class FileKnowledgeSource(private val baseDir: File) : KnowledgeSource {
    override fun read(path: String): String {
        val candidates = listOf(
            File(baseDir, path),
            File(baseDir, path.removePrefix("knowledge/")),
            File(baseDir, "knowledge/" + path.removePrefix("/"))
        )
        for (f in candidates) {
            if (f.exists() && f.isFile) {
                return f.readText(Charsets.UTF_8)
            }
        }
        throw FileNotFoundException("Knowledge file not found: $path in $baseDir")
    }
}
