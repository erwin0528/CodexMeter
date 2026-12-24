package com.kmnexus.codexmeter.ui.home

import androidx.annotation.StringRes
import com.kmnexus.codexmeter.domain.theme.CatStyle
import androidx.compose.runtime.CompositionLocalProvider
import com.kmnexus.codexmeter.ui.LocalNow
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import com.kmnexus.codexmeter.domain.quota.DataFreshness
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.ui.components.GlassPullToRefreshIndicator
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.data.currency.ExchangeRateReader
import com.kmnexus.codexmeter.domain.account.AccountListUseCase
import com.kmnexus.codexmeter.domain.account.NoopAccountListUseCase
import com.kmnexus.codexmeter.domain.account.DefaultAccountSelectUseCase
import com.kmnexus.codexmeter.domain.account.NoopDefaultAccountSelectUseCase
import com.kmnexus.codexmeter.domain.currency.CurrencyPreferenceReader
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.ProviderId
import com.kmnexus.codexmeter.domain.settings.NotificationPreferenceReader
import com.kmnexus.codexmeter.providers.ProviderRegistry
import com.kmnexus.codexmeter.ui.motion.rememberCodexMeterAnimatorsEnabled
import com.kmnexus.codexmeter.ui.theme.CodexMeterShapes
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import com.kmnexus.codexmeter.ui.theme.CodexMeterTypography
import java.time.Instant

@Composable
fun HomeRoute(
    modifier: Modifier = Modifier,
    currentQuotaStateLoader: HomeCurrentQuotaStateLoader,
    refreshUseCase: HomeRefreshUseCase,
    trendHistoryLoader: HomeTrendHistoryLoader = HomeTrendHistoryLoader { _, _ -> emptyList() },
    notificationPreferenceReader: NotificationPreferenceReader,
    currencyPreferenceReader: CurrencyPreferenceReader,
    exchangeRateReader: ExchangeRateReader,
    accountListUseCase: AccountListUseCase = NoopAccountListUseCase,
    defaultAccountSelectUseCase: DefaultAccountSelectUseCase = NoopDefaultAccountSelectUseCase,
    workdayModeReader: suspend () -> com.kmnexus.codexmeter.domain.quota.WorkdayMode =
        { com.kmnexus.codexmeter.domain.quota.WorkdayMode.DEFAULT },
    viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(
            currentQuotaStateLoader = currentQuotaStateLoader,
            refreshUseCase = refreshUseCase,
            trendHistoryLoader = trendHistoryLoader,
            notificationPreferenceReader = notificationPreferenceReader,
            currencyPreferenceReader = currencyPreferenceReader,
            exchangeRateReader = exchangeRateReader,
            accountListUseCase = accountListUseCase,
            defaultAccountSelectUseCase = defaultAccountSelectUseCase,
            workdayModeReader = workdayModeReader,
        ),
    ),
    onLoginClick: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(viewModel) {
        viewModel.loadCurrentState()
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadCurrentState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    HomeScreen(
        uiState = uiState,
        modifier = modifier,
        onRefreshClick = viewModel::refreshNow,
        onLoginClick = onLoginClick,
        onAccountSelected = viewModel::selectAccount,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    modifier: Modifier = Modifier,
    onRefreshClick: () -> Unit = {},
    onLoginClick: () -> Unit = {},
    onAccountSelected: (ProviderId, LocalAccountId) -> Unit = { _, _ -> },
) {
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefreshClick,
        modifier = modifier.fillMaxSize(),
        state = pullState,
        indicator = {
            GlassPullToRefreshIndicator(
                isRefreshing = uiState.isRefreshing,
                state = pullState,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
    ) {
    // 麻糬圓貓：整個首頁是貓的遊樂場，每張卡片的上緣都是平台
    // Q 版直立貓留在陽台；麻糬圓貓、胖胖貓會跑出來
    val realCats = LocalCatStyle.current != CatStyle.CLASSIC
    val perches = remember { CatPerchRegistry() }
    val catHub = remember { HomeCatHub() }
    CompositionLocalProvider(
        LocalCatPerches provides perches.takeIf { realCats },
        LocalHomeCatHub provides catHub.takeIf { realCats },
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CodexMeterSpacing.xl, vertical = CodexMeterSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.lg),
    ) {
        HomeHeader(
            uiState = uiState,
            onRefreshClick = onRefreshClick,
        )

        if (uiState.contentStatus != HomeContentStatus.Unauthenticated && uiState.accountChoices.size > 1) {
            HomeAccountPills(
                choices = uiState.accountChoices,
                selectedId = uiState.account?.localAccountId,
                onAccountSelected = onAccountSelected,
            )
            HomePoolLine(choices = uiState.accountChoices)
        }

        if (uiState.contentStatus == HomeContentStatus.Unauthenticated) {
            HomeActionCard(
                uiState = uiState,
                onLoginClick = onLoginClick,
            )
        } else {
            val stale = uiState.isStale(LocalNow.current())
            val refreshHelps = uiState.isStaleButRefreshable(stale)
            val mascotState =
                HomeMascotMoodResolver.resolve(uiState.contentStatus, refreshHelps, uiState.quotaCards, Instant.now())
            HomeMascotCard(
                modifier = Modifier.catPerch("mascot"),
                state = mascotState,
                bowl = uiState.account?.localAccountId?.let { id ->
                    MascotBowlSnapshot(id.value, uiState.account.displayName, mascotState.remainingPercent)
                },
                watch = BlackCatWatch.pick(uiState.accountChoices, uiState.account?.localAccountId),
                // 登入失效時更新也沒用，開場別叫人下拉
                stale = refreshHelps && !uiState.needsLogin,
                rateLimited = uiState.errorMessageResId == R.string.error_rate_limited,
            )
            ServiceStatusBanner(providerId = uiState.account?.providerId)
            if (uiState.quotaCards.isNotEmpty()) {
                // 舊資料、登入失效前的資料整塊調淡（只改透明度，不改大小，版面不會跳）
                Box(modifier = Modifier.alpha(uiState.quotaAlpha(stale)).catPerch("quota")) {
                    HomeQuotaCards(
                        quotaCards = uiState.quotaCards,
                    )
                }
                // 一兩天才一筆的（Muse）畫不出 24 小時趨勢，整張不放
                if (!ProviderRegistry.isSelfReported(uiState.account?.providerId)) {
                    var showTrendDetail by rememberSaveable { mutableStateOf(false) }
                    Box(modifier = Modifier.catPerch("trend")) {
                        HomeTrendCard(trend = uiState.trend, onClick = { showTrendDetail = true })
                    }
                    if (showTrendDetail) {
                        HomeTrendDetailSheet(trend = uiState.trend, onDismiss = { showTrendDetail = false })
                    }
                }
            } else {
                uiState.loading?.let { loading ->
                    HomeLoadingCard(loading = loading)
                }
            }
            // 正常時「更新於幾點」已經放在標題底下，這張卡只在出錯時才出來說明原因
            if (uiState.errorMessageResId != null) {
                HomeRefreshCard(
                    uiState = uiState,
                )
            }
            if (uiState.primaryAction != null || uiState.secondaryAction != null) {
                HomeActionCard(
                    uiState = uiState,
                    onLoginClick = onLoginClick,
                )
            }
        }

        MuseEntryCard(uiState = uiState)

        Spacer(modifier = Modifier.height(CodexMeterSpacing.bottomNavigationClearance))
    }
    if (realCats) HomePerchCats(floorInset = CodexMeterSpacing.bottomNavigationClearance)
    }
    }
    }
}

