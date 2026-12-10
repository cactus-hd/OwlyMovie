package com.amir.movieapp.navigation

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.amir.movieapp.R
import com.amir.movieapp.models.Movie
import com.amir.movieapp.ui.components.AppText as Text
import com.amir.movieapp.ui.theme.OwlyAccent
import com.amir.movieapp.ui.theme.OwlyBackground
import com.amir.movieapp.ui.theme.OwlyInk
import com.amir.movieapp.ui.theme.OwlyMuted
import com.amir.movieapp.ui.theme.OwlySurface
import com.amir.movieapp.utils.ShareCardFormat
import com.amir.movieapp.utils.ShareCardRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ShareCardDialog(
    movie: Movie,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedFormatName by rememberSaveable(movie.id, movie.type) { mutableStateOf(ShareCardFormat.PORTRAIT.name) }
    val selectedFormat = ShareCardFormat.valueOf(selectedFormatName)
    var preview by remember(movie.id, movie.type) { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var isSharing by remember { mutableStateOf(false) }
    var renderError by remember { mutableStateOf<String?>(null) }
    var retryToken by remember { mutableIntStateOf(0) }
    val facebookAppId = stringResource(R.string.facebook_app_id).trim()
    val isInstagramConfigured = facebookAppId.matches(Regex("\\d{5,}"))

    LaunchedEffect(movie, selectedFormat, retryToken) {
        isRendering = true
        renderError = null
        preview = null
        try {
            preview = ShareCardRenderer.render(context, movie, selectedFormat)
            isRendering = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            renderError = error.localizedMessage ?: "Couldn't create the share card."
            isRendering = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(28.dp),
            color = OwlySurface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OwlySurface)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Share this title", color = OwlyInk, fontWeight = FontWeight.Bold)
                        Text("A cinematic card, composed by OWLYMOVIE", color = OwlyMuted)
                    }
                    Surface(
                        modifier = Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onDismiss),
                        color = OwlyBackground,
                        shape = CircleShape
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("×", color = OwlyInk, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 150.dp, max = 380.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(OwlyBackground),
                    contentAlignment = Alignment.Center
                ) {
                    val previewAspectRatio = selectedFormat.width.toFloat() / selectedFormat.height.toFloat()
                    val previewWidth = minOf(maxWidth, 380.dp * previewAspectRatio)
                    when {
                        isRendering -> CircularProgressIndicator(color = OwlyAccent, strokeWidth = 2.5.dp)
                        preview != null -> Image(
                            bitmap = preview!!.asImageBitmap(),
                            contentDescription = "${movie.title} share card preview",
                            modifier = Modifier.width(previewWidth).aspectRatio(previewAspectRatio),
                            contentScale = ContentScale.Fit
                        )
                        else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = OwlyMuted)
                            Text(renderError ?: "Preview unavailable", color = OwlyMuted, textAlign = TextAlign.Center)
                            TextButton(onClick = { retryToken++ }) { Text("Try again", color = OwlyAccent) }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("FORMAT", color = OwlyMuted, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShareCardFormat.entries.forEach { format ->
                            ChoiceChip(
                                label = format.label,
                                selected = selectedFormat == format,
                                onClick = { selectedFormatName = format.name }
                            )
                        }
                    }
                }

                Text(
                    "Card colours are sampled from the cover artwork automatically.",
                    color = OwlyMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val bitmap = preview ?: return@OutlinedButton
                            isSaving = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching { saveToGallery(context, bitmap, movie.title) }
                                }
                                isSaving = false
                                result.onSuccess {
                                    android.widget.Toast.makeText(context, "Saved to Gallery · Pictures/Owlymovie", android.widget.Toast.LENGTH_LONG).show()
                                }.onFailure {
                                    android.widget.Toast.makeText(context, "Couldn't save the card: ${it.localizedMessage ?: "Unknown error"}", android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = preview != null && !isRendering && !isSaving && !isSharing,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        if (isSaving) CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(if (isSaving) "Saving" else "Save image")
                    }
                    Button(
                        onClick = {
                            val bitmap = preview ?: return@Button
                            isSharing = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching { createShareUri(context, bitmap, movie.title) }
                                }
                                isSharing = false
                                result.onSuccess { uri ->
                                    onDismiss()
                                    runCatching { launchShareSheet(context, uri, movie.title) }
                                        .onFailure {
                                            android.widget.Toast.makeText(context, "Couldn't open sharing: ${it.localizedMessage ?: "Unknown error"}", android.widget.Toast.LENGTH_LONG).show()
                                        }
                                }.onFailure {
                                    android.widget.Toast.makeText(context, "Couldn't prepare the card: ${it.localizedMessage ?: "Unknown error"}", android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = preview != null && !isRendering && !isSaving && !isSharing,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OwlyAccent)
                    ) {
                        if (isSharing) CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp, color = Color.White)
                        else Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(if (isSharing) "Preparing" else "Share card", color = Color.White)
                    }
                }
                OutlinedButton(
                    onClick = {
                        val appId = facebookAppId
                        if (!isInstagramConfigured) {
                            android.widget.Toast.makeText(
                                context,
                                "Instagram Story sharing is not activated for OWLYMOVIE yet. You can still save the Story card or use Share card.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                            return@OutlinedButton
                        }
                        isSharing = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    // Instagram Stories require a true 9:16 export even when
                                    // the dialog preview is currently showing the reference portrait.
                                    val storyBitmap = ShareCardRenderer.render(context, movie, ShareCardFormat.STORY)
                                    try {
                                        createShareUri(context, storyBitmap, movie.title)
                                    } finally {
                                        if (!storyBitmap.isRecycled) storyBitmap.recycle()
                                    }
                                }
                            }
                            isSharing = false
                            result.onSuccess { uri ->
                                runCatching { launchInstagramStory(context, uri, appId) }
                                    .onFailure {
                                        android.widget.Toast.makeText(context, it.localizedMessage ?: "Instagram Story couldn't be opened.", android.widget.Toast.LENGTH_LONG).show()
                                    }
                            }.onFailure {
                                android.widget.Toast.makeText(context, "Couldn't prepare the Story image: ${it.localizedMessage ?: "Unknown error"}", android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = preview != null && !isRendering && !isSaving && !isSharing,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add to Instagram Story")
                }
                if (!isInstagramConfigured) {
                    Text(
                        "Instagram Story mode needs OWLYMOVIE to be registered with Meta first. The 9:16 card can still be saved or shared from the Android menu.",
                        color = OwlyMuted,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Text(
                        "Portrait follows the OWLYMOVIE reference. Story is 9:16; Square and Landscape suit chats and feeds.",
                        color = OwlyMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) OwlyAccent.copy(alpha = 0.13f) else OwlyBackground,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (selected) OwlyAccent.copy(alpha = 0.65f) else OwlyMuted.copy(alpha = 0.18f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = OwlyAccent, modifier = Modifier.size(14.dp))
            Text(label, color = if (selected) OwlyAccent else OwlyInk, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}

private fun saveToGallery(context: Context, bitmap: Bitmap, title: String): Uri {
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val displayName = "Owlymovie_${safeFileName(title)}_$timestamp.png"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Owlymovie")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val resolver = context.contentResolver
    val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val uri = resolver.insert(collection, values) ?: error("Gallery couldn't create an image entry")
    try {
        resolver.openOutputStream(uri, "w")?.use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "Image encoding failed" }
            output.flush()
        } ?: error("Gallery output stream is unavailable")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val publish = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, publish, null, null)
        }
        return uri
    } catch (error: Throwable) {
        resolver.delete(uri, null, null)
        throw error
    }
}

private fun createShareUri(context: Context, bitmap: Bitmap, title: String): Uri {
    val directory = File(context.cacheDir, "shared_cards").apply { mkdirs() }
    directory.listFiles()?.filter { it.isFile && System.currentTimeMillis() - it.lastModified() > 7L * 24 * 60 * 60 * 1000 }?.forEach { it.delete() }
    val file = File(directory, "owly_${safeFileName(title)}_${System.currentTimeMillis()}.png")
    FileOutputStream(file).use { output ->
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "Image encoding failed" }
        output.flush()
    }
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private fun launchInstagramStory(context: Context, uri: Uri, metaAppId: String) {
    val packageName = "com.instagram.android"
    val intent = Intent("com.instagram.share.ADD_TO_STORY").apply {
        setPackage(packageName)
        setDataAndType(uri, "image/png")
        putExtra("source_application", metaAppId)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.grantUriPermission(packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) == null) {
        error("Instagram isn't installed or can't accept Story images on this device.")
    }
    context.startActivity(intent)
}

private fun launchShareSheet(context: Context, uri: Uri, title: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "$title · OWLYMOVIE")
        putExtra(Intent.EXTRA_TEXT, "$title — shared from OWLYMOVIE")
        clipData = ClipData.newUri(context.contentResolver, "OWLYMOVIE share card", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(sendIntent, "Share your movie card")
    if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}

private fun safeFileName(value: String): String = value
    .trim()
    .replace(Regex("[^A-Za-z0-9_-]+"), "_")
    .trim('_')
    .take(48)
    .ifBlank { "movie" }
