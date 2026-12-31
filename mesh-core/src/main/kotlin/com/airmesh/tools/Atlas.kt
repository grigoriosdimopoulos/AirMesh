package com.airmesh.tools

import java.time.ZoneId
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The towns that a phone knows without asking anybody: where they are and what time they keep. The
 * towns of Greece and Cyprus, and the cities of the world that people ask the time of.
 */
internal object Atlas {
    /**
     * A town. [known] finds its name in a text that is read [flat], in the cases that Greek puts it
     * in, and the name of its country where it stands for one. A town whose name is a word as well
     * has none: nobody means the town of Pyrgos with a tower.
     */
    class Place(val english: String, val greek: String, val zone: ZoneId, val latitude: Double, val longitude: Double, known: String) {
        val known: Regex? = known.takeIf { it.isNotEmpty() }?.let { wholeWords(it) }

        fun name(greek: Boolean): String = if (greek) this.greek else english
    }

    /** English name; Greek name; zone, where it is not the one of Athens; north; east; how it is found. */
    private val table = """
        Athens;Αθήνα;;37.98;23.73;αθηνα[σ]?|αθηνων|athens|ελλαδα[σ]?|greece
        Thessaloniki;Θεσσαλονίκη;;40.64;22.94;θεσσαλονικη[σ]?|σαλονικη[σ]?|thessaloniki|salonica
        Patras;Πάτρα;;38.25;21.73;πατρα[σ]?|πατρων|patras?
        Heraklion;Ηράκλειο;;35.34;25.13;ηρακλειο[υ]?|heraklion|iraklio
        Larissa;Λάρισα;;39.64;22.42;λαρισα[σ]?|larissa|larisa
        Volos;Βόλος;;39.36;22.94;βολο[συ]?|volos
        Ioannina;Ιωάννινα;;39.67;20.85;ιωαννιν(?:α|ων)|γιαννεν(?:α|ων)|ioannina
        Trikala;Τρίκαλα;;39.56;21.77;τρικαλ(?:α|ων)|trikala
        Chalkida;Χαλκίδα;;38.46;23.59;χαλκιδα[σ]?|chalkida|chalcis
        Serres;Σέρρες;;41.09;23.55;σερρεσ|σερρων|serres
        Alexandroupoli;Αλεξανδρούπολη;;40.85;25.87;αλεξανδρουπολη[σ]?|alexandroupoli[s]?
        Xanthi;Ξάνθη;;41.13;24.89;ξανθη[σ]?|xanthi
        Katerini;Κατερίνη;;40.27;22.51;κατερινη[σ]?|katerini
        Kalamata;Καλαμάτα;;37.04;22.11;καλαματα[σ]?|kalamata
        Kavala;Καβάλα;;40.94;24.41;καβαλα[σ]?|kavala
        Chania;Χανιά;;35.51;24.02;χανι(?:α|ων)|chania
        Lamia;Λαμία;;38.90;22.43;λαμια[σ]?|lamia
        Komotini;Κομοτηνή;;41.12;25.40;κομοτηνη[σ]?|komotini
        Rhodes;Ρόδος;;36.43;28.22;ροδο[συ]?|rhodes
        Agrinio;Αγρίνιο;;38.62;21.41;αγρινιο[υ]?|agrinio
        Drama;Δράμα;;41.15;24.15;
        Veria;Βέροια;;40.52;22.20;βεροια[σ]?|veria|veroia
        Kozani;Κοζάνη;;40.30;21.79;κοζανη[σ]?|kozani
        Karditsa;Καρδίτσα;;39.36;21.92;καρδιτσα[σ]?|karditsa
        Rethymno;Ρέθυμνο;;35.37;24.47;ρεθυμνο[υ]?|rethymno[n]?
        Ptolemaida;Πτολεμαΐδα;;40.51;21.68;πτολεμαιδα[σ]?|ptolemaida
        Tripoli;Τρίπολη;;37.51;22.37;τριπολη[σ]?
        Corinth;Κόρινθος;;37.94;22.93;κορινθο[συ]?|corinth
        Giannitsa;Γιαννιτσά;;40.79;22.41;γιαννιτσ(?:α|ων)|giannitsa
        Mytilene;Μυτιλήνη;;39.11;26.55;μυτιληνη[σ]?|λεσβο[συ]?|mytilene|lesvos|lesbos
        Chios;Χίος;;38.37;26.14;χιο[συ]?|chios
        Corfu;Κέρκυρα;;39.62;19.92;κερκυρα[σ]?|corfu
        Pyrgos;Πύργος;;37.67;21.44;
        Kilkis;Κιλκίς;;40.99;22.87;κιλκισ|kilkis
        Thebes;Θήβα;;38.32;23.32;θηβα[σ]?|thebes
        Argos;Άργος;;37.63;22.73;
        Arta;Άρτα;;39.16;20.99;αρτα[σ]?
        Livadeia;Λιβαδειά;;38.44;22.87;λιβαδεια[σ]?|livadeia
        Nafplio;Ναύπλιο;;37.57;22.80;ναυπλιο[υ]?|nafplio[n]?
        Sparta;Σπάρτη;;37.07;22.43;σπαρτη[σ]?|sparta
        Preveza;Πρέβεζα;;38.96;20.75;πρεβεζα[σ]?|preveza
        Orestiada;Ορεστιάδα;;41.50;26.53;ορεστιαδα[σ]?|orestiada
        Edessa;Έδεσσα;;40.80;22.05;εδεσσα[σ]?|edessa
        Florina;Φλώρινα;;40.78;21.41;φλωρινα[σ]?|florina
        Syros;Σύρος;;37.44;24.94;συρο[συ]?|syros
        Kastoria;Καστοριά;;40.52;21.27;καστορια[σ]?|kastoria
        Grevena;Γρεβενά;;40.08;21.43;γρεβεν(?:α|ων)|grevena
        Zakynthos;Ζάκυνθος;;37.79;20.90;ζακυνθο[συ]?|zakynthos|zante
        Argostoli;Αργοστόλι;;38.18;20.49;αργοστολι(?:ου)?|κεφαλονια[σ]?|argostoli|kefalonia|cephalonia
        Lefkada;Λευκάδα;;38.83;20.71;λευκαδα[σ]?|lefkada
        Igoumenitsa;Ηγουμενίτσα;;39.50;20.27;ηγουμενιτσα[σ]?|igoumenitsa
        Samos;Σάμος;;37.75;26.98;σαμο[συ]?|samos
        Kos;Κως;;36.89;27.29;κωσ|kos
        Mykonos;Μύκονος;;37.45;25.33;μυκονο[συ]?|mykonos
        Santorini;Σαντορίνη;;36.42;25.43;σαντορινη[σ]?|santorini
        Naxos;Νάξος;;37.10;25.38;ναξο[συ]?|naxos
        Paros;Πάρος;;37.08;25.15;παρο[συ]|paros
        Agios Nikolaos;Άγιος Νικόλαος;;35.19;25.72;αγιο[συ]? νικολαο[συ]?|agios nikolaos
        Sitia;Σητεία;;35.21;26.10;σητεια[σ]?|sitia
        Ierapetra;Ιεράπετρα;;35.01;25.74;ιεραπετρα[σ]?|ierapetra
        Karpenisi;Καρπενήσι;;38.92;21.79;καρπενησι(?:ου)?|karpenisi
        Messolonghi;Μεσολόγγι;;38.37;21.43;μεσολογγι(?:ου)?|messolonghi|missolonghi
        Polygyros;Πολύγυρος;;40.38;23.44;πολυγυρο[συ]?|χαλκιδικη[σ]?|polygyros|halkidiki|chalkidiki
        Myrina;Μύρινα;;39.88;25.06;μυρινα[σ]?|λημνο[συ]?|limnos|lemnos
        Skiathos;Σκιάθος;;39.16;23.49;σκιαθο[συ]?|skiathos
        Piraeus;Πειραιάς;;37.94;23.65;πειραια[σ]?|πειραιωσ|piraeus
        Amfissa;Άμφισσα;;38.53;22.38;αμφισσα[σ]?|amfissa
        Kalambaka;Καλαμπάκα;;39.71;21.63;καλαμπακα[σ]?|μετεωρ(?:α|ων)|kalambaka|kalabaka|meteora
        Metsovo;Μέτσοβο;;39.77;21.18;μετσοβο[υ]?|metsovo
        Nafpaktos;Ναύπακτος;;38.39;21.83;ναυπακτο[συ]?|nafpaktos
        Aigio;Αίγιο;;38.25;22.08;αιγιο[υ]?|aigio
        Karystos;Κάρυστος;;38.02;24.42;καρυστο[συ]?|karystos
        Thasos;Θάσος;;40.78;24.71;θασο[συ]?|thasos
        Samothraki;Σαμοθράκη;;40.47;25.52;σαμοθρακη[σ]?|samothraki|samothrace
        Andros;Άνδρος;;37.84;24.94;ανδρο[συ]|andros
        Tinos;Τήνος;;37.54;25.16;τηνο[συ]?|tinos
        Milos;Μήλος;;36.73;24.43;μηλο[συ]|milos
        Ios;Ίος;;36.72;25.28;
        Kalymnos;Κάλυμνος;;36.95;26.98;καλυμνο[συ]?|kalymnos
        Karpathos;Κάρπαθος;;35.51;27.21;καρπαθο[συ]?|karpathos
        Kythira;Κύθηρα;;36.15;23.00;κυθηρ(?:α|ων)|kythira|kythera
        Ikaria;Ικαρία;;37.61;26.29;ικαρια[σ]?|ikaria
        Skopelos;Σκόπελος;;39.12;23.73;σκοπελο[συ]?|skopelos
        Skyros;Σκύρος;;38.91;24.57;σκυρο[συ]?|skyros
        Hydra;Ύδρα;;37.35;23.47;υδρα[σ]?|hydra
        Aegina;Αίγινα;;37.75;23.43;αιγινα[σ]?|aegina
        Spetses;Σπέτσες;;37.26;23.16;σπετσεσ|σπετσων|spetses
        Patmos;Πάτμος;;37.32;26.55;πατμο[συ]?|patmos
        Leros;Λέρος;;37.15;26.85;λερο[συ]|leros
        Kastellorizo;Καστελλόριζο;;36.15;29.59;καστελλοριζο[υ]?|καστελοριζο[υ]?|kastellorizo
        Nicosia;Λευκωσία;Asia/Nicosia;35.17;33.36;λευκωσια[σ]?|nicosia|κυπρο[συ]?|cyprus
        Limassol;Λεμεσός;Asia/Nicosia;34.68;33.04;λεμεσο[συ]?|limassol
        Larnaca;Λάρνακα;Asia/Nicosia;34.92;33.63;λαρνακα[σ]?|larnaca
        Paphos;Πάφος;Asia/Nicosia;34.78;32.42;παφο[συ]?|paphos
        London;Λονδίνο;Europe/London;51.51;-0.13;λονδινο[υ]?|london|αγγλια[σ]?|england|βρετανια[σ]?|britain|ηνωμενο[υ]? βασιλειο[υ]?|uk|united kingdom
        Edinburgh;Εδιμβούργο;Europe/London;55.95;-3.19;εδιμβουργο[υ]?|edinburgh|σκωτια[σ]?|scotland
        Manchester;Μάντσεστερ;Europe/London;53.48;-2.24;μαντσεστερ|manchester
        Dublin;Δουβλίνο;Europe/Dublin;53.35;-6.26;δουβλινο[υ]?|dublin|ιρλανδια[σ]?|ireland
        Paris;Παρίσι;Europe/Paris;48.86;2.35;παρισι(?:ου)?|paris|γαλλια[σ]?|france
        Marseille;Μασσαλία;Europe/Paris;43.30;5.37;μασσαλια[σ]?|marseilles?
        Nice;Νίκαια;Europe/Paris;43.70;7.27;
        Berlin;Βερολίνο;Europe/Berlin;52.52;13.40;βερολινο[υ]?|berlin|γερμανια[σ]?|germany
        Munich;Μόναχο;Europe/Berlin;48.14;11.58;μοναχο[υ]?|munich
        Frankfurt;Φρανκφούρτη;Europe/Berlin;50.11;8.68;φρανκφουρτη[σ]?|frankfurt
        Hamburg;Αμβούργο;Europe/Berlin;53.55;9.99;αμβουργο[υ]?|hamburg
        Cologne;Κολωνία;Europe/Berlin;50.94;6.96;κολωνια[σ]?|cologne
        Stuttgart;Στουτγκάρδη;Europe/Berlin;48.78;9.18;στουτγκαρδη[σ]?|stuttgart
        Dusseldorf;Ντίσελντορφ;Europe/Berlin;51.23;6.78;ντισελντορφ|dusseldorf
        Madrid;Μαδρίτη;Europe/Madrid;40.42;-3.70;μαδριτη[σ]?|madrid|ισπανια[σ]?|spain
        Barcelona;Βαρκελώνη;Europe/Madrid;41.39;2.17;βαρκελωνη[σ]?|barcelona
        Rome;Ρώμη;Europe/Rome;41.90;12.50;ρωμη[σ]?|rome|ιταλια[σ]?|italy
        Milan;Μιλάνο;Europe/Rome;45.46;9.19;μιλανο[υ]?|milan
        Naples;Νάπολη;Europe/Rome;40.85;14.27;ναπολη[σ]?|naples
        Venice;Βενετία;Europe/Rome;45.44;12.32;βενετια[σ]?|venice
        Florence;Φλωρεντία;Europe/Rome;43.77;11.26;φλωρεντια[σ]?|florence
        Lisbon;Λισαβόνα;Europe/Lisbon;38.72;-9.14;λισαβονα[σ]?|λισσαβονα[σ]?|lisbon|πορτογαλια[σ]?|portugal
        Amsterdam;Άμστερνταμ;Europe/Amsterdam;52.37;4.90;αμστερνταμ|amsterdam|ολλανδια[σ]?|netherlands|holland
        Brussels;Βρυξέλλες;Europe/Brussels;50.85;4.35;βρυξελλεσ|βρυξελλων|brussels|βελγιο[υ]?|belgium
        Luxembourg;Λουξεμβούργο;Europe/Luxembourg;49.61;6.13;λουξεμβουργο[υ]?|luxembourg
        Vienna;Βιέννη;Europe/Vienna;48.21;16.37;βιεννη[σ]?|vienna|αυστρια[σ]?|austria
        Zurich;Ζυρίχη;Europe/Zurich;47.37;8.54;ζυριχη[σ]?|zurich|ελβετια[σ]?|switzerland
        Geneva;Γενεύη;Europe/Zurich;46.20;6.14;γενευη[σ]?|geneva
        Stockholm;Στοκχόλμη;Europe/Stockholm;59.33;18.07;στοκχολμη[σ]?|stockholm|σουηδια[σ]?|sweden
        Oslo;Όσλο;Europe/Oslo;59.91;10.75;οσλο|oslo|νορβηγια[σ]?|norway
        Copenhagen;Κοπεγχάγη;Europe/Copenhagen;55.68;12.57;κοπεγχαγη[σ]?|copenhagen|δανια[σ]?|denmark
        Helsinki;Ελσίνκι;Europe/Helsinki;60.17;24.94;ελσινκι|helsinki|φινλανδια[σ]?|finland
        Reykjavik;Ρέικιαβικ;Atlantic/Reykjavik;64.15;-21.94;ρεικιαβικ|reykjavik|ισλανδια[σ]?|iceland
        Warsaw;Βαρσοβία;Europe/Warsaw;52.23;21.01;βαρσοβια[σ]?|warsaw|πολωνια[σ]?|poland
        Prague;Πράγα;Europe/Prague;50.08;14.44;πραγα[σ]?|prague|τσεχια[σ]?|czechia|czech republic
        Bratislava;Μπρατισλάβα;Europe/Bratislava;48.15;17.11;μπρατισλαβα[σ]?|bratislava|σλοβακια[σ]?|slovakia
        Budapest;Βουδαπέστη;Europe/Budapest;47.50;19.04;βουδαπεστη[σ]?|budapest|ουγγαρια[σ]?|hungary
        Bucharest;Βουκουρέστι;Europe/Bucharest;44.43;26.10;βουκουρεστι(?:ου)?|bucharest|ρουμανια[σ]?|romania
        Sofia;Σόφια;Europe/Sofia;42.70;23.32;σοφια βουλγαρια[σ]?|sofia|βουλγαρια[σ]?|bulgaria
        Belgrade;Βελιγράδι;Europe/Belgrade;44.79;20.45;βελιγραδι(?:ου)?|belgrade|σερβια[σ]?|serbia
        Zagreb;Ζάγκρεμπ;Europe/Zagreb;45.81;15.98;ζαγκρεμπ|zagreb|κροατια[σ]?|croatia
        Ljubljana;Λιουμπλιάνα;Europe/Ljubljana;46.06;14.51;λιουμπλιανα[σ]?|ljubljana|σλοβενια[σ]?|slovenia
        Sarajevo;Σαράγεβο;Europe/Sarajevo;43.86;18.41;σαραγεβο[υ]?|sarajevo|βοσνια[σ]?|bosnia
        Podgorica;Ποντγκόριτσα;Europe/Podgorica;42.44;19.26;ποντγκοριτσα[σ]?|podgorica|μαυροβουνιο[υ]?|montenegro
        Tirana;Τίρανα;Europe/Tirane;41.33;19.82;τιραν(?:α|ων)|tirana|αλβανια[σ]?|albania
        Skopje;Σκόπια;Europe/Skopje;42.00;21.43;σκοπι(?:α|ων)|skopje|βορεια[σ]? μακεδονια[σ]?|north macedonia
        Istanbul;Κωνσταντινούπολη;Europe/Istanbul;41.01;28.98;κωνσταντινουπολη[σ]?|istanbul|τουρκια[σ]?|turkey
        Ankara;Άγκυρα;Europe/Istanbul;39.93;32.86;ankara
        Izmir;Σμύρνη;Europe/Istanbul;38.42;27.14;σμυρνη[σ]?|izmir|smyrna
        Moscow;Μόσχα;Europe/Moscow;55.76;37.62;μοσχα[σ]?|moscow|ρωσια[σ]?|russia
        Kyiv;Κίεβο;Europe/Kiev;50.45;30.52;κιεβο[υ]?|kyiv|kiev|ουκρανια[σ]?|ukraine
        Minsk;Μινσκ;Europe/Minsk;53.90;27.57;μινσκ|minsk|λευκορωσια[σ]?|belarus
        Riga;Ρίγα;Europe/Riga;56.95;24.11;ριγα[σ]?|riga|λετονια[σ]?|latvia
        Vilnius;Βίλνιους;Europe/Vilnius;54.69;25.28;βιλνιουσ|vilnius|λιθουανια[σ]?|lithuania
        Tallinn;Ταλίν;Europe/Tallinn;59.44;24.75;ταλιν|tallinn|εσθονια[σ]?|estonia
        Valletta;Βαλέτα;Europe/Malta;35.90;14.51;βαλετα[σ]?|valletta|μαλτα[σ]?|malta
        Cairo;Κάιρο;Africa/Cairo;30.04;31.24;στο καιρο|cairo|αιγυπτο[συ]?|egypt
        Alexandria;Αλεξάνδρεια;Africa/Cairo;31.20;29.92;αλεξανδρεια[σ]?|alexandria
        Casablanca;Καζαμπλάνκα;Africa/Casablanca;33.57;-7.59;καζαμπλανκα[σ]?|casablanca|μαροκο[υ]?|morocco
        Lagos;Λάγος;Africa/Lagos;6.52;3.38;lagos|νιγηρια[σ]?|nigeria
        Nairobi;Ναϊρόμπι;Africa/Nairobi;-1.29;36.82;ναιρομπι|nairobi|κενυα[σ]?|kenya
        Johannesburg;Γιοχάνεσμπουργκ;Africa/Johannesburg;-26.20;28.05;γιοχανεσμπουργκ|johannesburg|νοτια[σ]? αφρικη[σ]?|south africa
        Cape Town;Κέιπ Τάουν;Africa/Johannesburg;-33.92;18.42;κειπ ταουν|cape town
        Tel Aviv;Τελ Αβίβ;Asia/Jerusalem;32.09;34.78;τελ αβιβ|tel aviv|ισραηλ|israel
        Jerusalem;Ιερουσαλήμ;Asia/Jerusalem;31.78;35.22;ιερουσαλημ|ιεροσολυμ(?:α|ων)|jerusalem
        Beirut;Βηρυτός;Asia/Beirut;33.89;35.50;βηρυτο[συ]?|beirut|λιβανο[συ]?|lebanon
        Baghdad;Βαγδάτη;Asia/Baghdad;33.31;44.37;βαγδατη[σ]?|baghdad|ιρακ|iraq
        Tbilisi;Τιφλίδα;Asia/Tbilisi;41.72;44.83;τιφλιδα[σ]?|tbilisi|γεωργια[σ]? τησ ασιασ
        Yerevan;Ερεβάν;Asia/Yerevan;40.18;44.51;ερεβαν|yerevan|αρμενια[σ]?|armenia
        Dubai;Ντουμπάι;Asia/Dubai;25.20;55.27;ντουμπαι|dubai|εμιρατ(?:α|ων)|emirates|uae
        Riyadh;Ριάντ;Asia/Riyadh;24.71;46.68;ριαντ|riyadh|σαουδικη[σ]? αραβια[σ]?|saudi arabia
        Doha;Ντόχα;Asia/Qatar;25.29;51.53;ντοχα|doha|καταρ|qatar
        Tehran;Τεχεράνη;Asia/Tehran;35.69;51.39;τεχερανη[σ]?|tehran|ιραν|iran
        Karachi;Καράτσι;Asia/Karachi;24.86;67.01;καρατσι|karachi|πακισταν|pakistan
        Delhi;Δελχί;Asia/Kolkata;28.61;77.21;δελχι|delhi|ινδια[σ]?|india
        Mumbai;Μουμπάι;Asia/Kolkata;19.08;72.88;μουμπαι|βομβαη[σ]?|mumbai|bombay
        Bangkok;Μπανγκόκ;Asia/Bangkok;13.76;100.50;μπανγκοκ|bangkok|ταιλανδη[σ]?|thailand
        Kuala Lumpur;Κουάλα Λουμπούρ;Asia/Kuala_Lumpur;3.14;101.69;κουαλα λουμπουρ|kuala lumpur|μαλαισια[σ]?|malaysia
        Singapore;Σιγκαπούρη;Asia/Singapore;1.35;103.82;σιγκαπουρη[σ]?|singapore
        Jakarta;Τζακάρτα;Asia/Jakarta;-6.21;106.85;τζακαρτα[σ]?|jakarta|ινδονησια[σ]?|indonesia
        Manila;Μανίλα;Asia/Manila;14.60;120.98;μανιλα[σ]?|manila|φιλιππιν(?:εσ|ων)|philippines
        Hong Kong;Χονγκ Κονγκ;Asia/Hong_Kong;22.32;114.17;χονγκ κονγκ|hong kong
        Beijing;Πεκίνο;Asia/Shanghai;39.90;116.41;πεκινο[υ]?|beijing|κινα[σ]?|china
        Shanghai;Σαγκάη;Asia/Shanghai;31.23;121.47;σαγκαη[σ]?|shanghai
        Seoul;Σεούλ;Asia/Seoul;37.57;126.98;σεουλ|seoul|κορεα[σ]?|korea
        Tokyo;Τόκιο;Asia/Tokyo;35.68;139.69;τοκιο|tokyo|ιαπωνια[σ]?|japan
        Sydney;Σίδνεϊ;Australia/Sydney;-33.87;151.21;σιδνει|sydney|αυστραλια[σ]?|australia
        Melbourne;Μελβούρνη;Australia/Melbourne;-37.81;144.96;μελβουρνη[σ]?|melbourne
        Auckland;Όκλαντ;Pacific/Auckland;-36.85;174.76;οκλαντ|auckland|νεα[σ]? ζηλανδια[σ]?|new zealand
        Honolulu;Χονολουλού;Pacific/Honolulu;21.31;-157.86;χονολουλου|honolulu|χαβαη[σ]?|hawaii
        Los Angeles;Λος Άντζελες;America/Los_Angeles;34.05;-118.24;λοσ αντζελεσ|los angeles|καλιφορνια[σ]?|california
        San Francisco;Σαν Φρανσίσκο;America/Los_Angeles;37.77;-122.42;σαν φρανσισκο|san francisco
        Vancouver;Βανκούβερ;America/Vancouver;49.28;-123.12;βανκουβερ|vancouver
        Denver;Ντένβερ;America/Denver;39.74;-104.99;ντενβερ|denver
        Chicago;Σικάγο;America/Chicago;41.88;-87.63;σικαγο[υ]?|chicago
        Mexico City;Πόλη του Μεξικού;America/Mexico_City;19.43;-99.13;πολη του μεξικου|μεξικο[υ]?|mexico city|mexico
        Toronto;Τορόντο;America/Toronto;43.65;-79.38;τοροντο|toronto|καναδα[σ]?|canada
        Montreal;Μόντρεαλ;America/Toronto;45.50;-73.57;μοντρεαλ|montreal
        New York;Νέα Υόρκη;America/New_York;40.71;-74.01;νεα[σ]? υορκη[σ]?|new york|nyc|αμερικη[σ]?|ηπα|usa|united states
        Boston;Βοστώνη;America/New_York;42.36;-71.06;βοστωνη[σ]?|boston
        Washington;Ουάσιγκτον;America/New_York;38.91;-77.04;ουασιγκτον|ουασινγκτον|washington
        Miami;Μαϊάμι;America/New_York;25.76;-80.19;μαιαμι|miami
        Bogota;Μπογκοτά;America/Bogota;4.71;-74.07;μπογκοτα|bogota|κολομβια[σ]?|colombia
        Lima;Λίμα;America/Lima;-12.05;-77.04;λιμα[σ]? του περου|lima|περου|peru
        Santiago;Σαντιάγο;America/Santiago;-33.45;-70.67;σαντιαγο|santiago|χιλη[σ]?|chile
        Buenos Aires;Μπουένος Άιρες;America/Argentina/Buenos_Aires;-34.60;-58.38;μπουενοσ αιρεσ|buenos aires|αργεντινη[σ]?|argentina
        Sao Paulo;Σάο Πάολο;America/Sao_Paulo;-23.55;-46.63;σαο παολο|sao paulo|βραζιλια[σ]?|brazil
        Rio de Janeiro;Ρίο ντε Τζανέιρο;America/Sao_Paulo;-22.91;-43.17;ριο ντε τζανειρο|rio de janeiro|rio
    """.trimIndent()

