package com.clevertap.android.sdk.inapp

import androidx.annotation.RestrictTo

/**
 * How a full-screen Advanced In-App Builder (AIB) in-app treats the system bars (status bar, navigation bar, display
 * cutout). The dashboard picks it per campaign with the `safeArea` key at the root of the in-app payload, as on iOS.
 *
 * Only a full-screen AIB in-app has a mode; see [CTInAppNotification.safeAreaMode].
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal enum class SafeAreaMode(val wireValue: String) {
    /**
     * The in-app runs edge to edge and the SDK moves the creative's element layer (`#elementsContainer`) clear of the
     * system UI, edge by edge, but only at an edge where one of its elements would otherwise be covered: the status bar
     * and camera cutout at the top, a 3-button navigation bar at the bottom or side. The gesture navigation handle lets
     * taps through, so it is not avoided, as on iOS. The background stays edge to edge. The default, and the behaviour
     * the iOS SDK ships.
     */
    CONTENT("content"),

    /**
     * The in-app runs edge to edge and nothing in the creative is moved. The creative keeps its own content clear of
     * the system UI with the `--ct-safe-area-inset-*` CSS variables.
     */
    FULL("full"),

    /** The in-app stays inside the safe area, letterboxed between the system bars, as before. */
    NONE("none");

    /** True when the in-app draws behind the system bars. */
    val drawsEdgeToEdge: Boolean
        get() = this != NONE

    companion object {
        /** Key at the root of the in-app payload that carries the mode, as on iOS. */
        const val PAYLOAD_KEY: String = "safeArea"

        /**
         * Maps the payload value to a mode. A missing or unknown value is [CONTENT], so a campaign sent before the key
         * existed behaves the way it does on iOS.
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
 * The insets a full-screen in-app keeps clear of, in CSS pixels. The in-app WebView sets its initial scale to the
 * screen density, so one CSS pixel is one dp: a 63 px status bar on a 2.625x screen is 24 CSS px.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal data class SafeAreaInsetsCss(
    val top: Float,
    val right: Float,
    val bottom: Float,
    val left: Float,
    val viewWidth: Float,
    val viewHeight: Float,
) {
    companion object {
        /** Converts device-pixel insets and WebView size to CSS pixels. */
        @Suppress("LongParameterList") // the four edges and the view size are all needed, in device pixels
        fun fromPixels(
            top: Int,
            right: Int,
            bottom: Int,
            left: Int,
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
                viewWidth = viewWidth / scale,
                viewHeight = viewHeight / scale,
            )
        }
    }
}

