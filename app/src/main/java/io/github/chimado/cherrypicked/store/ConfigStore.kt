package io.github.chimado.cherrypicked.store

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class ConfigStore(private val dir: File) {
    private val file get() = File(dir, "config.json")
    private var loaded = Config()
    private var loadedAt = 0L // lastModified of the file [loaded] came from; 0 = none

    private var unreadable = false // the last load failed, so what the caller holds is not the owner's setup

    /** Defaults when the file can't be read right now (never crash boot on it); [save] then refuses until a load works. */
    fun load(): Config = try { loadOrThrow() } catch (_: IOException) { Config() }

    /** Parses only when the file changed since the last load or save through this store. */
    fun loadOrThrow(): Config {
        val m = file.lastModified()
        if (m == 0L || m != loadedAt) {
            unreadable = true
            loaded = parse()
            loadedAt = m
        }
        unreadable = false
        return loaded
    }

    private fun parse(): Config {
        if (!file.exists()) return Config()
        return try {
            Config.fromJson(file.readText())
        } catch (e: ConfigFormatException) {
            keepBad()
            Config()
        }
    }

    private fun keepBad() {
        try { file.copyTo(File(dir, "config.json.bad"), overwrite = true) } catch (_: IOException) {}
    }

    fun save(c: Config) {
        if (unreadable) throw IOException("config.json could not be read; not overwriting it")
        file.writeDurably(c.toJson())
        loaded = c
        loadedAt = file.lastModified()
    }
}

/** Writes via `<name>.tmp`, fsyncs it, then renames over this file, so a power cut leaves the old or the new content. */
fun File.writeDurably(text: String) {
    val tmp = File(parentFile, "$name.tmp")
    try {
        FileOutputStream(tmp).use { it.write(text.toByteArray()); it.fd.sync() }
        if (!tmp.renameTo(this)) throw IOException("rename failed")
    } catch (e: IOException) {
        tmp.delete()
        throw e
    }
}
