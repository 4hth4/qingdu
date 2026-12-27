package com.qingdu.reader.ui.reader

import android.app.Activity
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForwardIos
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.qingdu.reader.core.data.AnnotationEntity
import com.qingdu.reader.core.data.BookEntity
import com.qingdu.reader.core.data.DownloadStatus
import com.qingdu.reader.core.data.RemoteImageLoader
import com.qingdu.reader.core.model.PageMode
import com.qingdu.reader.core.model.ReaderTypography
import com.qingdu.reader.core.model.ReadingTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class ReaderSheet { CHAPTERS, NOTES, SETTINGS }

/** 呼出控制栏后无操作自动收起的时间。 */
private const val CONTROLS_AUTO_HIDE_MILLIS = 4_000L
private val READER_TOP_PADDING = 32.dp
private val READER_BOTTOM_PADDING = 10.dp
/** 中央菜单点击区占屏宽的比例，左右翻页带各占 (1 - 该值) / 2；纵向不参与分区，保证全屏无死区。 */
private const val READER_CENTER_TAP_FRACTION = 0.5f

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReaderScreen(bookId: String, targetChapter: Int = -1, targetPage: Int = -1, onBack: () -> Unit, onOpenDetail: (BookEntity) -> Unit) {
    val viewModel: ReaderViewModel = viewModel(factory = ReaderViewModel.factory(bookId, targetChapter, targetPage))
    val ui by viewModel.state.collectAsStateWithLifecycle()
    var controls by remember { mutableStateOf(false) }
    var controlsTick by remember { mutableStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<ReaderSheet?>(null) }
    var annotationDraft by remember { mutableStateOf<String?>(null) }
    var viewerUrl by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    BackHandler {
        when {
            sheet != null -> sheet = null
            annotationDraft != null -> annotationDraft = null
            menuOpen -> menuOpen = false
            controls -> controls = false
            else -> onBack()
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.setActive(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.setActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setActive(false)
            viewModel.saveNow()
        }
    }
    DisposableEffect(ui.settings.keepScreenOn) {
        view.keepScreenOn = ui.settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(ui.settings.brightness) {
        val activity = view.context as? Activity
        val old = activity?.window?.attributes?.screenBrightness ?: -1f
        if (activity != null && ui.settings.brightness >= 0) {
            val attributes = activity.window.attributes
            attributes.screenBrightness = ui.settings.brightness
            activity.window.attributes = attributes
        }
        onDispose {
            if (activity != null) {
                val attributes = activity.window.attributes
                attributes.screenBrightness = old
                activity.window.attributes = attributes
            }
        }
    }
    LaunchedEffect(ui.message) {
        ui.message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() }
    }
    LaunchedEffect(controls, controlsTick, sheet, annotationDraft, menuOpen) {
        if (controls && sheet == null && annotationDraft == null && !menuOpen) {
            delay(CONTROLS_AUTO_HIDE_MILLIS)
            controls = false
        }
    }

    val readingTheme = ui.settings.readingTheme
    SideEffect {
        (view.context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = readingTheme != ReadingTheme.DARK
                isAppearanceLightNavigationBars = readingTheme != ReadingTheme.DARK
            }
        }
    }

    Box(Modifier.fillMaxSize().background(readingTheme.background)) {
        when {
            ui.isLoading -> ReaderLoading(readingTheme)
            ui.error != null -> ReaderError(ui.error!!, readingTheme, onBack)
            ui.content != null && ui.book != null -> BoxWithConstraints(Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val textMeasurer = rememberTextMeasurer()
                val horizontalPadding = ui.settings.horizontalMargin.dp
                val contentWidth = (maxWidth - horizontalPadding * 2).coerceAtLeast(1.dp)
                val contentHeight = (maxHeight - READER_TOP_PADDING - READER_BOTTOM_PADDING).coerceAtLeast(100.dp)
                val widthPx = with(density) { contentWidth.toPx().roundToInt() }
                val heightPx = with(density) { contentHeight.toPx().roundToInt() }
                val chapter = ui.content!!.chapters[ui.chapterIndex]
                var pages by remember { mutableStateOf(emptyList<ReaderPage>()) }
                var pagesChapterIndex by remember { mutableStateOf(-1) }
                var paginating by remember { mutableStateOf(true) }
                var pagingReady by remember { mutableStateOf(false) }
                val pagerState = rememberPagerState(initialPage = ui.pageIndex.coerceAtLeast(0)) { pages.size.coerceAtLeast(1) }
                val scrollState = rememberScrollState()
                var autoNextEnabled by remember(ui.chapterIndex) { mutableStateOf(false) }

                LaunchedEffect(ui.chapterIndex, chapter.text, ui.chapterLoading, ui.chapterError, widthPx, heightPx, ui.settings.fontSize, ui.settings.spacingMode, ui.settings.serif, density.fontScale) {
                    pagingReady = false
                    pagesChapterIndex = -1
                    autoNextEnabled = false
                    if (ui.chapterLoading || ui.chapterError != null) {
                        pages = emptyList()
                        paginating = false
                        return@LaunchedEffect
                    }
                    paginating = true
                    delay(100)
                    pages = withContext(Dispatchers.Default) {
                        viewModel.pagesForCurrent(widthPx, heightPx, density, textMeasurer)
                    }
                    pagesChapterIndex = ui.chapterIndex
                    viewModel.setPageCount(pages.size)
                    paginating = false
                }
                LaunchedEffect(ui.chapterIndex, pages, pagesChapterIndex) {
                    if (pages.isNotEmpty() && pagesChapterIndex == ui.chapterIndex) {
                        val page = ui.pageIndex.coerceIn(0, pages.lastIndex)
                        pagerState.scrollToPage(page)
                        if (ui.settings.pageMode == PageMode.SCROLL) {
                            val fraction = page.toFloat() / pages.lastIndex.coerceAtLeast(1)
                            scrollState.scrollTo((scrollState.maxValue * fraction).roundToInt())
                        }
                        autoNextEnabled = page < pages.lastIndex
                        viewModel.onPageChanged(page, pages[page].text)
                        pagingReady = true
                    }
                }
                LaunchedEffect(pagerState.currentPage) {
                    if (pagingReady && ui.settings.pageMode != PageMode.SCROLL && pages.isNotEmpty()) {
                        val page = pagerState.currentPage.coerceIn(pages.indices)
                        viewModel.onPageChanged(page, pages[page].text)
                    }
                }
                LaunchedEffect(ui.pendingAnchor, ui.chapterIndex, pages, pagesChapterIndex, pagingReady) {
                    val anchor = ui.pendingAnchor ?: return@LaunchedEffect
                    if (!pagingReady || ui.chapterLoading || pagesChapterIndex != ui.chapterIndex || pages.isEmpty()) return@LaunchedEffect
                    val page = ReaderPaginator.pageForAnchor(chapter, anchor, pages)
                    if (page != null) {
                        autoNextEnabled = false
                        pagerState.scrollToPage(page)
                        if (ui.settings.pageMode == PageMode.SCROLL) {
                            val offset = withContext(Dispatchers.Default) {
                                ReaderPaginator.scrollOffsetForAnchor(chapter, anchor, widthPx, heightPx, density, textMeasurer, ui.settings)
                            }
                            if (offset != null) scrollState.scrollTo(offset.coerceIn(0, scrollState.maxValue))
                        }
                        autoNextEnabled = false
                        viewModel.onPageChanged(page, pages[page].text)
                    }
                    viewModel.finishAnchorJump(found = page != null)
                }
                LaunchedEffect(scrollState.value) {
                    if (pagingReady && ui.settings.pageMode == PageMode.SCROLL && pages.isNotEmpty() && scrollState.maxValue > 0) {
                        val page = ((scrollState.value.toFloat() / scrollState.maxValue) * pages.lastIndex).roundToInt().coerceIn(pages.indices)
                        if (page != ui.pageIndex) viewModel.onPageChanged(page, pages[page].text)
                        if (scrollState.value < scrollState.maxValue) {
                            autoNextEnabled = true
                        } else if (autoNextEnabled && ui.pendingAnchor == null && ui.chapterIndex < ui.content!!.chapters.lastIndex) {
                            autoNextEnabled = false
                            viewModel.goToChapter(ui.chapterIndex + 1)
                        }
                    }
                }

                fun turnPage(forward: Boolean) {
                    if (paginating || ui.chapterLoading || ui.chapterError != null || pages.isEmpty()) return
                    val direction = if (forward) 1 else -1
                    if (ui.settings.pageMode == PageMode.SCROLL) {
                        // 先看是否已滚动到边界，再决定滚动或跨章；
                        // 若用“目标值是否变化”判断，动画进行中再点击会被 clamp 到当前值而误跳章。
                        val canScroll = if (forward) scrollState.value < scrollState.maxValue else scrollState.value > 0
                        if (canScroll) {
                            val target = (scrollState.value + direction * heightPx).coerceIn(0, scrollState.maxValue)
                            scope.launch { scrollState.animateScrollTo(target) }
                        } else {
                            val targetChapter = ui.chapterIndex + direction
                            if (targetChapter in ui.content!!.chapters.indices) {
                                viewModel.goToChapter(targetChapter, if (forward) 0 else Int.MAX_VALUE)
                            }
                        }
                    } else {
                        // 用 targetPage（本次动画的最终落点）而非 currentPage 计算目标，
                        // 翻页动画未落定时连点也能逐页累加，不会重复停留在同一页。
                        val target = pagerState.targetPage + direction
                        if (target in pages.indices) {
                            scope.launch { pagerState.animateScrollToPage(target) }
                        } else {
                            val targetChapter = ui.chapterIndex + direction
                            if (targetChapter in ui.content!!.chapters.indices) {
                                viewModel.goToChapter(targetChapter, if (forward) 0 else Int.MAX_VALUE)
                            }
                        }
                    }
                }

                // 屏幕点按分区：-1 上一页、1 下一页、0 呼出/收起菜单。
                // 经 rememberUpdatedState 转交最新闭包，pointerInput 只启动一次，
                // 翻页导致的重组不再销毁重建手势，快速连点不会丢事件。
                val onZoneTap by rememberUpdatedState<(Int) -> Unit> { zone ->
                    when {
                        controls -> {
                            menuOpen = false
                            controls = false
                        }
                        zone == -1 -> turnPage(forward = false)
                        zone == 1 -> turnPage(forward = true)
                        else -> {
                            controlsTick++
                            controls = !controls
                        }
                    }
                }

                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        detectTapGestures(onTap = { offset ->
                            // 按水平位置三分屏幕：左右各 1/4 为翻页带，中间 1/2 全高为菜单带。
                            // 旧版还要求纵向落在中心矩形内，屏幕顶部/底部中带成为无响应死区，已改为纵向不参与判定。
                            val edgeFraction = (1f - READER_CENTER_TAP_FRACTION) / 2f
                            val horizontalFraction = offset.x / size.width
                            onZoneTap(
                                when {
                                    horizontalFraction < edgeFraction -> -1
                                    horizontalFraction > 1f - edgeFraction -> 1
                                    else -> 0
                                }
                            )
                        })
                    }.pointerInput(ui.chapterIndex, pages.size, ui.settings.pageMode, controls, paginating, ui.chapterLoading) {
                        if (ui.settings.pageMode != PageMode.SCROLL) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                var deltaX = 0f
                                var chapterDirection = 0
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    deltaX = change.position.x - down.position.x
                                    if (
                                        chapterDirection == 0 &&
                                        !controls &&
                                        !paginating &&
                                        !ui.chapterLoading &&
                                        ui.chapterError == null &&
                                        pages.isNotEmpty()
                                    ) {
                                        val atChapterEnd =
                                            deltaX <= -viewConfiguration.touchSlop &&
                                                ui.chapterIndex < ui.content!!.chapters.lastIndex &&
                                                pagerState.currentPage == pages.lastIndex &&
                                                pagerState.targetPage == pages.lastIndex
                                        val atChapterStart =
                                            deltaX >= viewConfiguration.touchSlop &&
                                                ui.chapterIndex > 0 &&
                                                pagerState.currentPage == 0 &&
                                                pagerState.targetPage == 0
                                        chapterDirection = when {
                                            atChapterEnd -> 1
                                            atChapterStart -> -1
                                            else -> 0
                                        }
                                    }
                                    if (chapterDirection != 0) change.consume()
                                    if (!change.pressed) break
                                }
                                val threshold = (size.width * 0.15f).coerceAtLeast(viewConfiguration.touchSlop * 2)
                                when {
                                    chapterDirection > 0 && deltaX <= -threshold -> viewModel.goToChapter(ui.chapterIndex + 1)
                                    chapterDirection < 0 && deltaX >= threshold -> viewModel.goToChapter(ui.chapterIndex - 1, Int.MAX_VALUE)
                                }
                            }
                        }
                    }
                ) {
                    when {
                        ui.chapterLoading -> {
                            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                CircularProgressIndicator(Modifier.size(30.dp), color = readingTheme.foreground.copy(alpha = 0.55f), strokeWidth = 2.dp)
                                Text("正在加载章节…", color = readingTheme.foreground.copy(alpha = 0.65f), fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp))
                            }
                        }
                        ui.chapterError != null -> {
                            Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(ui.chapterError ?: "章节加载失败", color = readingTheme.foreground, fontSize = 14.sp, textAlign = TextAlign.Center)
                                TextButton(onClick = viewModel::retryChapter, modifier = Modifier.padding(top = 12.dp)) { Text("重新加载") }
                            }
                        }
                        else -> if (ui.settings.pageMode == PageMode.SCROLL) {
                            val blocks = remember(chapter.text, chapter.title) { ReaderPaginator.chapterBlocks(chapter) }
                            ReaderBodyText(
                                blocks = blocks,
                                annotations = ui.annotations.filter { it.chapterIndex == ui.chapterIndex },
                                color = readingTheme.foreground,
                                settings = ui.settings,
                                pageWidthPx = widthPx, pageHeightPx = heightPx,
                                modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(horizontal = horizontalPadding).padding(top = READER_TOP_PADDING, bottom = READER_BOTTOM_PADDING),
                                onAnnotate = { annotationDraft = it }, onImageClick = { viewerUrl = it }
                            )
                        } else if (ui.settings.pageMode == PageMode.SIMULATION) {
                            ReaderSimulationPager(
                                state = pagerState,
                                paperColor = readingTheme.background,
                                modifier = Modifier.fillMaxSize(),
                                userScrollEnabled = !paginating && pages.isNotEmpty()
                            ) { pageIndex ->
                                Box(Modifier.fillMaxSize().background(readingTheme.background)) {
                                    pages.getOrNull(pageIndex)?.let { page ->
                                        ReaderBodyText(
                                            blocks = page.blocks,
                                            annotations = ui.annotations.filter { it.chapterIndex == ui.chapterIndex && it.pageIndex == pageIndex },
                                            color = readingTheme.foreground,
                                            settings = ui.settings,
                                            pageWidthPx = widthPx, pageHeightPx = heightPx,
                                            modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPadding).padding(top = READER_TOP_PADDING, bottom = READER_BOTTOM_PADDING),
                                            onAnnotate = { annotationDraft = it }, onImageClick = { viewerUrl = it }
                                        )
                                    }
                                }
                            }
                        } else {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxSize().clipToBounds(),
                                userScrollEnabled = !paginating && pages.isNotEmpty(),
                                pageSpacing = 0.dp
                            ) { pageIndex ->
                                val pageOffset = ((pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                                val pageModifier = if (ui.settings.pageMode == PageMode.COVER) {
                                    Modifier.fillMaxSize().graphicsLayer {
                                        translationX = if (pageOffset < 0) -pageOffset * size.width else 0f
                                    }
                                } else {
                                    Modifier.fillMaxSize()
                                }
                                Box(pageModifier.background(readingTheme.background)) {
                                    pages.getOrNull(pageIndex)?.let { page ->
                                        ReaderBodyText(
                                            blocks = page.blocks,
                                            annotations = ui.annotations.filter { it.chapterIndex == ui.chapterIndex && it.pageIndex == pageIndex },
                                            color = readingTheme.foreground,
                                            settings = ui.settings,
                                            pageWidthPx = widthPx, pageHeightPx = heightPx,
                                            modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPadding).padding(top = READER_TOP_PADDING, bottom = READER_BOTTOM_PADDING),
                                            onAnnotate = { annotationDraft = it }, onImageClick = { viewerUrl = it }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (paginating) CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), color = readingTheme.foreground.copy(alpha = 0.45f), strokeWidth = 2.dp)
                }

                ReaderControls(
                    visible = controls,
                    ui = ui,
                    menuOpen = menuOpen,
                    onMenuOpenChange = { open -> menuOpen = open; controlsTick++ },
                    onBack = onBack,
                    onClose = { controls = false },
                    onChapters = { controlsTick++; sheet = ReaderSheet.CHAPTERS },
                    onNotes = { controlsTick++; sheet = ReaderSheet.NOTES },
                    onSettings = { controlsTick++; sheet = ReaderSheet.SETTINGS },
                    onBookmark = { controlsTick++; viewModel.toggleBookmark() },
                    onDownload = { controlsTick++; viewModel.downloadBook() },
                    onViewDetail = { ui.book?.let { book -> controls = false; onOpenDetail(book) } },
                    onNight = { controlsTick++; viewModel.updateSettings { it.copy(readingTheme = if (it.readingTheme == ReadingTheme.DARK) ReadingTheme.PAPER else ReadingTheme.DARK) } },
                    onPreviousChapter = { controlsTick++; if (ui.chapterIndex > 0) viewModel.goToChapter(ui.chapterIndex - 1) },
                    onNextChapter = { controlsTick++; if (ui.chapterIndex < ui.content!!.chapters.lastIndex) viewModel.goToChapter(ui.chapterIndex + 1) },
                    onSeek = { fraction ->
                        val page = (fraction * pages.lastIndex.coerceAtLeast(0)).roundToInt().coerceIn(0, pages.lastIndex.coerceAtLeast(0))
                        if (pages.isNotEmpty()) {
                            if (ui.settings.pageMode == PageMode.SCROLL) scope.launch { scrollState.scrollTo((scrollState.maxValue * fraction).roundToInt()) }
                            else scope.launch { pagerState.scrollToPage(page) }
                            viewModel.onPageChanged(page, pages[page].text)
                        }
                    }
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (controls) 170.dp else 30.dp))
        viewerUrl?.let { url ->
            ReaderImageViewer(url = url, isNight = readingTheme == ReadingTheme.DARK, onDismiss = { viewerUrl = null })
        }
    }

    sheet?.let { currentSheet ->
        ReaderSheets(
            sheet = currentSheet,
            ui = ui,
            onDismiss = { sheet = null },
            onChapter = { chapter, anchor -> viewModel.goToChapter(chapter, anchor = anchor); sheet = null },
            onJump = { chapter, page -> viewModel.jumpTo(chapter, page); sheet = null },
            onSettings = viewModel::updateSettings,
            onDeleteBookmark = viewModel::removeBookmark,
            onDeleteAnnotation = viewModel::removeAnnotation
        )
    }
    annotationDraft?.let { quote ->
        AnnotationEditor(
            quote = quote,
            onDismiss = { annotationDraft = null },
            onSave = { note, color -> viewModel.addAnnotation(quote, note, color); annotationDraft = null }
        )
    }
}

