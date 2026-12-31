package com.airmesh.tools

/**
 * What the services answer that the tools of an agent ask about the world outside, as they answered one
 * morning at the end of December: rates, prices, the air, the sea, the earth, the map.
 */
object World {
    val rates = """<?xml version="1.0" encoding="UTF-8"?>
<gesmes:Envelope xmlns:gesmes="http://www.gesmes.org/xml/2002-08-01" xmlns="http://www.ecb.int/vocabulary/2002-08-01/eurofxref">
	<gesmes:subject>Reference rates</gesmes:subject>
	<gesmes:Sender>
		<gesmes:name>European Central Bank</gesmes:name>
	</gesmes:Sender>
	<Cube>
		<Cube time='2026-12-28'>
			<Cube currency='USD' rate='1.0444'/>
			<Cube currency='JPY' rate='163.20'/>
			<Cube currency='CZK' rate='25.185'/>
			<Cube currency='DKK' rate='7.4601'/>
			<Cube currency='GBP' rate='0.82900'/>
			<Cube currency='HUF' rate='410.35'/>
			<Cube currency='PLN' rate='4.2680'/>
			<Cube currency='RON' rate='4.9765'/>
			<Cube currency='SEK' rate='11.4590'/>
			<Cube currency='CHF' rate='0.9410'/>
			<Cube currency='NOK' rate='11.7950'/>
			<Cube currency='TRY' rate='36.7400'/>
			<Cube currency='AUD' rate='1.6772'/>
			<Cube currency='CAD' rate='1.5040'/>
			<Cube currency='CNY' rate='7.6230'/>
			<Cube currency='INR' rate='89.1500'/>
			<Cube currency='KRW' rate='1540.20'/>
		</Cube>
	</Cube>
</gesmes:Envelope>"""

    val bitcoin = """{"data":{"amount":"88012.345","base":"BTC","currency":"EUR"}}"""
    val bitcoinDay = """{"open":"86950.12","high":"89100","low":"86500.5","last":"88012.34","volume":"812.53","volume_30day":"25000.1"}"""
    val ether = """{"data":{"amount":"3300.455","base":"ETH","currency":"EUR"}}"""
    val doge = """{"data":{"amount":"0.31234","base":"DOGE","currency":"EUR"}}"""
    val etherDollars = """{"data":{"amount":"3447.02","base":"ETH","currency":"USD"}}"""

    val air = """{"latitude":38.0,"longitude":23.699997,"generationtime_ms":0.2,"utc_offset_seconds":7200,"timezone":"Europe/Athens","timezone_abbreviation":"EET","elevation":96.0,
"current_units":{"time":"iso8601","interval":"seconds","european_aqi":"EAQI","pm10":"μg/m³","pm2_5":"μg/m³","nitrogen_dioxide":"μg/m³","ozone":"μg/m³","sulphur_dioxide":"μg/m³","dust":"μg/m³","uv_index":""},
"current":{"time":"2026-12-29T09:00","interval":3600,"european_aqi":52,"pm10":31.4,"pm2_5":18.2,"nitrogen_dioxide":25.3,"ozone":48.0,"sulphur_dioxide":3.1,"dust":85.0,"uv_index":0.6},
"hourly_units":{"time":"iso8601","uv_index":""},
"hourly":{"time":["2026-12-29T00:00","2026-12-29T06:00","2026-12-29T12:00","2026-12-29T18:00"],"uv_index":[0.0,0.0,2.45,0.0]}}"""

    val sea = """{"latitude":38.041664,"longitude":24.041664,"generationtime_ms":0.1,"utc_offset_seconds":7200,"timezone":"Europe/Athens","timezone_abbreviation":"EET","elevation":0.0,
"current_units":{"time":"iso8601","interval":"seconds","wave_height":"m","wave_direction":"°","wave_period":"s","sea_surface_temperature":"°C"},
"current":{"time":"2026-12-29T09:00","interval":3600,"wave_height":0.82,"wave_direction":38,"wave_period":4.25,"sea_surface_temperature":16.8},
"daily_units":{"time":"iso8601","wave_height_max":"m","wave_direction_dominant":"°"},
"daily":{"time":["2026-12-29","2026-12-30","2026-12-31"],"wave_height_max":[1.24,0.58,2.1],"wave_direction_dominant":[40,25,10]}}"""

