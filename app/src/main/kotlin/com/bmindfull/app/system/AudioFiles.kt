package com.bmindfull.app.system

import java.io.File

/** Storage for recorded reflection clips. */
interface AudioFiles {
    fun read(path: String): ByteArray?
    fun delete(path: String)
}

class LocalAudioFiles : AudioFiles {
    override fun read(path: String): ByteArray? = File(path).takeIf { it.isFile }?.readBytes()

    override fun delete(path: String) {
        File(path).delete()
    }
}
