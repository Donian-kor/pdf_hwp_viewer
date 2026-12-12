package kr.docuview.app

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemColors
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kr.docuview.app.data.DocumentDatabase
import kr.docuview.app.data.DocumentScanCache
import kr.docuview.app.data.SettingsManager
import kr.docuview.app.importer.DocumentImporter
import kr.docuview.app.importer.DocumentScanner
import kr.docuview.app.ui.FileBrowserScreen
import kr.docuview.app.ui.HomeScreen
import kr.docuview.app.ui.PrivacyPolicyScreen
import kr.docuview.app.ui.ReaderScreen
import kr.docuview.app.ui.SettingsScreen
import kr.docuview.app.ui.theme.DocuViewTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    internal val pendingOpenRequestTracker = PendingOpenRequestTracker<Uri>()

    /** 리더 화면에서 UI가 숨겨진 상태인지 여부. 시스템 내비게이션 바 표시를 결정한다. */
    internal val readerChromeHidden = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureSystemBars()
        publishIncomingUri(intent, savedInstanceState == null)

        val database = DocumentDatabase.getInstance(applicationContext)
        val settingsManager = SettingsManager(applicationContext)

        setContent {
            val settings by settingsManager.settings.collectAsState()
            val pendingOpenRequest by pendingOpenRequestTracker.request.collectAsState()

            DocuViewTheme(themeMode = settings.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    DocumentViewerApp(
                        database = database,
                        settingsManager = settingsManager,
                        pendingOpenRequest = pendingOpenRequest,
                        onPendingOpenRequestHandled = { requestId ->
                            pendingOpenRequestTracker.finish(requestId)
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        publishIncomingUri(intent, allowRedelivery = true)
    }

    /**
     * Publishes [intent]'s URI as a new request.
     *
     * On a recreated activity, the delivered intent is retained by the platform,
     * so the same URI is intentionally republished even after the previous
     * tracker state was lost with the process. A fresh integer-delivered intent
     * may safely be published again because it receives a new request ID.
     */
    private fun publishIncomingUri(intent: Intent?, allowRedelivery: Boolean) {
        if (!allowRedelivery) return
        resolveIncomingUri(intent)?.let(pendingOpenRequestTracker::publish)
    }

    private fun resolveIncomingUri(intent: Intent?): Uri? {
        if (intent == null) return null

        val action = intent.action ?: return null
        if (action != Intent.ACTION_VIEW && action != Intent.ACTION_SEND && action != Intent.ACTION_OPEN_DOCUMENT) {
            return null
        }

        return intent.data
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
    }

    override fun onResume() {
        super.onResume()
        configureSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            configureSystemBars()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 화면 회전·폴드 전환 후에도 시스템 바 숨김 상태를 유지한다.
        configureSystemBars()
    }

    internal fun setReaderChromeHidden(hidden: Boolean) {
        if (readerChromeHidden.value == hidden) return
        readerChromeHidden.value = hidden
        configureSystemBars()
    }

    private fun configureSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            // 문서만 보는 모드에서는 시스템 내비게이션 바까지 숨겨 화면 전체를 사용한다.
            if (readerChromeHidden.value) {
                hide(WindowInsetsCompat.Type.navigationBars())
            } else {
                show(WindowInsetsCompat.Type.navigationBars())
            }
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

@Composable
private fun DocumentViewerApp(
    database: DocumentDatabase,
    settingsManager: SettingsManager,
    pendingOpenRequest: PendingOpenRequest<Uri>? = null,
    onPendingOpenRequestHandled: (Long) -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? MainActivity
    val readerChromeHidden = activity?.readerChromeHidden?.value == true
    val dao = remember(database) { database.documentDao() }
    val importer = remember(context, dao) { DocumentImporter(context.applicationContext, dao) }
    val recentDocuments by dao.observeRecent().collectAsState(initial = emptyList())
    val settings by settingsManager.settings.collectAsState()
    val scope = rememberCoroutineScope()

    var activeDocument by remember { mutableStateOf<kr.docuview.app.data.DocumentEntity?>(null) }
    var appTab by rememberSaveable { mutableStateOf(AppTab.Home) }
    var showPrivacyPolicy by rememberSaveable { mutableStateOf(false) }
    val scanCache = remember(context) { DocumentScanCache(context.applicationContext) }
    var scannedFiles by remember { mutableStateOf(scanCache.loadFiles()) }
    // 캐시된 목록은 즉시 보여주되, 프로세스 시작 후 첫 문서찾기 진입 시 한 번 재스캔한다.
    var hasScanned by rememberSaveable { mutableStateOf(false) }
    var scanningFiles by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    // 뒤로 가기 및 앱 완전 종료 처리
    BackHandler {
        when {
            showPrivacyPolicy -> {
                showPrivacyPolicy = false
            }
            activeDocument != null -> {
                activeDocument = null
            }
            appTab != AppTab.Home -> {
                appTab = AppTab.Home
            }
            else -> {
                // 더 이상 뒤로 갈 화면이 없으면 최근 앱 목록에도 안 남게 완벽 종료
                activity?.finishAndRemoveTask()
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                importing = true
                errorMessage = null
                try {
                    activeDocument = importer.import(uri)
                } catch (error: Exception) {
                    errorMessage = error.message ?: "파일을 가져오지 못했습니다."
                } finally {
                    importing = false
                }
            }
        }
    }

    val openHome: () -> Unit = {
        appTab = AppTab.Home
        activeDocument = null
    }

    val openBrowser: () -> Unit = {
        appTab = AppTab.Browser
        activeDocument = null
    }

    val openSettingsScreen: () -> Unit = {
        appTab = AppTab.Settings
        activeDocument = null
    }

    val startScan: () -> Unit = {
        if (!scanningFiles) {
            scope.launch {
                scanningFiles = true
                val result = withContext(Dispatchers.IO) { DocumentScanner.scan() }
                scannedFiles = result
                scanCache.save(result)
                hasScanned = true
                scanningFiles = false
            }
        }
    }

    // 외부에서 전달된 문서 열기 요청을 처리한다. 완료 신호는 ID가 일치하는
    // 요청만 지우므로, 늦게 도착한 이전 처리 결과가 새 요청을 지우지 않는다.
    LaunchedEffect(pendingOpenRequest) {
        val request = pendingOpenRequest ?: return@LaunchedEffect
        importing = true
        errorMessage = null
        try {
            activeDocument = withContext(Dispatchers.IO) {
                importer.import(request.value)
            }
        } catch (error: Exception) {
            errorMessage = error.message ?: "파일을 가져오지 못했습니다."
        } finally {
            importing = false
            onPendingOpenRequestHandled(request.id)
        }
    }

    // 리더를 벗어나면 UI 숨김 상태를 해제해 시스템 바를 원래대로 되돌린다.
    LaunchedEffect(activeDocument) {
        if (activeDocument == null) activity?.setReaderChromeHidden(false)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // 600dp 이상(태블릿·폴더블 펼침·스마트폰 가로)에서는 하단 바 대신 좌측 레일을 사용한다.
        val useNavigationRail = maxWidth >= 600.dp
        val showNavigation = activeDocument == null || !readerChromeHidden
        val activeNavIndex = when {
            activeDocument != null -> -1
            appTab == AppTab.Settings -> 2
            appTab == AppTab.Browser -> 1
            else -> 0
        }
        val navItems = listOf(
            AppNavItem("홈", "홈", Icons.Default.Home, 0),
            AppNavItem("문서 찾기", "문서", Icons.Default.Add, 1),
            AppNavItem("설정", "설정", Icons.Default.Settings, 2),
        )
        val onNavigate: (Int) -> Unit = { index ->
            when (index) {
                0 -> openHome()
                1 -> openBrowser()
                2 -> openSettingsScreen()
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            // 문서만 보는 모드에서는 시스템 바 인셋까지 무시해 화면 끝까지 채운다.
            contentWindowInsets = if (activeDocument != null && readerChromeHidden) {
                WindowInsets(0, 0, 0, 0)
            } else {
                WindowInsets.safeDrawing
            },
            bottomBar = {
                if (!useNavigationRail && showNavigation) {
                    AppBottomNavigationBar(navItems, activeNavIndex, onNavigate)
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    // 안쪽 화면의 Scaffold가 같은 인셋을 한 번 더 더하지 않도록 소비한다.
                    .consumeWindowInsets(innerPadding),
            ) {
                if (useNavigationRail && showNavigation) {
                    AppNavigationRail(navItems, activeNavIndex, onNavigate)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    if (showPrivacyPolicy) {
                        PrivacyPolicyScreen(onBack = { showPrivacyPolicy = false })
                    } else if (activeDocument != null) {
                        ReaderScreen(
                            document = activeDocument!!,
                            dao = dao,
                            onBack = { activeDocument = null },
                            restoreLastPage = settings.restoreLastPage,
                            compactMode = settings.compactMode,
                            keepScreenOn = settings.keepScreenOn,
                            fullscreenReading = settings.fullscreenReading,
                            onChromeHiddenChange = { hidden -> activity?.setReaderChromeHidden(hidden) },
                        )
                    } else if (appTab == AppTab.Settings) {
                        SettingsScreen(
                            onBack = { openHome() },
                            restoreLastPage = settings.restoreLastPage,
                            onRestoreLastPageChange = { settingsManager.setRestoreLastPage(it) },
                            compactMode = settings.compactMode,
                            onCompactModeChange = { settingsManager.setCompactMode(it) },
                            keepScreenOn = settings.keepScreenOn,
                            onKeepScreenOnChange = { settingsManager.setKeepScreenOn(it) },
                            themeMode = settings.themeMode,
                            onThemeModeChange = { settingsManager.setThemeMode(it) },
                            fullscreenReading = settings.fullscreenReading,
                            onFullscreenReadingChange = { settingsManager.setFullscreenReading(it) },
                            onClearRecentDocuments = {
                                scope.launch {
                                    dao.clearRecentDocuments()
                                }
                            },
                            onPrivacyPolicyClick = { showPrivacyPolicy = true },
                        )
                    } else if (appTab == AppTab.Browser) {
                        FileBrowserScreen(
                            importing = importing,
                            initialFiles = scannedFiles,
                            hasScanned = hasScanned,
                            scanning = scanningFiles,
                            onScan = startScan,
                            onBack = { openHome() },
                            onOpenFile = { file ->
                                scope.launch {
                                    importing = true
                                    errorMessage = null
                                    try {
                                        activeDocument = importer.import(Uri.fromFile(file))
                                    } catch (error: Exception) {
                                        errorMessage = error.message ?: "파일을 가져오지 못했습니다."
                                    } finally {
                                        importing = false
                                    }
                                }
                            },
                            onFileDeleted = { file ->
                                scope.launch {
                                    // 경로가 일치하는 문서만 삭제한다. 이름 기준 폴백은
                                    // 같은 이름의 무관한 문서까지 지울 수 있다.
                                    val deletedDocuments = dao.getDocumentsByLocalPath(file.absolutePath)
                                    deletedDocuments.forEach { dao.deleteDocument(it.id) }
                                    if (activeDocument?.localPath == file.absolutePath) {
                                        activeDocument = null
                                    }
                                    scannedFiles = scannedFiles.filter { it.absolutePath != file.absolutePath }
                                    scanCache.save(scannedFiles)
                                }
                            },
                        )
                    } else {
                        HomeScreen(
                            documents = recentDocuments,
                            importing = importing,
                            errorMessage = errorMessage,
                            onOpenPicker = { openBrowser() },
                            onOpenDocument = { document ->
                                // 홈 화면은 importer를 거치지 않으므로, 외부에서 삭제·이동된
                                // file:// 문서는 여기서 존재 여부를 확인해야 한다.
                                // 확인하지 않으면 리더가 기술적 예외 문자열을 노출한다.
                                if (java.io.File(document.localPath).isFile) {
                                    activeDocument = document
                                } else {
                                    errorMessage = "원본 파일이 삭제되어 열 수 없습니다."
                                }
                            },
                            onDismissError = { errorMessage = null },
                            compactMode = settings.compactMode,
                        )
                    }
                }
            }
        }
    }
}

/** 하단 탭 중 현재 표시 화면인 것을 단일 값으로 나타낸다. */
private enum class AppTab { Home, Browser, Settings }

private data class AppNavItem(
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
    val index: Int,
)

@Composable
private fun AppBottomNavigationBar(
    items: List<AppNavItem>,
    activeIndex: Int,
    onNavigate: (Int) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
    ) {
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .heightIn(min = 56.dp),
        ) {
            items.forEach { item ->
                NavigationBarItem(
                    selected = activeIndex == item.index,
                    onClick = { onNavigate(item.index) },
                    icon = {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                    alwaysShowLabel = true,
                    colors = NavigationBarItemColors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        selectedIndicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                        disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                    ),
                    modifier = Modifier.height(48.dp),
                )
            }
        }
    }
}

@Composable
private fun AppNavigationRail(
    items: List<AppNavItem>,
    activeIndex: Int,
    onNavigate: (Int) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
        NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxHeight(),
        ) {
            items.forEach { item ->
                NavigationRailItem(
                    selected = activeIndex == item.index,
                    onClick = { onNavigate(item.index) },
                    icon = { Icon(item.icon, contentDescription = item.label) },
                    label = { Text(item.shortLabel, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
    }
}