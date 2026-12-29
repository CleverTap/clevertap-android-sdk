package com.clevertap.android.sdk.inapp

import androidx.annotation.RestrictTo
import kotlin.math.roundToInt

/**
 * How a full-screen Advanced In-App Builder (AIB) in-app treats the system UI (status bar, navigation bar, display
 * cutout). The dashboard picks it per campaign with the `safeArea` key at the root of the in-app payload, as on iOS.
 *
 * Only a full-screen AIB in-app has a mode; see [CTInAppNotification.safeAreaMode].
 *
 * @property wireValue the payload value.
 * @property pageValue the value of the page's `--ct-safe-area-mode` CSS variable, the same number iOS publishes.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal enum class SafeAreaMode(val wireValue: String, val pageValue: Int) {
    /**
     * The in-app runs edge to edge and the SDK moves the creative's element layer (`#elementsContainer`) down just far
     * enough for its top element to clear the status bar and camera cutout, as on iOS. Android also moves it up clear
     * of a 3-button navigation bar, whose buttons take the taps; the gesture handle lets taps through, so it is not
     * avoided, like the iOS home indicator. The background stays edge to edge. The default, and the behaviour the iOS
     * SDK ships.
     */
    CONTENT("content", 0),

    /**
     * The in-app runs edge to edge and nothing in the creative is moved. The creative keeps its own content clear of
     * the system UI with the `--ct-safe-area-inset-*` CSS variables.
     */
    FULL("full", 1),

    /**
     * In portrait the in-app stays inside the safe area, letterboxed between the system bars, as before. In landscape
     * the system UI sits at the sides, so, as on iOS, it runs edge to edge and nothing is moved.
     */
    NONE("none", 2);

    /** True when the in-app draws behind the system UI in this orientation. */
    fun drawsEdgeToEdge(landscape: Boolean): Boolean = this != NONE || landscape

    companion object {
        /** Key at the root of the in-app payload that carries the mode, as on iOS. */
        const val PAYLOAD_KEY: String = "safeArea"

        /**
         * Key at the root of the in-app payload that the custom HTML editor sets to `custom-html`. Advanced Builder
         * in-apps send no format; iOS keeps custom-HTML-editor in-apps inside the safe area by this key, and so does
         * Android.
         */
        const val FORMAT_KEY: String = "format"

        /**
         * Maps the payload value to a mode. A missing or unknown value is [CONTENT], the default on both platforms, so
         * a campaign sent before the key existed behaves the way it does on iOS.
         *
         * Example: `"full"` → [FULL], `"FULL "` → [FULL], `""` → [CONTENT], `"edge"` → [CONTENT].
         */
        fun fromWireValue(value: String?): SafeAreaMode {
            val normalized = value?.trim()?.lowercase()
            return entries.firstOrNull { it.wireValue == normalized } ?: CONTENT
        }
    }
}

/**
 * What the page gets, in CSS pixels. The in-app WebView sets its initial scale to the screen density, so one CSS pixel
 * is one dp: a 63 px status bar on a 2.625x screen is 24 CSS px.
 *
 * @property top the safe-area insets: everything that covers the WebView (status bar, navigation bar or gesture handle,
 *   camera cutout), like the iOS `safeAreaInsets`. Published as `--ct-safe-area-inset-*`.
 * @property controlBottom the part of the bottom that takes taps (a 3-button navigation bar), which content mode moves
 *   the creative clear of; 0 with gesture navigation.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal data class SafeAreaInsetsCss(
    val top: Float,
    val right: Float,
    val bottom: Float,
    val left: Float,
    val controlBottom: Float,
    val viewWidth: Float,
    val viewHeight: Float,
) {
    companion object {
        /** Converts device-pixel insets and WebView size to CSS pixels. */
        @Suppress("LongParameterList") // the edges and the view size are all needed, in device pixels
        fun fromPixels(
            top: Int,
            right: Int,
            bottom: Int,
            left: Int,
            controlBottom: Int,
            viewWidth: Int,
            viewHeight: Int,
            density: Float,
        ): SafeAreaInsetsCss {
            val scale =
                if (density > 0f) {
                    density
                } else {
                    1f
                }
            return SafeAreaInsetsCss(
                top = top / scale,
                right = right / scale,
                bottom = bottom / scale,
                left = left / scale,
                controlBottom = controlBottom / scale,
                viewWidth = viewWidth / scale,
                viewHeight = viewHeight / scale,
            )
        }
    }
}