/** 各家的「太舊」門檻不同，一律從這裡判斷，標題、貓和額度卡才會一致。 */
private fun HomeUiState.isStale(now: Instant): Boolean = DataFreshness.isStale(
    refresh.lastSuccessfulRefreshAt,
    now,
    ProviderRegistry.freshnessFor(account?.providerId).staleAfter,
)

@Composable
private fun HomeHeader(
    uiState: HomeUiState,
    onRefreshClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm),
            ) {
                Text(
                    text = stringResource(uiState.titleResId),
                    style = CodexMeterTypography.current.display,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                val lastSuccess = uiState.refresh.lastSuccessfulRefreshAt
                val now = LocalNow.current()
                // 超過 2 小時沒更新：改成琥珀色提醒，別讓舊數字被當成現在的額度
                val stale = uiState.isStale(now)
                Text(
                    text = when {
                        stale && !uiState.needsLogin && lastSuccess != null -> stringResource(
                            uiState.staleHintResId(),
                            DataFreshness.hoursAgo(lastSuccess, now).toInt(),
                        )
                        uiState.errorMessageResId == null && lastSuccess != null ->
                            stringResource(R.string.home_updated_at_format, formattedInstant(lastSuccess))
                        else -> stringResource(uiState.statusDescriptionResId)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (stale || uiState.needsLogin) {
                        CodexMeterTheme.colors.warning
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (uiState.contentStatus != HomeContentStatus.Unauthenticated) {
                HomeRefreshIconButton(
                    isRefreshing = uiState.isRefreshing,
                    onRefreshClick = onRefreshClick,
                )
            }
        }
    }
}


@Composable
private fun HomeRefreshIconButton(
    isRefreshing: Boolean,
    onRefreshClick: () -> Unit,
) {
    val animatorsEnabled = rememberCodexMeterAnimatorsEnabled()
    val rotation = if (isRefreshing && animatorsEnabled) {
        val transition = rememberInfiniteTransition(label = "home_refresh_icon")
        val animatedRotation by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
            ),
            label = "home_refresh_icon_rotation",
        )
        animatedRotation
    } else {
        0f
    }
    IconButton(
        onClick = onRefreshClick,
        enabled = !isRefreshing,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_action_refresh),
            contentDescription = stringResource(R.string.home_refresh),
            tint = CodexMeterTheme.colors.accent,
            modifier = Modifier.graphicsLayer {
                rotationZ = if (isRefreshing) rotation else 0f
            },
        )
    }
}

/** 靠人回報的（Muse）下拉也沒有新數字，貓不要叫人下拉。 */
private fun HomeUiState.isStaleButRefreshable(stale: Boolean): Boolean =
    stale && !ProviderRegistry.isSelfReported(account?.providerId)

@StringRes
private fun HomeUiState.staleHintResId(): Int =
    if (ProviderRegistry.isSelfReported(account?.providerId)) {
        R.string.home_stale_hint_self_report
    } else {
        R.string.home_stale_hint
    }

private fun HomeUiState.quotaAlpha(stale: Boolean): Float = if (stale || needsLogin) STALE_ALPHA else 1f

private const val STALE_ALPHA = 0.5f
