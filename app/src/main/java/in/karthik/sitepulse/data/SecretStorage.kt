package `in`.karthik.sitepulse.data

import java.io.File

/**
 * Encrypts every value before it is stored. A value that cannot be opened is reported and never treated as empty,
 * because the next save would then replace all data with nothing.
 */
class SecretKeyValueStore(private val inner: KeyValueStore, private val encrypt: (String) -> String = VaultCrypto::encrypt, private val decrypt: (String) -> String = VaultCrypto::decrypt) : KeyValueStore {
    override fun get(key: String): String? = inner.get(key)?.let {
        try { decrypt(it) } catch (e: Exception) { throw OfficeRefused("The business data cannot be opened on this phone. Restore it from a backup under More > Backup.") }
    }
    override fun put(key: String, value: String?) = inner.put(key, value?.let(encrypt))
}

/**
 * For data that older versions stored readable. The first use encrypts everything in one step. If the phone's key is gone, the data
 * looks empty, but nothing is written over it.
 */
class SealedStore(private val inner: KeyValueStore, dump: () -> Map<String, String>, replaceAll: (Map<String, String>) -> Boolean, private val encrypt: (String) -> String = VaultCrypto::encrypt, private val decrypt: (String) -> String = VaultCrypto::decrypt) : KeyValueStore {
    var broken = false
        private set

    init {
        if (inner.get(MARK) == null) try { replaceAll(dump().mapValues { encrypt(it.value) } + (MARK to "1")) } catch (e: Exception) { broken = true }
    }

    override fun get(key: String): String? = inner.get(key)?.let { if (inner.get(MARK) == null) it else try { decrypt(it) } catch (e: Exception) { broken = true; null } }
    override fun put(key: String, value: String?) { get(key); if (!broken) inner.put(key, value?.let(encrypt)) }

    companion object { const val MARK = "#sealed" }
}

/** Encrypted files: logo, signature and documents of clients. */
class OfficeFiles(private val folder: File, private val encrypt: (String) -> String = VaultCrypto::encrypt, private val decrypt: (String) -> String = VaultCrypto::decrypt) {
    private fun file(name: String): File { require(Regex("[a-z0-9-]{1,80}").matches(name)); return File(folder, name) }

    fun put(name: String, bytes: ByteArray) {
        if (bytes.size > MOST) throw OfficeRefused("The file is larger than 5 MB.")
        if (total() + bytes.size > ALL) throw OfficeRefused("All documents together may have 30 MB. Delete an old one first.")
        folder.mkdirs()
        // Written next to the old file first, so an interruption never leaves half a file.
        val new = File(folder, "$name.new")
        new.writeText(encrypt(java.util.Base64.getEncoder().encodeToString(bytes)))
        if (!new.renameTo(file(name))) throw OfficeRefused("The file could not be saved.")
    }

    fun get(name: String): ByteArray? = if (name.isEmpty()) null else file(name).takeIf { it.isFile }?.let {
        try { java.util.Base64.getDecoder().decode(decrypt(it.readText())) } catch (e: Exception) { null }
    }

    fun delete(name: String) { file(name).delete() }
    fun names(): List<String> = folder.listFiles()?.map { it.name }?.filter { Regex("[a-z0-9-]{1,80}").matches(it) }?.sorted() ?: emptyList()
    private fun total() = folder.listFiles()?.sumOf { it.length() * 3 / 5 } ?: 0

    fun dump(): Map<String, String> = names().mapNotNull { n -> get(n)?.let { n to java.util.Base64.getEncoder().encodeToString(it) } }.toMap()

    fun replaceAll(files: Map<String, String>) {
        val decoded = files.mapValues { java.util.Base64.getDecoder().decode(it.value) }
        names().filter { it !in files }.forEach(::delete)
        decoded.forEach { (n, b) -> put(n, b) }
    }

    companion object {
        const val MOST = 5_000_000

        /** At most one byte more than allowed, so that [put] can refuse a file that is too large without filling the memory. Works on every Android version, unlike readNBytes. */
        fun read(input: java.io.InputStream): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            val part = ByteArray(16_384)
            while (out.size() <= MOST) {
                val n = input.read(part, 0, minOf(part.size, MOST + 1 - out.size()))
                if (n < 0) break
                out.write(part, 0, n)
            }
            return out.toByteArray()
        }
        const val ALL = 30_000_000
        /** The same picture always gets the same name, so an old invoice keeps its old logo. */
        fun pictureName(bytes: ByteArray) = "img-" + java.security.MessageDigest.getInstance("SHA-256").digest(bytes).take(16).joinToString("") { "%02x".format(it) }
    }
}