    val wind = """{"latitude":38.0,"longitude":24.0,"generationtime_ms":0.1,"utc_offset_seconds":7200,"timezone":"Europe/Athens","timezone_abbreviation":"EET","elevation":3.0,
"current_units":{"time":"iso8601","interval":"seconds","wind_speed_10m":"km/h","wind_direction_10m":"°","wind_gusts_10m":"km/h"},
"current":{"time":"2026-12-29T09:15","interval":900,"wind_speed_10m":32.4,"wind_direction_10m":41,"wind_gusts_10m":49.3},
"daily_units":{"time":"iso8601","wind_speed_10m_max":"km/h","wind_direction_10m_dominant":"°"},
"daily":{"time":["2026-12-29","2026-12-30","2026-12-31"],"wind_speed_10m_max":[41.0,22.3,58.9],"wind_direction_10m_dominant":[38,20,5]}}"""

    /** The weather over the middle of Athens, for a week. */
    val outside = """{"latitude":38.0,"longitude":23.75,"generationtime_ms":0.2,"utc_offset_seconds":7200,"timezone":"Europe/Athens","timezone_abbreviation":"EET","elevation":92.0,
"current_units":{"time":"iso8601","interval":"seconds","temperature_2m":"°C","apparent_temperature":"°C","relative_humidity_2m":"%","precipitation":"mm","weather_code":"wmo code","wind_speed_10m":"km/h"},
"current":{"time":"2026-12-29T09:15","interval":900,"temperature_2m":11.8,"apparent_temperature":9.6,"relative_humidity_2m":71,"precipitation":0.0,"weather_code":2,"wind_speed_10m":14.2},
"daily_units":{"time":"iso8601","weather_code":"wmo code","temperature_2m_max":"°C","temperature_2m_min":"°C","precipitation_sum":"mm","precipitation_probability_max":"%","wind_speed_10m_max":"km/h"},
"daily":{"time":["2026-12-29","2026-12-30","2026-12-31","2027-01-01","2027-01-02","2027-01-03","2027-01-04"],"weather_code":[61,3,0,1,80,3,0],
"temperature_2m_max":[13.9,14.5,15.8,16.1,13.2,12.0,13.4],"temperature_2m_min":[8.2,7.9,6.5,7.3,9.1,6.0,5.2],
"precipitation_sum":[3.4,0.0,0.0,0.0,6.2,0.2,0.0],"precipitation_probability_max":[80,20,5,0,85,40,10],"wind_speed_10m_max":[24.1,18.0,12.3,10.4,35.2,28.0,15.1]}}"""

    val quakes = """{"type":"FeatureCollection","metadata":{"count":3},"features":[
{"geometry":{"type":"Point","coordinates":[25.31,35.12,-10.0]},"type":"Feature","id":"20261229_0000081","properties":{"source_id":"1750001","source_catalog":"EMSC-RTS","lastupdate":"2026-12-29T07:01:12.0Z","time":"2026-12-29T06:50:22.1Z","flynn_region":"CRETE, GREECE","lat":35.12,"lon":25.31,"depth":10.0,"evtype":"ke","auth":"NOA","mag":3.4,"magtype":"ml","unid":"20261229_0000081"}},
{"geometry":{"type":"Point","coordinates":[22.05,38.31,-8.0]},"type":"Feature","id":"20261228_0000311","properties":{"source_id":"1749880","source_catalog":"EMSC-RTS","lastupdate":"2026-12-28T21:20:00.0Z","time":"2026-12-28T21:10:05.0Z","flynn_region":"GREECE","lat":38.31,"lon":22.05,"depth":8.0,"evtype":"ke","auth":"NOA","mag":2.6,"magtype":"ml","unid":"20261228_0000311"}},
{"geometry":{"type":"Point","coordinates":[27.2,36.9,-12.0]},"type":"Feature","id":"20261227_0000190","properties":{"source_id":"1749001","source_catalog":"EMSC-RTS","lastupdate":"2026-12-27T12:20:00.0Z","time":"2026-12-27T12:02:41.9Z","flynn_region":"DODECANESE IS.-TURKEY BORDER REG","lat":36.9,"lon":27.2,"depth":12.0,"evtype":"ke","auth":"KOERI","mag":4.1,"magtype":"mw","unid":"20261227_0000190"}}]}"""

