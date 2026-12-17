package dev.svmarvinthepa.statsviewer.modules.wrapped;

import dev.svmarvinthepa.statsviewer.modules.wrapped.Slide.Row;

import java.util.List;
import java.util.Map;

/**
 * Renders slides as one self-contained web page: no external files, fonts or scripts, so the
 * page can be saved, mailed or hosted anywhere. Every slide fills the screen; scrolling,
 * swiping or the arrow keys move to the next one, and the numbers count up when a slide appears.
 * <p>
 * All values are escaped. No Bukkit dependency.
 */
public final class HtmlRenderer {

    /** Background (two colours) and text colour per theme. */
    private static final Map<String, String[]> THEMES = Map.ofEntries(
            Map.entry("intro", new String[]{"#6d28d9", "#1e3a8a", "#ffffff"}),
            Map.entry("time", new String[]{"#c2410c", "#9d174d", "#ffffff"}),
            Map.entry("travel", new String[]{"#0e7490", "#1e40af", "#ffffff"}),
            Map.entry("combat", new String[]{"#b91c1c", "#7f1d1d", "#ffffff"}),
            Map.entry("pvp", new String[]{"#991b1b", "#111827", "#ffffff"}),
            Map.entry("death", new String[]{"#374151", "#0b0f19", "#ffffff"}),
            Map.entry("mining", new String[]{"#475569", "#0f172a", "#ffffff"}),
            Map.entry("farming", new String[]{"#4d7c0f", "#14532d", "#ffffff"}),
            Map.entry("wood", new String[]{"#92400e", "#451a03", "#ffffff"}),
            Map.entry("fishing", new String[]{"#0369a1", "#1e3a8a", "#ffffff"}),
            Map.entry("enchant", new String[]{"#7e22ce", "#3b0764", "#ffffff"}),
            Map.entry("brew", new String[]{"#be185d", "#581c87", "#ffffff"}),
            Map.entry("cook", new String[]{"#b45309", "#7c2d12", "#ffffff"}),
            Map.entry("trade", new String[]{"#047857", "#064e3b", "#ffffff"}),
            Map.entry("client", new String[]{"#4338ca", "#1e1b4b", "#ffffff"}),
            Map.entry("plugin", new String[]{"#0d9488", "#312e81", "#ffffff"}),
            Map.entry("persona", new String[]{"#fde047", "#f97316", "#1c1203"}),
            Map.entry("outro", new String[]{"#0f766e", "#134e4a", "#ffffff"})
    );

    private static final String[] FALLBACK = {"#334155", "#0f172a", "#ffffff"};

    private HtmlRenderer() {}

    public static String render(String pageTitle, List<Slide> slides, Lang lang) {
        StringBuilder body = new StringBuilder();
        StringBuilder dots = new StringBuilder();

        int index = 0;
        for (Slide slide : slides) {
            String[] colours = THEMES.getOrDefault(slide.theme(), FALLBACK);

            body.append("<section class=\"slide\" id=\"s").append(index)
                .append("\" style=\"--c1:").append(colours[0])
                .append(";--c2:").append(colours[1])
                .append(";--fg:").append(colours[2]).append("\">\n")
                .append("<div class=\"inner\">\n");

            body.append("<div class=\"kicker\" style=\"--i:0\"><span class=\"icon\">")
                .append(esc(slide.icon())).append("</span>").append(esc(slide.kicker())).append("</div>\n");

            body.append("<div class=\"big").append(slide.bigNumber() == null && slide.big().length() > 8 ? " long" : "")
                .append("\" style=\"--i:1\"");
            if (slide.bigNumber() != null) {
                body.append(" data-count=\"").append(slide.bigNumber()).append("\" data-suffix=\"")
                    .append(esc(slide.bigSuffix())).append('"');
            }
            body.append('>').append(esc(slide.big())).append("</div>\n");

            if (slide.caption() != null && !slide.caption().isBlank()) {
                body.append("<div class=\"caption\" style=\"--i:2\">").append(esc(slide.caption())).append("</div>\n");
            }

            if (!slide.rows().isEmpty()) {
                body.append("<ul class=\"rows\">\n");
                int r = 0;
                for (Row row : slide.rows()) {
                    body.append("<li style=\"--i:").append(3 + r++).append('"');
                    if (row.share() >= 0) {
                        body.append(" class=\"has-bar\" data-share=\"")
                            .append(Math.round(Math.max(0.04, Math.min(1.0, row.share())) * 100)).append('"');
                    }
                    body.append("><span class=\"label\">").append(esc(row.label()))
                        .append("</span><span class=\"value\">").append(esc(row.value())).append("</span></li>\n");
                }
                body.append("</ul>\n");
            }

            if (index == 0) {
                body.append("<div class=\"hint\" style=\"--i:4\">").append(esc(lang.get("web.hint"))).append(" ↓</div>\n");
            }
            body.append("</div>\n</section>\n");

            dots.append("<a href=\"#s").append(index).append("\" aria-label=\"Slide ")
                .append(index + 1).append("\"></a>");
            index++;
        }

        return TEMPLATE
                .replace("{{LANG}}", esc(lang.code()))
                .replace("{{SEP}}", lang.get("fmt.thousands"))
                .replace("{{TITLE}}", esc(pageTitle))
                .replace("{{BODY}}", body)
                .replace("{{DOTS}}", dots);
    }

