package com.airmesh.tools

/**
 * What services answered once, kept for the tests and for the rehearsal on phones: see [Rehearsal].
 * The names of people and papers in it are made up, what it looks like is not.
 */
object Answers {
    /** The places that are called Elati, from the service that knows where places are. */
    val elati = """{"results":[
    {"id":1,"name":"Ελάτη","latitude":39.5,"longitude":21.5333,"elevation":905.0,"country_code":"GR","country":"Ελλάδα","admin1":"Θεσσαλία","admin2":"Π.Ε. Τρικάλων","admin3":"Δήμος Πύλης"},
    {"id":2,"name":"Ελάτη","latitude":40.05,"longitude":21.8,"elevation":720.0,"country":"Ελλάδα","admin1":"Δυτική Μακεδονία","admin2":"Π.Ε. Κοζάνης"},
    {"id":3,"name":"Ελάτη","latitude":37.8,"longitude":20.75,"elevation":20.0,"country":"Ελλάδα","admin1":"Ιόνια Νησιά","admin2":"Π.Ε. Ζακύνθου"}
],"generationtime_ms":0.7}"""

    /** The places that are called Athens: one that everybody means, and towns that were named after it. */
    val athens = """{"results":[
    {"id":264371,"name":"Athens","latitude":37.98376,"longitude":23.72784,"elevation":42.0,"feature_code":"PPLC","country_code":"GR","timezone":"Europe/Athens","population":664046,"country":"Greece","admin1":"Attica","admin2":"Nomarchía Athínas"},
    {"id":4180386,"name":"Athens","latitude":33.96095,"longitude":-83.37794,"elevation":217.0,"feature_code":"PPLA2","country_code":"US","timezone":"America/New_York","population":116714,"country":"United States","admin1":"Georgia","admin2":"Clarke County"},
    {"id":4505542,"name":"Athens","latitude":39.32924,"longitude":-82.10126,"elevation":219.0,"feature_code":"PPLA2","country_code":"US","timezone":"America/New_York","population":23832,"country":"United States","admin1":"Ohio","admin2":"Athens","admin3":"Athens Township"},
    {"id":4830668,"name":"Athens","latitude":34.80243,"longitude":-86.97219,"elevation":219.0,"feature_code":"PPLA2","country_code":"US","timezone":"America/Chicago","population":25616,"country":"United States","admin1":"Alabama","admin2":"Limestone County"}
],"generationtime_ms":0.9}"""

    /** The weather of one of them. */
    val forecast = """{"latitude":39.5,"longitude":21.5,"timezone":"Europe/Athens","elevation":905.0,
    "current":{"time":"2026-12-29T09:15","interval":900,"temperature_2m":2.6,"apparent_temperature":-0.8,"relative_humidity_2m":86,"precipitation":0.3,"weather_code":71,"wind_speed_10m":11.6},
    "daily":{"time":["2026-12-29","2026-12-30","2026-12-31"],"weather_code":[73,3,0],"temperature_2m_max":[4.6,6.2,8.9],"temperature_2m_min":[-1.4,-2.0,-3.5],
    "precipitation_sum":[4.25,0.0,0.0],"precipitation_probability_max":[90,35,null],"wind_speed_10m_max":[19.0,12.1,44.4]}}"""