    val litochoro = """{"results":[{"id":258656,"name":"Λιτόχωρο","latitude":40.10294,"longitude":22.50751,"elevation":293.0,"feature_code":"PPL","country_code":"GR","admin1_id":6697801,"timezone":"Europe/Athens","population":7011,"country_id":390903,"country":"Ελλάδα","admin1":"Κεντρική Μακεδονία","admin2":"Πιερία","admin3":"Δήμος Δίου-Ολύμπου"}],"generationtime_ms":0.5}"""
    val kalamata = """{"results":[{"id":261604,"name":"Καλαμάτα","latitude":37.03913,"longitude":22.11265,"elevation":21.0,"feature_code":"PPLA2","country_code":"GR","timezone":"Europe/Athens","population":54100,"country":"Ελλάδα","admin1":"Πελοπόννησος","admin2":"Μεσσηνία","admin3":"Δήμος Καλαμάτας"}],"generationtime_ms":0.5}"""
    val zermatt = """{"results":[{"id":2657928,"name":"Zermatt","latitude":46.02126,"longitude":7.74912,"elevation":1620.0,"feature_code":"PPL","country_code":"CH","timezone":"Europe/Zurich","population":5802,"country":"Switzerland","admin1":"Valais","admin2":"Visp District","admin3":"Zermatt"}],"generationtime_ms":0.5}"""

    val rafina = """{"results":[{"id":254352,"name":"Ραφήνα","latitude":38.01667,"longitude":24.0,"elevation":15.0,"feature_code":"PPL","country_code":"GR","timezone":"Europe/Athens","population":12168,"country":"Ελλάδα","admin1":"Αττική","admin2":"Ανατολική Αττική","admin3":"Δήμος Ραφήνας-Πικερμίου"}],"generationtime_ms":0.5}"""

    val walk = """{"code":"Ok","routes":[{"legs":[{"steps":[],"summary":"","weight":150000.5,"duration":153420.0,"distance":204880.2}],"weight_name":"duration","weight":150000.5,"duration":153420.0,"distance":204880.2}],"waypoints":[]}"""
    val route = """{"code":"Ok","routes":[{"legs":[{"steps":[],"summary":"","weight":8120.5,"duration":8095.3,"distance":211456.7}],"weight_name":"routability","weight":8120.5,"duration":8095.3,"distance":211456.7}],"waypoints":[{"hint":"x","distance":12.3,"name":"Σταδίου","location":[23.7301,37.9801]},{"hint":"y","distance":4.1,"name":"Μαιζώνος","location":[21.7302,38.2499]}]}"""
    val noRoute = """{"code":"NoRoute","message":"Impossible route between points"}"""

    /** From Athens to New York, as the service answered on 31 December 2026: the far end put on a road in Portugal, 5,535 kilometres from New York. */
    val overTheOcean = """{"code":"Ok","routes":[{"legs":[{"steps":[],"weight":162388.5,"summary":"","duration":162388.5,"distance":4276116.5}],"weight_name":"routability","weight":162388.5,"duration":162388.5,"distance":4276116.5}],"waypoints":[{"hint":"x","location":[23.729956,37.980007],"name":"Αριστείδου","distance":3.943244434},{"hint":"x","location":[-9.497727,38.78069],"name":"","distance":5535133.817}]}"""

    val pharmacies = """{"version":0.6,"generator":"Overpass API 0.7.62.1","osm3s":{"timestamp_osm_base":"2026-12-29T07:00:00Z","copyright":"The data included in this document is from www.openstreetmap.org. The data is made available under ODbL."},"elements":[
{"type":"node","id":1,"lat":37.9772,"lon":23.7361,"tags":{"amenity":"pharmacy","name":"Φαρμακείο Παπαδάκη","addr:street":"Βουλής","addr:housenumber":"12","opening_hours":"Mo-Fr 08:00-21:00"}},
{"type":"node","id":2,"lat":37.9741,"lon":23.7320,"tags":{"amenity":"pharmacy","name":"Φαρμακείο Συντάγματος","opening_hours":"24/7"}},
{"type":"way","id":3,"center":{"lat":37.9801,"lon":23.7402},"tags":{"amenity":"pharmacy","dispensing":"yes"}}]}"""
    val nothingAround = """{"version":0.6,"generator":"Overpass API 0.7.62.1","elements":[]}"""

    private val at = Regex("latitude=([0-9.-]+)&longitude=([0-9.-]+)")
    private val name = Regex("[?&]name=([^&]*)")

    /** An internet that knows what the tools ask about the world outside, and nothing else. */
    fun web(): ScriptedWeb = ScriptedWeb { address -> looked(address) }

