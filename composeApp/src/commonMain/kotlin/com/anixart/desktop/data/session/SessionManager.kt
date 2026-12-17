package com.anixart.desktop.data.session

import com.anixart.desktop.data.model.UserSession
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.RandomAccessFile

object SessionManager {
    private val json = Json { ignoreUnknownKeys = true }
    private val sessionFile = File(AppPaths.dataDir, "session.dat")
    private val legacyFile = File(AppPaths.dataDir, "session.json")

    var currentSession: UserSession? = null
        private set

    init {
        loadSession()
    }

    fun saveSession(session: UserSession) {
        currentSession = session
        try {
            val encrypted = SecureStore.protect(json.encodeToString(session).toByteArray(Charsets.UTF_8))
            if (encrypted == null) {
                println("[Session] шифрование недоступно — сессия не сохранена на диск")
                return
            }
            val tmp = File(sessionFile.parentFile, sessionFile.name + ".tmp")
            tmp.writeBytes(encrypted)
            if (!tmp.renameTo(sessionFile)) {
                sessionFile.delete()
                tmp.renameTo(sessionFile)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun loadSession(): UserSession? {
        try {
            if (sessionFile.exists()) {
                val bytes = SecureStore.unprotect(sessionFile.readBytes())
                if (bytes != null) {
                    val session = json.decodeFromString<UserSession>(bytes.toString(Charsets.UTF_8))
                    bytes.fill(0)
                    currentSession = session
                    wipe(legacyFile)
                    return session
                }
                println("[Session] session.dat не расшифровывается (другой пользователь или компьютер) — нужен повторный вход")
                sessionFile.delete()
            }
            if (legacyFile.exists()) {
                val session = json.decodeFromString<UserSession>(legacyFile.readText())
                currentSession = session
                saveSession(session)
                if (sessionFile.exists()) wipe(legacyFile)
                return session
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    fun clearSession() {
        currentSession = null
        try {
            wipe(sessionFile)
            wipe(legacyFile)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun wipe(file: File) {
        if (!file.exists()) return
        runCatching {
            RandomAccessFile(file, "rws").use { raf ->
                raf.seek(0)
                raf.write(ByteArray(raf.length().toInt()))
            }
        }
        file.delete()
    }
}
