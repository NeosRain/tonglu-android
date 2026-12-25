package cn.tonglu.app.ui.focus

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.savedstate.SavedStateRegistryOwner
import cn.tonglu.app.data.ai.AssistantPersona
import cn.tonglu.app.data.focus.*
import cn.tonglu.app.ui.ContainerOrigin
import cn.tonglu.app.ui.LaunchOrigin
import cn.tonglu.app.ui.OverlayMotion
import cn.tonglu.app.ui.overlayMotion
import cn.tonglu.app.ui.rememberOverlayMotionImpl
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * UI state shared by learning shortcuts and **every** floating-window overlay.
 *
 * 🔴 Why this is not local to [PomodoroOverlay]: the app renders each full-screen page in its own
 * window (Compose `Dialog`). A new page therefore gets a fresh `ComposeView`/composition while the
 * old one is still visible behind it. If `expanded`/the measured height live in the composition,
 * the new page briefly draws a collapsed 42dp avatar (and expansion restarts from zero), which is
 * the "switch a page and it flashes" report. One shared state keeps every window identical.
 */
object PomodoroUi {
    var requested by mutableStateOf(false)
    internal var requestedOrigin: ContainerOrigin? = null
    internal var audioQuiet by mutableStateOf(false)

    /** Floating control card expanded, shared across page-sized windows. */
    internal var expanded by mutableStateOf(false)
    /** Expanded content height measured at its final width; drives the card height without reflow. */
    internal var bubbleHeight by mutableFloatStateOf(0f)
    internal var dragging by mutableStateOf(false)
    /** Session whose card state is current; a new timer starts collapsed. */
    internal var sessionId by mutableStateOf<String?>(null)
    /** Last controller sequence whose phase rule was applied (once, not per window). */
    internal var appliedSequence by mutableLongStateOf(-1L)
    fun open() { requested=true }
    internal fun openFromTool() {
        requestedOrigin=LaunchOrigin.takeContainer()
        open()
    }
}

private const val PANEL_WINDOW="tonglu-pomodoro-panel"
private object KnownWindows {
    val roots=java.util.WeakHashMap<ViewGroup,Int>()
    val dialogContentSizes=java.util.WeakHashMap<View,IntSize>()
    var changed: (() -> Unit)? = null
}

/** 普通弹窗的动画窗口铺满屏幕。陪伴层仍按实际卡片尺寸判断能否挂载。 */
internal fun updatePomodoroDialogContentSize(root: View, size: IntSize?) {
    if(size==null) KnownWindows.dialogContentSizes.remove(root)
    else KnownWindows.dialogContentSizes[root]=size
}