    /** A Greek word in the Greek dictionary, written here in the older of the two ways in which such a site marks its headings. */
    val eudaimonia = """{"batchcomplete":true,"query":{"pages":[{"pageid":63487,"ns":0,"title":"ευδαιμονία","extract":"<h2><span id=\"Νέα_ελληνικά_(el)\">Νέα ελληνικά (el)</span></h2>\n<h3><span id=\"Ετυμολογία\">Ετυμολογία</span></h3>\n<dl><dd><b>ευδαιμονία</b> &lt; (<i>διαχρονικό δάνειο</i>) αρχαία ελληνική  εὐδαιμονία</dd></dl>\n<h3><span id=\"Προφορά\">Προφορά</span></h3>\n<p>ΔΦΑ : /e.vðe.moˈni.a/</p>\n<dl><dd>τυπογραφικός συλλαβισμός : ευ‐δαι‐μο‐νί‐α</dd></dl>\n<h3><span id=\"Ουσιαστικό\">Ουσιαστικό</span></h3>\n<p><b>ευδαιμονία</b> <i>θηλυκό</i>\n</p>\n<ol><li>η έντονη <a href=\"/wiki/ευτυχία\" title=\"ευτυχία\">ευτυχία</a></li>\n<li>η κατάσταση άνθισης, καλής τύχης, επιτυχημένης κοινωνικής κατάστασης</li></ol>\n<h4><span id=\"Δείτε_επίσης\">Δείτε επίσης</span></h4>\n<ul><li>ευδαιμονία  στη  Βικιπαίδεια</li></ul>\n<h4><span id=\"Μεταφράσεις\">Μεταφράσεις</span></h4>\n<h3><span id=\"Αναφορές\">Αναφορές</span></h3>"}]}}"""

    /** An English word in the Greek dictionary, which explains it in Greek: what was kept of its answer that morning, closed where the meanings end. */
    val serendipityInGreek = """{"batchcomplete":true,"query":{"pages":[{"pageid":459392,"ns":0,"title":"serendipity","extract":"<h2><span id=\"Αγγλικά_(en)\">Αγγλικά (en)</span></h2>\n<h3><span id=\"Ετυμολογία\">Ετυμολογία</span></h3>\n<dl><dd><b>serendipity</b> &lt; Serendip (<i>άλλη μορφή του</i> Serendib: Σερεντίπ, Κεϋλάνη, παλαιότερη ονομασία της Σρι Λάνκα) + -ity</dd>\n<dd>Ο όρος αποδόθηκε από τον Άγγλο συγγραφέα Οράτιο Ουόλπολ σε επιστολή του το 1754, βασισμένος στο περσικό παραμύθι «Οι τρεις πρίγκιπες της Σερεντίπ».</dd></dl>\n<h3><span id=\"Προφορά\">Προφορά</span></h3>\n<dl><dd>ΔΦΑ : /ˌsɛ.ɹən.ˈdɪp.ɪ.ti/</dd></dl>\n<h3><span id=\"Ουσιαστικό\">Ουσιαστικό</span></h3>\n<p><b>serendipity</b> (en)\n</p>\n<ol><li><a href=\"/wiki/σερεντίπιτι\" title=\"σερεντίπιτι\">σερεντίπιτι</a>, απρόσμενη τυχαία ανακάλυψη</li>\n<li>(<i>κυρίως στους επιστημονικούς τομείς</i>) τύχη, καλοτυχία, τυχαιότητα για αναπάντεχες ανακαλύψεις\n<dl><dd><i>The discovery of penicillin was a case of <b>serendipity</b>.</i></dd>\n<dd>Η ανακάλυψη της πενικιλίνης ήταν μια περίπτωση σερεντίπιτι.</dd></dl></li>\n<li>το ταλέντο, η φυσική ικανότητα κάποιου να κάνει τέτοιες ανακαλύψεις</li></ol>\n<h4><span id=\"Συγγενικά\">Συγγενικά</span></h4>\n<ul><li>serendipitous</li>\n<li>serendipitously</li></ul>\n<h3><span id=\"Αναφορές\">Αναφορές</span></h3>"}]}}"""

    /** The same word in the English dictionary, whose meanings come as pieces of a page. */
    val serendipity = """{"en":[{"partOfSpeech":"Noun","language":"English","definitions":[{"definition":"The <a rel=\"mw:WikiLink\" href=\"/wiki/phenomenon\" title=\"phenomenon\">phenomenon</a> of making an <a rel=\"mw:WikiLink\" href=\"/wiki/unplanned\" title=\"unplanned\">unplanned</a>, <a rel=\"mw:WikiLink\" href=\"/wiki/fortunate\" title=\"fortunate\">fortunate</a> <a rel=\"mw:WikiLink\" href=\"/wiki/discovery\" title=\"discovery\">discovery</a> through a <a rel=\"mw:WikiLink\" href=\"/wiki/combination\" title=\"combination\">combination</a> of <a rel=\"mw:WikiLink\" href=\"/wiki/unexpected\" title=\"unexpected\">unexpected</a> <a rel=\"mw:WikiLink\" href=\"/wiki/circumstance\" title=\"circumstance\">circumstances</a> and <a rel=\"mw:WikiLink\" href=\"/wiki/insightful\" title=\"insightful\">insightful</a> <a rel=\"mw:WikiLink\" href=\"/wiki/recognition\" title=\"recognition\">recognition</a>."},{"definition":"An unsought, unintended or unexpected, but fortunate, discovery or learning experience that occurs by accident."},{"definition":"The occurrence and development of events by chance in a happy or beneficial way."}]}]}"""

