package com.lipabill.app.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.File
import java.io.InputStream

/**
 * On-device encryption for the database key, settings and saved files.
 *
 * Built on androidx.security.crypto, which Google deprecated with no drop-in replacement.
 * Moving off it means re-encrypting what people already have saved, so every use goes
 * through here and the eventual switch is one file. Key, schemes and file layout must stay
 * exactly as they are, or existing data becomes unreadable.
 */
@Suppress("DEPRECATION")
object LocalEncryption {

    private fun masterKey(context: Context): MasterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private fun encryptedFile(context: Context, file: File): EncryptedFile = EncryptedFile.Builder(
        context,
        file,
        masterKey(context),
        EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
    ).build()

    /** Opens an encrypted file for reading. */
    fun openInput(context: Context, file: File): InputStream =
        encryptedFile(context, file).openFileInput()

    fun readBytes(context: Context, file: File): ByteArray =
        openInput(context, file).use { it.readBytes() }

    /** Writes a new encrypted file; [file] must not exist yet. */
    fun writeBytes(context: Context, file: File, bytes: ByteArray) {
        encryptedFile(context, file).openFileOutput().use { it.write(bytes) }
    }

    /** Encrypted shared preferences stored under [name]. */
    fun preferences(context: Context, name: String): SharedPreferences =
        EncryptedSharedPreferences.create(
            context,
            name,
            masterKey(context),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
}