@Composable
private fun ReaderBodyText(
    blocks: List<ReaderBlock>,
    annotations: List<AnnotationEntity>,
    color: Color,
    settings: com.qingdu.reader.core.model.ReaderSettings,
    pageWidthPx: Int,
    pageHeightPx: Int,
    modifier: Modifier,
    onAnnotate: (String) -> Unit,
    onImageClick: (String) -> Unit
) {
    val density = LocalDensity.current
    Column(modifier) {
        blocks.forEachIndexed { index, block ->
            val gap = ReaderTypography.blockGapDp(settings.fontSize, settings.spacingMode).dp
            val topSpacing = if (index == 0) 0.dp else gap
            if (block.kind == ReaderBlockKind.IMAGE) {
                val boxHeight = with(density) {
                    ReaderPaginator.imageHeightPx(pageWidthPx, pageHeightPx, block.mediaWidth, block.mediaHeight).toDp()
                }
                ReaderImageBlock(
                    url = block.text,
                    height = boxHeight,
                    color = color,
                    topSpacing = topSpacing,
                    onClick = { onImageClick(block.text) }
                )
            } else {
                ReaderParagraph(
                    text = block.text,
                    kind = block.kind,
                    annotations = annotations,
                    color = color,
                    settings = settings,
                    topSpacing = topSpacing,
                    onAnnotate = onAnnotate
                )
            }
        }
    }
}