/**
 * Builds the script that publishes the safe-area insets to a full-screen AIB page and, in [SafeAreaMode.CONTENT], moves
 * the creative clear of the system UI. A port of the iOS SDK's `pushSafeAreaInsetsToWebView` (iOS PR #626), with the
 * same variables, stylesheet rule and checks.
 *
 * What the script does, as on iOS:
 * - Sets `--ct-safe-area-inset-top/-right/-bottom/-left` (whole CSS px), `--ct-safe-area-mode` (0 content, 1 full, 2
 *   none), `--ct-inapp-fullscreen` and the view size on the root element whenever the in-app is drawn edge to edge
 *   (every mode except [SafeAreaMode.NONE] in portrait, which gets no script), so a creative can use them.
 * - In [SafeAreaMode.CONTENT] only, measures the on-screen boxes of the direct children of `#elementsContainer`. When
 *   the topmost one reaches more than [INTRUSION_TOLERANCE_PX] under the top inset, the container is moved down just
 *   far enough to clear it, never more than the inset: `--ct-el-top` / `--ct-el-shift` are set and `data-ct-safe-area`
 *   on the root element turns on an `!important` stylesheet rule (the builder's own script keeps rewriting the
 *   container's inline size). A creative that already clears the status bar, or a card centred on the screen, is left
 *   exactly as drawn. The background layers are siblings of the container, so they stay edge to edge.
 * - An entry animation is followed to where it lands: the check runs again on every `animationend` and `transitionend`
 *   in the page (the exact signal for CSS motion), and every [RECHECK_DELAY_MS], up to [RECHECKS] times, while the
 *   layer still moves or a finite animation is still running (`document.getAnimations()`; an endless one is ignored).
 *   The sampling is the fallback for motion driven from script, which fires no event. While the layer is still off
 *   screen the shift is clamped to the inset, so it never asks for more.
 * - Waits until the document has been laid out at the WebView's size before deciding, retrying every
 *   [SETTLE_RETRY_DELAY_MS] up to [SETTLE_MAX_RETRIES] times, because insets change before the page is relaid out.
 * - Runs the check again on the page's resize event and when the container or its parent changes size.
 *
 * Where Android differs, and why:
 * - The bottom: the same check and move, against [SafeAreaInsetsCss.controlBottom], so a creative's buttons stay above
 *   a 3-button navigation bar. iOS has no such bar; with gesture navigation it is 0 and nothing moves, as on iOS.
 * - [SETTLE_TOLERANCE_PX] is 4 px, not 1: Chromium rounds its viewport to whole CSS px, so 1 px never passes.
 * - After the last settle retry the check runs anyway, so a page whose size never matches is still checked.
 *
 * The side insets are published but never move anything, as on iOS: narrowing the container makes the builder redraw
 * and mis-size its close button. Content mode keeps the WebView itself clear of a side 3-button navigation bar (see
 * `CTInAppHtmlCoverFragment`).
 *
 * Needs JavaScript enabled on the WebView, so only an in-app with `isJsEnabled` gets a mode. An AIB creative needs it
 * anyway to lay itself out.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal object InAppSafeAreaScript {

    /** id of the layer the AIB editor puts a creative's text, images and buttons in. */
    const val ELEMENTS_CONTAINER_ID: String = "elementsContainer"

    /** How far an element may reach into an inset and still count as clear of it, so rounding never moves content. */
    const val INTRUSION_TOLERANCE_PX: Int = 4

    const val SETTLE_RETRY_DELAY_MS: Int = 32

    /**
     * How far the document's size may differ from the WebView's and still count as laid out at it. Chromium rounds its
     * viewport to whole CSS pixels (a 1080 px WebView at 2.625x is 411.43 CSS px but lays out at 412), so an exact
     * match never comes; a rotation that has not been laid out yet differs by hundreds of pixels.
     */
    const val SETTLE_TOLERANCE_PX: Int = 4

    const val SETTLE_MAX_RETRIES: Int = 32

    /** Cadence of the re-check while the creative's layer is still moving, as on iOS. */
    const val RECHECK_DELAY_MS: Int = 250

    /** Most re-checks while the layer keeps moving (12 s at [RECHECK_DELAY_MS]), as on iOS. */
    const val RECHECKS: Int = 48

    /**
     * The script for [mode] and [insets]. Running it again with new values (an inset change, a foldable changing
     * screens) updates the variables and re-runs the check; the listeners are installed once per page.
     */
    fun build(mode: SafeAreaMode, insets: SafeAreaInsetsCss): String =
        """
        (function(){try{
        var s=document.documentElement.style;
        s.setProperty('--ct-safe-area-inset-top','${insets.top.roundToInt()}px');
        s.setProperty('--ct-safe-area-inset-right','${insets.right.roundToInt()}px');
        s.setProperty('--ct-safe-area-inset-bottom','${insets.bottom.roundToInt()}px');
        s.setProperty('--ct-safe-area-inset-left','${insets.left.roundToInt()}px');
        s.setProperty('--ct-control-inset-bottom','${insets.controlBottom.roundToInt()}px');
        s.setProperty('--ct-inapp-fullscreen','1');
        s.setProperty('--ct-safe-area-mode','${mode.pageValue}');
        s.setProperty('--ct-view-w','${insets.viewWidth.roundToInt()}');
        s.setProperty('--ct-view-h','${insets.viewHeight.roundToInt()}');
        """
            .trimIndent() + "\n" + applyScript + "\n}catch(e){}})()"

    /** Installs the stylesheet rule and the check (once per page) and runs the check. */
    private val applyScript: String =
        """
        window.__ctSafeAreaTries=0;window.__ctRecheck=0;window.__ctLastTop=undefined;window.__ctLastBottom=undefined;
        if(window.__ctSafeAreaTimer){clearTimeout(window.__ctSafeAreaTimer);window.__ctSafeAreaTimer=0;}
        if(!document.getElementById('ct-safe-area-style')){
        var y=document.createElement('style');y.id='ct-safe-area-style';
        y.textContent='html[data-ct-safe-area] #$ELEMENTS_CONTAINER_ID{position:absolute!important;'
        +'top:var(--ct-el-top,0px)!important;height:calc(100% - var(--ct-el-shift,0px))!important;}';
        (document.head||document.documentElement).appendChild(y);}
        if(!window.__ctApplySafeArea){
        window.__ctAnimRunning=function(){try{
        if(!document.getAnimations)return false;
        var a=document.getAnimations();
        for(var i=0;i<a.length;i++){
        if(a[i].playState!=='running')continue;
        var tm=null;try{tm=a[i].effect&&a[i].effect.getTiming();}catch(e){}
        if(tm&&tm.iterations===Infinity)continue;
        return true;}
        }catch(e){}return false;};
        window.__ctApplySafeArea=function(){
        if(window.__ctSafeAreaBusy)return;
        window.__ctSafeAreaBusy=1;try{
        var de=document.documentElement,v=getComputedStyle(de);
        var g=function(n){return parseFloat(v.getPropertyValue(n))||0;};
        var t=g('--ct-safe-area-inset-top'),b=g('--ct-control-inset-bottom');
        var ec=document.getElementById('$ELEMENTS_CONTAINER_ID');
        if(!((t>0||b>0)&&ec&&g('--ct-inapp-fullscreen')===1&&g('--ct-safe-area-mode')===0)){
        de.removeAttribute('data-ct-safe-area');return;}
        var vw=g('--ct-view-w'),vh=g('--ct-view-h'),n=window.__ctSafeAreaTries||0;
        if(vw>0&&vh>0&&n<$SETTLE_MAX_RETRIES&&
        (Math.abs(de.clientWidth-vw)>$SETTLE_TOLERANCE_PX||Math.abs(de.clientHeight-vh)>$SETTLE_TOLERANCE_PX)){
        window.__ctSafeAreaTries=n+1;
        if(window.__ctSafeAreaTimer)clearTimeout(window.__ctSafeAreaTimer);
        window.__ctSafeAreaTimer=setTimeout(function(){window.__ctSafeAreaTimer=0;window.__ctApplySafeArea();},$SETTLE_RETRY_DELAY_MS);
        return;}
        window.__ctSafeAreaTries=0;
        de.removeAttribute('data-ct-safe-area');
        void ec.offsetHeight;
        var h=de.clientHeight,mt=1e9,mb=-1e9;
        for(var i=0;i<ec.children.length;i++){
        var kr=ec.children[i].getBoundingClientRect();
        if(kr.width<1||kr.height<1)continue;
        if(kr.top<mt)mt=kr.top;
        if(kr.bottom>mb)mb=kr.bottom;}
        var lt=window.__ctLastTop,lb=window.__ctLastBottom;window.__ctLastTop=mt;window.__ctLastBottom=mb;
        var st=0,sb=0;
        if(t>0&&mt<t-$INTRUSION_TOLERANCE_PX)st=Math.min(t,Math.max(0,Math.round(t-mt)));
        if(b>0&&mb>h-b+$INTRUSION_TOLERANCE_PX)sb=Math.min(b,Math.max(0,Math.round(mb-(h-b))));
        if(st>0||sb>0){
        de.style.setProperty('--ct-el-top',(ec.offsetTop+st)+'px');
        de.style.setProperty('--ct-el-shift',(st+sb)+'px');
        de.setAttribute('data-ct-safe-area','');}
        if(lt===undefined||Math.abs(mt-lt)>1||Math.abs(mb-lb)>1||window.__ctAnimRunning()){
        if((window.__ctRecheck||0)<$RECHECKS){
        window.__ctRecheck=(window.__ctRecheck||0)+1;
        if(window.__ctRecheckTimer)clearTimeout(window.__ctRecheckTimer);
        window.__ctRecheckTimer=setTimeout(window.__ctApplySafeArea,$RECHECK_DELAY_MS);}}
        }catch(e){}finally{window.__ctSafeAreaBusy=0;}};
        window.addEventListener('resize',window.__ctApplySafeArea);
        window.addEventListener('animationend',window.__ctApplySafeArea,true);
        window.addEventListener('transitionend',window.__ctApplySafeArea,true);}
        if(!window.__ctSafeAreaObs&&window.ResizeObserver){
        var oe=document.getElementById('$ELEMENTS_CONTAINER_ID');
        if(oe){window.__ctSafeAreaObs=new ResizeObserver(function(){
        if(!window.__ctSafeAreaBusy)window.__ctApplySafeArea();});
        window.__ctSafeAreaObs.observe(oe);
        if(oe.parentElement)window.__ctSafeAreaObs.observe(oe.parentElement);}}
        window.__ctApplySafeArea();
        """
            .trimIndent()
}