    private val athens = ZoneId.of("Europe/Athens")

    /** In the order of the table: the first town of a zone is the one that stands for it. */
    val all: List<Place> = table.lines().mapNotNull { line ->
        val parts = line.trim().split(';', limit = 6)
        if (parts.size < 6) return@mapNotNull null
        val zone = try {
            if (parts[2].isEmpty()) athens else ZoneId.of(parts[2])
        } catch (e: Exception) {
            // A phone that has not heard of the zone does without the town.
            return@mapNotNull null
        }
        Place(parts[0], parts[1], zone, parts[3].toDouble(), parts[4].toDouble(), parts[5])
    }

    /** The towns that [text] names, in the order in which it names them. Where two names share a place, the longer one counts. */
    fun find(text: String): List<Place> = found(flat(text)).map { it.second }.distinct()

    /** The places that a text names, which is read [flat], each with where it stands in it. */
    fun found(flat: String): List<Pair<IntRange, Place>> {
        val found = all.flatMap { place -> place.known?.findAll(flat)?.map { it.range to place }.orEmpty() }
            .sortedWith(compareBy<Pair<IntRange, Place>> { it.first.first }.thenByDescending { it.first.last })
        val kept = ArrayList<Pair<IntRange, Place>>()
        found.forEach { one -> if (kept.none { one.first.first <= it.first.last && it.first.first <= one.first.last }) kept += one }
        return kept
    }