@Composable
private fun ReaderImageBlock(url: String, height: Dp, color: Color, topSpacing: Dp, onClick: () -> Unit) {
    var settled by remember(url) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(initialValue = RemoteImageLoader.cached(url), url) {
        if (value == null) value = RemoteImageLoader.load(url)
        settled = true
    }
    val interaction = remember { MutableInteractionSource() }
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(top = topSpacing).height(height),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null && image.width > 0 && image.height > 0) {
            val ratio = image.width.toFloat() / image.height.toFloat()
            val fittedWidth = min(maxWidth.value, maxHeight.value * ratio).dp
            Box(
                Modifier
                    .size(fittedWidth, (fittedWidth.value / ratio).dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(interactionSource = interaction, indication = null) { onClick() }
            ) {
                Image(image.asImageBitmap(), contentDescription = "查看大图", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        } else {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.045f)), contentAlignment = Alignment.Center) {
                if (!settled) CircularProgressIndicator(Modifier.size(20.dp), color = color.copy(alpha = 0.35f), strokeWidth = 1.5.dp)
                else Text("图片加载失败", color = color.copy(alpha = 0.45f), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ReaderImageViewer(url: String, isNight: Boolean, onDismiss: () -> Unit) {
    var settled by remember(url) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(initialValue = RemoteImageLoader.cached(url), url) {
        if (value == null) value = RemoteImageLoader.load(url)
        settled = true
    }
    val appear = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var closing by remember { mutableStateOf(false) }
    var scale by remember(url) { mutableStateOf(1f) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(candidate: Offset, currentScale: Float): Offset {
        if (currentScale <= 1f || viewSize.width == 0 || viewSize.height == 0) return Offset.Zero
        val maxX = (viewSize.width * (currentScale - 1f)) / 2f
        val maxY = (viewSize.height * (currentScale - 1f)) / 2f
        return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
    }

    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            appear.animateTo(0f, tween(170, easing = FastOutLinearInEasing))
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        appear.animateTo(1f, tween(240, easing = LinearOutSlowInEasing))
    }
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
        onDispose {
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isNight
                    isAppearanceLightNavigationBars = !isNight
                }
            }
        }
    }
    BackHandler(enabled = true) { close() }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear.value }
            .background(Color.Black)
            .onSizeChanged { viewSize = it }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val next = (scale * zoom).coerceIn(1f, 5f)
                    scale = next
                    offset = clampOffset(offset + pan, next)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { close() },
                    onDoubleTap = {
                        scale = if (scale > 1f) 1f else 2.5f
                        offset = Offset.Zero
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        when {
            image != null -> Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "插图",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val enter = 0.94f + 0.06f * appear.value
                        scaleX = scale * enter
                        scaleY = scale * enter
                        translationX = offset.x
                        translationY = offset.y
                    },
                contentScale = ContentScale.Fit
            )
            !settled -> CircularProgressIndicator(Modifier.size(26.dp), color = Color.White.copy(alpha = 0.6f), strokeWidth = 2.dp)
            else -> Text("图片加载失败", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
        }
    }
}

