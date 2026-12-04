package com.example.netschooldiary.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.netschooldiary.data.AttachmentItem
import com.example.netschooldiary.ui.theme.AppColors
import com.example.netschooldiary.ui.theme.AppText
import com.example.netschooldiary.web.NetSchoolClient
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class ResolvedAttachmentFile(
    val diskFile: File,
    val displayName: String,
    val mimeType: String,
    val attachmentId: String,
)

private val EXT_TO_MIME = mapOf(
    "pdf" to "application/pdf",
    "doc" to "application/msword",
    "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "xls" to "application/vnd.ms-excel",
    "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "ppt" to "application/vnd.ms-powerpoint",
    "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "odt" to "application/vnd.oasis.opendocument.text",
    "ods" to "application/vnd.oasis.opendocument.spreadsheet",
    "odp" to "application/vnd.oasis.opendocument.presentation",
    "rtf" to "application/rtf",
    "txt" to "text/plain",
    "csv" to "text/csv",
    "md" to "text/plain",
    "log" to "text/plain",
    "json" to "application/json",
    "xml" to "application/xml",
    "html" to "text/html",
    "htm" to "text/html",
    "jpg" to "image/jpeg",
    "jpeg" to "image/jpeg",
    "png" to "image/png",
    "webp" to "image/webp",
    "gif" to "image/gif",
    "bmp" to "image/bmp",
    "heic" to "image/heic",
    "mp3" to "audio/mpeg",
    "m4a" to "audio/mp4",
    "wav" to "audio/wav",
    "ogg" to "audio/ogg",
    "mp4" to "video/mp4",
    "mov" to "video/quicktime",
    "webm" to "video/webm",
    "zip" to "application/zip",
    "rar" to "application/vnd.rar",
    "7z" to "application/x-7z-compressed",
)

private val MIME_TO_EXT = mapOf(
    "application/pdf" to "pdf",
    "application/msword" to "doc",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
    "application/vnd.ms-excel" to "xls",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
    "application/vnd.ms-powerpoint" to "ppt",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx",
    "text/plain" to "txt",
    "text/csv" to "csv",
    "text/html" to "html",
    "image/jpeg" to "jpg",
    "image/png" to "png",
    "image/webp" to "webp",
    "image/gif" to "gif",
    "image/bmp" to "bmp",
    "audio/mpeg" to "mp3",
    "video/mp4" to "mp4",
    "application/zip" to "zip",
)

private fun sanitizeFileName(raw: String): String {
    val cleaned = raw
        .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
        .replace("..", "_")
        .trim()
    return cleaned.ifBlank { "file" }.take(120)
}

private fun sanitizeIdPrefix(id: String): String =
    id.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "att" }

private fun resolveFileName(
    itemName: String,
    suggestedName: String?,
    contentType: String?,
): String {
    val candidate = suggestedName?.takeIf { it.isNotBlank() && it.contains('.') }
        ?: itemName.takeIf { it.isNotBlank() }
        ?: suggestedName
        ?: "Файл"
    val safe = sanitizeFileName(candidate)
    if (safe.contains('.') && safe.substringAfterLast('.').length in 1..6) {
        return safe
    }
    val mimeExt = contentType?.lowercase(Locale.US)?.let { MIME_TO_EXT[it] }
        ?: contentType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
    return if (!mimeExt.isNullOrBlank()) "$safe.$mimeExt" else safe
}

fun resolveMimeType(fileName: String, contentType: String? = null): String {
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
    if (ext.isNotBlank()) {
        EXT_TO_MIME[ext]?.let { return it }
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
    }
    return contentType
        ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
        ?: "application/octet-stream"
}

fun canPreviewInApp(resolved: ResolvedAttachmentFile): Boolean {
    val ext = resolved.diskFile.extension.lowercase(Locale.US)
    val mime = resolved.mimeType.lowercase(Locale.US)
    return mime == "application/pdf" ||
        ext == "pdf" ||
        mime.startsWith("image/") ||
        ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") ||
        mime.startsWith("text/") ||
        ext in setOf("txt", "csv", "md", "log", "json", "xml")
}