/**
 * Builds the script that publishes the safe-area insets to a full-screen AIB page and, in [SafeAreaMode.CONTENT], moves
 * the creative clear of the system UI. A port of the iOS SDK's `pushSafeAreaInsetsToWebView`, extended to the bottom
 * inset, which the fragment sets only for a 3-button navigation bar: its buttons take the taps, where the gesture
 * handle (like the iOS home indicator) lets them through and publishes 0.
 *
 * What the script does:
 * - Sets `--ct-safe-area-inset-top/-right/-bottom/-left` (CSS px) and `--ct-safe-area-mode` on the root element, in
 *   every mode, so a creative can use them itself.
 * - In [SafeAreaMode.CONTENT] only, and only for a creative whose own box (the container's parent, `#content`) reaches
 *   under an inset (a card centred on a transparent full-screen in-app is left exactly as drawn), checks the direct
 *   children of `#elementsContainer`, top and bottom separately. Only an edge where a child reaches more than
 *   [INTRUSION_TOLERANCE_PX] into the inset is moved, and only by as much as the creative's box reaches into it:
 *   `--ct-safe-area-shift-top/-bottom` are set to that overlap (0 for the other edge) and `data-ct-safe-area` on the
 *   root element turns on a stylesheet rule that starts `#elementsContainer` at the top inset and ends it at the bottom
 *   one. Boxes are measured where layout puts them (`offsetTop`/`offsetHeight`), ignoring transforms, so a creative's
 *   entrance animation (a card sliding in for 10 s) is judged by where it comes to rest, not where it is mid-slide. A
 *   creative whose only covered element is at the top is therefore moved exactly as on iOS, and its bottom stays where
 *   it was drawn. The background layers are siblings of the container, so they stay edge to edge. The rule is an
 *   `!important` stylesheet rule because the builder's own script keeps rewriting the container's inline size.
 * - Waits until the document has been laid out at the WebView's size before deciding, retrying every
 *   [SETTLE_RETRY_DELAY_MS] up to [SETTLE_MAX_RETRIES] times, because insets change on rotation before the page is
 *   relaid out. After the last retry it decides anyway, so a page whose size never matches is still checked.
 * - Runs the check again on the page's resize event and when the container or its parent changes size.
 *
 * The side insets are not handled here: narrowing the container in landscape made the iOS builder redraw against a box
 * that was still settling and collapse its close button. In content mode a side 3-button navigation bar is kept clear
 * by narrowing the WebView itself (see `CTInAppHtmlCoverFragment`), so the page publishes 0 for the sides; in full mode
 * it publishes them.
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

    /**
     * The script for [mode] and [insets]. Running it again with new values (rotation, a foldable changing screens)
     * updates the variables and re-runs the check; the listeners are installed once per page.
     */
    fun build(mode: SafeAreaMode, insets: SafeAreaInsetsCss): String =
        """
        (function(){try{
        var de=document.documentElement,s=de.style;
        s.setProperty('--ct-safe-area-inset-top','${insets.top}px');
        s.setProperty('--ct-safe-area-inset-right','${insets.right}px');
        s.setProperty('--ct-safe-area-inset-bottom','${insets.bottom}px');
        s.setProperty('--ct-safe-area-inset-left','${insets.left}px');
        s.setProperty('--ct-safe-area-mode','${mode.wireValue}');
        s.setProperty('--ct-view-w','${insets.viewWidth}');
        s.setProperty('--ct-view-h','${insets.viewHeight}');
        """
            .trimIndent() + "\n" + applyScript + "\n}catch(e){}})()"

    /**
     * Installs the stylesheet rule and the check (once per page) and runs the check. Expects `de` to be the root
     * element, as set by [build].
     */
    private val applyScript: String =
        """
        window.__ctSafeAreaTries=0;
        if(window.__ctSafeAreaTimer){clearTimeout(window.__ctSafeAreaTimer);window.__ctSafeAreaTimer=0;}
        if(!document.getElementById('ct-safe-area-style')){
        var y=document.createElement('style');y.id='ct-safe-area-style';
        y.textContent='html[data-ct-safe-area] #$ELEMENTS_CONTAINER_ID{position:absolute!important;'
        +'left:0!important;right:0!important;margin-left:auto!important;margin-right:auto!important;'
        +'top:var(--ct-safe-area-shift-top,0px)!important;'
        +'height:calc(100% - var(--ct-safe-area-shift-top,0px) - var(--ct-safe-area-shift-bottom,0px))!important;}';
        (document.head||de).appendChild(y);}
        if(!window.__ctApplySafeArea){
        window.__ctApplySafeArea=function(){
        if(window.__ctSafeAreaBusy)return;
        window.__ctSafeAreaBusy=1;try{
        var v=getComputedStyle(de);
        var g=function(n){return parseFloat(v.getPropertyValue(n))||0;};
        var t=g('--ct-safe-area-inset-top'),b=g('--ct-safe-area-inset-bottom');
        var mode=v.getPropertyValue('--ct-safe-area-mode').trim();
        var ec=document.getElementById('$ELEMENTS_CONTAINER_ID');
        if(!((t>0||b>0)&&ec&&mode==='content')){de.removeAttribute('data-ct-safe-area');return;}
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
        var box=function(e){
        if(typeof e.offsetTop!=='number'){var q=e.getBoundingClientRect();return [q.top,q.bottom,Math.min(q.width,q.height)];}
        var y=-(window.scrollY||0);for(var o=e;o;o=o.offsetParent)y+=o.offsetTop;
        return [y,y+e.offsetHeight,Math.min(e.offsetWidth,e.offsetHeight)];};
        var h=de.clientHeight,pr=box(ec.parentElement||de);
        var mt=1e9,mb=-1e9;
        for(var i=0;i<ec.children.length;i++){
        var r=box(ec.children[i]);
        if(r[2]<1)continue;
        if(r[0]<mt)mt=r[0];
        if(r[1]>mb)mb=r[1];}
        var ht=pr[0]<t-$INTRUSION_TOLERANCE_PX&&mt<t-$INTRUSION_TOLERANCE_PX;
        var hb=pr[1]>h-b+$INTRUSION_TOLERANCE_PX&&mb>h-b+$INTRUSION_TOLERANCE_PX;
        de.style.setProperty('--ct-safe-area-shift-top',ht?(t-pr[0])+'px':'0px');
        de.style.setProperty('--ct-safe-area-shift-bottom',hb?(b-(h-pr[1]))+'px':'0px');
        if(ht||hb){de.setAttribute('data-ct-safe-area','');}
        }catch(e){}finally{window.__ctSafeAreaBusy=0;}};
        window.addEventListener('resize',window.__ctApplySafeArea);}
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
