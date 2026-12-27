package com.netmusiclite.ui.screens.friends

import com.netmusiclite.ui.components.WatchLoading

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Group
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil.compose.AsyncImage
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.FriendInfo
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.data.Song
import com.netmusiclite.ui.m3e.LocalItemTransformation
import com.netmusiclite.ui.m3e.M3eContactRow
import com.netmusiclite.ui.m3e.M3eList
import com.netmusiclite.ui.m3e.M3eTheme
import com.netmusiclite.ui.theme.EffectiveSeed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ShareTarget(val component: ComponentName, val label: String, val icon: Drawable?)

private fun songLink(song: Song): String? = null

private fun textIntent() = Intent(Intent.ACTION_SEND).setType("text/plain")

@Suppress("DEPRECATION")
private fun Context.shareTargets(): List<ShareTarget> {
    val packages = packageManager
    val priority = listOf("com.tencent.qqlite", "com.tencent.mobileqq", "com.tencent.mm")
    return packages.queryIntentActivities(textIntent(), PackageManager.MATCH_DEFAULT_ONLY)
        .mapNotNull { result ->
            val activity = result.activityInfo ?: return@mapNotNull null
            if (!activity.exported || activity.packageName == packageName) return@mapNotNull null
            val permission = activity.permission
            if (permission != null && checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                return@mapNotNull null
            }
            ShareTarget(
                ComponentName(activity.packageName, activity.name),
                result.loadLabel(packages).toString(),
                runCatching { result.loadIcon(packages) }.getOrNull(),
            )
        }
        .distinctBy { it.component }
        .sortedWith(compareBy<ShareTarget> {
            priority.indexOf(it.component.packageName).takeIf { index -> index >= 0 } ?: priority.size
        }.thenBy { it.label })
}

@Composable
fun SharePickScreen() {
    val song = remember { PlayerEngine.current }
    if (AppearancePrefs.isM3e) ShareOptions(song)
    else M3eTheme(EffectiveSeed) { ShareOptions(song) }
}

@Composable
private fun ShareOptions(song: Song?) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val link = remember(song) { song?.let { listOf(it.title, it.artist).filter(String::isNotBlank).joinToString(" - ") } }
    var targets by remember { mutableStateOf<List<ShareTarget>?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var friends by remember { mutableStateOf<List<FriendInfo>?>(null) }
    var sending by remember { mutableStateOf<Long?>(null) }
    fun notifyUser(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    LaunchedEffect(link) {
        if (link != null) targets = withContext(Dispatchers.IO) {
            runCatching { context.shareTargets() }.getOrDefault(emptyList())
        }
    }
    LaunchedEffect(expanded) {
        if (expanded && friends.isNullOrEmpty()) {
            friends = try {
                MusicGateway.friends(SessionStore.uid).distinctBy { it.id }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                notifyUser("好友获取失败，请重试")
                emptyList()
            }
        }
    }
    M3eList(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
        item(key = "track") {
            ListHeader(modifier = Modifier.fillMaxWidth(), transformation = LocalItemTransformation.current) {
                Text(song?.title ?: "分享歌曲", maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (song == null) {
            item { Text("暂无可分享的歌曲") }
            return@M3eList
        }
        if (SessionStore.loggedIn && !false) {
            item(key = "friends") {
                Button(
                    onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth(),
                    transformation = LocalItemTransformation.current,
                    icon = { Icon(Icons.Rounded.Group, null) },
                    label = { Text(if (expanded) "收起好友" else "分享给好友") },
                )
            }
            if (expanded) {
                if (friends.isNullOrEmpty()) item(key = "friends_status") {
                    if (friends == null) WatchLoading() else Text("暂无可分享的好友")
                }
                items(friends.orEmpty(), key = { it.id }) { friend ->
                    M3eContactRow(friend.name, friend.avatarUrl, null,
                        if (sending == friend.id) "发送中" else "发送", onClick = {
                            if (sending != null) return@M3eContactRow
                            sending = friend.id
                            scope.launch {
                                try {
                                    val response = MusicGateway.shareSongToDetailed(friend.id, song)
                                    notifyUser(if (response.ok) "已分享给${friend.name}" else response.reason ?: "分享失败")
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: Exception) {
                                    notifyUser("分享失败，请重试")
                                } finally {
                                    sending = null
                                }
                            }
                        })
                }
            }
        }
        item(key = "copy") {
            Button(
                onClick = {
                    clipboard.setText(AnnotatedString(link.orEmpty()))
                    notifyUser("已复制歌曲信息")
                },
                modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.filledTonalButtonColors(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(Icons.Rounded.ContentCopy, null) }, label = { Text("复制歌曲信息") },
            )
        }
        item(key = "apps") {
            ListHeader(modifier = Modifier.fillMaxWidth(), transformation = LocalItemTransformation.current) {
                Text("系统分享")
            }
        }
        if (targets?.isEmpty() == true) item { Text("手表上没有可接收链接的应用") }
        items(targets.orEmpty(), key = { it.component.flattenToString() }) { target ->
            Button(
                onClick = {
                    val description = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" - ")
                    val intent = textIntent().setComponent(target.component)
                        .putExtra(Intent.EXTRA_SUBJECT, song.title)
                        .putExtra(Intent.EXTRA_TEXT, "$description\n$link")
                    runCatching { context.startActivity(intent) }.onFailure { notifyUser("无法打开${target.label}") }
                },
                modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.filledTonalButtonColors(),
                transformation = LocalItemTransformation.current,
                icon = { AsyncImage(target.icon, null, modifier = Modifier.size(24.dp)) },
                label = { Text(target.label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}