suspend fun downloadOrGetCachedAttachment(
    context: Context,
    client: NetSchoolClient,
    item: AttachmentItem,
): ResolvedAttachmentFile = withContext(Dispatchers.IO) {
    val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
    val idPrefix = "${sanitizeIdPrefix(item.id)}_"

    val existing = dir.listFiles()?.firstOrNull {
        it.isFile && it.name.startsWith(idPrefix) && it.length() > 0L
    }
    if (existing != null) {
        val display = existing.name.removePrefix(idPrefix).ifBlank { item.name }
        return@withContext ResolvedAttachmentFile(
            diskFile = existing,
            displayName = display,
            mimeType = resolveMimeType(display),
            attachmentId = item.id,
        )
    }

    val downloaded = client.downloadAttachment(item.id)
    val finalName = resolveFileName(
        itemName = item.name,
        suggestedName = downloaded.suggestedFileName,
        contentType = downloaded.contentType,
    )
    val targetFile = File(dir, "$idPrefix$finalName")
    targetFile.writeBytes(downloaded.bytes)

    ResolvedAttachmentFile(
        diskFile = targetFile,
        displayName = finalName,
        mimeType = resolveMimeType(finalName, downloaded.contentType),
        attachmentId = item.id,
    )
}

fun openAttachmentExternally(context: Context, resolved: ResolvedAttachmentFile): Boolean {
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", resolved.diskFile)
    }.getOrNull() ?: return false

    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, resolved.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = ClipData.newRawUri(resolved.displayName, uri)
    }
    return try {
        context.startActivity(viewIntent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: Exception) {
        false
    }
}

