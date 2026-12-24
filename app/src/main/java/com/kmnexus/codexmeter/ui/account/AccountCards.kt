package com.kmnexus.codexmeter.ui.account

import com.kmnexus.codexmeter.ui.LocalNow
import androidx.compose.ui.draw.alpha
import com.kmnexus.codexmeter.domain.quota.DataFreshness
import kotlin.math.roundToInt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kmnexus.codexmeter.R
import com.kmnexus.codexmeter.domain.model.LocalAccountId
import com.kmnexus.codexmeter.domain.model.QuotaWindowId
import com.kmnexus.codexmeter.ui.home.formattedInstant
import com.kmnexus.codexmeter.ui.motion.CodexMeterMotion
import com.kmnexus.codexmeter.ui.motion.rememberCodexMeterAnimatorsEnabled
import com.kmnexus.codexmeter.ui.theme.CodexMeterTheme
import com.kmnexus.codexmeter.ui.theme.CodexMeterShapes
import com.kmnexus.codexmeter.ui.theme.CodexMeterSpacing
import com.kmnexus.codexmeter.ui.theme.avatarColor
import com.kmnexus.codexmeter.ui.theme.avatarInitialColor
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun DefaultAccountCard(account: AccountItemUi) {
    AccountSurfaceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccountAvatar(account = account, size = 48.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.xs),
            ) {
                Text(
                    text = account.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.account_default_card_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusBadge(account = account)
        }
    }
}

@Composable
internal fun EmptyAccountsCard(onAddAccountClick: () -> Unit) {
    AccountSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md)) {
            Text(
                text = stringResource(R.string.account_no_accounts_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.account_no_accounts_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onAddAccountClick, shape = CodexMeterShapes.md) {
                Text(text = stringResource(R.string.account_add_account))
            }
        }
    }
}

@Composable
internal fun AccountCard(
    account: AccountItemUi,
    onRenameClick: (LocalAccountId) -> Unit,
    onReloginClick: (LocalAccountId) -> Unit,
    onQuotaAlertToggle: (LocalAccountId, QuotaWindowId, Boolean) -> Unit,
    onDeleteClick: (LocalAccountId) -> Unit,
    onToggleExpanded: (LocalAccountId) -> Unit,
) {
    AccountSurfaceCard {
        val animatorsEnabled = rememberCodexMeterAnimatorsEnabled()
        Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md)) {
            val toggleLabel = stringResource(
                if (account.isExpanded) R.string.account_collapse else R.string.account_expand,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = toggleLabel) { onToggleExpanded(account.id) },
                horizontalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccountAvatar(account = account, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // 收合狀態也看得到額度：正常帳號把「已連線」換成「5 小時 87% · 7 天 89%」，
                    // 有狀況（需重新登入等）才顯示狀態文字，讓問題比較顯眼。
                    // 超過 2 小時沒更新：額度那行調淡、更新時間改成琥珀色「建議刷新」
                    val now = LocalNow.current()
                    val stale = DataFreshness.isStale(account.lastSuccessfulRefreshAt, now, account.staleAfter)
                    Text(
                        text = collapsedQuotaLine(account) ?: stringResource(account.statusLabelResId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.alpha(if (stale) STALE_ALPHA else 1f),
                    )
                    Text(
                        text = account.lastSuccessfulRefreshAt?.let {
                            if (stale) {
                                stringResource(R.string.home_stale_hint, DataFreshness.hoursAgo(it, now).toInt())
                            } else {
                                stringResource(account.refreshSummaryResId, formattedInstant(it))
                            }
                        } ?: stringResource(account.refreshSummaryResId),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (stale) {
                            CodexMeterTheme.colors.warning
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(CodexMeterSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusBadge(account = account)
                    AccountExpandIconButton(
                        isExpanded = account.isExpanded,
                        contentDescription = toggleLabel,
                        animatorsEnabled = animatorsEnabled,
                        onClick = { onToggleExpanded(account.id) },
                    )
                }
            }
            AccountDetailsDrawer(
                account = account,
                animatorsEnabled = animatorsEnabled,
                onRenameClick = onRenameClick,
                onReloginClick = onReloginClick,
                onQuotaAlertToggle = onQuotaAlertToggle,
                onDeleteClick = onDeleteClick,
            )
        }
    }
}

@Composable
private fun AccountExpandIconButton(
    isExpanded: Boolean,
    contentDescription: String,
    animatorsEnabled: Boolean,
    onClick: () -> Unit,
) {
    val rotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = if (animatorsEnabled) {
            tween(
                durationMillis = CodexMeterMotion.AccountDrawerDurationMillis,
                easing = FastOutSlowInEasing,
            )
        } else {
            snap()
        },
        label = "account_expand_icon_rotation",
    )
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(R.drawable.ic_chevron_down),
            contentDescription = contentDescription,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer { rotationZ = rotation },
            tint = CodexMeterTheme.colors.accent,
        )
    }
}