/** Legacy Android has no WindowInspector: common dialog shells register their public root View. */
@Composable
fun RegisterPomodoroWindow() {
    val root=LocalView.current.rootView as? ViewGroup ?: return
    DisposableEffect(root) {
        KnownWindows.roots[root]=(KnownWindows.roots[root] ?: 0)+1
        val listener=object:View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view:View) { KnownWindows.changed?.invoke() }
            override fun onViewDetachedFromWindow(view:View) { KnownWindows.changed?.invoke() }
        }
        root.addOnAttachStateChangeListener(listener)
        KnownWindows.changed?.invoke()
        onDispose {
            val count=(KnownWindows.roots[root] ?: 1)-1
            if(count<=0) KnownWindows.roots.remove(root) else KnownWindows.roots[root]=count
            root.removeOnAttachStateChangeListener(listener)
            KnownWindows.changed?.invoke()
        }
    }
}
private fun Context.activity(): Activity? = when(this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** Attach inside this process's windows, including reading Dialogs. No system overlay permission. */
@Composable
fun PomodoroHost(owner: String?) {
    val context=LocalContext.current
    val activity=context.activity() ?: return
    val controller=remember { PomodoroController.get(context) }
    val scope=rememberCoroutineScope()
    val parent=rememberCompositionContext()
    val lifecycle=LocalLifecycleOwner.current
    val state by controller.state.collectAsState()
    val options by controller.options.collectAsState()
    LaunchedEffect(owner) { if(owner!=null) controller.bindOwner(owner) }

    // The card's expanded state is a single state machine owned by the host, not by each window's
    // composition. A new page/window must not replay the phase rules and collapse (or re-expand) the
    // card that is already on screen. Session reset and the phase rule live in one effect so their
    // order cannot race on the first frame after "start".
    LaunchedEffect(state?.id,state?.sequence,options.alwaysExpanded,options.expandRest) {
        val current=state
        if(current==null) {
            PomodoroUi.sessionId=null
            PomodoroUi.expanded=false
            PomodoroUi.dragging=false
            PomodoroUi.bubbleHeight=0f
            PomodoroUi.appliedSequence=-1L
            return@LaunchedEffect
        }
        if(PomodoroUi.sessionId!=current.id) {
            PomodoroUi.sessionId=current.id
            PomodoroUi.expanded=false
            PomodoroUi.dragging=false
            PomodoroUi.bubbleHeight=0f
            PomodoroUi.appliedSequence=-1L
        }
        if(PomodoroUi.appliedSequence==current.sequence) return@LaunchedEffect
        PomodoroUi.appliedSequence=current.sequence
        PomodoroUi.expanded=options.alwaysExpanded ||
            (current.phase==PomodoroPhase.Paused && PomodoroUi.expanded) ||
            current.phase in listOf(PomodoroPhase.Preparing,PomodoroPhase.Rest,PomodoroPhase.Complete,PomodoroPhase.Review)
        if(current.phase==PomodoroPhase.Rest && !options.expandRest) PomodoroUi.expanded=false
    }
    LaunchedEffect(options.alwaysExpanded) { if(options.alwaysExpanded) PomodoroUi.expanded=true }
    LaunchedEffect(PomodoroUi.expanded,PomodoroUi.dragging,state?.id,state?.sequence,options.alwaysExpanded) {
        if(PomodoroUi.expanded && !PomodoroUi.dragging && state?.phase==PomodoroPhase.Focus && !options.alwaysExpanded) {
            delay(6000)
            PomodoroUi.expanded=false
        }
    }
    DisposableEffect(activity,parent,owner) {
        // Keep one already-composed overlay across all app windows. Recreating a ComposeView
        // after a dialog gains focus leaves blank frames while its first composition is prepared.
        val focused=mutableStateOf(false)
        val view=ComposeView(activity).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setViewTreeLifecycleOwner(lifecycle)
            (activity as? SavedStateRegistryOwner)?.let { setViewTreeSavedStateRegistryOwner(it) }
            setParentCompositionContext(parent)
            setViewCompositionStrategy(androidx.compose.ui.platform.ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { PomodoroOverlay(controller,focused.value) }
        }
        val listeners=mutableMapOf<ViewGroup,android.view.ViewTreeObserver.OnWindowFocusChangeListener>()
        var currentRoot:ViewGroup?=null
        var syncing=false
        fun syncWindows() {
            if(syncing) return
            syncing=true
            try {
                val roots=if(owner==null || !controller.isBoundTo(owner)) emptyList() else if(Build.VERSION.SDK_INT>=29)
                    (WindowInspector.getGlobalWindowViews().filterIsInstance<ViewGroup>()+KnownWindows.roots.keys.toList()).distinct()
                    else (listOfNotNull(activity.window.decorView as? ViewGroup)+KnownWindows.roots.keys.toList()).distinct()
                val px=context.resources.displayMetrics.density
                val eligible=roots.filter {
                    val size=KnownWindows.dialogContentSizes[it] ?: IntSize(it.width,it.height)
                    it.isAttachedToWindow && it.tag!=PANEL_WINDOW && it !is androidx.compose.ui.platform.AbstractComposeView &&
                        (it in KnownWindows.roots || (size.width>=220*px && size.height>=300*px))
                }
                listeners.keys.toList().filter { it !in eligible }.forEach { root ->
                    listeners.remove(root)?.let { if(root.viewTreeObserver.isAlive) root.viewTreeObserver.removeOnWindowFocusChangeListener(it) }
                }
                eligible.forEach { root ->
                    if(root !in listeners) {
                        val listener=android.view.ViewTreeObserver.OnWindowFocusChangeListener { KnownWindows.changed?.invoke() }
                        listeners[root]=listener
                        root.viewTreeObserver.addOnWindowFocusChangeListener(listener)
                    }
                }
                // The newest page must own the view before the first focus event; focus arrives
                // after window creation and otherwise leaves a gap during the entry animation.
                val target=eligible.lastOrNull()
                if(target!==currentRoot) {
                    (view.parent as? ViewGroup)?.removeView(view)
                    currentRoot=target
                    target?.addView(view,ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT))
                }
                focused.value=target?.hasWindowFocus()==true
            } finally { syncing=false }
        }
        val onWindowsChanged: () -> Unit = { syncWindows() }
        KnownWindows.changed=onWindowsChanged
        val job=scope.launch {
            lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    controller.refresh()
                    var audioPoll=0
                    while(true) {
                        // Registration/focus events handle app pages immediately. Polling only
                        // discovers unregistered platform windows and recording state.
                        if(audioPoll++%10==0) {
                            PomodoroUi.audioQuiet=try {
                                context.getSystemService(android.media.AudioManager::class.java).activeRecordingConfigurations.isNotEmpty()
                            } catch(e:SecurityException) {
                                android.util.Log.w("Pomodoro","无法读取录音状态，暂停陪伴弹幕",e)
                                true
                            }
                        }
                        syncWindows()
                        val current=controller.state.value
                        if(current?.running==true && current.remaining(SystemClock.elapsedRealtime())==0L) controller.refresh()
                        delay(120)
                    }
                } finally {
                    focused.value=false
                    (view.parent as? ViewGroup)?.removeView(view)
                    currentRoot=null
                }
            }
        }
        onDispose {
            if(KnownWindows.changed===onWindowsChanged) KnownWindows.changed=null
            job.cancel()
            listeners.forEach { (root,listener) -> if(root.viewTreeObserver.isAlive) root.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
            listeners.clear()
            (view.parent as? ViewGroup)?.removeView(view)
            view.disposeComposition()
        }
    }
}

