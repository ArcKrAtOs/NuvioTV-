package com.nuvio.tv.core.backup

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.system.exitProcess

private const val FORMAT_VERSION = 1
private const val BACKUP_FOLDER = "MONuvio"
private const val PBKDF2_ITERATIONS = 120_000
private const val KEY_BITS = 256
private const val SALT_BYTES = 16
private const val IV_BYTES = 12
private const val GCM_TAG_BITS = 128

internal data class SavedBackupInfo(
    val name: String,
    val bytes: ByteArray,
    val modifiedAtMs: Long,
    val encrypted: Boolean,
    val includeSecrets: Boolean,
    val sizeBytes: Long,
    val locationLabel: String
)

internal sealed class BackupParseResult {
    data class Plain(val payload: JSONObject) : BackupParseResult()
    data class NeedsPin(val envelope: JSONObject) : BackupParseResult()
    data class Error(val message: String) : BackupParseResult()
}

internal object BackupArchive {
    private val secretFileHints = listOf(
        "auth", "token", "secret", "debrid", "trakt", "simkl", "mdblist",
        "usenet", "torbox", "realdebrid", "alldebrid", "premiumize",
        "supabase", "session", "credential", "password", "pin", "api_key"
    )

    private fun isSecretFile(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        return secretFileHints.any { lower.contains(it) }
    }

    fun isEncryptedBackup(rawBytes: ByteArray): Boolean = runCatching {
        val obj = JSONObject(String(rawBytes, Charsets.UTF_8))
        obj.optBoolean("encrypted", false)
    }.getOrDefault(false)

    fun createBackupBytes(
        context: Context,
        includeSecrets: Boolean,
        pin: String?
    ): ByteArray {
        val payload = JSONObject().apply {
            put("app", "MONuvio")
            put("formatVersion", FORMAT_VERSION)
            put("createdAt", System.currentTimeMillis())
            put("includeSecrets", includeSecrets)

            val dataStoresJson = JSONObject()
            val dsDir = File(context.filesDir, "datastore")
            if (dsDir.exists()) {
                dsDir.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".preferences_pb") }
                    ?.filter { includeSecrets || !isSecretFile(it.name) }
                    ?.sortedBy { it.name }
                    ?.forEach { file ->
                        val encoded = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                        dataStoresJson.put(file.name, encoded)
                    }
            }
            put("dataStores", dataStoresJson)