    /** What the Greek dictionary answers when it is asked to look for that word without its accent: the same page, as the first that it found. */
    val eudaimoniaSought = """{"batchcomplete":true,"query":{"pages":[{"pageid":63487,"ns":0,"title":"ευδαιμονία","extract":"<h2><span id=\"Νέα_ελληνικά_(el)\">Νέα ελληνικά (el)</span></h2>\n<h3><span id=\"Ετυμολογία\">Ετυμολογία</span></h3>\n<dl><dd><b>ευδαιμονία</b> &lt; (<i>διαχρονικό δάνειο</i>) αρχαία ελληνική  εὐδαιμονία</dd></dl>\n<h3><span id=\"Προφορά\">Προφορά</span></h3>\n<p>ΔΦΑ : /e.vðe.moˈni.a/</p>\n<dl><dd>τυπογραφικός συλλαβισμός : ευ‐δαι‐μο‐νί‐α</dd></dl>\n<h3><span id=\"Ουσιαστικό\">Ουσιαστικό</span></h3>\n<p><b>ευδαιμονία</b> <i>θηλυκό</i>\n</p>\n<ol><li>η έντονη <a href=\"/wiki/ευτυχία\" title=\"ευτυχία\">ευτυχία</a></li>\n<li>η κατάσταση άνθισης, καλής τύχης, επιτυχημένης κοινωνικής κατάστασης</li></ol>\n<h4><span id=\"Δείτε_επίσης\">Δείτε επίσης</span></h4>\n<ul><li>ευδαιμονία  στη  Βικιπαίδεια</li></ul>\n<h4><span id=\"Μεταφράσεις\">Μεταφράσεις</span></h4>\n<h3><span id=\"Αναφορές\">Αναφορές</span></h3>","index":1}]}}"""

    /** Two answers of the English dictionary that are written here in the shape of the real one above: a word of English, and one of Greek. */
    val petrichor = """{"en":[{"partOfSpeech":"Noun","language":"English","definitions":[{"definition":"The distinctive <a rel=\"mw:WikiLink\" href=\"/wiki/scent\" title=\"scent\">scent</a>, usually pleasant, that accompanies the first rain after a long dry spell."},{"definition":""}]}]}"""
    val filotimo = """{"el":[{"partOfSpeech":"Noun","language":"Greek","definitions":[{"definition":"sense of <a rel=\"mw:WikiLink\" href=\"/wiki/honour\" title=\"honour\">honour</a>, <a rel=\"mw:WikiLink\" href=\"/wiki/pride\" title=\"pride\">pride</a> in doing what is right"}]}]}"""