@Composable
private fun AccountDetailsDrawer(
    account: AccountItemUi,
    animatorsEnabled: Boolean,
    onRenameClick: (LocalAccountId) -> Unit,
    onReloginClick: (LocalAccountId) -> Unit,
    onQuotaAlertToggle: (LocalAccountId, QuotaWindowId, Boolean) -> Unit,
    onDeleteClick: (LocalAccountId) -> Unit,
) {
    AnimatedVisibility(
        visible = account.isExpanded,
        modifier = Modifier.clipToBounds(),
        enter = if (animatorsEnabled) {
            expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = tween(
                    durationMillis = CodexMeterMotion.AccountDrawerDurationMillis,
                    easing = FastOutSlowInEasing,
                ),
            ) + fadeIn(
                animationSpec = tween(
                    durationMillis = CodexMeterMotion.AccountDrawerDurationMillis,
                    easing = FastOutSlowInEasing,
                ),
            )
        } else {
            EnterTransition.None
        },
        exit = if (animatorsEnabled) {
            shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = tween(
                    durationMillis = CodexMeterMotion.AccountDrawerDurationMillis,
                    easing = FastOutSlowInEasing,
                ),
            ) + fadeOut(
                animationSpec = tween(
                    durationMillis = CodexMeterMotion.AccountDrawerDurationMillis,
                    easing = FastOutSlowInEasing,
                ),
            )
        } else {
            ExitTransition.None
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md)) {
            PlanCreditsRow(account = account)
            AccountQuotaSection(account)
            QuotaAlertSwitches(
                account = account,
                onQuotaAlertToggle = onQuotaAlertToggle,
            )
            AccountActions(
                account = account,
                onRenameClick = onRenameClick,
                onReloginClick = onReloginClick,
                onDeleteClick = onDeleteClick,
            )
        }
    }
}

@Composable
internal fun SectionLabel(resId: Int) {
    Text(
        text = stringResource(resId),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun AccountSurfaceCard(content: @Composable () -> Unit) {
    Card(
        shape = CodexMeterShapes.xl,
        colors = CardDefaults.cardColors(containerColor = CodexMeterTheme.colors.surface),
        border = BorderStroke(1.dp, CodexMeterTheme.colors.border),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CodexMeterSpacing.lg),
        ) {
            content()
        }
    }
}