    /** The town that stands for the place a phone keeps the time of. */
    fun home(zone: ZoneId): Place? = all.firstOrNull { it.zone == zone } ?: all.firstOrNull { it.zone.rules == zone.rules && it.zone.id.substringBefore('/') == zone.id.substringBefore('/') }

    /** The town of the table that is nearest to a point, and how many kilometres away. */
    fun nearest(latitude: Double, longitude: Double): Pair<Place, Double> =
        all.map { it to distance(latitude, longitude, it.latitude, it.longitude) }.minBy { it.second }

    /** Kilometres between two points, as the crow flies. */
    fun distance(latitude: Double, longitude: Double, toLatitude: Double, toLongitude: Double): Double {
        val a = sin(Math.toRadians(toLatitude - latitude) / 2).pow(2) +
            cos(Math.toRadians(latitude)) * cos(Math.toRadians(toLatitude)) * sin(Math.toRadians(toLongitude - longitude) / 2).pow(2)
        return 2 * EARTH_KM * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /** Which way the second point is from the first, in degrees from north over east. */
    fun bearing(latitude: Double, longitude: Double, toLatitude: Double, toLongitude: Double): Double {
        val from = Math.toRadians(latitude)
        val to = Math.toRadians(toLatitude)
        val across = Math.toRadians(toLongitude - longitude)
        val degrees = Math.toDegrees(atan2(sin(across) * cos(to), cos(from) * sin(to) - sin(from) * cos(to) * cos(across)))
        return (degrees + 360) % 360
    }

    private val winds = listOf(
        "north" to "βόρεια", "north-east" to "βορειοανατολικά", "east" to "ανατολικά", "south-east" to "νοτιοανατολικά",
        "south" to "νότια", "south-west" to "νοτιοδυτικά", "west" to "δυτικά", "north-west" to "βορειοδυτικά",
    )

    /** A direction in a word: 47 degrees are north-east. */
    fun wind(degrees: Double, greek: Boolean): String = winds[(((degrees % 360 + 360) % 360 + 22.5) / 45).toInt() % 8].let { if (greek) it.second else it.first }

    private const val EARTH_KM = 6371.0
}
