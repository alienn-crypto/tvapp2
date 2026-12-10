package com.streamtv.app

/** JavaScript the app injects into web pages. */
object Scripts {

    /** Hides ad slots, kills window.open pop-ups and removes invisible click-hijack overlays. */
    val CLEAN = """
(function(){
  if (window.__stvClean) return; window.__stvClean = 1;
  try { window.open = function(){ return null; }; } catch(e) {}
  var css = 'ins.adsbygoogle,[id^="google_ads"],[id^="div-gpt-ad"],[data-ad-slot],[data-ad-unit],' +
    '[class*="taboola"],[id*="taboola"],[class*="outbrain"],[id*="outbrain"],[class~="ad"],[class~="ads"],' +
    '[class*="ad-container"],[class*="ad-wrapper"],[class*="adsbox"],[class*="advert"],[id*="advert"],' +
    '[aria-label="Advertisement"],iframe[src*="doubleclick"],iframe[src*="googlesyndication"],' +
    'iframe[src*="adservice"]{display:none!important}';
  var s = document.createElement('style'); s.textContent = css;
  (document.head || document.documentElement).appendChild(s);
  function sweep(){
    if (!document.body) return;
    var W = innerWidth, H = innerHeight;
    var els = document.body.querySelectorAll('div,a,span');
    for (var i = 0; i < els.length; i++) {
      var e = els[i], st = getComputedStyle(e);
      if (st.position !== 'fixed' && st.position !== 'absolute') continue;
      if ((parseInt(st.zIndex) || 0) < 100) continue;
      var r = e.getBoundingClientRect();
      if (r.width * r.height < W * H * 0.5) continue;
      if (e.querySelector('video,iframe') || e.closest('[data-stv-t]')) continue;
      var invisible = parseFloat(st.opacity) < 0.1 ||
        (st.backgroundColor === 'rgba(0, 0, 0, 0)' && !(e.innerText || '').trim());
      if (invisible) e.remove();
    }
  }
  var t = null;
  function later(){ if (t) return; t = setTimeout(function(){ t = null; sweep(); }, 1500); }
  sweep();
  new MutationObserver(later).observe(document.documentElement, {childList: true, subtree: true});
})();
""".trimIndent()

    /** Makes the biggest video (or video iframe) fill the screen. Run again to undo. */
    val THEATER = """
(function(){
  var id = '__stv_theater', old = document.getElementById(id);
  if (old) {
    old.remove();
    document.querySelectorAll('[data-stv-t],[data-stv-a]').forEach(function(e){
      e.removeAttribute('data-stv-t'); e.removeAttribute('data-stv-a');
    });
    return 'off';
  }
  function area(e){ var r = e.getBoundingClientRect(); return r.width * r.height; }
  var c = [].slice.call(document.querySelectorAll('video,iframe')).filter(function(e){ return area(e) > 20000; });
  if (!c.length) return 'none';
  c.sort(function(a, b){ return area(b) - area(a); });
  var t = c[0];
  var v = c.filter(function(e){ return e.tagName === 'VIDEO'; })[0];
  if (v && area(v) > area(t) * 0.5) t = v;
  t.setAttribute('data-stv-t', '1');
  for (var p = t.parentElement; p && p !== document.documentElement; p = p.parentElement) p.setAttribute('data-stv-a', '1');
  var s = document.createElement('style'); s.id = id;
  s.textContent = '[data-stv-t]{position:fixed!important;top:0!important;left:0!important;width:100vw!important;' +
    'height:100vh!important;max-width:none!important;max-height:none!important;margin:0!important;border:0!important;' +
    'z-index:2147483647!important;background:#000!important;transform:none!important;object-fit:contain!important}' +
    '[data-stv-a]{transform:none!important;filter:none!important;contain:none!important;z-index:2147483647!important}' +
    'html,body{overflow:hidden!important}';
  document.head.appendChild(s);
  if (t.tagName === 'VIDEO') { t.controls = true; if (t.paused) t.play().catch(function(){}); }
  return 'on';
})()
""".trimIndent()

    private const val BIGGEST_VIDEO =
        "[].slice.call(document.querySelectorAll('video')).sort(function(a,b){" +
        "return b.clientWidth*b.clientHeight-a.clientWidth*a.clientHeight})[0]"

    val PLAY_PAUSE = "(function(){var v=$BIGGEST_VIDEO;if(!v)return;if(v.paused)v.play();else v.pause();})()"

    fun seek(seconds: Int) = "(function(){var v=$BIGGEST_VIDEO;if(v)v.currentTime+=$seconds;})()"

    const val PAUSE_ALL = "document.querySelectorAll('video,audio').forEach(function(m){m.pause()})"

    /** Scrolls whatever is scrollable under the pointer (falls back to the page). */
    const val SCROLL_AT = """function(x,y,dx,dy){var e=document.elementFromPoint(x,y);
while(e&&e!==document.body&&e!==document.documentElement){var s=getComputedStyle(e);
if((dy&&e.scrollHeight>e.clientHeight&&/(auto|scroll)/.test(s.overflowY))||
(dx&&e.scrollWidth>e.clientWidth&&/(auto|scroll)/.test(s.overflowX))){e.scrollBy(dx,dy);return;}
e=e.parentElement;}window.scrollBy(dx,dy);}"""
}