    /** The news of a day, as Google News hands them out. */
    val news = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/"><channel>
    <generator>NFE/5.0</generator><title>Κυριότερες ειδήσεις - Google Ειδήσεις</title><link>https://news.google.com/?hl=el</link><language>el</language>
    <item><title>Χιόνια στα ορεινά &amp; κρύο σε όλη τη χώρα - Η Εφημερίδα</title><link>https://news.google.com/rss/articles/CBMiAAA?oc=5</link><guid isPermaLink="false">1</guid>
    <pubDate>Tue, 29 Dec 2026 06:40:00 GMT</pubDate><description>&lt;a href="https://news.google.com/rss/articles/CBMiAAA?oc=5" target="_blank"&gt;Χιόνια στα ορεινά&lt;/a&gt;&amp;nbsp;&amp;nbsp;&lt;font color="#6f6f6f"&gt;Η Εφημερίδα&lt;/font&gt;</description>
    <source url="https://www.example.gr">Η Εφημερίδα</source></item>
    <item><title><![CDATA[Τι αλλάζει στα διόδια από την 1η Ιανουαρίου - Το Κανάλι]]></title><link>https://news.google.com/rss/articles/CBMiBBB?oc=5</link>
    <pubDate>Mon, 28 Dec 2026 18:05:00 GMT</pubDate><source url="https://www.example.com">Το Κανάλι</source></item>
    <item><title></title><link>https://news.google.com/rss/articles/empty</link></item>
    </channel></rss>"""

    /** What a search engine found, with what it was paid to find on top. */
    val duck = """<html><body><div class="serp__results">
    <div class="result results_links results_links_deep result--ad"><h2 class="result__title">
      <a rel="nofollow" class="result__a" href="https://duckduckgo.com/y.js?ad_domain=shop.example&amp;ad_provider=x">Buy ferries now</a></h2>
      <a class="result__snippet" href="https://duckduckgo.com/y.js?x">An advertisement.</a></div>
    <div class="result results_links results_links_deep web-result "><div class="links_main links_deep result__body">
      <h2 class="result__title">
        <a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fwww.ferries.example%2Fpiraeus%2Dnaxos%3Fday%3Dtoday&amp;rut=abc">Piraeus &ndash; Naxos <b>ferry</b> timetable</a>
      </h2>
      <div class="result__extras"><a class="result__url" href="//duckduckgo.com/l/?uddg=x">www.ferries.example/piraeus-naxos</a></div>
      <a class="result__snippet" href="//duckduckgo.com/l/?uddg=x">The last <b>ferry</b> leaves Piraeus at 17:30 &amp; arrives at 22:45.</a>
    </div></div>
    <div class="result results_links results_links_deep web-result "><div class="links_main links_deep result__body">
      <h2 class="result__title"><a href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fnaxos.example%2Fhow&amp;rut=def" class="result__a" rel="nofollow">How to get to Naxos</a></h2>
    </div></div>
    <div class="result"><h2 class="result__title"><a class="result__a" href="//duckduckgo.com/l/?uddg=http%3A%2F%2Fold.example%2F">Not encrypted</a></h2></div>
    </div></body></html>"""

    /** The same from another search engine, which hands it out as news. */
    val bing = """<?xml version="1.0" encoding="utf-8" ?><rss version="2.0"><channel><title>Bing: x</title>
    <item><title>Ferry timetable</title><link>https://www.ferries.example/</link><description>All <strong>ferries</strong> of today.</description><pubDate>Tue, 29 Dec 2026 06:40:00 GMT</pubDate></item>
    </channel></rss>"""

    /** And from the encyclopedia, asked as a search engine. */
    val naxos = """{"batchcomplete":true,"query":{"search":[{"ns":0,"title":"Νάξος (πόλη)","pageid":7,"snippet":"Η <span class=\"searchmatch\">Νάξος</span> είναι η πρωτεύουσα του νησιού"}]}}"""

    /** Articles of the encyclopedia about a name. */
    val kapodistrias = """{"batchcomplete":true,"query":{"pages":[
    {"pageid":2,"ns":0,"title":"Κυβερνείο Καποδίστρια","index":2,"extract":"Το Κυβερνείο…"},
    {"pageid":1,"ns":0,"title":"Ιωάννης Καποδίστριας","index":1,"extract":"Ο Ιωάννης Καποδίστριας (1776–1831) ήταν Έλληνας διπλωμάτης και πολιτικός, πρώτος Κυβερνήτης της Ελλάδας.\n"},
    {"pageid":3,"ns":0,"title":"Καποδίστριας (σχέδιο)","index":3}]}}"""

    /** A page of a newspaper that says what it is about. */
    val page = """<!DOCTYPE html><html lang="el"><head><meta charset="utf-8"><title>Χιόνια στα ορεινά &ndash; Η Εφημερίδα</title>
    <script>var secret = "<p>not text</p>";</script><style>p { color: red }</style></head>
    <body><nav><ul><li><a href="/">Αρχική</a></li><li><a href="/sports">Αθλητικά</a></li></ul></nav>
    <!-- <p>a comment</p> -->
    <main><article><header><h1>Χιόνια στα ορεινά</h1></header>
    <p>Χιόνια έπεσαν από το πρωί στα ορεινά της <a href="/thessaly">Θεσσαλίας</a>, όπου το θερμόμετρο έδειξε &minus;3&deg;C. Οι δρόμοι προς τα χωριά της Πίνδου είναι ανοιχτοί
    μόνο με αλυσίδες, και η Τροχαία ζητά από τους οδηγούς να μη ξεκινούν χωρίς λόγο.</p>
    <ul><li>Ελάτη: 20 εκατοστά</li><li>Περτούλι: 35&nbsp;εκατοστά</li></ul>
    <p>Ο καιρός βελτιώνεται από την Πέμπτη, λέει η Μετεωρολογική Υπηρεσία, με ήλιο και παγετό τα πρωινά σε όλα τα ορεινά της χώρας. &#x1F328; &#169; &amp;amp;</p>
    <figure><img src="x.jpg"><figcaption>Φωτογραφία</figcaption></figure>
    </article></main>
    <aside>Διαβάστε επίσης</aside><footer>Όροι χρήσης</footer><script src="a.js"></script></body></html>"""

    /**
     * A page of the encyclopedia as it is sent to phones: with every language it is written in and a
     * table of numbers before its first sentence, and with whole lists kept inside its marks.
     */
    val article = """<!DOCTYPE html><html lang="en"><head><meta charset="UTF-8"><title>Olive oil - Wikipedia</title></head><body>
    <div class="vector-header-container"><a href="/wiki/Main_Page">Wikipedia</a> <a href="/wiki/Special:Search" title="Search Wikipedia [f]">Search</a></div>
    <main id="content" class="mw-body"><header class="mw-body-header"><h1 id="firstHeading" class="firstHeading"><span class="mw-page-title-main">Olive oil</span></h1>
    <div id="p-lang-btn"><ul><li><a href="//ar.wikipedia.org/wiki/x" lang="ar">العربية</a></li><li><a lang="bg">Български</a></li><li><a lang="ca">Català</a></li>
    <li><a lang="cs">Čeština</a></li><li><a lang="da">Dansk</a></li><li><a lang="de">Deutsch</a></li><li><a lang="el">Ελληνικά</a></li><li><a lang="es">Español</a></li>
    <li><a lang="fr">Français</a></li><li><a lang="ko">한국어</a></li><li><a lang="it">Italiano</a></li><li><a lang="he">עברית</a></li><li><a lang="nl">Nederlands</a></li>
    <li><a lang="ja">日本語</a></li><li><a lang="pl">Polski</a></li><li><a lang="pt">Português</a></li><li><a lang="ru">Русский</a></li><li><a lang="fi">Suomi</a></li>
    <li><a lang="sv">Svenska</a></li><li><a lang="tr">Türkçe</a></li><li><a lang="uk">Українська</a></li><li><a lang="zh">中文</a></li></ul></div></header>
    <div class="vector-page-toolbar"><ul><li>Article</li><li>Talk</li></ul><ul><li>Read</li><li>Edit</li><li>View history</li></ul></div>
    <div id="bodyContent"><div class="shortdescription nomobile" style="display:none">Liquid fat made from olives</div>
    <div role="note" class="hatnote navigation-not-searchable">For the character in the comics, see <a href="/wiki/Olive_Oyl">Olive Oyl</a>.</div>
    <table class="infobox"><tbody><tr><th colspan="2" class="infobox-above">Olive oil</th></tr>
    <tr><th>Fat composition</th><td><span typeof="mw:Transclusion" data-mw='{"parts":[{"template":{"target":{"wt":"Infobox oil"},"params":{"sat":{"wt":"[[Palmitic acid]]: 13.0%<br />[[Stearic acid]]: 1.5%"},"unsat":{"wt":"> 85%"}}}}]}'>Saturated fats 14%</span></td></tr>
    <tr><th>Food energy per 100 g</th><td>3,700 kJ (880 kcal)</td></tr><tr><th>Melting point</th><td>−6.0 °C (21.2 °F)</td></tr><tr><th>Boiling point</th><td>299 °C (570 °F)</td></tr>
    <tr><th>Specific gravity at 20 °C</th><td>0.911</td></tr><tr><th>Viscosity at 20 °C</th><td>84 cP</td></tr><tr><th>Refractive index</th><td>1.4677–1.4705 (virgin and refined)</td></tr>
    <tr><th>Smoke point</th><td>190–215 °C</td></tr></tbody></table>
    <p id="mwCg"><b>Olive oil</b> is a vegetable oil obtained by pressing whole olives, the fruit of <i>Olea europaea</i>, a traditional tree crop of the Mediterranean Basin, and extracting the oil.<sup class="reference"><a href="#cite_note-1">[1]</a></sup></p>
    <table class="wikitable"><tbody><tr><th>Largest producers</th><th>Tonnes</th></tr><tr><td>Spain</td><td>766,400</td></tr><tr><td>Italy</td><td>288,900</td></tr></tbody></table>
    <p>It is commonly used in cooking for frying foods, as a condiment, or as a salad dressing. It can also be found in some cosmetics, medicines, soaps, and fuels for traditional oil lamps.</p>
    <h2 id="History">History</h2><p>Olive oil has long been a common ingredient in Mediterranean cuisine.</p></div></main>
    <div id="footer-info">Text is available under a free licence.</div></body></html>"""

    /** A report on a page that does not say where its middle is, between everything else the paper has. */
    val report = """<html><head><title>Snow in the mountains | The Paper</title></head><body>
    <div class="top"><a href="/">Home</a> <a href="/weather">Weather</a> <a href="/sport">Sport</a> <a href="/login">Sign in</a></div>
    <div class="story"><h1>Snow in the mountains</h1><div class="by">By A. Writer, 29 December 2026</div>
    <p>Snow has been falling since the morning in the mountains of Thessaly, where it was three degrees below zero at noon. The roads to the villages are open only to cars with chains.</p>
    <p>The weather gets better from Thursday on, says the weather service, with sun during the day and frost in the mornings in all the mountains of the country.</p></div>
    <div class="more"><h3>Read on</h3><a href="/ploughs">Where the snow ploughs are</a></div></body></html>"""

    /** The first page of a newspaper: many things in a few words each, and at its end who writes it. */
    val front: String = "<html><head><title>The Paper</title></head><body><div class=\"top\"><a href=\"/\">Home</a> <a href=\"/sport\">Sport</a></div>" +
        (1..30).joinToString("") { "<div class=\"teaser\"><h2><a href=\"/news/$it\">What happened, number $it</a></h2><p>In a few words, number $it.</p></div>" } +
        "<div class=\"about\"><p>The Paper has been written every day since 1901 by people who live where it is read, and it belongs to nobody but those who read it.</p>" +
        "<p>Whoever wants to write to us finds us at the old harbour, in the house with the green door, every morning except on Sundays and after elections.</p></div></body></html>"

    /** Marks as people write them who do not follow the rules, and as programs write them that do. */
    val marks = """<html><body><table><tr><td><span typeof="mw:Transclusion" data-mw='{"parts":[{"wt":"> 85%<br />[[Fat]]"}]}' title="a > b">Fat</span> 13%</td></tr></table>
    <a href=/don't>go on</a> <img alt='5 > 3' src=x.png> <input value = "a>b" disabled><br clear="all">end</body></html>"""
}
