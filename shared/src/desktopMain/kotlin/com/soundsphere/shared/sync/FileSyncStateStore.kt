package com.soundsphere.shared.sync

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class FileSyncStateStore(
    private val file: File,
) : SyncStateStore {
    override fun read(): String? = file.takeIf(File::exists)?.readText()

    override fun write(json: String) {
        file.parentFile.mkdirs()
        val temporary = File(file.path + ".new")
        temporary.writeText(json)
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    companion object {
        /** In the folder that holds the music database. */
        fun inFolder(folder: File) = File(folder, "soundsphere-sync.json")
    }
}