@Composable
private fun ReaderParagraph(
    text: String,
    kind: ReaderBlockKind,
    annotations: List<AnnotationEntity>,
    color: Color,
    settings: com.qingdu.reader.core.model.ReaderSettings,
    topSpacing: Dp,
    onAnnotate: (String) -> Unit
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val textColor = if (kind == ReaderBlockKind.AUTHOR_NOTE) color.copy(alpha = 0.55f) else color
    val annotated = remember(text, annotations) {
        buildAnnotatedString {
            append(text)
            annotations.forEach { annotation ->
                if (annotation.quote.isNotBlank()) {
                    var start = text.indexOf(annotation.quote)
                    while (start >= 0) {
                        addStyle(SpanStyle(background = Color(annotation.color).copy(alpha = 0.24f)), start, start + annotation.quote.length)
                        start = text.indexOf(annotation.quote, start + annotation.quote.length)
                    }
                }
            }
        }
    }
    Text(
        text = annotated,
        modifier = Modifier.fillMaxWidth().padding(top = topSpacing).pointerInput(text) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var cancelled = false
                withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed || change.isConsumed ||
                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                        ) {
                            cancelled = true
                            return@withTimeoutOrNull
                        }
                    }
                }
                if (!cancelled) {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                        if (event.changes.all { !it.pressed }) break
                    }
                    val currentLayout = layout ?: return@awaitEachGesture
                    val offset = currentLayout.getOffsetForPosition(down.position).coerceIn(0, text.lastIndex.coerceAtLeast(0))
                    val lineBreak = text.lastIndexOf('\n', (offset - 1).coerceAtLeast(0))
                    val start = if (lineBreak < 0) 0 else lineBreak + 1
                    val nextBreak = text.indexOf('\n', offset)
                    val end = if (nextBreak < 0) text.length else nextBreak
                    onAnnotate(text.substring(start, end).trim().ifBlank { text.take(120) })
                }
            }
        },
        onTextLayout = { layout = it },
        color = textColor,
        style = ReaderPaginator.textStyle(kind, settings)
    )
}

