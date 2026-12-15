package com.lipabill.app.data.statement

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper

/** What opening a Safaricom statement PDF produced. The password is never logged. */
sealed class StatementPdfRead {
    data class Text(val value: String) : StatementPdfRead()
    data object NeedsPassword : StatementPdfRead()
    data object WrongPassword : StatementPdfRead()
    data object Unreadable : StatementPdfRead()
}

/**
 * Extracts text from a Safaricom statement PDF on the device.
 * Call from a background thread. [password] is the ID or passport number Safaricom uses.
 */
object StatementPdfReader {
    fun read(context: Context, bytes: ByteArray, password: String?): StatementPdfRead {
        if (bytes.isEmpty()) return StatementPdfRead.Unreadable
        return try {
            PDFBoxResourceLoader.init(context.applicationContext)
            val document = if (password.isNullOrEmpty()) {
                PDDocument.load(bytes)
            } else {
                PDDocument.load(bytes, password)
            }
            document.use { doc ->
                if (doc.numberOfPages < 1) return@use StatementPdfRead.Unreadable
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                    startPage = 1
                    endPage = doc.numberOfPages
                }
                val text = stripper.getText(doc).orEmpty()
                if (text.isBlank()) StatementPdfRead.Unreadable else StatementPdfRead.Text(text)
            }
        } catch (_: InvalidPasswordException) {
            if (password.isNullOrEmpty()) StatementPdfRead.NeedsPassword else StatementPdfRead.WrongPassword
        } catch (_: Throwable) {
            StatementPdfRead.Unreadable
        }
    }
}