@Composable
private fun PlanCreditsRow(account: AccountItemUi) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val planType = account.planType
    val hasCredits = account.credits !is AccountCreditsUi.Unavailable
    if (planType == null && !hasCredits) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md),
    ) {
        if (planType != null) {
            AccountMetadataTile(
                label = stringResource(R.string.account_plan_label),
                value = planType,
                modifier = Modifier.weight(1f),
            )
        }
        if (hasCredits) {
            AccountMetadataTile(
                label = stringResource(R.string.account_credits_label),
                value = account.credits.displayText(locale),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AccountMetadataTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(CodexMeterShapes.md)
            .background(CodexMeterTheme.colors.surfaceSoft)
            .padding(CodexMeterSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.xs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 額度數字；登入失效時整塊調淡，並寫明是失效前的數字。 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun AccountQuotaSection(account: AccountItemUi) {
    val needsLogin = account.status == com.kmnexus.codexmeter.domain.model.AccountStatus.NeedsReauth
    if (needsLogin && account.quotaSummaries.isNotEmpty()) {
        Text(
            text = stringResource(R.string.account_quota_before_logout),
            style = MaterialTheme.typography.bodySmall,
            color = CodexMeterTheme.colors.warning,
        )
    }
    Column(
        modifier = Modifier.alpha(if (needsLogin) STALE_ALPHA else 1f),
        verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md),
    ) {
        QuotaSummaryRow(account.quotaSummaries)
        if (account.modelFamilies.isNotEmpty()) {
            ModelDetailsSection(account.modelFamilies)
        }
    }
}

@Composable
private fun QuotaSummaryRow(summaries: List<AccountQuotaSummaryUi>) {
    Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md)) {
        summaries.chunked(2).forEach { rowSummaries ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CodexMeterSpacing.md),
            ) {
                rowSummaries.forEach { summary ->
                    QuotaSummaryTile(summary = summary, modifier = Modifier.weight(1f))
                }
                if (rowSummaries.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun QuotaSummaryTile(
    summary: AccountQuotaSummaryUi,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(CodexMeterShapes.md)
            .background(CodexMeterTheme.colors.surfaceSoft)
            .padding(CodexMeterSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.xs),
    ) {
        Text(
            text = stringResource(summary.labelResId),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = summary.valueText
                ?: summary.percent?.let {
                    stringResource(R.string.account_quota_percent_format, it)
                }
                ?: stringResource(R.string.account_quota_placeholder_no_data),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        // 重置時間：展開帳號卡時一眼看到這個額度什麼時候回滿。
        // 有百分比卻沒有重置時間＝這個週期還沒開始用（例如 Claude 閒置時），明講比空白好。
        val resetText = summary.resetAt?.let {
            stringResource(R.string.widget_reset_at_compact_format, formattedInstant(it))
        } ?: summary.percent?.let { stringResource(R.string.account_quota_reset_not_started) }
        resetText?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        summary.weeklyForecast?.let { WeeklyForecastLines(it) }
        // Original native balance (shown when conversion occurred)
        summary.originalValueText?.let { original ->
            Text(
                text = original,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (summary.grantedText != null || summary.toppedUpText != null) {
            Text(
                text = stringResource(
                    R.string.quota_balance_breakdown_format,
                    summary.grantedText.orEmpty(),
                    summary.toppedUpText.orEmpty(),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ModelDetailsSection(families: List<AccountModelFamilyUi>) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CodexMeterShapes.md)
            .background(CodexMeterTheme.colors.surfaceSoft)
            .padding(CodexMeterSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.account_model_details_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (expanded) "▾" else "▸",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            families.forEach { family ->
                Text(
                    text = family.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                family.models.forEach { model ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = CodexMeterSpacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = model.displayName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.account_quota_percent_format, model.remainingPercent),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuotaAlertSwitches(
    account: AccountItemUi,
    onQuotaAlertToggle: (LocalAccountId, QuotaWindowId, Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CodexMeterShapes.md)
            .background(CodexMeterTheme.colors.surfaceSoft)
            .padding(CodexMeterSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm),
    ) {
        Text(
            text = stringResource(R.string.account_quota_alerts_label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        account.alertToggles.forEach { toggle ->
            QuotaAlertSwitchLine(
                label = stringResource(toggle.labelResId),
                checked = toggle.enabled,
                onCheckedChange = { enabled ->
                    onQuotaAlertToggle(account.id, QuotaWindowId(toggle.windowId), enabled)
                },
            )
        }
    }
}

@Composable
private fun QuotaAlertSwitchLine(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun AccountActions(
    account: AccountItemUi,
    onRenameClick: (LocalAccountId) -> Unit,
    onReloginClick: (LocalAccountId) -> Unit,
    onDeleteClick: (LocalAccountId) -> Unit,
) {
    val actionButtonBorder = BorderStroke(1.dp, CodexMeterTheme.colors.border)
    Column(verticalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm)) {
            OutlinedButton(
                onClick = { onRenameClick(account.id) },
                modifier = Modifier.weight(1f),
                shape = CodexMeterShapes.md,
            ) {
                Text(text = stringResource(R.string.account_rename))
            }
            OutlinedButton(
                onClick = { onReloginClick(account.id) },
                modifier = Modifier.weight(1f),
                shape = CodexMeterShapes.md,
            ) {
                Text(
                    text = stringResource(
                        if (account.isSelfReported) R.string.account_update_reading else R.string.account_relogin,
                    ),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(CodexMeterSpacing.sm)) {
            OutlinedButton(
                onClick = { onDeleteClick(account.id) },
                modifier = Modifier.weight(1f),
                shape = CodexMeterShapes.md,
                border = actionButtonBorder,
            ) {
                Text(
                    text = stringResource(R.string.account_delete),
                    color = CodexMeterTheme.colors.danger,
                )
            }
        }
    }
}


@Composable
private fun StatusBadge(account: AccountItemUi) {
    Box(
        modifier = Modifier
            .clip(CodexMeterShapes.pill)
            .background(account.tone.softColor())
            .padding(horizontal = CodexMeterSpacing.md, vertical = CodexMeterSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(account.badgeLabelResId),
            style = MaterialTheme.typography.labelSmall,
            color = account.tone.color(),
            maxLines = 1,
        )
    }
}

@Composable
private fun AccountAvatar(account: AccountItemUi, size: Dp) {
    val iconRes = account.providerIconResId
    if (iconRes != null) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(CodexMeterTheme.colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = CodexMeterTheme.colors.primary,
                modifier = Modifier.size(size * 0.56f),
            )
        }
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(avatarColor(account.avatarColorKey)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = account.avatarInitial,
                style = MaterialTheme.typography.titleMedium,
                color = avatarInitialColor(),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun formattedInstant(instant: Instant): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(instant, locale) {
        val zone = ZoneId.systemDefault()
        // 今天只顯示時間（下午 9:42），其他天「11/24 下午 9:42」；年份省略，卡片上才放得下。
        val skeleton = if (instant.atZone(zone).toLocalDate() == java.time.LocalDate.now(zone)) "jm" else "Mdjm"
        DateTimeFormatter
            .ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale)
            .withZone(zone)
            .format(instant)
    }
}

@Composable
private fun collapsedQuotaLine(account: AccountItemUi): String? {
    if (account.status != com.kmnexus.codexmeter.domain.model.AccountStatus.Active) return null
    val parts = account.quotaSummaries.take(2).mapNotNull { summary ->
        val value = summary.percent?.let { stringResource(R.string.account_quota_percent_format, it) }
            ?: summary.valueText
            ?: return@mapNotNull null
        "${com.kmnexus.codexmeter.widget.overview.compactLabel(stringResource(summary.labelResId))} $value"
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

@Composable
private fun AccountCreditsUi.displayText(locale: Locale): String =
    when (this) {
        is AccountCreditsUi.Balance -> stringResource(
            R.string.account_credits_balance_format,
            formatCreditBalance(amount, locale),
        )
        AccountCreditsUi.Unlimited -> stringResource(R.string.account_credits_unlimited)
        AccountCreditsUi.Unavailable -> stringResource(R.string.account_credits_unavailable)
    }

private fun formatCreditBalance(amount: Double, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 2
    }.format(amount)

@Composable
@ReadOnlyComposable
private fun AccountStatusTone.color(): Color =
    when (this) {
        AccountStatusTone.Neutral -> CodexMeterTheme.colors.secondary
        AccountStatusTone.Success -> CodexMeterTheme.colors.success
        AccountStatusTone.Warning -> CodexMeterTheme.colors.warning
        AccountStatusTone.Danger -> CodexMeterTheme.colors.danger
    }

@Composable
@ReadOnlyComposable
private fun AccountStatusTone.softColor(): Color =
    when (this) {
        AccountStatusTone.Neutral -> CodexMeterTheme.colors.neutralAlt
        AccountStatusTone.Success -> CodexMeterTheme.colors.successSoft
        AccountStatusTone.Warning -> CodexMeterTheme.colors.warningSoft
        AccountStatusTone.Danger -> CodexMeterTheme.colors.dangerSoft
    }

/** 每週額度的預測兩行：照這速度何時用完（或會剩多少），以及每天可用多少。冷啟動時第一行不出現。 */
@Suppress("FunctionNaming") // Compose 元件慣例用大寫開頭
@Composable
private fun WeeklyForecastLines(forecast: com.kmnexus.codexmeter.domain.quota.WeeklyPaceForecast) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val paceLine = when {
        forecast.runOutAt != null && forecast.actualUsedPercent < FULL_PERCENT -> stringResource(
            R.string.account_forecast_run_out,
            java.time.format.DateTimeFormatter.ofPattern("EEE HH:mm", locale)
                .format(forecast.runOutAt.atZone(java.time.ZoneId.systemDefault())),
        )
        forecast.willLastToReset -> forecast.projectedLeftoverPercent
            ?.takeIf { it >= MIN_REPORTED_LEFTOVER }
            ?.let { stringResource(R.string.account_forecast_leftover, it.roundToInt()) }
            ?: stringResource(R.string.account_forecast_exact)
        else -> null
    }
    val dailyLine = forecast.dailyTargetPercent
        ?.takeIf { forecast.actualUsedPercent < FULL_PERCENT }
        ?.let { stringResource(R.string.account_forecast_daily, it.roundToInt()) }
    listOfNotNull(paceLine, dailyLine).forEach {
        Text(
            text = it,
            style = MaterialTheme.typography.bodySmall,
            color = CodexMeterTheme.colors.primary,
        )
    }
}

private const val FULL_PERCENT = 100.0

// 預估會剩不到 5% 就當作剛好用完，不用特別提醒
private const val MIN_REPORTED_LEFTOVER = 5.0

private const val STALE_ALPHA = 0.5f