@Composable
private fun ReaderControls(
    visible: Boolean,
    ui: ReaderUiState,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onChapters: () -> Unit,
    onNotes: () -> Unit,
    onSettings: () -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onViewDetail: () -> Unit,
    onNight: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSeek: (Float) -> Unit
) {
    val background = ui.settings.readingTheme.background
    val foreground = ui.settings.readingTheme.foreground
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = visible, modifier = Modifier.align(Alignment.TopCenter), enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
            Surface(color = background.copy(alpha = 0.97f), shadowElevation = 2.dp) {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回", tint = foreground) }
                        Column(Modifier.weight(1f)) {
                            Text(ui.book?.title.orEmpty(), color = foreground, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(ui.content?.chapters?.getOrNull(ui.chapterIndex)?.title.orEmpty(), color = foreground.copy(alpha = 0.6f), fontSize = 11.sp, maxLines = 1)
                        }
                        IconButton(onClick = onBookmark) { Icon(if (ui.isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, "书签", tint = foreground) }
                        Box {
                            IconButton(onClick = { onMenuOpenChange(true) }) { Icon(Icons.Outlined.MoreVert, "更多", tint = foreground) }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpenChange(false) }) {
                                if (ui.isNetworkBook) {
                                    val task = ui.downloadTask
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                when {
                                                    ui.downloadCompleted -> "下载完成"
                                                    task?.status == DownloadStatus.DOWNLOADING -> if ((task?.total ?: 0) > 0) "正在下载 ${task?.done ?: 0}/${task?.total ?: 0} 章" else "正在准备下载…"
                                                    else -> "下载全本"
                                                }
                                            )
                                        },
                                        onClick = { onMenuOpenChange(false); onDownload() },
                                        enabled = !ui.downloadCompleted && task?.status != DownloadStatus.DOWNLOADING,
                                        leadingIcon = { Icon(Icons.Outlined.FileDownload, null) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("查看详情") },
                                        onClick = { onMenuOpenChange(false); onViewDetail() },
                                        leadingIcon = { Icon(Icons.Outlined.Info, null) }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("书签与批注") },
                                    onClick = { onMenuOpenChange(false); onNotes() },
                                    leadingIcon = { Icon(Icons.Outlined.EditNote, null) }
                                )
                            }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(visible = visible, modifier = Modifier.align(Alignment.BottomCenter), enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
            Surface(color = background.copy(alpha = 0.98f), shadowElevation = 8.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onPreviousChapter, enabled = ui.chapterIndex > 0) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, null, Modifier.size(15.dp)); Text("上一章") }
                        Text("${ui.pageIndex + 1} / ${ui.pageCount.coerceAtLeast(1)}", color = foreground.copy(alpha = 0.65f), fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        TextButton(onClick = onNextChapter, enabled = ui.content?.let { ui.chapterIndex < it.chapters.lastIndex } == true) { Text("下一章"); Icon(Icons.AutoMirrored.Outlined.ArrowForwardIos, null, Modifier.size(15.dp)) }
                    }
                    Slider(
                        value = if (ui.pageCount > 1) ui.pageIndex.toFloat() / (ui.pageCount - 1) else 0f,
                        onValueChange = onSeek,
                        colors = SliderDefaults.colors(activeTrackColor = foreground, thumbColor = foreground, inactiveTrackColor = foreground.copy(alpha = 0.15f))
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        ReaderAction(Icons.AutoMirrored.Outlined.List, "目录", foreground, onChapters)
                        ReaderAction(if (ui.isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, "书签", foreground, onBookmark)
                        ReaderAction(Icons.Outlined.NightsStay, if (ui.settings.readingTheme == ReadingTheme.DARK) "日间" else "夜间", foreground, onNight)
                        ReaderAction(Icons.Outlined.TextFields, "设置", foreground, onSettings)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) { Icon(icon, label, tint = color) }
        Text(label, fontSize = 11.sp, color = color.copy(alpha = 0.75f), modifier = Modifier.padding(top = 0.dp))
    }
}

@Composable
private fun ReaderLoading(theme: ReadingTheme) {
    val transition = rememberInfiniteTransition(label = "reader_loading")
    val alpha by transition.animateFloat(initialValue = 0.25f, targetValue = 0.9f, animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "alpha")
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("倾", fontSize = 44.sp, fontFamily = FontFamily.Serif, color = theme.foreground.copy(alpha = alpha))
        Text("正在铺好书页", fontSize = 12.sp, color = theme.foreground.copy(alpha = 0.55f), modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun ReaderError(message: String, theme: ReadingTheme, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("暂时无法打开这本书", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = theme.foreground)
        Text(message, color = theme.foreground.copy(alpha = 0.65f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
        TextButton(onClick = onBack, modifier = Modifier.padding(top = 20.dp)) { Text("返回书架") }
    }
}