    static String esc(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static final String TEMPLATE = """
<!DOCTYPE html>
<html lang="{{LANG}}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex, nofollow">
<meta name="color-scheme" content="dark">
<title>{{TITLE}}</title>
<style>
:root { color-scheme: dark; }
* { box-sizing: border-box; margin: 0; padding: 0; }
html, body { height: 100%; background: #0b0f19; }
body { font-family: system-ui, -apple-system, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
       -webkit-font-smoothing: antialiased; }
.story { height: 100vh; height: 100dvh; overflow-y: scroll; scroll-snap-type: y mandatory;
         scroll-behavior: smooth; scrollbar-width: none; }
.story::-webkit-scrollbar { display: none; }
.slide { position: relative; min-height: 100vh; min-height: 100dvh; scroll-snap-align: start;
         display: flex; align-items: center; justify-content: center; overflow: hidden;
         padding: 56px 24px; color: var(--fg);
         background: linear-gradient(155deg, var(--c1), var(--c2)); }
.slide::before, .slide::after { content: ""; position: absolute; border-radius: 50%; filter: blur(70px);
         opacity: .35; background: var(--fg); pointer-events: none; }
.slide::before { width: 46vmax; height: 46vmax; top: -18vmax; right: -14vmax; opacity: .18; }
.slide::after { width: 36vmax; height: 36vmax; bottom: -16vmax; left: -12vmax; opacity: .12; }
.inner { position: relative; z-index: 1; width: min(100%, 640px); text-align: left; }
.inner > *, .rows li { opacity: 0; transform: translateY(22px);
         transition: opacity .6s ease, transform .6s cubic-bezier(.2,.7,.2,1);
         transition-delay: calc(var(--i, 0) * 90ms); }
.slide.in .inner > *, .slide.in .rows li { opacity: 1; transform: none; }
.rows { list-style: none; }
.kicker { font-size: clamp(14px, 2.4vw, 18px); font-weight: 700; letter-spacing: .14em;
          text-transform: uppercase; opacity: .85; display: flex; align-items: center; gap: 10px; }
.slide.in .kicker { opacity: .85; }
.icon { font-size: 1.5em; letter-spacing: 0; }
.big { font-size: clamp(52px, 15vw, 132px); font-weight: 900; line-height: 1.02; letter-spacing: -.03em;
       margin: 14px 0 6px; overflow-wrap: anywhere; font-variant-numeric: tabular-nums; }
.big.long { font-size: clamp(34px, 10.5vw, 84px); overflow-wrap: normal; word-break: normal; hyphens: auto; }
.caption { font-size: clamp(18px, 3.2vw, 26px); font-weight: 600; opacity: .92; margin-bottom: 28px; }
.rows li { position: relative; display: flex; justify-content: space-between; gap: 18px;
           padding: 13px 16px; margin-bottom: 10px; border-radius: 14px; overflow: hidden;
           background: rgba(255,255,255,.14); backdrop-filter: blur(6px); -webkit-backdrop-filter: blur(6px);
           font-size: clamp(15px, 2.6vw, 19px); }
.rows li::before { content: ""; position: absolute; inset: 0 auto 0 0; width: 0; background: rgba(255,255,255,.2);
           transition: width 1s cubic-bezier(.2,.7,.2,1) .35s; }
.slide.in .rows li.has-bar::before { width: calc(var(--share, 0) * 1%); }
.label, .value { position: relative; }
.label { opacity: .9; }
.value { font-weight: 800; text-align: right; }
.hint { margin-top: 30px; font-size: 14px; opacity: .7; }
.slide:last-child .hint { display: none; }
.dots { position: fixed; right: 14px; top: 50%; transform: translateY(-50%); z-index: 5;
        display: flex; flex-direction: column; gap: 9px; }
.dots a { width: 8px; height: 8px; border-radius: 50%; background: rgba(255,255,255,.35); transition: .25s; }
.dots a.on { background: #fff; transform: scale(1.5); }
.bar { position: fixed; left: 0; top: 0; height: 4px; width: 0; z-index: 6; background: #fff; transition: width .25s; }
.brand { position: fixed; left: 16px; bottom: 12px; z-index: 5; font-size: 12px; color: #fff; opacity: .55; }
@media (max-width: 600px) { .dots { right: 8px; } .dots a { width: 6px; height: 6px; } }
@media (prefers-reduced-motion: reduce) {
  .story { scroll-behavior: auto; }
  .inner > *, .rows li { opacity: 1; transform: none; transition: none; }
  .rows li::before { transition: none; }
}
</style>
</head>
<body>
<div class="bar" id="bar"></div>
<main class="story" id="story">
{{BODY}}</main>
<nav class="dots" id="dots">{{DOTS}}</nav>
<div class="brand">StatsViewer Wrapped</div>
<script>
(function () {
  var story = document.getElementById('story');
  var slides = Array.prototype.slice.call(document.querySelectorAll('.slide'));
  var dots = Array.prototype.slice.call(document.querySelectorAll('#dots a'));
  var bar = document.getElementById('bar');
  var reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  function format(n) { return String(Math.round(n)).replace(/\\B(?=(\\d{3})+(?!\\d))/g, '{{SEP}}'); }

  function count(el) {
    var target = parseInt(el.getAttribute('data-count'), 10);
    var suffix = el.getAttribute('data-suffix') || '';
    if (isNaN(target) || reduced || target < 2) return;
    var start = null, duration = Math.min(1600, 600 + String(target).length * 160);
    function step(t) {
      if (start === null) start = t;
      var p = Math.min(1, (t - start) / duration);
      el.textContent = format(target * (1 - Math.pow(1 - p, 3))) + suffix;
      if (p < 1) requestAnimationFrame(step); else el.textContent = format(target) + suffix;
    }
    requestAnimationFrame(step);
  }

  slides.forEach(function (s) {
    Array.prototype.forEach.call(s.querySelectorAll('li[data-share]'), function (li) {
      li.style.setProperty('--share', li.getAttribute('data-share'));
    });
  });

  var seen = {};
  var io = new IntersectionObserver(function (entries) {
    entries.forEach(function (e) {
      if (!e.isIntersecting) return;
      var i = slides.indexOf(e.target);
      e.target.classList.add('in');
      dots.forEach(function (d, k) { d.classList.toggle('on', k === i); });
      bar.style.width = ((i + 1) / slides.length * 100) + '%';
      if (!seen[i]) {
        seen[i] = true;
        Array.prototype.forEach.call(e.target.querySelectorAll('[data-count]'), count);
      }
    });
  }, { root: story, threshold: 0.55 });
  slides.forEach(function (s) { io.observe(s); });

  function current() {
    var y = story.scrollTop + story.clientHeight / 2, best = 0;
    slides.forEach(function (s, i) { if (s.offsetTop <= y) best = i; });
    return best;
  }
  function go(i) {
    i = Math.max(0, Math.min(slides.length - 1, i));
    slides[i].scrollIntoView({ behavior: reduced ? 'auto' : 'smooth' });
  }
  document.addEventListener('keydown', function (e) {
    if (e.key === 'ArrowDown' || e.key === 'PageDown' || e.key === ' ' || e.key === 'ArrowRight') { e.preventDefault(); go(current() + 1); }
    else if (e.key === 'ArrowUp' || e.key === 'PageUp' || e.key === 'ArrowLeft') { e.preventDefault(); go(current() - 1); }
    else if (e.key === 'Home') { e.preventDefault(); go(0); }
    else if (e.key === 'End') { e.preventDefault(); go(slides.length - 1); }
  });
})();
</script>
</body>
</html>
""";
}
