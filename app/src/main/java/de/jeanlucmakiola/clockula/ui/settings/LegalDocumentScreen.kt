package de.jeanlucmakiola.clockula.ui.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTopBar
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 应用内纯本地文档类型（零联网，读取 `assets/legal/` 打包产物）。 */
internal enum class LegalDocumentKind {
    LICENSE,
    PRIVACY,
    CHANGELOG,
}

private enum class LicenseTab(val assetPath: String, val isMarkdown: Boolean) {
    GPL3("legal/LICENSE.txt", isMarkdown = false),
    PROVENANCE("PROVENANCE", isMarkdown = true),
    MIT("legal/MIT.txt", isMarkdown = false),
    APACHE2("legal/Apache-2.0.txt", isMarkdown = false),
    MPL2("legal/MPL-2.0.txt", isMarkdown = false),
    NOTICE("legal/floret-core-NOTICE.txt", isMarkdown = false),
}

@Composable
internal fun LegalDocumentScreen(
    kind: LegalDocumentKind,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locales = LocalConfiguration.current.locales
    val isChinese = if (locales.isEmpty) true else locales[0].language.startsWith("zh", ignoreCase = true)
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX

    var selectedLicenseTab by rememberSaveable { mutableIntStateOf(0) }
    val licenseTabs = LicenseTab.entries

    val assetPath = when (kind) {
        LegalDocumentKind.LICENSE -> {
            val tab = licenseTabs[selectedLicenseTab.coerceIn(0, licenseTabs.lastIndex)]
            if (tab == LicenseTab.PROVENANCE) {
                if (isChinese) "legal/provenance-zh.md" else "legal/provenance-en.md"
            } else {
                tab.assetPath
            }
        }
        LegalDocumentKind.PRIVACY -> if (isChinese) "legal/privacy-zh.md" else "legal/privacy-en.md"
        LegalDocumentKind.CHANGELOG -> if (isChinese) "legal/changelog-zh.md" else "legal/changelog-en.md"
    }

    val isMarkdown = kind != LegalDocumentKind.LICENSE ||
        licenseTabs[selectedLicenseTab.coerceIn(0, licenseTabs.lastIndex)].isMarkdown

    val fallbackError = stringResource(R.string.legal_load_error)
    val documentText by produceState(initialValue = "", key1 = assetPath) {
        value = withContext(Dispatchers.IO) {
            loadLegalAsset(context, assetPath) ?: fallbackError
        }
    }

    val title = when (kind) {
        LegalDocumentKind.LICENSE -> stringResource(R.string.settings_license)
        LegalDocumentKind.PRIVACY -> stringResource(R.string.settings_privacy)
        LegalDocumentKind.CHANGELOG -> stringResource(R.string.settings_changelog)
    }

    val backgroundColor = if (isMiuix) MiuixTheme.colorScheme.background else MaterialTheme.colorScheme.surface
    val bodyColor = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
    ) {
        AdaptiveTopBar(title = title, onBack = onBack)

        if (kind == LegalDocumentKind.LICENSE) {
            val tabLabels = listOf(
                stringResource(R.string.legal_tab_gpl3),
                stringResource(R.string.legal_tab_provenance),
                stringResource(R.string.legal_tab_mit),
                stringResource(R.string.legal_tab_apache2),
                stringResource(R.string.legal_tab_mpl2),
                stringResource(R.string.legal_tab_notice),
            )
            if (isMiuix) {
                TabRow(
                    tabs = tabLabels,
                    selectedTabIndex = selectedLicenseTab,
                    onTabSelected = { selectedLicenseTab = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            } else {
                PrimaryScrollableTabRow(
                    selectedTabIndex = selectedLicenseTab,
                    edgePadding = 16.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    tabLabels.forEachIndexed { index, label ->
                        Tab(
                            selected = selectedLicenseTab == index,
                            onClick = { selectedLicenseTab = index },
                            text = { Text(label, maxLines = 1) },
                        )
                    }
                }
            }
        }

        val scrollState = rememberScrollState()
        SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                AdaptiveCard(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    if (isMarkdown) {
                        MarkdownBody(
                            raw = documentText,
                            color = bodyColor,
                            headingColor = bodyColor,
                        )
                    } else {
                        Text(
                            text = documentText,
                            style = (if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.bodySmall)
                                .copy(fontFamily = FontFamily.Monospace),
                            color = bodyColor,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun loadLegalAsset(context: Context, path: String): String? =
    runCatching {
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull()

/**
 * 轻量纯本地 Markdown 渲染：剥离 YAML frontmatter、HTML 注释与顶部语言切换行，
 * 渲染标题、无序列表、段落与行内 `**加粗**`，避免引入任何第三方 Markdown 依赖。
 */
@Composable
private fun MarkdownBody(
    raw: String,
    color: androidx.compose.ui.graphics.Color,
    headingColor: androidx.compose.ui.graphics.Color,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val bodyStyle = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium
    val monoStyle = (if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.bodySmall)
        .copy(fontFamily = FontFamily.Monospace)
    val h1Style = (if (isMiuix) MiuixTheme.textStyles.title2 else MaterialTheme.typography.titleLarge)
        .copy(fontWeight = FontWeight.Bold)
    val h2Style = (if (isMiuix) MiuixTheme.textStyles.headline1 else MaterialTheme.typography.titleMedium)
        .copy(fontWeight = FontWeight.Bold)
    val h3Style = (if (isMiuix) MiuixTheme.textStyles.subtitle else MaterialTheme.typography.titleSmall)
        .copy(fontWeight = FontWeight.SemiBold)
    val lines = stripMarkdownChrome(raw)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lines.forEach { rawLine ->
            val line = rawLine.trimEnd()
            when {
                line.isBlank() -> Spacer(Modifier.height(4.dp))
                line.startsWith("### ") -> Text(
                    text = renderInlineBold(line.removePrefix("### ")),
                    style = h3Style,
                    color = headingColor,
                    modifier = Modifier.padding(top = 6.dp),
                )
                line.startsWith("## ") -> Text(
                    text = renderInlineBold(line.removePrefix("## ")),
                    style = h2Style,
                    color = headingColor,
                    modifier = Modifier.padding(top = 10.dp),
                )
                line.startsWith("# ") -> Text(
                    text = renderInlineBold(line.removePrefix("# ")),
                    style = h1Style,
                    color = headingColor,
                )
                line.startsWith("- ") || line.startsWith("* ") -> Text(
                    text = renderInlineBold("· " + line.drop(2)),
                    style = bodyStyle,
                    color = color,
                    modifier = Modifier.padding(start = 6.dp),
                )
                line.startsWith("|") -> Text(
                    text = line,
                    style = monoStyle,
                    color = color,
                )
                else -> Text(
                    text = renderInlineBold(line),
                    style = bodyStyle,
                    color = color,
                )
            }
        }
    }
}

internal fun stripMarkdownChrome(raw: String): List<String> {
    var text = raw.replace("\r\n", "\n")
    // Strip leading YAML frontmatter if present.
    if (text.startsWith("---\n")) {
        val end = text.indexOf("\n---\n", startIndex = 4)
        if (end >= 0) text = text.substring(end + 5)
    }
    // Strip HTML comments.
    text = Regex("<!--[\\s\\S]*?-->").replace(text, "")
    return text.lines().filterNot { line ->
        val trimmed = line.trim()
        trimmed.startsWith("**语言**") || trimmed.startsWith("**Language**")
    }
}

private fun renderInlineBold(text: String): AnnotatedString {
    val cleaned = Regex("\\[([^]]+)]\\(([^)]+)\\)").replace(text) { it.groupValues[1] }
        .replace("`", "")
    return buildAnnotatedString {
        var i = 0
        while (i < cleaned.length) {
            val start = cleaned.indexOf("**", startIndex = i)
            if (start < 0) {
                append(cleaned.substring(i))
                break
            }
            val end = cleaned.indexOf("**", startIndex = start + 2)
            if (end < 0) {
                append(cleaned.substring(i))
                break
            }
            append(cleaned.substring(i, start))
            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            append(cleaned.substring(start + 2, end))
            pop()
            i = end + 2
        }
    }
}
