package com.netmusiclite.ui.m3e

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.netmusiclite.data.HomeSection
import com.netmusiclite.data.SessionStore
import com.netmusiclite.data.Song
import com.netmusiclite.data.SongRepository
import com.netmusiclite.data.fetchHomepageSections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class HomeRecommendations(
    val loggedIn: Boolean,
    val accountId: Long,
    val sessionEpoch: Int,
) : MutableState<List<Song>> by mutableStateOf(emptyList<Song>()) {
    var sections by mutableStateOf(emptyList<HomeSection>())
        private set
    var chartPage = 1
    var topicIndex = 0
    val songMutex = Mutex()
    private val sectionScope = CoroutineScope(Dispatchers.Main.immediate)
    private var sectionRequest: Deferred<List<HomeSection>>? = null

    fun close() = sectionScope.cancel()

    suspend fun loadSections(force: Boolean = false): Boolean {
        if (!loggedIn) return false
        val request = sectionRequest?.takeUnless { force && it.isCompleted } ?: sectionScope.async {
            val result = try {
                fetchHomepageSections()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            ensureActive()
            if (result.isNotEmpty()) sections = result
            result
        }.also { sectionRequest = it }
        return request.await().isNotEmpty()
    }

    suspend fun refresh() = coroutineScope {
        val sectionsLoaded = async { loadSections(force = true) }
        val songsLoaded = songMutex.withLock {
            
            
            val songs = try {
                SongRepository.recommendations(emptyList())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            currentCoroutineContext().ensureActive()
            if (songs.isNotEmpty()) {
                value = songs
                chartPage = 1
                topicIndex = 0
            }
            songs.isNotEmpty()
        }
        check(sectionsLoaded.await() || songsLoaded)
    }
}

private var homeSession: HomeRecommendations? = null

@Composable
internal fun rememberHomeRecommendations(
    loggedIn: Boolean,
    accountId: Long = SessionStore.uid,
    sessionEpoch: Int = SessionStore.epoch,
): HomeRecommendations = remember(loggedIn, accountId, sessionEpoch) {
    homeSession?.takeIf {
        it.loggedIn == loggedIn && it.accountId == accountId && it.sessionEpoch == sessionEpoch
    } ?: HomeRecommendations(loggedIn, accountId, sessionEpoch).also {
        homeSession?.close()
        homeSession = it
    }
}
