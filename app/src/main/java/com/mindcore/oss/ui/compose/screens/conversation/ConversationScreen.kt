package com.mindcore.oss.ui.compose.screens.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mindcore.oss.ui.compose.components.MindCoreChip
import com.mindcore.oss.ui.compose.components.MindCoreFilterChip
import com.mindcore.oss.ui.compose.components.MindCoreIcon
import com.mindcore.oss.ui.compose.components.MindCoreIcons
import com.mindcore.oss.ui.compose.components.MindCoreInfoBanner
import com.mindcore.oss.ui.compose.components.MindCorePillActionButton
import com.mindcore.oss.ui.compose.components.MindCoreTopAppBar
import com.mindcore.oss.ui.compose.components.expressivePressScale
import com.mindcore.oss.ui.compose.theme.MindCoreShapeTokens
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled

private const val CLOUD_AI_NOTICE_TITLE = "Best with Cloud AI"
private const val CLOUD_AI_NOTICE_TEXT =
    "Cloud AI works best for chat — local models have limited context. A larger model gives more accurate answers from your memories."

private val UserBubbleShape = RoundedCornerShape(
    topStart = 20.dp,
    topEnd = 20.dp,
    bottomStart = 20.dp,
    bottomEnd = 6.dp
)
private val AssistantBubbleShape = RoundedCornerShape(
    topStart = 6.dp,
    topEnd = 20.dp,
    bottomStart = 20.dp,
    bottomEnd = 20.dp
)
private val ComposerPillShape = RoundedCornerShape(26.dp)

private val BULLET_REGEX = Regex("(?m)^\\s*[*-]\\s+")
private val BOLD_REGEX = Regex("\\*\\*(.+?)\\*\\*")

@Immutable
data class ChatSourceMemory(
    val id: String,
    val title: String,
    val sourceApp: String = "",
    val timestamp: String = ""
)

@Immutable
data class ChatItemUiModel(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val citedMemoriesCount: Int = 0,
    val isDeepThink: Boolean = false,
    val isPending: Boolean = false,
    val isError: Boolean = false,
    val sources: List<ChatSourceMemory> = emptyList()
)