internal fun PomodoroState.mood()=when(phase) {
    PomodoroPhase.Focus -> AssistantPersona.Mood.Focus
    PomodoroPhase.Rest -> AssistantPersona.Mood.Rest
    PomodoroPhase.Paused, PomodoroPhase.Review -> AssistantPersona.Mood.Paused
    PomodoroPhase.Complete -> AssistantPersona.Mood.Complete
    else -> AssistantPersona.Mood.Idle
}
internal fun PomodoroPhase.label()=when(this) {
    PomodoroPhase.Preparing -> "准备专注"
    PomodoroPhase.Focus -> "专注"
    PomodoroPhase.Rest -> "休息"
    PomodoroPhase.Paused -> "已暂停"
    PomodoroPhase.Review -> "确认进度"
    PomodoroPhase.Complete -> "全部完成"
    PomodoroPhase.Stopped -> "已结束"
}
internal fun timerText(ms:Long):String {
    val seconds=(ms.coerceAtLeast(0)+999)/1000
    return "%02d:%02d".format(seconds/60,seconds%60)
}

internal data class PomodoroBubbleSize(
    val width: Float,
    val height: Float,
    val corner: Float,
    val shadow: Float,
)

internal data class PomodoroBubbleFrame(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val corner: Float,
    val shadow: Float,
    val contentAlpha: Float,
)

internal fun pomodoroBubbleFrame(
    progress: Float,
    screenWidth: Float,
    screenHeight: Float,
    collapsed: PomodoroBubbleSize,
    expanded: PomodoroBubbleSize,
    anchorRight: Boolean,
    yFraction: Float,
    edgeInset: Float,
    topInset: Float,
    bottomInset: Float,
    dragX: Float = 0f,
    dragY: Float = 0f,
    collapsedInset: Float = edgeInset,
): PomodoroBubbleFrame {
    val t = progress.coerceIn(0f, 1f)
    val width = collapsed.width + (expanded.width - collapsed.width) * t
    val height = collapsed.height + (expanded.height - collapsed.height) * t
    val corner = collapsed.corner + (expanded.corner - collapsed.corner) * t
    val shadow = collapsed.shadow + (expanded.shadow - collapsed.shadow) * t
    // 收起时有一小截藏进屏幕边，少挡内容；展开时完整露出。
    val inset = collapsedInset + (edgeInset - collapsedInset) * t
    val x = (if (anchorRight) screenWidth - inset - width else inset) + dragX
    val maxY = (screenHeight - bottomInset - height).coerceAtLeast(topInset)
    val y = (screenHeight * yFraction + dragY).coerceIn(topInset, maxY)
    return PomodoroBubbleFrame(
        x = x,
        y = y,
        width = width,
        height = height,
        corner = corner,
        shadow = shadow,
        contentAlpha = t,
    )
}