            val sharedPrefsJson = JSONObject()
            val spDir = File(context.applicationInfo.dataDir, "shared_prefs")
            if (spDir.exists()) {
                spDir.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".xml") }
                    ?.filter { includeSecrets || !isSecretFile(it.name) }
                    ?.sortedBy { it.name }
                    ?.forEach { file ->
                        val encoded = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                        sharedPrefsJson.put(file.name, encoded)
                    }
            }
            put("sharedPrefs", sharedPrefsJson)
        }

        val plainBytes = payload.toString().toByteArray(Charsets.UTF_8)
        return if (includeSecrets && !pin.isNullOrBlank()) {
            val random = SecureRandom()
            val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
            val iv = ByteArray(IV_BYTES).also(random::nextBytes)
            val key = deriveKey(pin, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val ciphertext = cipher.doFinal(plainBytes)

            JSONObject().apply {
                put("app", "MONuvio")
                put("formatVersion", FORMAT_VERSION)
                put("encrypted", true)
                put("includeSecrets", true)
                put("createdAt", System.currentTimeMillis())
                put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("ciphertext", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            }.toString().toByteArray(Charsets.UTF_8)
        } else {
            JSONObject().apply {
                put("app", "MONuvio")
                put("formatVersion", FORMAT_VERSION)
                put("encrypted", false)
                put("includeSecrets", includeSecrets)
                put("createdAt", payload.getLong("createdAt"))
                put("payload", payload)
            }.toString().toByteArray(Charsets.UTF_8)
        }
    }

    fun generateFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        return "monuvio-backup-$stamp.monuviobak"
    }

    fun saveToDownloads(context: Context, fileName: String, bytes: ByteArray): Result<String> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$BACKUP_FOLDER")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: error("Could not open output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return@runCatching "Downloads/$BACKUP_FOLDER/$fileName"
            }
        }
        val baseDir = runCatching {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        }.getOrNull() ?: context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "backups")
        val targetDir = File(baseDir, BACKUP_FOLDER).apply { mkdirs() }
        val file = File(targetDir, fileName)
        file.writeBytes(bytes)
        file.absolutePath
    }.recoverCatching {
        val fallbackDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, BACKUP_FOLDER)
            .apply { mkdirs() }
        val file = File(fallbackDir, fileName)
        file.writeBytes(bytes)
        file.absolutePath
    }

    fun listSavedBackups(context: Context): List<SavedBackupInfo> {
        val results = linkedMapOf<String, SavedBackupInfo>()

        fun addCandidate(name: String, bytes: ByteArray, modifiedAtMs: Long, label: String) {
            if (!name.endsWith(".monuviobak", true) && !name.endsWith(".json", true)) return
            val obj = runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrNull() ?: return
            if (obj.optString("app") != "MONuvio" && !obj.has("dataStores") && !obj.has("payload")) return
            val key = "${name}_${bytes.size}"
            if (key in results) return
            results[key] = SavedBackupInfo(
                name = name,
                bytes = bytes,
                modifiedAtMs = modifiedAtMs,
                encrypted = obj.optBoolean("encrypted", false),
                includeSecrets = obj.optBoolean("includeSecrets", false),
                sizeBytes = bytes.size.toLong(),
                locationLabel = label
            )
        }

        // MediaStore Downloads (Android 10+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val projection = arrayOf(
                    MediaStore.Downloads._ID,
                    MediaStore.Downloads.DISPLAY_NAME,
                    MediaStore.Downloads.DATE_MODIFIED
                )
                val selection = "${MediaStore.Downloads.DISPLAY_NAME} LIKE ? OR ${MediaStore.Downloads.DISPLAY_NAME} LIKE ?"
                val args = arrayOf("%.monuviobak", "monuvio-backup-%.json")
                context.contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    "${MediaStore.Downloads.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                    val modCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol) ?: continue
                        val modMs = cursor.getLong(modCol) * 1000L
                        val uri = android.content.ContentUris.withAppendedId(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            id
                        )
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: continue
                        addCandidate(name, bytes, modMs, "Downloads")
                    }
                }
            }
        }

        // File-based fallback directories
        val dirs = listOfNotNull(
            runCatching { File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), BACKUP_FOLDER) }.getOrNull(),
            runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }.getOrNull(),
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { File(it, BACKUP_FOLDER) },
            File(context.filesDir, BACKUP_FOLDER)
        )
        dirs.forEach { dir ->
            if (!dir.exists() || !dir.isDirectory) return@forEach
            dir.listFiles()
                ?.filter { it.isFile && (it.name.endsWith(".monuviobak", true) || it.name.startsWith("monuvio-backup-", true)) }
                ?.forEach { file ->
                    runCatching {
                        addCandidate(file.name, file.readBytes(), file.lastModified(), dir.name)
                    }
                }
        }

        return results.values.sortedByDescending { it.modifiedAtMs }
    }

    fun parseBackup(rawBytes: ByteArray): BackupParseResult {
        val obj = runCatching { JSONObject(String(rawBytes, Charsets.UTF_8)) }.getOrElse {
            return BackupParseResult.Error("Invalid backup file format.")
        }
        if (obj.optBoolean("encrypted", false)) {
            return BackupParseResult.NeedsPin(obj)
        }
        val payload = obj.optJSONObject("payload") ?: obj
        if (!payload.has("dataStores") && !payload.has("sharedPrefs")) {
            return BackupParseResult.Error("Backup file is missing MONuvio settings data.")
        }
        return BackupParseResult.Plain(payload)
    }

    fun decryptBackup(envelope: JSONObject, pin: String): Result<JSONObject> = runCatching {
        val salt = Base64.decode(envelope.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
        val ciphertext = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)
        val key = deriveKey(pin, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plain = cipher.doFinal(ciphertext)
        JSONObject(String(plain, Charsets.UTF_8))
    }

    fun applyPayload(context: Context, payload: JSONObject): Result<Int> = runCatching {
        var restoredCount = 0
        val dsDir = File(context.filesDir, "datastore").apply { mkdirs() }
        val dataStoresJson = payload.optJSONObject("dataStores")
        if (dataStoresJson != null) {
            val keys = dataStoresJson.keys()
            while (keys.hasNext()) {
                val name = keys.next()
                if (!isSafeFileName(name) || !name.endsWith(".preferences_pb")) continue
                val bytes = Base64.decode(dataStoresJson.getString(name), Base64.NO_WRAP)
                val target = File(dsDir, name)
                val tmp = File(dsDir, "$name.restore_tmp")
                tmp.writeBytes(bytes)
                if (target.exists()) target.delete()
                tmp.renameTo(target)
                restoredCount++
            }
        }

        val spDir = File(context.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
        val sharedPrefsJson = payload.optJSONObject("sharedPrefs")
        if (sharedPrefsJson != null) {
            val keys = sharedPrefsJson.keys()
            while (keys.hasNext()) {
                val name = keys.next()
                if (!isSafeFileName(name) || !name.endsWith(".xml")) continue
                val bytes = Base64.decode(sharedPrefsJson.getString(name), Base64.NO_WRAP)
                val target = File(spDir, name)
                val tmp = File(spDir, "$name.restore_tmp")
                tmp.writeBytes(bytes)
                if (target.exists()) target.delete()
                tmp.renameTo(target)
                restoredCount++
            }
        }
        restoredCount
    }

    fun restartApp(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        exitProcess(0)
    }

    private fun isSafeFileName(name: String): Boolean =
        name.isNotBlank() && !name.contains("/") && !name.contains("\\") && !name.contains("..")

    private fun deriveKey(pin: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(encoded, "AES")
    }
}
