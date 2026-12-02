package com.local.carchivexp.ui.components

import android.text.format.DateUtils
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.local.carchivexp.RemoteFileEntry
import com.local.carchivexp.data.vfs.VfsRouter
import com.local.carchivexp.ui.plural
import java.io.File
import java.util.Locale

enum class FileKind { FOLDER, IMAGE, VIDEO, AUDIO, PDF, APK, ARCHIVE, CODE, TEXT, OTHER }

fun kindOf(entry: RemoteFileEntry): FileKind {
    if (entry.isDirectory) return FileKind.FOLDER
    return when (entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif" -> FileKind.IMAGE
        "mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v" -> FileKind.VIDEO
        "mp3", "flac", "ogg", "wav", "m4a", "aac", "opus" -> FileKind.AUDIO
        "pdf" -> FileKind.PDF
        "apk", "apks", "xapk", "apkm", "obb" -> FileKind.APK
        "zip", "rar", "7z", "tar", "gz", "xz", "bz2", "zst" -> FileKind.ARCHIVE
        "kt", "java", "js", "ts", "py", "c", "cpp", "h", "json", "xml", "html", "css", "sh", "gradle", "kts", "yml", "yaml" -> FileKind.CODE
        "txt", "md", "log", "csv", "ini", "conf", "cfg", "properties", "srt" -> FileKind.TEXT
        else -> FileKind.OTHER
    }
}

data class KindVisual(val icon: ImageVector, val tint: Color)

@Composable
fun visualFor(kind: FileKind): KindVisual {
    val cs = MaterialTheme.colorScheme
    return when (kind) {
        FileKind.FOLDER -> KindVisual(Icons.Outlined.Folder, cs.primary)
        FileKind.IMAGE -> KindVisual(Icons.Outlined.Image, Color(0xFF3FAE7A))
        FileKind.VIDEO -> KindVisual(Icons.Outlined.VideoFile, Color(0xFFD9568E))
        FileKind.AUDIO -> KindVisual(Icons.Outlined.AudioFile, Color(0xFF8E6FE0))
        FileKind.PDF -> KindVisual(Icons.Outlined.PictureAsPdf, Color(0xFFE0594F))
        FileKind.APK -> KindVisual(Icons.Outlined.Android, Color(0xFF4CAF50))
        FileKind.ARCHIVE -> KindVisual(Icons.Outlined.FolderZip, Color(0xFFD99A1E))
        FileKind.CODE -> KindVisual(Icons.Outlined.Code, Color(0xFF3D8FD9))
        FileKind.TEXT -> KindVisual(Icons.AutoMirrored.Outlined.TextSnippet, cs.onSurfaceVariant)
        FileKind.OTHER -> KindVisual(Icons.AutoMirrored.Outlined.InsertDriveFile, cs.onSurfaceVariant)
    }
}

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var i = 0
    while (value >= 1024 && i < units.lastIndex) {
        value /= 1024; i++
    }
    val pt = Locale.forLanguageTag("pt-BR")
    return String.format(pt, if (value >= 100) "%.0f %s" else "%.1f %s", value, units[i])
}

fun formatDateShort(ctx: android.content.Context, millis: Long): String {
    if (millis <= 0) return ""
    return when {
        DateUtils.isToday(millis) -> "Hoje, " + DateUtils.formatDateTime(ctx, millis, DateUtils.FORMAT_SHOW_TIME)
        DateUtils.isToday(millis + DateUtils.DAY_IN_MILLIS) -> "Ontem, " + DateUtils.formatDateTime(ctx, millis, DateUtils.FORMAT_SHOW_TIME)
        else -> DateUtils.formatDateTime(ctx, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
    }
}

fun formatDateLong(ctx: android.content.Context, millis: Long): String =
    if (millis <= 0) "—" else DateUtils.formatDateTime(
        ctx, millis,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME
    )

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRow(
    entry: RemoteFileEntry,
    selected: Boolean,
    compact: Boolean,
    showThumbnail: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val kind = kindOf(entry)
    val visual = visualFor(kind)
    val bg by animateColorAsState(if (selected) cs.secondaryContainer else Color.Transparent, label = "rowBg")
    val iconBox = if (compact) 36.dp else 44.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .heightIn(min = if (compact) 52.dp else 66.dp)
            .padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(iconBox)
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) cs.primary else visual.tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                selected -> Icon(Icons.Filled.Check, "Selecionado", tint = cs.onPrimary, modifier = Modifier.size(22.dp))
                showThumbnail && kind == FileKind.IMAGE && entry.path.startsWith("/") && !VfsRouter.isRestricted(entry.path) -> {
                    Icon(visual.icon, null, tint = visual.tint, modifier = Modifier.size(22.dp))
                    AsyncImage(
                        model = ImageRequest.Builder(ctx)
                            .data(File(entry.path))
                            .size(160)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                else -> Icon(visual.icon, null, tint = visual.tint, modifier = Modifier.size(if (compact) 20.dp else 24.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = cs.onSurface,
                style = MaterialTheme.typography.bodyLarge,
            )
            val info = buildString {
                if (entry.isDirectory) {
                    if (entry.childCount >= 0) append(plural(entry.childCount, "item", "itens")) else append("Pasta")
                } else append(formatSize(entry.size))
                val date = formatDateShort(ctx, entry.lastModified)
                if (date.isNotEmpty()) append("  ·  ").append(date)
            }
            Text(
                info,
                maxLines = 1,
                color = cs.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