@Composable
private fun PomodoroOverlay(controller: PomodoroController, focused: Boolean) {
    val state by controller.state.collectAsState()
    val options by controller.options.collectAsState()
    val scope=rememberCoroutineScope()
    var panel by remember { mutableStateOf(false) }
    var panelOrigin by remember { mutableStateOf<ContainerOrigin?>(null) }
    var edgeRight by remember(options.edgeRight) { mutableStateOf(options.edgeRight) }
    var yFraction by remember(options.edgeY) { mutableFloatStateOf(options.edgeY) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var actionBusy by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var line by remember { mutableStateOf<String?>(null) }
    var lineMood by remember { mutableStateOf<AssistantPersona.Mood?>(null) }
    val scroll=remember { Animatable(0f) }
    val density=LocalDensity.current
    val ime=WindowInsets.ime.getBottom(density)>0
    val quiet=ime || PomodoroUi.audioQuiet
    LaunchedEffect(focused) { while(focused) { now=SystemClock.elapsedRealtime();delay(1000) } }
    LaunchedEffect(PomodoroUi.requested,focused) {
        if(PomodoroUi.requested && focused) {
            panelOrigin=PomodoroUi.requestedOrigin.takeUnless { options.reduceMotion }
            PomodoroUi.requestedOrigin=null
            PomodoroUi.requested=false
            panel=true
        }
    }
    // A window switch cancels detectDragGestures without a guaranteed onDragCancel; never leave the
    // shared drag flag stuck (that would pin the card open forever).
    DisposableEffect(focused) { onDispose { if(focused) PomodoroUi.dragging=false } }
    // Expansion is driven once by PomodoroHost (a single state machine), never re-applied here:
    // every new page-sized window composes this overlay again and must keep the card as-is.
    LaunchedEffect(focused,quiet,options.companion,state?.sequence) {
        if(!focused || quiet || !options.companion) { line=null;return@LaunchedEffect }
        val current=state ?: return@LaunchedEffect
        // Do not send a reminder on entering focus; wait fifteen minutes of this phase.
        if(current.phase!=PomodoroPhase.Focus) return@LaunchedEffect
        delay((15*60_000L-(SystemClock.elapsedRealtime()-current.phaseStartedElapsed)).coerceAtLeast(0))
        line=controller.companion(quiet=quiet)
    }
    LaunchedEffect(line) {
        if(line!=null) {
            scroll.snapTo(0f)
            if(!options.reduceMotion && Build.VERSION.SDK_INT>=26 && android.animation.ValueAnimator.areAnimatorsEnabled())
                scroll.animateTo(1f,tween(6500,easing=LinearEasing))
            else delay(6500)
            line=null;lineMood=null
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx=constraints.maxWidth.toFloat()
        val heightPx=constraints.maxHeight.toFloat()
        val current=state
        // There is only one retained view. Focus gates input, never painting: window handoff
        // can briefly have no focused window and must not blank the avatar.
        if(current!=null && current.phase!=PomodoroPhase.Stopped) {
            val wide=PomodoroUi.expanded
            val motion=if(options.reduceMotion) 0 else 240
            val progress by animateFloatAsState(
                targetValue=if(wide) 1f else 0f,
                animationSpec=if(options.reduceMotion) snap() else tween(motion,easing=FastOutSlowInEasing),
                label="pomodoro-expand",
            )
            val edgeInset=with(density){8.dp.toPx()}
            val collapsedInset=with(density){(-10).dp.toPx()}
            val collapsedSize=PomodoroBubbleSize(
                with(density){42.dp.toPx()},with(density){46.dp.toPx()},
                with(density){18.dp.toPx()},with(density){3.dp.toPx()},
            )
            val expandedWidth=minOf(with(density){232.dp.toPx()},widthPx-with(density){16.dp.toPx()})
            val expandedHeight=if(PomodoroUi.bubbleHeight>0f) PomodoroUi.bubbleHeight else with(density){180.dp.toPx()}
            val expandedSize=PomodoroBubbleSize(
                expandedWidth,expandedHeight,
                with(density){20.dp.toPx()},with(density){6.dp.toPx()},
            )
            val safeTop=WindowInsets.statusBars.getTop(density).toFloat()+with(density){12.dp.toPx()}
            val bottomInset=maxOf(WindowInsets.navigationBars.getBottom(density),WindowInsets.ime.getBottom(density))
                .toFloat()+with(density){85.dp.toPx()}
            val frameAt: (Boolean,Float,Float,Float) -> PomodoroBubbleFrame = { anchorRight,fraction,offsetX,offsetY ->
                pomodoroBubbleFrame(
                    progress=progress,screenWidth=widthPx,screenHeight=heightPx,
                    collapsed=collapsedSize,expanded=expandedSize,anchorRight=anchorRight,
                    yFraction=fraction,edgeInset=edgeInset,topInset=safeTop,bottomInset=bottomInset,
                    dragX=offsetX,dragY=offsetY,collapsedInset=collapsedInset,
                )
            }
            val latestFrameAt by rememberUpdatedState(frameAt)
            val frame=frameAt(edgeRight,yFraction,dragX,dragY)
            var pendingSnap by remember { mutableStateOf<Float?>(null) }
            var snapTrigger by remember { mutableStateOf(0) }
            var snapActive by remember { mutableStateOf(false) }
            val snapAnim=remember { Animatable(0f) }
            LaunchedEffect(snapTrigger) {
                val start=pendingSnap ?: return@LaunchedEffect
                snapAnim.snapTo(start)
                snapActive=true
                pendingSnap=null
                snapAnim.animateTo(0f,tween(motion,easing=FastOutSlowInEasing))
                snapActive=false
            }
            val snapCorrection=pendingSnap ?: if(snapActive) snapAnim.value else 0f
            val displayX=frame.x+snapCorrection
            val cardWidth=frame.width.roundToInt()
            val cardHeight=frame.height.roundToInt()
            val cardX=if(edgeRight) (displayX+frame.width-cardWidth).roundToInt() else displayX.roundToInt()
            val cardShape=RoundedCornerShape(CornerSize(frame.corner))
            val settledWide=wide && progress>=1f
            var avatarRowY by remember { mutableFloatStateOf(0f) }
            // 动画途中按钮不可点，但不变灰，否则展开收起时会闪一下。
            val buttonColors=if(settledWide) ButtonDefaults.textButtonColors()
                else ButtonDefaults.textButtonColors(disabledContentColor=MaterialTheme.colorScheme.primary)
            val saySomething:()->Unit={
                scope.launch {
                    line=controller.companion(quiet=quiet,automatic=false)
                    if(line!=null) lineMood=AssistantPersona.Mood.Encourage
                }
            }
            val interaction=remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val pressScale by animateFloatAsState(
                targetValue=if(pressed && !settledWide) 0.96f else 1f,
                animationSpec=if(options.reduceMotion) snap() else tween(90),
                label="pomodoro-press",
            )
            BackHandler(enabled=focused && !panel && wide) { PomodoroUi.expanded=false }
            fun perform(block:suspend ()->Unit) {
                if(!wide || actionBusy) return
                scope.launch {
                    actionBusy=true;actionError=null
                    try { block() } catch(e:Exception) {
                        if(e is kotlinx.coroutines.CancellationException) throw e
                        actionError=e.message ?: "操作失败，请重试"
                    } finally { actionBusy=false }
                }
            }
            Box(Modifier.offset { IntOffset(cardX,frame.y.roundToInt()) }
                .size(with(density){cardWidth.toDp()},with(density){cardHeight.toDp()})
                .graphicsLayer {
                    shape=cardShape
                    shadowElevation=frame.shadow
                    clip=true
                    scaleX=pressScale
                    scaleY=pressScale
                }
                .background(MaterialTheme.colorScheme.surface,cardShape)
                .pointerInput(widthPx,heightPx) {
                    detectDragGestures(onDragStart={
                        val correction=pendingSnap ?: if(snapActive) snapAnim.value else 0f
                        if(pendingSnap!=null || snapActive) {
                            if(correction!=0f) dragX=correction
                            pendingSnap=null;snapActive=false;snapTrigger++
                        }
                        PomodoroUi.dragging=true
                    },onDragEnd={
                        val dropped=latestFrameAt(edgeRight,yFraction,dragX,dragY)
                        val nextEdge=dropped.x+dropped.width/2f>widthPx/2f
                        val nextFraction=(dropped.y/heightPx).coerceIn(0f,1f)
                        edgeRight=nextEdge;yFraction=nextFraction;dragX=0f;dragY=0f;PomodoroUi.dragging=false
                        if(!options.reduceMotion) {
                            val targetX=latestFrameAt(nextEdge,nextFraction,0f,0f).x
                            pendingSnap=dropped.x-targetX;snapTrigger++
                        }
                        scope.launch {
                            try { controller.updateOptions(controller.options.value.copy(edgeRight=edgeRight,edgeY=yFraction)) }
                            catch(e:Exception) {
                                if(e is kotlinx.coroutines.CancellationException) throw e
                                android.util.Log.w("Pomodoro","小窗位置保存失败",e);line="小窗位置保存失败，请重试"
                            }
                        }
                    },onDragCancel={
                        dragX=0f;dragY=0f;pendingSnap=null;snapActive=false;snapTrigger++;PomodoroUi.dragging=false
                    }) { change,delta ->
                        change.consume();dragX+=delta.x;dragY+=delta.y
                    }
                }
            ) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    Layout(
                        modifier=Modifier.fillMaxSize(),
                        content={
                            Column(
                                Modifier.onSizeChanged { PomodoroUi.bubbleHeight=it.height.toFloat() }
                                    .fillMaxWidth()
                                    .alpha(frame.contentAlpha)
                                    .then(if(!settledWide) Modifier.clearAndSetSemantics {} else Modifier)
                                    .padding(horizontal=12.dp,vertical=10.dp),
                                verticalArrangement=Arrangement.spacedBy(4.dp),
                            ) {
                                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    // 头像只画一个，由下面那张从小窗中间移到这里；这里只占位。
                                    Spacer(Modifier.size(38.dp).onPlaced { avatarRowY=it.positionInParent().y })
                                    Column(Modifier.weight(1f)) {
                                        Text("${current.phase.label()} · ${current.round}/${current.preset.rounds}",style=MaterialTheme.typography.labelMedium)
                                        Text(timerText(current.remaining(now)),style=MaterialTheme.typography.headlineSmall)
                                    }
                                    TextButton(colors=buttonColors,enabled=settledWide,onClick={ PomodoroUi.expanded=false },contentPadding=PaddingValues(horizontal=4.dp)) { Text("收起",style=MaterialTheme.typography.labelMedium) }
                                }
                                val detail=when(current.phase) {
                                    PomodoroPhase.Rest -> if(current.round==current.preset.rounds) "最后一次休息，随后结束" else if(current.remaining(now)<=3000) "马上开始 ${current.preset.focusMinutes} 分钟专注 · 还剩 ${current.preset.rounds-current.round} 轮" else "接下来专注 ${current.preset.focusMinutes} 分钟 · 还剩 ${current.preset.rounds-current.round} 轮"
                                    PomodoroPhase.Preparing -> "即将开始 ${current.preset.focusMinutes} 分钟专注"
                                    else -> current.label
                                }
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
                                    Text(detail,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                                    if(current.running) TextButton(colors=buttonColors,enabled=settledWide && !actionBusy,onClick={perform { controller.pause() }},contentPadding=PaddingValues(horizontal=8.dp)) { Text("暂停") }
                                    if(current.phase==PomodoroPhase.Paused) TextButton(colors=buttonColors,enabled=settledWide && !actionBusy,onClick={perform { controller.resume() }},contentPadding=PaddingValues(horizontal=8.dp)) { Text("继续") }
                                    if(current.phase==PomodoroPhase.Rest) TextButton(colors=buttonColors,enabled=settledWide && !actionBusy,onClick={perform { controller.skipRest() }},contentPadding=PaddingValues(horizontal=8.dp)) { Text("跳过休息") }
                                    TextButton(colors=buttonColors,enabled=settledWide,onClick={panel=true},contentPadding=PaddingValues(horizontal=8.dp)) { Text("设置") }
                                }
                                actionError?.let { Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall) }
                            }
                            Box(Modifier.size(40.dp)
                                .graphicsLayer { val scale=1f-.05f*progress;scaleX=scale;scaleY=scale }
                                .then(if(settledWide) Modifier.clearAndSetSemantics {} else Modifier),
                                contentAlignment=Alignment.Center) {
                                Image(painterResource(AssistantPersona.avatar(lineMood ?: current.mood())),null,Modifier.size(40.dp))
                            }
                            // 收起后透明的卡片按钮仍在原处，会吃掉点击；没完全展开前由最上面这层统一接收。
                            if(!settledWide) Box(Modifier.fillMaxSize()
                                .combinedClickable(
                                    interactionSource=interaction,indication=null,
                                    onClickLabel=if(wide) "收起番茄钟小窗" else "展开番茄钟小窗",
                                    onLongClickLabel=if(!wide) "让番茄酱说句话" else null,
                                    onLongClick=saySomething.takeIf { !wide },
                                    onClick={ PomodoroUi.expanded=!wide },
                                )
                                .semantics {
                                    if(!wide) contentDescription="${AssistantPersona.NAME}，${current.phase.label()}，${timerText(current.remaining(now))}，点按展开"
                                })
                        }
                    ) { measurables,constraints ->
                        val content=measurables[0].measure(Constraints(
                            minWidth=expandedWidth.roundToInt(),maxWidth=expandedWidth.roundToInt(),
                            minHeight=0,maxHeight=Constraints.Infinity,
                        ))
                        val avatar=measurables[1].measure(Constraints())
                        val touch=measurables.getOrNull(2)?.measure(constraints)
                        layout(constraints.maxWidth,constraints.maxHeight) {
                            content.place(0,0)
                            val fromX=(collapsedSize.width-avatar.width)/2f
                            val fromY=(collapsedSize.height-avatar.height)/2f
                            // 40 与 38 的头像对齐中心，各边差 1。
                            val toX=11.dp.toPx()
                            val toY=9.dp.toPx()+avatarRowY
                            avatar.place((fromX+(toX-fromX)*progress).roundToInt(),(fromY+(toY-fromY)*progress).roundToInt())
                            touch?.place(0,0)
                        }
                    }
                }
            }
            if(line!=null && !quiet) {
                // A single unobtrusive line; never overlaps the keyboard or timer controls.
                val moving=!options.reduceMotion && Build.VERSION.SDK_INT>=26 && android.animation.ValueAnimator.areAnimatorsEnabled()
                Surface(Modifier.align(Alignment.TopCenter).offset {
                    IntOffset(if(moving) ((1f-2f*scroll.value)*widthPx).roundToInt() else 0,0)
                }.statusBarsPadding().padding(top=52.dp,start=24.dp,end=24.dp),
                    shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.secondaryContainer) {
                    Text(line.orEmpty(),Modifier.padding(horizontal=14.dp,vertical=8.dp),style=MaterialTheme.typography.bodySmall)
                }
            }
        }
        val closePanel = { PomodoroUi.expanded=false;panel=false;panelOrigin=null }
        val origin = panelOrigin
        if (origin != null) {
            val motion = rememberOverlayMotionImpl(onClose = closePanel, predictive = OverlayMotion.enabledState,
                selfDrag = false, backEnabled = focused, origin = origin, takePending = false)
            Surface(Modifier.fillMaxSize().zIndex(1f).overlayMotion(motion, fade = false), color = MaterialTheme.colorScheme.background) {
                PomodoroPanel(controller, onClose = motion::requestClose, onHide = motion::requestClose)
            }
        } else {
            BackHandler(enabled=focused && panel, onBack=closePanel)
            AnimatedVisibility(visible=panel,modifier=Modifier.fillMaxSize().zIndex(1f),
                enter=slideInHorizontally(tween(if(options.reduceMotion) 0 else 280,easing=FastOutSlowInEasing)) { it },
                exit=slideOutHorizontally(tween(if(options.reduceMotion) 0 else 240,easing=FastOutSlowInEasing)) { it }) {
                PomodoroPanel(controller,onClose=closePanel,onHide=closePanel)
            }
        }
    }
}