    /**
     * The page of a verb in the Greek dictionary, in the marks that it was sent with on 31 December 2026 and cut short:
     * an example below some of its meanings, lists of other things further down, and the same word in an older Greek.
     * From el.wiktionary.org, whose text is free under CC BY-SA.
     */
    val running = """{"batchcomplete":true,"query":{"pages":[{"pageid":3021,"ns":0,"title":"τρέχω","extract":"<h2 data-mw-anchor=\"Νέα_ελληνικά_(el)\" data-mw-fallback-anchor=\".CE.9D.CE.AD.CE.B1_.CE.B5.CE.BB.CE.BB.CE.B7.CE.BD.CE.B9.CE.BA.CE.AC_.28el.29\" data-mw-wikitext=\"\"><span title=\"Από το 1700 ως σήμερα\">Νέα ελληνικά</span> (<span title=\"Κατηγορία:νέα ελληνικά. Από το 1700 ως σήμερα\">el</span>)</h2>\n<h3 data-mw-anchor=\"Ετυμολογία\" data-mw-wikitext=\"\"><span title=\"Προέλευση και ιστορία της λέξης\"><span typeof=\"mw:File\"><span></span></span> Ετυμολογία </span></h3>\n<dl><dd><b>τρέχω</b> &lt; (κληρονομημένο) <span>αρχαία ελληνική</span>  τρέχω</dd></dl>\n<h3 data-mw-anchor=\"Προφορά\" data-mw-wikitext=\"\"><span typeof=\"mw:File\"><span></span></span> <span>Προφορά</span></h3>\n<dl><dd><span title=\"ΔΦΑ - Διεθνές Φωνητικό Αλφάβητο\">ΔΦΑ</span> : /<span>ˈtɾe.xo</span>/</dd>\n<dd><span title=\"ο χωρισμός γραπτής λέξης σε συλλαβές\"><i>τυπογραφικός συλλαβισμός</i></span> <i>:</i> τρέ‐χω</dd></dl>\n<h3 data-mw-anchor=\"Ρήμα\" data-mw-wikitext=\"\"><span id=\"elρήμα\"></span><span><span typeof=\"mw:File\"><span></span></span> Ρήμα</span></h3>\n<p><b>τρέχω</b>, <i><span title=\"παρατατικός\">πρτ</span>.</i>: <b>έτρεχα</b>, <i><span title=\"αόριστος\">αόρ</span>.</i>: <b>έτρεξα</b> (<i>χωρίς <span title=\"παθητική φωνή\">παθητική φωνή</span></i>)\n</p>\n<ol><li>χρησιμοποιώ τα πόδια μου για να κινηθώ γρήγορα</li>\n<li>συμμετέχω σε αγώνα δρόμου ή ταχύτητας</li>\n<li>ενεργώ με ταχύτητα για να αντιμετωπίσω κάτι επείγον, σπεύδω\n<dl><dd><i><b>τρέξε</b> να πάρεις τηλέφωνο το πρώτων βοηθειών!</i></dd></dl></li>\n<li>(<span title=\"μεταφορικά\"><i>μεταφορικά</i></span>) κινούμαι, μεταβάλλομαι με ταχύτητα\n<dl><dd><i>οι εξελίξεις <b>τρέχουν</b> και δυσκολεύομαι να τις παρακολουθήσω</i></dd></dl></li>\n<li>ρέω, κυλώ (για υγρά)</li>\n<li>(<i>πληροφορική</i>) για ένα πρόγραμμα που είναι ενεργό\n<dl><dd><i>όταν <b>τρέχει</b> το πρόγραμμα αυτό, ο υπολογιστής μου γίνεται πολύ αργός</i></dd></dl>\n<ul><li>(<i>μεταβατικό</i>) θέτω σε λειτουργία ή χρησιμοποιώ ένα πρόγραμμα\n<dl><dd><i>όταν <b>έτρεξα</b> την καινούρια έκδοση, είδα μεγάλη διαφορά</i></dd></dl></li></ul></li></ol>\n<h4 data-mw-anchor=\"Εκφράσεις\" data-mw-wikitext=\"\"><span title=\"Εκφράσεις που περιέχουν τη λέξη «τρέχω»\">Εκφράσεις</span></h4>\n<ul><li><b>τρέχω όλη μέρα</b> : έχω πολλές δουλειές να κάνω και είμαι σε διαρκή κίνηση όλη μέρα</li>\n<li><b>τρέχει η μύτη μου</b>: έχω συνάχι</li></ul>\n<h4 data-mw-anchor=\"Συγγενικά\" data-mw-wikitext=\"\"><span title=\"Λέξεις της ίδιας γλώσσας με ετυμολογική συγγένεια\">Συγγενικά</span></h4>\n\n<h4 data-mw-anchor=\"Σύνθετα\" data-mw-wikitext=\"\"><span title=\"Για τις σύνθετες λέξεις «τρέχω»\">Σύνθετα</span></h4>\n<ul><li>ανατρέχω</li>\n<li>διατρέχω</li></ul>\n<h4 data-mw-anchor=\"Κλίση\" data-mw-wikitext=\"\"><span title=\"Πίνακας κλίσης της λέξης\">Κλίση</span></h4>\n\n\n<h4 data-mw-anchor=\"Μεταφράσεις\" data-mw-wikitext=\"\"><span typeof=\"mw:File\"><span></span></span> <span>Μεταφράσεις</span></h4>\n\n<p><br/>\n</p>\n<hr/>\n\n<p><br/>\n</p>\n<h2 data-mw-anchor=\"Αρχαία_ελληνικά_(grc)\" data-mw-wikitext=\"\"><span title=\"Aπό τον Όμηρο ως την ελληνιστική κοινή\">Αρχαία ελληνικά</span> (<span>grc</span>)</h2>\n<h3 data-mw-anchor=\"Ρήμα_2\" data-mw-wikitext=\"\"><span id=\"grcρήμα\"></span><span><span typeof=\"mw:File\"><span></span></span> Ρήμα</span></h3>\n<p><b>τρέχω</b>\n</p>\n<ul><li>(<i>όπως και σήμερα</i>) τρέχω</li></ul>"}]}}"""