fun shareAttachment(context: Context, resolved: ResolvedAttachmentFile) {
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", resolved.diskFile)
    }.getOrNull()
    if (uri == null) {
        Toast.makeText(context, "Не удалось подготовить файл", Toast.LENGTH_SHORT).show()
        return
    }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = resolved.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, resolved.displayName)
        clipData = ClipData.newRawUri(resolved.displayName, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(sendIntent, "Открыть или отправить файл"))
    }.onFailure {
        Toast.makeText(context, "Нет подходящих приложений для этого файла", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun AttachmentsCard(
    attachments: List<AttachmentItem>,
    client: NetSchoolClient,
    modifier: Modifier = Modifier,
) {
    if (attachments.isEmpty()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadingId by remember { mutableStateOf<String?>(null) }
    var previewFile by remember { mutableStateOf<ResolvedAttachmentFile?>(null) }

    fun handleOpen(item: AttachmentItem, preferInApp: Boolean = false) {
        if (loadingId != null) return
        loadingId = item.id
        scope.launch {
            runCatching {
                downloadOrGetCachedAttachment(context, client, item)
            }.onSuccess { resolved ->
                loadingId = null
                if (preferInApp && canPreviewInApp(resolved)) {
                    previewFile = resolved
                } else if (!openAttachmentExternally(context, resolved)) {
                    if (canPreviewInApp(resolved)) {
                        previewFile = resolved
                    } else {
                        shareAttachment(context, resolved)
                    }
                }
            }.onFailure { err ->
                loadingId = null
                Toast.makeText(
                    context,
                    "Не удалось скачать файл: ${err.message ?: "ошибка сети"}",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    WhiteCard(
        modifier = modifier.testTag("attachments_card"),
        padding = PaddingValues(16.dp),
        spacing = 8.dp,
    ) {
        Text("Файлы (${attachments.size})", style = AppText.Date)
        attachments.forEach { file ->
            val isLoading = loadingId == file.id
            val extLabel = file.name.substringAfterLast('.', "").uppercase(Locale.US)
                .takeIf { it.isNotBlank() && it.length <= 5 }
            val looksPreviewable = extLabel?.lowercase(Locale.US) in setOf(
                "pdf", "jpg", "jpeg", "png", "webp", "gif", "bmp", "txt", "csv", "md", "log", "json", "xml",
            )

            val itemShape = SquircleShape(16.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .clip(itemShape)
                    .background(AppColors.Item, itemShape)
                    .clickable(enabled = loadingId == null) { handleOpen(file) }
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                    .testTag("attachment_item_${file.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(AppColors.AccentSoft, SquircleShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = AppColors.Accent,
                        )
                    } else {
                        Icon(
                            imageVector = FaIcons.Paperclip,
                            contentDescription = "Файл",
                            tint = AppColors.Accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = file.name,
                        style = AppText.ItemTitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isLoading) "Загрузка..." else extLabel?.let { "$it • Нажмите, чтобы открыть" } ?: "Нажмите, чтобы открыть",
                        style = AppText.Date,
                        maxLines = 1,
                    )
                }

                if (looksPreviewable) {
                    IconButton(
                        onClick = { handleOpen(file, preferInApp = true) },
                        enabled = loadingId == null,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("attachment_preview_${file.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = "Предпросмотр",
                            tint = AppColors.TextSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }

    previewFile?.let { resolved ->
        AttachmentPreviewDialog(
            resolved = resolved,
            onOpenExternal = {
                if (!openAttachmentExternally(context, resolved)) {
                    shareAttachment(context, resolved)
                }
            },
            onShare = { shareAttachment(context, resolved) },
            onDismiss = { previewFile = null },
        )
    }
}

@Composable
fun AttachmentPreviewDialog(
    resolved: ResolvedAttachmentFile,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(resolved.mimeType)
    ) { targetUri ->
        if (targetUri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(targetUri)?.use { out ->
                        resolved.diskFile.inputStream().use { inp -> inp.copyTo(out) }
                    } ?: error("Не удалось записать файл")
                }
            }.onSuccess {
                Toast.makeText(context, "Файл сохранён", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Ошибка сохранения: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.Background)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = AppColors.TextPrimary,
                    )
                }
                Text(
                    text = resolved.displayName,
                    style = AppText.ItemTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { saveLauncher.launch(resolved.displayName) },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Сохранить файл",
                        tint = AppColors.TextPrimary,
                    )
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Поделиться",
                        tint = AppColors.TextPrimary,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val ext = resolved.diskFile.extension.lowercase(Locale.US)
                val mime = resolved.mimeType.lowercase(Locale.US)
                when {
                    mime == "application/pdf" || ext == "pdf" -> {
                        PdfPreviewBody(resolved.diskFile)
                    }
                    mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") -> {
                        ImagePreviewBody(resolved.diskFile)
                    }
                    else -> {
                        TextPreviewBody(resolved.diskFile)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Button(
                    onClick = onOpenExternal,
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 16.dp,
                    colors = ButtonDefaults.buttonColorsPrimary(
                        color = AppColors.Accent,
                        contentColor = AppColors.OnAccent,
                    ),
                ) {
                    Text(
                        text = "Открыть в другом приложении",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.OnAccent,
                    )
                }
            }
        }
    }
}

@Composable
private fun ImagePreviewBody(file: File) {
    var bitmap by remember(file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(file.absolutePath) { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(file.absolutePath) {
        val decoded = withContext(Dispatchers.IO) {
            runCatching { decodeSampledBitmap(file, 2048, 2048) }.getOrNull()
        }
        bitmap = decoded
        loadFailed = decoded == null
    }

    val bmp = bitmap
    when {
        loadFailed -> Text("Не удалось открыть изображение", style = AppText.CurrentMeta)
        bmp == null -> CircularProgressIndicator(color = AppColors.Accent)
        else -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 4f)
                        }
                    }
                    .clickable { scale = if (scale > 1.2f) 1f else 2f },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = file.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                )
            }
        }
    }
}

@Composable
private fun PdfPreviewBody(file: File) {
    var pageIndex by remember(file.absolutePath) { mutableIntStateOf(0) }
    var pageCount by remember(file.absolutePath) { mutableIntStateOf(0) }
    var pageBitmap by remember(file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember(file.absolutePath) { mutableStateOf<String?>(null) }
    var rendererHolder by remember(file.absolutePath) { mutableStateOf<Pair<ParcelFileDescriptor, PdfRenderer>?>(null) }

    DisposableEffect(file.absolutePath) {
        onDispose {
            runCatching { rendererHolder?.second?.close() }
            runCatching { rendererHolder?.first?.close() }
            rendererHolder = null
        }
    }

    LaunchedEffect(file.absolutePath) {
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                pfd to renderer
            }
        }
        opened.onSuccess { pair ->
            rendererHolder = pair
            pageCount = pair.second.pageCount
            pageIndex = 0
        }.onFailure {
            errorMsg = "Не удалось открыть PDF (${it.message})"
        }
    }

    LaunchedEffect(rendererHolder, pageIndex) {
        val (_, renderer) = rendererHolder ?: return@LaunchedEffect
        if (pageCount <= 0 || pageIndex !in 0 until pageCount) return@LaunchedEffect
        val rendered = withContext(Dispatchers.IO) {
            runCatching {
                renderer.openPage(pageIndex).use { page ->
                    val maxWidth = 1400
                    val ratio = maxWidth.toFloat() / page.width.coerceAtLeast(1)
                    val w = maxWidth
                    val h = (page.height * ratio).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(AndroidColor.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }.getOrNull()
        }
        if (rendered != null) {
            pageBitmap = rendered
        }
    }

    when {
        errorMsg != null -> Text(errorMsg!!, style = AppText.CurrentMeta)
        pageBitmap == null -> CircularProgressIndicator(color = AppColors.Accent)
        else -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = pageBitmap!!.asImageBitmap(),
                        contentDescription = "Страница ${pageIndex + 1}",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SquircleShape(14.dp)),
                    )
                }

                if (pageCount > 1) {
                    val navShape = SquircleShape(12.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 96.dp, minHeight = 42.dp)
                                .clip(navShape)
                                .background(AppColors.Card, navShape)
                                .clickable(enabled = pageIndex > 0) { pageIndex-- }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Назад",
                                color = if (pageIndex > 0) AppColors.TextPrimary else AppColors.TextMuted,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            text = "${pageIndex + 1} / $pageCount",
                            style = AppText.ItemTitle,
                        )
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 96.dp, minHeight = 42.dp)
                                .clip(navShape)
                                .background(AppColors.Card, navShape)
                                .clickable(enabled = pageIndex < pageCount - 1) { pageIndex++ }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Далее",
                                color = if (pageIndex < pageCount - 1) AppColors.TextPrimary else AppColors.TextMuted,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextPreviewBody(file: File) {
    var content by remember(file.absolutePath) { mutableStateOf<String?>(null) }

    LaunchedEffect(file.absolutePath) {
        content = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = file.inputStream().use { inp ->
                    val buf = ByteArray(256 * 1024)
                    val read = inp.read(buf)
                    if (read > 0) buf.copyOf(read) else ByteArray(0)
                }
                bytes.toString(Charsets.UTF_8)
            }.getOrElse { "Не удалось прочитать файл" }
        }
    }

    val text = content
    if (text == null) {
        CircularProgressIndicator(color = AppColors.Accent)
    } else {
        SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Text(text = text, style = AppText.CurrentMeta, color = AppColors.TextPrimary)
            }
        }
    }
}

private fun decodeSampledBitmap(file: File, reqWidth: Int, reqHeight: Int): Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, opts)
    var inSampleSize = 1
    if (opts.outHeight > reqHeight || opts.outWidth > reqWidth) {
        val halfH = opts.outHeight / 2
        val halfW = opts.outWidth / 2
        while (halfH / inSampleSize >= reqHeight && halfW / inSampleSize >= reqWidth) {
            inSampleSize *= 2
        }
    }
    val finalOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
    return BitmapFactory.decodeFile(file.absolutePath, finalOpts)
}
