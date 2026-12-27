package dev.daz.pianotrainer.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.daz.pianotrainer.score.ScoreFolder
import dev.daz.pianotrainer.score.StoredScoreEntry

internal enum class ScoreSortOption(val shortLabel: String, val menuLabel: String) {
    RECENT("Recent", "Recently Practiced"),
    TITLE("Title", "Title (A–Z)"),
    BPM("BPM", "BPM (Slow → Fast)"),
    KEY("Key", "Key Signature"),
}

@Composable
internal fun BreadcrumbChip(
    label: String,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
            )
            .then(
                if (isHovered && !isCurrent) {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                } else {
                    Modifier
                },
            )
            .hoverable(interactionSource)
            .then(if (!isCurrent) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
            .clickable(
                enabled = !isCurrent,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun FolderCard(
    folder: ScoreFolder,
    subfolderCount: Int,
    scoreCount: Int,
    isDropTarget: Boolean = false,
    onBoundsChanged: (Rect) -> Unit = {},
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = when {
            isDropTarget -> 1.03f
            isPressed -> 0.985f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "folderCardScale",
    )
    val cardCorner by animateDpAsState(
        targetValue = if (isPressed || isDropTarget) 18.dp else 24.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "folderCardCorner",
    )
    val countParts = buildList {
        if (scoreCount > 0) add(if (scoreCount == 1) "1 score" else "$scoreCount scores")
        if (subfolderCount > 0) add(if (subfolderCount == 1) "1 folder" else "$subfolderCount folders")
    }
    val subtitle = if (countParts.isEmpty()) "Empty" else countParts.joinToString(" · ")
    val shape = RoundedCornerShape(cardCorner)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInRoot()) }
            .clip(shape)
            .background(
                if (isDropTarget) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            .then(
                when {
                    isDropTarget -> Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, shape)
                    isHovered -> Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), shape)
                    else -> Modifier
                },
            )
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .onSecondaryClick(folder.id) { menuExpanded = true }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onOpen,
            )
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                FolderGlyph(modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Box {
                OverflowButton(label = folder.name, onClick = { menuExpanded = true })
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Move to folder…") },
                        onClick = {
                            menuExpanded = false
                            onMove()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete folder", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Open folder",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                imageVector = AppIcons.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private val ScoreCardDefaultShape = RoundedCornerShape(24.dp)
private val ScoreCardPressedShape = RoundedCornerShape(18.dp)
private val MetaChipShape = RoundedCornerShape(10.dp)
private val SamplePillShape = RoundedCornerShape(50)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScoreCard(
    entry: StoredScoreEntry,
    canMoveToParent: Boolean,
    isDragging: Boolean = false,
    onOpen: () -> Unit,
    onMoveToFolder: () -> Unit,
    onMoveToParent: () -> Unit,
    onDelete: () -> Unit,
    dragModifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "scoreCardScale",
    )
    val shape = if (isPressed || isDragging) ScoreCardPressedShape else ScoreCardDefaultShape

    Column(
        modifier = dragModifier
            .fillMaxWidth()
            .height(148.dp)
            .graphicsLayer {
                alpha = if (isDragging) 0.45f else 1f
                scaleX = cardScale
                scaleY = cardScale
            }
            .clip(shape)
            .background(
                if (isHovered) MaterialTheme.colorScheme.surfaceContainer
                else MaterialTheme.colorScheme.surfaceContainerLow,
            )
            .then(
                if (isHovered) Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), shape)
                else Modifier,
            )
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .onSecondaryClick(entry.id) { menuExpanded = true }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onOpen,
            )
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Box {
                OverflowButton(label = entry.title, onClick = { menuExpanded = true })
                if (menuExpanded) {
                    DropdownMenu(
                        expanded = true,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Move to folder…") },
                            onClick = {
                                menuExpanded = false
                                onMoveToFolder()
                            },
                        )
                        if (canMoveToParent) {
                            DropdownMenuItem(
                                text = { Text("Move out to parent") },
                                onClick = {
                                    menuExpanded = false
                                    onMoveToParent()
                                },
                            )
                        }
                        if (!entry.isSample) {
                            DropdownMenuItem(
                                text = { Text("Remove", color = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            MetaChip(entry.timeSig)
            MetaChip(entry.keySig)
            MetaChip("${entry.bpm} BPM")
            if (entry.measureCount > 0) {
                MetaChip(if (entry.measureCount == 1) "1 bar" else "${entry.measureCount} bars")
            }
            MetaChip("${entry.noteCount} notes")

            if (entry.isSample) {
                Box(
                    modifier = Modifier
                        .clip(SamplePillShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "Sample",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
internal fun OverflowButton(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                contentDescription = "More options for $label"
                role = Role.Button
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = AppIcons.MoreVert,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun FolderGlyph(modifier: Modifier = Modifier) {
    val tabColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
    val bodyColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tabColor,
            topLeft = Offset(0f, h * 0.16f),
            size = Size(w * 0.44f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        )
        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(0f, h * 0.28f),
            size = Size(w, h * 0.58f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
        )
    }
}

@Composable
internal fun MetaChip(text: String) {
    Box(
        modifier = Modifier
            .clip(MetaChipShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun MidiStatusPill(
    connectedName: String?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .widthIn(max = 220.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (connectedName != null) colors.tertiaryContainer
                else colors.surfaceVariant,
            )
            .border(
                width = 1.dp,
                color = if (connectedName != null) colors.tertiary
                else colors.outlineVariant,
                shape = RoundedCornerShape(50),
            )
            .semantics {
                contentDescription = if (connectedName != null) {
                    "MIDI connected to $connectedName. Tap to manage connection."
                } else {
                    "MIDI disconnected. Tap to connect."
                }
                role = Role.Button
            }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (connectedName != null) colors.tertiary else colors.onSurfaceVariant),
        )
        Text(
            text = connectedName ?: "Connect MIDI",
            style = MaterialTheme.typography.labelLarge,
            color = if (connectedName != null) colors.onTertiaryContainer else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
