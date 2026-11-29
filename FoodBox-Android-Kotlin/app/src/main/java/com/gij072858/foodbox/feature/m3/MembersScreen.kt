package com.gij072858.foodbox.feature.m3

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.domain.MemberProfile
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.feature.shell.LocalOverlay
import kotlinx.coroutines.CompletableDeferred
import kotlin.math.roundToInt

private val MemberCardShape = RoundedCornerShape(20.dp)
private val DeleteShape = RoundedCornerShape(14.dp)
private val DeleteWidth = 76.dp
private val DeleteThreshold = 38.dp
private val MaxOverdraw = 48.dp

@Composable
fun MembersScreen(vm: M3ViewModel, data: M3Data, back: () -> Unit, body: () -> Unit) {
    val overlay = LocalOverlay.current
    val members = remember(data.members) { data.members.withSelf() }
    var activeId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(members) {
        if (members.none { it.id == activeId }) activeId = null
    }

    fun edit(member: MemberProfile) {
        if (member.isSelf) body()
        else overlay.showSheet { MemberEditor(vm, member) { overlay.hideSheet() } }
    }

    Box(Modifier.fillMaxSize().pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val revealed = activeId ?: return@awaitEachGesture
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val touch = event.changes.firstOrNull { it.id == down.id } ?: break
                if ((touch.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                if (!touch.pressed) {
                    if (activeId == revealed) activeId = null
                    break
                }
            }
        }
    }) {
        SubPage("同桌成员", back, overlay = {
            BottomFloat {
                GlassButton("添加成员", {
                    activeId = null
                    edit(MemberProfile(name = "", role = "adult"))
                }, icon = FoodBoxIcons.Plus)
            }
        }, bottomExtra = 112.dp) {
            item("memberGroup") {
                FrostedGlassSurface(
                    Modifier.fillMaxWidth(), shape = MemberCardShape, backdrop = LocalAmbientBackdrop.current,
                    tint = LocalFoodBoxColors.current.panelTint, shadow = false, edgeWidth = 1.dp,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        members.forEach { member ->
                            key(member.id) {
                                val onClick = {
                                    if (activeId != null) activeId = null else edit(member)
                                }
                                if (member.isSelf) {
                                    // 横向手势在这里消耗，避免在「本人」行上滑动时松手误进档案。
                                    Box(Modifier.draggable(rememberDraggableState {}, Orientation.Horizontal)) {
                                        MemberRow(member, onClick = onClick)
                                    }
                                } else {
                                    RemovableMember(
                                        member, vm, activeId == member.id, onClick,
                                        onDragStart = { if (activeId != member.id) activeId = null },
                                        onReveal = { revealed -> activeId = if (revealed) member.id else null },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemovableMember(
    member: MemberProfile, vm: M3ViewModel, opened: Boolean, onClick: () -> Unit,
    onDragStart: () -> Unit, onReveal: (Boolean) -> Unit,
) {
    val motion = LocalMotionLevel.current
    val visibility = remember { MutableTransitionState(true) }
    var pendingDelete by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    DisposableEffect(Unit) {
        onDispose { pendingDelete?.complete(Unit) }
    }
    LaunchedEffect(visibility.isIdle, visibility.currentState, pendingDelete) {
        if (visibility.isIdle && !visibility.currentState && !visibility.targetState) {
            pendingDelete?.complete(Unit)
        }
    }
    fun delete() {
        if (pendingDelete != null) return
        val exitFinished = CompletableDeferred<Unit>()
        pendingDelete = exitFinished
        onReveal(false)
        visibility.targetState = false
        vm.action {
            exitFinished.await()
            try {
                vm.app.m3.deleteMember(member)
            } catch (failure: Exception) {
                pendingDelete = null
                visibility.targetState = true
                throw failure
            }
        }
    }
    AnimatedVisibility(
        visibility,
        enter = if (motion == MotionLevel.Off) EnterTransition.None else
            expandVertically(FoodBoxMotion.spatial(motion), expandFrom = Alignment.Top) + fadeIn(FoodBoxMotion.alphaSpec(motion)),
        exit = if (motion == MotionLevel.Off) ExitTransition.None else
            shrinkVertically(FoodBoxMotion.spatial(motion), shrinkTowards = Alignment.Top) + fadeOut(FoodBoxMotion.alphaSpec(motion)),
    ) {
        Column {
            HairlineDivider(Modifier.padding(start = 12.dp), HairlineStyle.Solid)
            MemberSwipeRow(member, opened, onClick, onDragStart, onReveal, onDelete = ::delete)
        }
    }
}

@Composable
private fun MemberSwipeRow(
    member: MemberProfile, opened: Boolean, onClick: () -> Unit,
    onDragStart: () -> Unit, onReveal: (Boolean) -> Unit, onDelete: () -> Unit,
) {
    val motion = LocalMotionLevel.current
    val colors = LocalFoodBoxColors.current
    val backdrop = LocalAmbientBackdrop.current
    val density = LocalDensity.current
    val width = with(density) { DeleteWidth.toPx() }
    val threshold = with(density) { DeleteThreshold.toPx() }
    val overdraw = with(density) { MaxOverdraw.toPx() }
    var offset by remember { mutableFloatStateOf(0f) }
    var rawOffset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val visible by remember { derivedStateOf { offset < -0.5f } }
    val drag = rememberDraggableState { delta ->
        rawOffset = (rawOffset + delta).coerceIn(-width - overdraw, 0f)
        offset = if (rawOffset < -width) -width + (rawOffset + width) * 0.25f else rawOffset
    }
    LaunchedEffect(opened, dragging, width, motion) {
        if (!dragging) {
            Animatable(offset).animateTo(if (opened) -width else 0f, FoodBoxMotion.spatial(motion)) {
                offset = value.coerceAtMost(0f)
            }
        }
    }

    Box(Modifier.fillMaxWidth().clipToBounds()) {
        if (visible) {
            Box(Modifier.matchParentSize().drawWithContent {
                clipRect(left = (size.width + offset).coerceIn(0f, size.width)) { this@drawWithContent.drawContent() }
            }) {
                FrostedGlassSurface(
                    Modifier.align(Alignment.CenterEnd).width(DeleteWidth).height(40.dp)
                        .semantics { contentDescription = "删除${member.name}" }
                        .springClickable(shape = DeleteShape, enabled = opened && !dragging, onClick = onDelete),
                    shape = DeleteShape, backdrop = backdrop, tint = LightColors.danger.copy(alpha = 0.82f),
                    shadow = false, contentAlignment = Alignment.Center,
                ) {
                    FoodText("删除", TypeLevel.Meta, color = colors.onAccent)
                }
            }
        }
        Box(
            Modifier.layout { measurable, constraints ->
                val fullWidth = constraints.maxWidth
                val rowWidth = (fullWidth + offset.roundToInt()).coerceIn(0, fullWidth)
                val row = measurable.measure(constraints.copy(minWidth = rowWidth, maxWidth = rowWidth))
                // 右侧跟手让出操作区，左边保留姓名，删除前仍能确认对象。
                layout(fullWidth, row.height) { row.place(0, 0) }
            }
                .draggable(
                    state = drag, orientation = Orientation.Horizontal,
                    onDragStarted = {
                        rawOffset = offset
                        dragging = true
                        onDragStart()
                    },
                    onDragStopped = {
                        onReveal(offset <= -threshold)
                        dragging = false
                    },
                )
                .semantics {
                    customActions = if (opened) {
                        listOf(CustomAccessibilityAction("删除${member.name}") { onDelete(); true })
                    } else {
                        listOf(CustomAccessibilityAction("显示删除操作") { onReveal(true); true })
                    }
                },
        ) {
            MemberRow(member, onClick = onClick)
        }
    }
}
