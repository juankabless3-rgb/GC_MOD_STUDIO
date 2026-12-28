package com.example.core.nintendont

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import com.example.core.BinaryUtils
import com.example.core.GameCubeSpec
import com.example.data.local.GameEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.CRC32
import kotlin.coroutines.coroutineContext

data class NintendontCompatibilityReport(
    val isCompatible: Boolean,
    val gameId: String,
    val folderName: String,
    val targetRelativePath: String,
    val targetIsoFileName: String,
    val checks: List<Pair<String, Boolean>>,
    val warnings: List<String>
)

data class NintendontExportResult(
    val exportedPathLabel: String,
    val bytesWritten: Long,
    val outputCrc32Hex: String,
    val outputSha256Hex: String,
    val durationMs: Long
)

/**
 * Fase 29: Real Nintendont USB folder organizer & validator for GameCube ISO/GCM images.
 * Builds exact layout: games/<Sanitized Title> [<GAMEID6>]/game.iso (or disc2.iso for Disc 2).
 * Never modifies Wii system files or settings.
 */
object NintendontEngine {

    private val illegalFolderChars = Regex("[\\\\/:*?\"<>|]")

    fun sanitizeFolderTitle(rawTitle: String, fallbackGameId: String): String {
        val cleaned = rawTitle
            .replace(illegalFolderChars, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(48)
        return cleaned.ifEmpty { fallbackGameId }
    }

    fun buildTargetIsoFileName(discNumber: Int): String =
        if (discNumber >= 2) "disc2.iso" else "game.iso"

    fun buildFolderName(title: String, gameId: String): String {
        val cleanTitle = sanitizeFolderTitle(title, gameId)
        val cleanId = gameId.uppercase().take(6)
        return "$cleanTitle [$cleanId]"
    }

    fun validateForNintendont(game: GameEntity): NintendontCompatibilityReport {
        val checks = mutableListOf<Pair<String, Boolean>>()
        val warnings = mutableListOf<String>()

        val validMagic = game.isValidGameCubeIso && game.magicWordHex.equals("0xC2339F3D", ignoreCase = true)
        checks.add("Firma GameCube DVD Magic (0xC2339F3D)" to validMagic)

        val validGameId = game.gameId.length == 6 && game.gameId.all { it.isLetterOrDigit() }
        checks.add("Game ID de 6 caracteres (${game.gameId})" to validGameId)

        val hasFst = game.totalFiles > 0 && game.fstOffset > 0L
        checks.add("Tabla FST indexada (${game.totalFiles} archivos)" to hasFst)

        val hasDol = game.dolOffset > 0L
        checks.add("Ejecutable main.dol localizado" to hasDol)

        val standardSize = game.fileSizeBytes == GameCubeSpec.STANDARD_GCM_SIZE
        checks.add("Tamaño estándar 1:1 (1.36 GB)" to standardSize)
        if (!standardSize && game.fileSizeBytes > 0L) {
            warnings.add("Imagen recortada o no estándar (${BinaryUtils.formatBytes(game.fileSizeBytes)}). Nintendont suele admitirlas, pero una copia 1:1 garantiza máxima compatibilidad.")
        }

        val folderName = buildFolderName(game.displayName, game.gameId)
        val isoFileName = buildTargetIsoFileName(game.discNumber)
        val relPath = "games/$folderName/$isoFileName"
        val isCompatible = validMagic && validGameId && hasFst

        if (!isCompatible) {
            warnings.add("Corrige los requisitos fallidos antes de copiar a la memoria USB para Nintendont.")
        }

        return NintendontCompatibilityReport(
            isCompatible = isCompatible,
            gameId = game.gameId.uppercase(),
            folderName = folderName,
            targetRelativePath = relPath,
            targetIsoFileName = isoFileName,
            checks = checks,
            warnings = warnings
        )
    }

    /**
     * Exports a real verified copy into <Selected USB Tree>/games/<Title> [<ID>]/game.iso via SAF DocumentsContract.
     */
    suspend fun exportToUsbTree(
        contentResolver: ContentResolver,
        game: GameEntity,
        usbTreeUri: Uri,
        customFolderTitle: String? = null,
        bufferSizeKb: Int = 256,
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> }
    ): NintendontExportResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val report = validateForNintendont(game)
        if (!report.isCompatible) {
            throw IOException("El ISO no cumple los requisitos mínimos de compatibilidad para Nintendont.")
        }

        val treeDocId = DocumentsContract.getTreeDocumentId(usbTreeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(usbTreeUri, treeDocId)

        val gamesDirUri = findOrCreateDirectory(contentResolver, usbTreeUri, rootDocUri, "games")
        val finalFolderName = if (!customFolderTitle.isNullOrBlank()) {
            buildFolderName(customFolderTitle, game.gameId)
        } else {
            report.folderName
        }
        val gameDirUri = findOrCreateDirectory(contentResolver, usbTreeUri, gamesDirUri, finalFolderName)

        onProgress("Creando ${report.targetIsoFileName} en USB…", 0.05f)
        val destDocUri = DocumentsContract.createDocument(
            contentResolver,
            gameDirUri,
            "application/octet-stream",
            report.targetIsoFileName
        ) ?: throw IOException("No se pudo crear ${report.targetIsoFileName} en la carpeta seleccionada.")

        val buffer = ByteArray(bufferSizeKb.coerceIn(64, 2048) * 1024)
        val crc = CRC32()
        val sha = MessageDigest.getInstance("SHA-256")
        var total = 0L

        contentResolver.openOutputStream(destDocUri)?.use { output ->
            contentResolver.openInputStream(Uri.parse(game.safUri))?.use { input ->
                while (true) {
                    coroutineContext.ensureActive()
                    val r = input.read(buffer)
                    if (r <= 0) break
                    output.write(buffer, 0, r)
                    crc.update(buffer, 0, r)
                    sha.update(buffer, 0, r)
                    total += r
                    if (game.fileSizeBytes > 0L) {
                        val p = 0.08f + (total.toFloat() / game.fileSizeBytes.toFloat()) * 0.90f
                        onProgress("Copiando a games/$finalFolderName/${report.targetIsoFileName}…", p.coerceIn(0.08f, 0.98f))
                    }
                }
                output.flush()
            } ?: throw IOException("No se pudo abrir el ISO origen.")
        } ?: throw IOException("No se pudo abrir el destino USB para escritura.")

        if (game.fileSizeBytes > 0L && total != game.fileSizeBytes) {
            throw IOException("Copia USB incompleta: $total B escritos de ${game.fileSizeBytes} B.")
        }

        onProgress("Exportación Nintendont verificada.", 1f)
        NintendontExportResult(
            exportedPathLabel = "games/$finalFolderName/${report.targetIsoFileName}",
            bytesWritten = total,
            outputCrc32Hex = java.lang.Long.toHexString(crc.value).padStart(8, '0').uppercase(),
            outputSha256Hex = BinaryUtils.bytesToHex(sha.digest(), uppercase = true, spaced = false),
            durationMs = System.currentTimeMillis() - startMs
        )
    }

    private fun findOrCreateDirectory(
        contentResolver: ContentResolver,
        treeUri: Uri,
        parentDocUri: Uri,
        dirName: String
    ): Uri {
        val parentDocId = DocumentsContract.getDocumentId(parentDocUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                val name = cursor.getString(1)
                val mime = cursor.getString(2)
                if (name.equals(dirName, ignoreCase = true) && mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                }
            }
        }
        return DocumentsContract.createDocument(
            contentResolver,
            parentDocUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            dirName
        ) ?: throw IOException("No se pudo crear la carpeta '$dirName' en el destino USB.")
    }
}
