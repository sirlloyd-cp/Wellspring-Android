package com.lloyd.wellspring

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lloyd.wellspring.data.BibleChapter
import com.lloyd.wellspring.data.BibleTranslation
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VerseContextScreen(
    reference: String,
    viewModel: VerseSearchViewModel,
    onBack: () -> Unit
) {
    val selection = remember(reference, viewModel) { viewModel.chapterSelection(reference) }
    val translation by viewModel.currentVersion.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.read_in_context)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.verse_context_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (selection == null) {
                ChapterMessage(stringResource(R.string.verse_context_unavailable))
                return@Column
            }

            var chapterNumber by rememberSaveable(reference) { mutableIntStateOf(selection.firstChapter) }
            if (selection.firstChapter != selection.lastChapter) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { chapterNumber-- },
                        enabled = chapterNumber > selection.firstChapter
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.verse_context_previous_chapter)
                        )
                    }
                    Text(stringResource(R.string.verse_context_chapter, chapterNumber))
                    IconButton(
                        onClick = { chapterNumber++ },
                        enabled = chapterNumber < selection.lastChapter
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.verse_context_next_chapter)
                        )
                    }
                }
            }

            key(chapterNumber, translation) {
                ChapterContent(translation, selection.selectedVerses(chapterNumber)) {
                    viewModel.getChapter(translation, selection.bookId, chapterNumber)
                }
            }
        }
    }
}

@Composable
private fun ChapterContent(
    translation: BibleTranslation,
    selection: IntRange,
    load: suspend () -> BibleChapter?
) {
    var chapter by remember { mutableStateOf<BibleChapter?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        isLoading = true
        chapter = try {
            load()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        isLoading = false
    }

    val loadedChapter = chapter
    when {
        isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        loadedChapter != null -> ChapterReader(loadedChapter, translation, selection)
        else -> ChapterMessage(
            message = stringResource(R.string.verse_context_load_failed),
            onRetry = { attempt++ }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterReader(chapter: BibleChapter, translation: BibleTranslation, selection: IntRange) {
    val selectedIndex = chapter.verses.indexOfFirst { it.overlaps(selection) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceAtLeast(0))
    val fontFamily = LocalVerseFontFamily.current
    val fontScale = LocalVerseFontScale.current
    val selectedVerseLabel = stringResource(R.string.verse_context_selected)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        stickyHeader {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = chapter.reference,
                    fontFamily = fontFamily,
                    fontSize = (22 * fontScale).sp,
                    fontWeight = FontWeight.Bold
                )
                Text(translation.displayName, style = MaterialTheme.typography.labelLarge)
            }
        }
        items(chapter.verses) { verse ->
            val highlighted = verse.overlaps(selection)
            val colors = MaterialTheme.colorScheme
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (highlighted) colors.secondaryContainer else colors.background,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .semantics(mergeDescendants = true) {
                        if (highlighted) stateDescription = selectedVerseLabel
                    },
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (verse.number.isNotEmpty()) {
                    Text(
                        text = verse.number,
                        modifier = Modifier.widthIn(min = 28.dp),
                        fontSize = (14 * fontScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (highlighted) colors.onSecondaryContainer else colors.onSurfaceVariant
                    )
                }
                Text(
                    text = verse.text,
                    fontFamily = fontFamily,
                    fontSize = (18 * fontScale).sp,
                    lineHeight = (27 * fontScale).sp,
                    color = if (highlighted) colors.onSecondaryContainer else colors.onBackground
                )
            }
        }
        if (chapter.copyright.isNotBlank()) {
            item {
                Text(
                    text = chapter.copyright,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChapterMessage(message: String, onRetry: (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(message, textAlign = TextAlign.Center)
        if (onRetry != null) {
            TextButton(onClick = onRetry) { Text(stringResource(R.string.verse_context_retry)) }
        }
    }
}