    /** A word that the Greek dictionary does not have. */
    val noSuchWord = """{"batchcomplete":true,"query":{"pages":[{"ns":0,"title":"qqqxyzzy","missing":true}]}}"""

    /**
     * The page that the Greek encyclopedia keeps for a day of the year. Its services refused the computer that was to
     * fetch a real one for this, so these two are written the way such pages are laid out: what happened under one
     * heading, a line for each year, with a dash or a hyphen after the year.
     */
    val december29 = """{"batchcomplete":true,"query":{"pages":[{"pageid":3121,"ns":0,"title":"29 Δεκεμβρίου","extract":"Η 29η Δεκεμβρίου είναι η 363η ημέρα του έτους κατά το Γρηγοριανό ημερολόγιο (364η σε δίσεκτα έτη). Υπολείπονται 2 ημέρες.\n\n\n== Γεγονότα ==\n1170 - Ο Αρχιεπίσκοπος του Καντέρμπερι Τόμας Μπέκετ δολοφονείται μέσα στον καθεδρικό ναό του.\n1845 - Το Τέξας γίνεται η 28η πολιτεία των ΗΠΑ.\n1890 - Σφαγή στο Γούντεντ Νι: ο αμερικανικός στρατός σκοτώνει περισσότερους από 150 Λακότα.\n1911 - Ο Σουν Γιατ-σεν εκλέγεται πρώτος πρόεδρος της Δημοκρατίας της Κίνας.\n1937 - Το Ιρλανδικό Ελεύθερο Κράτος μετονομάζεται σε Ιρλανδία, με νέο σύνταγμα.\n1949 - Στο Μπρίτζπορτ του Κονέκτικατ εκπέμπει ο πρώτος τηλεοπτικός σταθμός UHF με τακτικό πρόγραμμα.\n1989 - Ο Βάτσλαβ Χάβελ εκλέγεται πρόεδρος της Τσεχοσλοβακίας.\n1996 - Η κυβέρνηση της Γουατεμάλας και οι αντάρτες υπογράφουν ειρήνη, μετά από 36 χρόνια εμφυλίου.\n2006 - Το Ηνωμένο Βασίλειο εξοφλεί τα τελευταία δάνεια του Β΄ Παγκοσμίου Πολέμου.\n\n\n== Γεννήσεις ==\n1809 - Ουίλιαμ Γκλάντστοουν, Βρετανός πολιτικός\n1946 - Μάριαν Φέιθφουλ, Αγγλίδα τραγουδίστρια\n\n\n== Θάνατοι ==\n1926 - Ράινερ Μαρία Ρίλκε, Αυστριακός ποιητής\n\n\n== Αργίες και εορτές ==\n"}]}}"""
    val march25 = """{"batchcomplete":true,"query":{"pages":[{"pageid":2710,"ns":0,"title":"25 Μαρτίου","extract":"Η 25η Μαρτίου είναι η 84η ημέρα του έτους κατά το Γρηγοριανό ημερολόγιο (85η σε δίσεκτα έτη).\n\n\n== Γεγονότα ==\n421 – Ιδρύεται, κατά την παράδοση, η Βενετία.\n1821 – Ημέρα που γιορτάζεται ως έναρξη της Ελληνικής Επανάστασης.\n1957 – Υπογράφεται η Συνθήκη της Ρώμης, που ιδρύει την Ευρωπαϊκή Οικονομική Κοινότητα.\n\n\n== Γεννήσεις ==\n1881 – Μπέλα Μπάρτοκ, Ούγγρος συνθέτης\n"}]}}"""

    /** What the English encyclopedia chose for a day, in the shape that its service answers in: the newest first. */
    val chosenForTheDay = """{"selected":[{"text":"The United Kingdom settled its Anglo-American loan, the last of its debts from World War II.","pages":[{"type":"standard","title":"Anglo-American_loan"}],"year":2006},{"text":"The Guatemalan government and guerrilla leaders signed a peace accord, ending the 36-year civil war.","pages":[],"year":1996},{"text":"Playwright and dissident Václav Havel , once jailed for it , was elected president of Czechoslovakia .","pages":[],"year":1989},{"text":"The Constitution of Ireland came into force, replacing the Irish Free State with Ireland.","pages":[],"year":1937},{"text":"Sun Yat-sen was elected the first provisional president of the Republic of China.","pages":[],"year":1911},{"text":"The U.S. 7th Cavalry Regiment killed more than 150 Lakota at Wounded Knee, South Dakota.","pages":[],"year":1890},{"text":"The Republic of Texas was admitted to the United States as the 28th state.","pages":[],"year":1845},{"text":"Archbishop Thomas Becket was murdered in Canterbury Cathedral by four knights of King Henry II.","pages":[],"year":1170}]}"""