@Immutable
data class ConversationUiState(
    val messages: List<ChatItemUiModel> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val isSending: Boolean = false,
    val isThinkingEnabled: Boolean = true,
    val isCloudConfigured: Boolean = false
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConversationScreen(
    uiState: ConversationUiState,
    onBackClick: () -> Unit,
    onSendMessage: (String) -> Unit,
    onRefreshSuggestions: () -> Unit,
    onToggleThinking: () -> Unit,
    onClearChat: () -> Unit,
    onOpenMemory: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val reducedMotion = rememberReducedMotionEnabled()
    var inputText by rememberSaveable { mutableStateOf("") }

    val hasMessages by remember(uiState.messages) {
        derivedStateOf { uiState.messages.isNotEmpty() }
    }
    val lastMsg = uiState.messages.lastOrNull()
    val lastMessageKey = lastMsg?.id
    val shouldForceScroll = lastMsg != null && (lastMsg.isUser || lastMsg.isPending)
    val totalItemCount by remember {
        derivedStateOf { listState.layoutInfo.totalItemsCount }
    }
    val shouldAutoScroll by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - 3
        }
    }

    LaunchedEffect(lastMessageKey, totalItemCount) {
        val lastIndex = totalItemCount - 1
        if (hasMessages && lastIndex >= 0 && (shouldAutoScroll || shouldForceScroll)) {
            if (reducedMotion) {
                listState.scrollToItem(lastIndex)
            } else {
                listState.animateScrollToItem(lastIndex)
            }
        }
    }

    val submitInput = remember(uiState.isSending, onSendMessage) {
        {
            val trimmed = inputText.trim()
            if (!uiState.isSending && trimmed.isNotEmpty()) {
                inputText = ""
                onSendMessage(trimmed)
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            MindCoreTopAppBar(
                title = "Let's Chat",
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        MindCoreIcon(
                            imageVector = MindCoreIcons.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (hasMessages) {
                        MindCorePillActionButton(
                            label = "New chat",
                            onClick = onClearChat,
                            leadingIcon = MindCoreIcons.Add,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!hasMessages) {
                    item(key = "welcome_header", contentType = "welcome_header") {
                        WelcomeHeadingBlock()
                    }

                    item(key = "cloud_ai_banner", contentType = "info_banner") {
                        MindCoreInfoBanner(
                            title = CLOUD_AI_NOTICE_TITLE,
                            text = CLOUD_AI_NOTICE_TEXT,
                            icon = MindCoreIcons.Cloud,
                            actionLabel = if (uiState.isCloudConfigured) null else "Settings",
                            onActionClick = if (uiState.isCloudConfigured) null else onOpenSettings
                        )
                    }

                    item(key = "suggested_header", contentType = "section_header") {
                        SuggestedHeaderRow(onRefreshClick = onRefreshSuggestions)
                    }

                    items(
                        items = uiState.suggestions,
                        key = { query -> "suggest_$query" },
                        contentType = { "suggestion" }
                    ) { query ->
                        SuggestedQueryCard(
                            query = query,
                            onClick = { onSendMessage(query) }
                        )
                    }
                } else {
                    item(key = "active_intro_banner", contentType = "info_banner") {
                        ActiveChatIntroBanner(
                            isCloudConfigured = uiState.isCloudConfigured,
                            onOpenSettings = onOpenSettings
                        )
                    }

                    items(
                        items = uiState.messages,
                        key = { msg -> msg.id },
                        contentType = { msg ->
                            when {
                                msg.isUser -> "user_msg"
                                msg.isPending -> "pending_msg"
                                else -> "assistant_msg"
                            }
                        }
                    ) { msg ->
                        when {
                            msg.isUser -> UserPromptBubble(text = msg.text)
                            msg.isPending -> ThinkingPlaceholderBubble(
                                text = msg.text,
                                isDeepThink = msg.isDeepThink
                            )
                            else -> AssistantAnswerCard(
                                message = msg,
                                onOpenMemory = onOpenMemory
                            )
                        }
                    }
                }
            }

            ChatComposerBar(
                inputText = inputText,
                onInputChange = { inputText = it },
                isSending = uiState.isSending,
                isThinkingEnabled = uiState.isThinkingEnabled,
                isCloudConfigured = uiState.isCloudConfigured,
                onToggleThinking = onToggleThinking,
                onSendClick = submitInput,
                onOpenSettings = onOpenSettings
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WelcomeHeadingBlock() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                MindCoreIcon(
                    imageVector = MindCoreIcons.ChatBubble,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Ask about your memories",
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Search notes, screenshots, and collections locally",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActiveChatIntroBanner(
    isCloudConfigured: Boolean,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Ask about your memories",
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface
        )
        MindCoreInfoBanner(
            text = CLOUD_AI_NOTICE_TEXT,
            icon = MindCoreIcons.Cloud,
            actionLabel = if (isCloudConfigured) null else "Settings",
            onActionClick = if (isCloudConfigured) null else onOpenSettings
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SuggestedHeaderRow(onRefreshClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Suggested",
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = onRefreshClick) {
            MindCoreIcon(
                imageVector = MindCoreIcons.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Refresh",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun SuggestedQueryCard(
    query: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MindCoreShapeTokens.Box)
            .expressivePressScale(interactionSource, pressedScale = 0.98f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        shape = MindCoreShapeTokens.Box,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                MindCoreIcon(
                    imageVector = MindCoreIcons.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = query,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            MindCoreIcon(
                imageVector = MindCoreIcons.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun UserPromptBubble(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 52.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 320.dp),
            shape = UserBubbleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            SelectionContainer {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ThinkingPlaceholderBubble(
    text: String,
    isDeepThink: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 40.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Surface(
            shape = AssistantBubbleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LoadingIndicator(
                    modifier = Modifier.size(28.dp),
                    color = MaterialTheme.colorScheme.primary
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isDeepThink) {
                        Text(
                            text = "Thinking enabled",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AssistantAnswerCard(
    message: ChatItemUiModel,
    onOpenMemory: (String) -> Unit
) {
    val formattedText = remember(message.text) {
        formatSimpleMarkdown(message.text)
    }
    val border = if (message.isError) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 24.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = AssistantBubbleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = border
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                if (message.isError) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        MindCoreIcon(
                            imageVector = if (message.isError) {
                                MindCoreIcons.Warning
                            } else {
                                MindCoreIcons.AutoAwesome
                            },
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = if (message.isError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                    }
                    Text(
                        text = buildString {
                            append("Referenced ")
                            append(message.citedMemoriesCount)
                            append(if (message.citedMemoriesCount == 1) " memory" else " memories")
                            if (message.isDeepThink) append(" · Thinking")
                        },
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                SelectionContainer {
                    Text(
                        text = formattedText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (message.sources.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Sources",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            message.sources.forEach { source ->
                                MindCoreChip(
                                    label = source.title,
                                    leadingIcon = MindCoreIcons.Link,
                                    onClick = { onOpenMemory(source.id) },
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.widthIn(max = 220.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChatComposerBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    isSending: Boolean,
    isThinkingEnabled: Boolean,
    isCloudConfigured: Boolean,
    onToggleThinking: () -> Unit,
    onSendClick: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val canSend = !isSending && inputText.isNotBlank()
    val sendInteraction = remember { MutableInteractionSource() }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ComposerPillShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = "Ask about your memories",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = onInputChange,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                maxLines = 4,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    imeAction = ImeAction.Send
                                ),
                                keyboardActions = KeyboardActions(
                                    onSend = { onSendClick() }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (canSend) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                )
                                .expressivePressScale(
                                    interactionSource = sendInteraction,
                                    enabled = canSend,
                                    pressedScale = 0.90f
                                )
                                .clickable(
                                    enabled = canSend,
                                    interactionSource = sendInteraction,
                                    indication = ripple(),
                                    onClick = onSendClick
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Send,
                                contentDescription = "Send message",
                                modifier = Modifier.size(20.dp),
                                tint = if (canSend) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MindCoreFilterChip(
                        label = "Thinking",
                        selected = isThinkingEnabled,
                        onClick = onToggleThinking,
                        leadingIcon = MindCoreIcons.Psychology
                    )
                    Surface(
                        modifier = Modifier
                            .clip(MindCoreShapeTokens.Pill)
                            .clickable(
                                enabled = !isCloudConfigured,
                                onClick = onOpenSettings
                            ),
                        shape = MindCoreShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            MindCoreIcon(
                                imageVector = MindCoreIcons.Cloud,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (isCloudConfigured) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Text(
                                text = if (isCloudConfigured) "Cloud AI ready" else "Set up Cloud AI",
                                style = MaterialTheme.typography.labelLargeEmphasized,
                                color = if (isCloudConfigured) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatSimpleMarkdown(raw: String): AnnotatedString {
    val normalized = raw.replace(BULLET_REGEX, "• ")
    return buildAnnotatedString {
        var idx = 0
        for (match in BOLD_REGEX.findAll(normalized)) {
            append(normalized.substring(idx, match.range.first))
            val start = length
            append(match.groupValues[1])
            addStyle(
                style = SpanStyle(fontWeight = FontWeight.Bold),
                start = start,
                end = length
            )
            idx = match.range.last + 1
        }
        if (idx < normalized.length) {
            append(normalized.substring(idx))
        }
    }
}
