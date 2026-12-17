package com.anixart.desktop.data.session

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString

object SecureStore {
    private const val CRYPTPROTECT_UI_FORBIDDEN = 0x1
    private val ENTROPY = "AnixartDesktop.session.v1".toByteArray()

    @Structure.FieldOrder("cbData", "pbData")
    class DataBlob() : Structure() {
        @JvmField var cbData: Int = 0
        @JvmField var pbData: Pointer? = null

        constructor(bytes: ByteArray) : this() {
            if (bytes.isNotEmpty()) {
                val mem = Memory(bytes.size.toLong())
                mem.write(0, bytes, 0, bytes.size)
                pbData = mem
            }
            cbData = bytes.size
        }

        fun bytes(): ByteArray = pbData?.getByteArray(0, cbData) ?: ByteArray(0)
    }

    private interface Crypt32 : Library {
        fun CryptProtectData(
            pDataIn: DataBlob, szDataDescr: WString?, pOptionalEntropy: DataBlob?,
            pvReserved: Pointer?, pPromptStruct: Pointer?, dwFlags: Int, pDataOut: DataBlob
        ): Boolean

        fun CryptUnprotectData(
            pDataIn: DataBlob, ppszDataDescr: Pointer?, pOptionalEntropy: DataBlob?,
            pvReserved: Pointer?, pPromptStruct: Pointer?, dwFlags: Int, pDataOut: DataBlob
        ): Boolean
    }

    private interface Kernel32 : Library {
        fun LocalFree(hMem: Pointer?): Pointer?
    }

    private val crypt32: Crypt32? by lazy { runCatching { Native.load("Crypt32", Crypt32::class.java) }.getOrNull() }
    private val kernel32: Kernel32? by lazy { runCatching { Native.load("Kernel32", Kernel32::class.java) }.getOrNull() }

    val isAvailable: Boolean get() = crypt32 != null && kernel32 != null

    fun protect(data: ByteArray): ByteArray? {
        val api = crypt32 ?: return null
        val out = DataBlob()
        val ok = api.CryptProtectData(DataBlob(data), null, DataBlob(ENTROPY), null, null, CRYPTPROTECT_UI_FORBIDDEN, out)
        if (!ok) {
            println("[SecureStore] CryptProtectData: ошибка ${Native.getLastError()}")
            return null
        }
        return out.bytes().also { kernel32?.LocalFree(out.pbData) }
    }

    fun unprotect(data: ByteArray): ByteArray? {
        val api = crypt32 ?: return null
        val out = DataBlob()
        val ok = api.CryptUnprotectData(DataBlob(data), null, DataBlob(ENTROPY), null, null, CRYPTPROTECT_UI_FORBIDDEN, out)
        if (!ok) {
            println("[SecureStore] CryptUnprotectData: ошибка ${Native.getLastError()}")
            return null
        }
        return out.bytes().also { bytes ->
            out.pbData?.clear(bytes.size.toLong())
            kernel32?.LocalFree(out.pbData)
        }
    }
}