    /** What the services answer that are asked at [address], or nothing where it is none of theirs. */
    fun looked(address: String): String? =
        when {
            "eurofxref" in address -> rates
            "prices/BTC-EUR/spot" in address -> bitcoin
            "products/BTC-EUR/stats" in address -> bitcoinDay
            "prices/ETH-EUR/spot" in address -> ether
            "prices/DOGE-EUR/spot" in address -> doge
            "prices/ETH-USD/spot" in address -> etherDollars
            "api.coinbase.com" in address -> "?There is no such page at api.coinbase.com."
            "api.exchange.coinbase.com" in address -> "?There is no such page at api.exchange.coinbase.com."
            "air-quality-api" in address -> air
            // Larissa lies in the middle of a plain, and Karditsa where the nearest sea is far.
            "marine-api" in address && "latitude=39.6" in address -> "!marine-api.open-meteo.com answered with an error (400)."
            "marine-api" in address -> at.find(address)?.let { sea.replace("\"latitude\":38.041664,\"longitude\":24.041664", "\"latitude\":${it.groupValues[1]},\"longitude\":${it.groupValues[2]}") } ?: sea
            "api.open-meteo.com/v1/forecast" in address && "temperature_2m" in address -> outside
            "api.open-meteo.com/v1/forecast" in address && "wind_speed_10m" in address -> wind
            "seismicportal" in address && "minmag=4.5" in address -> "?There is no such page at www.seismicportal.eu."
            "seismicportal" in address -> quakes
            // Names are found however they are written, as the service finds them.
            "geocoding-api" in address -> when (name.find(address)?.groupValues?.get(1)?.lowercase()) {
                "λιτόχωρο" -> litochoro
                "καλαμάτα", "kalamata" -> kalamata
                "zermatt" -> zermatt
                "ραφήνα" -> rafina
                else -> """{"generationtime_ms":0.3}"""
            }
            ("routed-car" in address || "project-osrm" in address) && "-74.01" in address -> overTheOcean
            "routed-car" in address || "project-osrm" in address -> route
            "routed-foot" in address -> walk
            "routed-bike" in address -> noRoute
            "el.wiktionary.org" in address && address.endsWith("gsrsearch=ευδαιμονια") -> eudaimoniaSought
            // A form of a verb has no page. Whoever looks for it finds the verb, and so does somebody here who looks for a table.
            "el.wiktionary.org" in address && address.endsWith("gsrsearch=τρέχει") -> running
            "el.wiktionary.org" in address && address.endsWith("gsrsearch=τραπεζάκι") -> running
            // Whoever looks for something and finds nothing is told nothing at all.
            "el.wiktionary.org" in address && "generator=search" in address -> """{"batchcomplete":true}"""
            "el.wiktionary.org" in address && address.endsWith("titles=ευδαιμονία") -> eudaimonia
            "el.wiktionary.org" in address && address.endsWith("titles=serendipity") -> serendipityInGreek
            "el.wiktionary.org" in address && address.endsWith("titles=τρέχω") -> running
            "el.wiktionary.org" in address -> noSuchWord
            "en.wiktionary.org" in address && address.endsWith("/definition/serendipity") -> serendipity
            "en.wiktionary.org" in address && address.endsWith("/definition/petrichor") -> petrichor
            "en.wiktionary.org" in address && address.endsWith("/definition/φιλότιμο") -> filotimo
            "en.wiktionary.org" in address -> "?There is no such page at en.wiktionary.org."
            "el.wikipedia.org" in address && "prop=extracts&explaintext=1" in address && "titles=29_" in address -> december29
            "el.wikipedia.org" in address && "prop=extracts&explaintext=1" in address && "titles=25_" in address -> march25
            "el.wikipedia.org" in address && "prop=extracts&explaintext=1" in address -> "?There is no such page at el.wikipedia.org."
            "feed/onthisday/selected" in address -> chosenForTheDay
            "interpreter" in address && "pharmacy" in address -> pharmacies
            "interpreter" in address -> nothingAround
            else -> null
        }
}
