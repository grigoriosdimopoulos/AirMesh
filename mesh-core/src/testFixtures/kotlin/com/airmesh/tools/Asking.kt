package com.airmesh.tools

/**
 * What people ask a phone, as they write it: with and without accents, in capitals, in Greek and in
 * English. Some of it is for a tool of the phone and some only sounds like it.
 */
internal object Asking {
    val all: List<String> = listOf(
        "Τι έχω αύριο;", "Τι έχω σήμερα το απόγευμα;", "Τι έχω το βράδυ;", "Έχω τίποτα το απόγευμα;", "Do I have anything in the evening?", "What do I have tomorrow?", "Τι έχω την Παρασκευή στο ημερολόγιο;", "Έχω κάτι την Πέμπτη;",
        "Τι ραντεβού έχω αυτή την εβδομάδα;", "Πότε είναι το ΚΤΕΟ;", "Πότε έχω θέατρο;", "Τι έχω στο ημερολόγιο;", "Είμαι ελεύθερος το Σάββατο;", "Τι έχω στις 12 Ιανουαρίου;",
        "What's on my calendar next week?", "Τι είχα την περασμένη Τετάρτη;", "Έχω πονοκέφαλο από χθες, τι να κάνω;", "Πόση μπαταρία έχω;", "Φορτίζει το κινητό;",
        "How much battery is left?", "Πόσες μέρες μέχρι το Πάσχα;", "Πόσες μέρες έμειναν μέχρι τις 25 Μαρτίου;", "How many days until 14 February?",
        "Τι μέρα πέφτει η 28η Οκτωβρίου του χρόνου;", "Τι μέρα ήταν στις 17 Νοεμβρίου 1973;", "Πόσες μέρες πέρασαν από την 1η Σεπτεμβρίου;",
        "How many days between 1 March and 15 June?", "Τι ημερομηνία έχουμε σήμερα;", "Τι μέρα είναι σήμερα;", "Πόσων χρονών είναι κάποιος που γεννήθηκε στις 14/3/1990;",
        "Σε πόσες μέρες είναι τα Χριστούγεννα;", "Τι μέρα είναι σε 45 μέρες;", "Πότε είναι το Πάσχα του χρόνου;", "Πότε είναι το Πάσχα το 2028;", "When is Easter next year?",
        "Είναι αργία την Καθαρά Δευτέρα;", "Πότε πέφτει η Καθαρά Δευτέρα;", "Ποιες είναι οι αργίες του 2027;", "Είναι αργία αύριο;", "Είναι αργία την Πρωτοχρονιά;",
        "Ποια είναι η επόμενη αργία;", "Τι αργίες έχει ο Μάιος;", "Πότε είναι του Αγίου Πνεύματος;", "Πότε είναι το Πάσχα των Καθολικών;", "Is 1 May a holiday?",
        "Πόσα χιλιόμετρα είναι 26,2 μίλια;", "How many kilometres are 26.2 miles?", "Πόσα κιλά είναι 12 λίβρες;", "Μετάτρεψε 350 Φαρενάιτ σε Κελσίου", "Πόσο είναι 70 Φαρενάιτ;",
        "Πόσα ml είναι 2 κούπες;", "5 πόδια και 9 ίντσες σε εκατοστά", "Πόσα στρέμματα είναι 2 εκτάρια;", "Πόσα λεπτά είναι 2,5 ώρες;", "Πόσες ώρες είναι 450 λεπτά;",
        "Θέλω 2 κούπες αλεύρι και 100 ml γάλα για τη συνταγή", "Πόσο κάνουν 3 κιλά μήλα προς 2 ευρώ το κιλό;", "Έτρεξα 10 χιλιόμετρα σε 50 λεπτά, τι ρυθμό είχα;",
        "100 km/h σε mph", "20 κόμβοι σε χιλιόμετρα την ώρα", "Πόσα γραμμάρια είναι 8 ουγγιές;", "Convert 180 pounds to kg", "What is 6 feet in metres?",
        "Θυμήσου ότι ο κωδικός της πόρτας είναι 4821", "Remember that the bins are collected on Tuesdays.", "Τι σου είχα πει για το πάρκινγκ;", "Πού έχω παρκάρει το αυτοκίνητο;",
        "Ποιος είναι ο κωδικός του wifi στο εξοχικό;", "Δείξε μου τις σημειώσεις μου", "Ξέχνα τον κωδικό του wifi", "Σημείωσε: ο υδραυλικός έρχεται Πέμπτη στις 10",
        "Θυμάσαι τι σου είπα για το αυτοκίνητο;", "Γράψε ένα ποίημα για τη θάλασσα", "Τι καιρό έχει στην Αθήνα;", "Τι ώρα είναι στο Τόκιο;", "What time is it in New York?",
        "Τι ώρα είναι τώρα στο Λονδίνο και στο Σίδνεϊ;", "Πόσες ώρες διαφορά έχουμε με τη Νέα Υόρκη;", "Αν εδώ είναι 15:00 τι ώρα είναι στο Τόκιο;",
        "Όταν είναι 9 το πρωί ώρα Νέας Υόρκης, τι ώρα είναι εδώ;", "Τι ώρα είναι στην Ινδία;", "Τι ώρα είναι;", "Τι ώρα δύει ο ήλιος σήμερα;",
        "Πότε ανατέλλει ο ήλιος αύριο στη Θεσσαλονίκη;", "When is sunset in London on 21 June?", "Πότε έχει πανσέληνο;", "Τι φάση έχει το φεγγάρι σήμερα;",
        "Πόσες ώρες μέρα έχει σήμερα;", "Τι ώρα νυχτώνει στο Ηράκλειο το Σάββατο;", "When does the sun rise in Reykjavik on 21 December?",
        "Πόση δόση βγαίνει για δάνειο 100.000 ευρώ με 4,5% σε 20 χρόνια;", "What is the monthly payment on a 15,000 loan at 7% over 5 years?",
        "Αν βάλω 5.000 ευρώ στην τράπεζα με 3% για 10 χρόνια, πόσα θα έχω;", "Τι τόκο θα πάρω για 1.200 ευρώ με 5% σε 8 μήνες;",
        "Στεγαστικό 150 χιλιάδες με επιτόκιο 3,8 για 25 έτη", "Τι είναι το επιτόκιο;", "Ρίξε ένα ζάρι", "Roll two dice.", "Κορώνα ή γράμματα;",
        "Διάλεξε έναν αριθμό από 1 έως 50", "Διάλεξε στην τύχη: Άννα, Βασίλης ή Γιώργος", "Φτιάξε μου έναν δυνατό κωδικό με 20 χαρακτήρες", "Δώσε μου αριθμούς για το Τζόκερ",
        "Pick a random number between 10 and 20", "How many times is the letter r in strawberry?", "Πόσες φορές υπάρχει το γράμμα α στη λέξη θάλασσα;",
        "Πόσα γράμματα έχει η λέξη ηλεκτροεγκεφαλογράφημα;", "Πόσες λέξεις έχει αυτό το κείμενο: Η γάτα κοιμάται στον καναπέ. Ο σκύλος παίζει.",
        "Βάλε σε αλφαβητική σειρά: μήλο, αχλάδι, κεράσι, Άννα, ζάχαρη", "Γράψε ανάποδα τη λέξη «καλημέρα»", "Sort these numbers: 12, 3, 45, 7",
        "Γράψε με κεφαλαία: καλή χρονιά σε όλους", "Πρόσθεσε γάλα, ψωμί και αυγά στη λίστα για τα ψώνια", "Τι έχει η λίστα με τα ψώνια;",
        "Σβήσε το γάλα από τη λίστα με τα ψώνια", "Βάλε στις εκκρεμότητες: να πληρώσω το ρεύμα", "Τι εκκρεμότητες έχω;", "Ποιες λίστες έχω;",
        "Add batteries and tape to the shopping list", "What's on my shopping list?", "Άδειασε τη λίστα με τα ψώνια", "Πρόσθεσε αντηλιακό στη λίστα για το ταξίδι",
        "Έχω αδιάβαστα μηνύματα;", "Τι μου έγραψε η Μαρία;", "Δείξε μου τα τελευταία SMS", "Βρες το μήνυμα με τον κωδικό", "Ποιο μήνυμα είναι για το δέμα;", "Τι SMS πήρα χθες;",
        "Τι έγραψα στον Νίκο;", "Έχω αναπάντητες κλήσεις;", "Ποιος με πήρε τηλέφωνο σήμερα;", "Πότε μίλησα τελευταία φορά με τη μαμά;", "Δείξε μου τις τελευταίες κλήσεις",
        "Did I miss any calls?", "Ποιο είναι το τηλέφωνο της Μαρίας;", "Το email του Γιώργου Παππά;", "Πότε έχει γενέθλια ο Νίκος;", "Ποιος έχει γενέθλια τον Ιανουάριο;",
        "Πόσες επαφές έχω;", "What is Anna's phone number?", "Τι ειδοποιήσεις έχω;", "Έχω κάτι στο Viber;", "Έχω κάτι στο Telegram;", "Do I have any notifications?",
        "Πού είμαι;", "Ποιες είναι οι συντεταγμένες μου;", "Σε τι υψόμετρο είμαι;", "Πόσα βήματα έκανα σήμερα;", "How many steps today?", "Πού είναι ο βορράς;",
        "Which way am I facing?", "Πόσο φως έχει εδώ μέσα;", "Τι πίεση δείχνει το βαρόμετρο;", "Πόσο χώρο έχω ελεύθερο στο κινητό;", "Τι κινητό έχω;",
        "How much memory does my phone have?", "Είμαι συνδεδεμένος στο wifi;", "Είναι ανοιχτό το Bluetooth;", "Έχω ίντερνετ;", "Τι ώρα χτυπάει το ξυπνητήρι;",
        "Βάλε ξυπνητήρι στις 7", "When is my next alarm?", "Έχω εγκατεστημένο το Viber;", "Ποιες εφαρμογές έχω;", "Is Spotify installed?", "Ποιος είναι κοντά μου τώρα;",
        "Είναι ο Bob κοντά;", "Who is in range?", "Έχω αδιάβαστα στο AirMesh;", "Τι μου έγραψε ο Bob;", "Τι λένε οι συνομιλίες μου;", "Πόσα μηνύματα έχω στείλει;",
        "Παραδόθηκαν όλα τα μηνύματά μου;", "Στατιστικά του πλέγματος", "Ρίξε τρία ζάρια", "Στρίψε ένα κέρμα", "Πες έναν τυχαίο αριθμό", "Τι είναι το Τζόκερ;",
        "Τι νόμισμα έχει η Ιαπωνία;", "Πόσες πλευρές έχει ένα ζάρι;", "Pick a good movie for tonight", "Γράψε με κεφαλαία: καλή χρονιά σε όλους, ή μήπως όχι; Το ρολόι της Μαΐου",
        "Τι έχει η λίστα για το ταξίδι;", "Τι μου έγραψε η Κατερίνα;", "Τι SMS πήρα την Τρίτη;", "Πόσα SMS πήρα σήμερα;", "Πόσα μηνύματα έχω;",
        "Στείλε SMS στη Μαρία ότι θα αργήσω", "Ποιο είναι το μήνυμα της ταινίας Matrix;", "Τι μου έγραψε η Μαρία στο Viber;", "Do I have messages from Anna?",
        "What did Bob write?", "Με πήρε η μαμά;", "Με πήρε ο ύπνος στον καναπέ, τι να κάνω;", "Με πήρε η Κατερίνα;", "Call mom", "Πάρε τηλέφωνο τη Μαρία",
        "I missed the bus, what do I do?", "Πότε έχει γενέθλια η Μαμά;", "Ποιο είναι το τηλέφωνο του ΕΚΑΒ;", "Έχω νέα email;", "Είναι η Μαρία κοντά;", "Is Carl near?",
        "Ποια φαρμακεία είναι κοντά μου;", "Είναι η Θεσσαλονίκη κοντά στην Αθήνα;", "Με περιμένουν στο σπίτι, τι ώρα φεύγει το λεωφορείο;",
        "Τι ώρα ανατέλλει ο ήλιος στην Αθήνα στις 21 Ιουνίου;", "Τι ώρα ανατέλλει ο ήλιος στην Αθήνα στις 21 Δεκεμβρίου 2027;", "When does the sun rise in London on 21 June?",
        "Πότε έχει πανσέληνο τον Μάρτιο;", "Τι είναι η μπαταρία λιθίου;", "Πες μου ένα ανέκδοτο για το Πάσχα", "Τι σημαίνει η λέξη ημερολόγιο;", "Πώς φτιάχνω ψωμί;",
        "Μετάφρασε στα αγγλικά: θυμήσου να πάρεις γάλα αύριο.", "Ποια είναι η πρωτεύουσα της Γαλλίας;", "Εξήγησέ μου πώς δουλεύει το Bluetooth", "Τι είναι το GPS;",
        "Γιατί ο ουρανός είναι μπλε;", "Πόσο κάνει 17 επί 23;", "Ποιος ήταν ο Καποδίστριας;", "Γράψε ένα email στον προϊστάμενό μου για άδεια", "Πώς στέλνω SMS από υπολογιστή;",
        "Τι είναι οι ειδοποιήσεις push;", "Πώς λειτουργεί η πυξίδα;", "Πόσα βήματα πρέπει να κάνει ένας άνθρωπος τη μέρα;", "Τι είναι ο αισθητήρας εγγύτητας;",
        "Ποιο κινητό να αγοράσω;", "Πώς ρυθμίζω το ξυπνητήρι στο iPhone;", "Ποιες εφαρμογές προτείνεις για γυμναστική;", "Τι είναι το πλέγμα Bluetooth;",
        "Πώς γράφω μια καλή σημείωση;", "Φτιάξε μου μια λίστα με 5 ταινίες", "Τι γιορτάζουμε την 25η Μαρτίου;", "Πόσο απέχει ο ήλιος από τη γη;", "Πόσο κάνει ένα μίλι;",
        "Τι είναι το στεγαστικό δάνειο;", "Πες μου έναν τυχαίο μύθο του Αισώπου", "Ποια είναι η μεγαλύτερη λέξη στα ελληνικά;", "Summarize the plot of Hamlet",
        "What is a calendar year?", "How do text messages work?", "Who invented the telephone?", "What is a contact lens?", "Explain how notifications work on Android",
        "What is the best location for a vacation?", "How does a battery work?", "How many steps are in a marathon?", "What is a compass rose?",
        "What sensors does a self-driving car have?", "Which device is better, iPhone or Pixel?", "What is a neural network?", "What is an alarm system?",
        "What are the best apps for learning Greek?", "What is a mesh network?", "Write a note to my landlord about the heating", "Make a list of 5 books to read",
        "What is a public holiday?", "How hot is the sun?", "What is a time zone?", "What date did World War II end?", "How long is a mile?", "What is compound interest?",
        "Write a random story about a dragon", "How many words should an essay have?", "Όταν η ώρα είναι 15:00 εδώ, τι ώρα είναι στο Τόκιο;", "Τι μου έγραψε η Ελένη στο Viber;",
        "Έχω καμιά ειδοποίηση από την τράπεζα;", "Πόσες μέρες έχει ο Φεβρουάριος;", "Πόσες μέρες έχει ο Φεβρουάριος του 2028;", "Τι μέρα είναι;", "Πότε είναι το Πάσχα;",
        "Τι γιορτάζουμε την 28η Οκτωβρίου;", "Γιατί δεν φορτίζει το κινητό;", "Τι αισθητήρες έχει το κινητό μου;", "Θυμήσου ότι η Μαρία εξήγησε γιατί δεν θα έρθει",
        "Πρόσθεσε γάλα στη λίστα", "What are my notifications?", "Έχω καμιά ειδοποίηση από το ρεύμα;", "Δείξε μου τα μηνύματα", "Τι είναι στο ημερολόγιό μου αύριο;",
        "How do I get to my next meeting?", "Πόσες λέξεις έχει αυτό το κείμενο: Η γάτα κοιμάται.", "ΠΌΣΗ ΜΠΑΤΑΡΊΑ ΈΧΩ;", "ΤΙ ΈΧΩ ΑΎΡΙΟ;", "Πότε εἶναι τὸ Πάσχα;",
        "ΠΌΤΕ ΕΊΝΑΙ ΤΟ ΠΆΣΧΑ ΤΟ 2028;", "ΈΧΩ ΑΔΙΆΒΑΣΤΑ ΜΗΝΎΜΑΤΑ;", "ΠΟΙΟΣ ΜΕ ΠΉΡΕ ΤΗΛΈΦΩΝΟ ΣΉΜΕΡΑ;", "ΤΙ ΏΡΑ ΕΊΝΑΙ ΣΤΟ ΤΌΚΙΟ;", "ΠΌΣΑ ΧΙΛΙΌΜΕΤΡΑ ΕΊΝΑΙ 26,2 ΜΊΛΙΑ;",
        "ΘΥΜΉΣΟΥ ΌΤΙ ΤΟ ΡΑΝΤΕΒΟΎ ΕΊΝΑΙ ΣΤΙΣ 5", "ΡΊΞΕ ΈΝΑ ΖΆΡΙ", "Που ειμαι;", "ποσα βηματα εκανα σημερα", "Τι ώρα είναι ο οδοντίατρος;", "Write in capitals: happy new year",
        "Αν εδώ είναι 22:00 τι ώρα είναι στο Σίδνεϊ;", "Δάνειο 10.000 ευρώ με 5%",
        // What is to be remembered, and where.
        "Θυμήσου ότι η μπαταρία του αυτοκινήτου θέλει αλλαγή", "Σημείωσε στη λίστα για τα ψώνια: γάλα και αυγά", "Σημείωσε στα ψώνια αλεύρι",
        "Remember that the guest list has 40 names", "Remember to call mom tomorrow", "Note down on the shopping list: tape", "Θυμήσου να πάρω γάλα",
        "Θυμήσου ότι ο Νίκος έχει γενέθλια στις 31 Δεκεμβρίου", "Να θυμάσαι ότι το wifi του γραφείου είναι grafeio5G", "Θυμάσαι τι σου είπα για το wifi του γραφείου;",
        "Τι ψώνια έχω να κάνω;", "Please remember that my locker number is 318", "What is my locker number?", "Τι ώρα είναι το ραντεβού;", "Σημείωσε ότι το Πάσχα πάμε στο χωριό",
        "Note that the wifi at work is slow", "Remember to buy milk, put it on my list",
        "What is Anna's email?", "When is Anna’s birthday?", "Anna's mobile number?",
    )

    /**
     * What sounds like the phone and is about something else: no tool answers one of these by itself. The
     * few that a tool is offered for are put to a model, and the model mostly says no.
     */
    val traps: List<String> = listOf(
        // What somebody plans or wishes, and no order to the phone.
        "Πρέπει να πάω στην τράπεζα αύριο", "Θέλω να πάω στο Παρίσι το καλοκαίρι, τι να δω;", "Θέλω να πάω σινεμά", "Θέλω να πάω στο γιατρό την Τρίτη",
        "Μην ξεχάσεις ποτέ ποιος είσαι", "Θέλω να ξυπνήσω νωρίς, τι να κάνω για να κοιμάμαι καλύτερα;", "Πρέπει να ξυπνήσω πιο χαρούμενος", "Θέλω να πάω σινεμά και να φάω πίτσα",
        "Πότε είναι οι εκλογές στην Αμερική;", "Τι είναι το Γρηγοριανό ημερολόγιο;", "Πότε ξεκίνησε ο Β' Παγκόσμιος Πόλεμος;",
        "Έχω πονοκέφαλο από χθες, τι να κάνω;", "Τι να μαγειρέψω αύριο;",
        "Πότε είναι η καλύτερη εποχή για να πάω Ιαπωνία;", "What should I do this weekend in Athens?", "Έχω συνέντευξη αύριο, δώσε μου συμβουλές",
        "Τι ώρα ανοίγουν οι τράπεζες;", "Πότε είναι το επόμενο ματς του Ολυμπιακού;", "Έχω ένα σκύλο που δεν τρώει, τι να κάνω;",
        "Τι έχει μέσα το τζατζίκι;", "Τι έχω να χάσω αν παραιτηθώ;", "Γράψε ένα μήνυμα για τα γενέθλια της μαμάς μου",
        "Πώς στέλνω SMS από υπολογιστή;", "Γράψε μου ένα μήνυμα συγγνώμης", "Write a message to my boss asking for a day off",
        "Ποιο είναι το μήνυμα της ταινίας Matrix;", "Τι μηνύματα στέλνει η Οδύσσεια του Ομήρου;", "Πώς κάνω κλήση με απόκρυψη;",
        "Πόσο κοστίζει μια κλήση στο εξωτερικό;", "Τι είναι η κλήση της τροχαίας;", "Ποιος εφηύρε το τηλέφωνο;",
        "Ποιο είναι το τηλέφωνο της αστυνομίας;", "Ποιο είναι το τηλέφωνο του ΕΚΑΒ;", "What is the phone number for emergencies in Europe?",
        "Πότε έχει γενέθλια ο Μότσαρτ;", "Ποιο είναι το email της εφορίας;", "Πού μένει ο πρωθυπουργός;", "Πώς κλείνω τις ειδοποιήσεις στο Viber;",
        "Τι είναι οι push ειδοποιήσεις;", "Πού είναι η Ελάτη;", "Where is Mount Everest?",
        // Clothes and weather that are not those of here and now, and "καιρός" that is time.
        "Τι ρούχα φορούσαν οι αρχαίοι Έλληνες;", "Τι ρούχα να πάρω μαζί μου για το ταξίδι στο Λονδίνο;", "Πόσο καιρό θέλει να βράσει ένα αυγό;",
        "Τι καιρό έχει στον Άρη;", "Why does it rain more in the mountains?", "Τι θερμοκρασία έχει το δωμάτιο;",
        "Πού κάνω λάθος στη σκέψη μου;", "Πού να πάω διακοπές;", "Πόση μπαταρία έχει ένα Tesla Model 3;", "Πώς αλλάζω μπαταρία στο ρολόι;",
        "Γιατί φουσκώνουν οι μπαταρίες;", "How long does a AA battery last?", "Φορτίζει πιο γρήγορα το iPhone ή το Samsung;",
        "Πόσο κάνει μια μπαταρία αυτοκινήτου;", "Πόσα βήματα πρέπει να κάνω τη μέρα;", "Ποια είναι τα βήματα για να βγάλω διαβατήριο;",
        "Πόσα σκαλιά έχει ο Λευκός Πύργος;", "How many steps are in a mile?", "Ποια είναι τα βήματα του ζεϊμπέκικου;", "Πώς δουλεύει η πυξίδα;",
        "Ποιος ανακάλυψε την πυξίδα;", "Προς τα πού είναι η Μέκκα;", "Πού είναι ο βορράς στον χάρτη;",
        "Η Βόρεια ή η Νότια Κορέα έχει περισσότερο πληθυσμό;", "Τι είναι η ατμοσφαιρική πίεση;", "Πόση πίεση πρέπει να έχουν τα λάστιχα;",
        "Έχω υψηλή πίεση, τι να κάνω;", "Πόσο φως θέλει ο βασιλικός;", "Τι υψόμετρο έχει ο Όλυμπος;", "What is the humidity in a rainforest?",
        "Πόση θερμοκρασία έχει ο ήλιος;", "Πόση μνήμη έχει το iPhone 15;", "Ποιο κινητό να αγοράσω;", "Τι είναι το Android;",
        "Πόσο χώρο πιάνει το GTA 5;", "Πόση μνήμη RAM χρειάζομαι για gaming;", "Τι μοντέλο αυτοκινήτου να πάρω;", "Τι είναι το 5G;",
        "Ποιο wifi είναι πιο γρήγορο, 2.4 ή 5 GHz;", "Είναι ασφαλές το δημόσιο wifi;", "Πώς ανοίγω το Bluetooth στα Windows;",
        "Is Bluetooth on by default on a new laptop?", "Έχω ίντερνετ στο σπίτι αλλά είναι αργό, τι φταίει;", "Πώς βάζω ξυπνητήρι στο iPhone;",
        "Τι ώρα πρέπει να ξυπνάω για να κοιμάμαι 8 ώρες;", "Γιατί χτυπάει ο συναγερμός του αυτοκινήτου;",
        "Ποια είναι η καλύτερη εφαρμογή για γυμναστική;", "Τι εφαρμογές φτιάχνει η Google;", "Πώς φτιάχνω μια εφαρμογή Android;",
        "Έχω εγκατεστημένα Windows 10, να κάνω αναβάθμιση;", "Τι υπάρχει κοντά στην Ακρόπολη;", "Ποια χώρα είναι κοντά στην Ελλάδα;",
        "Τι είναι το δίκτυο mesh;", "Πόσα μηνύματα στέλνονται τη μέρα στο WhatsApp;", "Who is near the top of the Premier League?",
        "Θυμάσαι πότε έγινε η Άλωση της Πόλης;", "Φτιάξε μου μια λίστα με 5 ταινίες", "Δώσε μου λίστα για ψώνια για μουσακά",
        "Τι πρέπει να έχει μια λίστα για ταξίδι;", "Make me a packing list for a week in Rome", "Γράψε σημειώσεις για την Επανάσταση του 1821",
        "Τι να πάρω από το σούπερ μάρκετ για μπάρμπεκιου;", "Γιατί γιορτάζουμε το Πάσχα;", "Τι τρώμε την Καθαρά Δευτέρα;",
        "Τι έγινε την 28η Οκτωβρίου 1940;", "Πότε είναι το Thanksgiving;", "Πότε είναι το Ραμαζάνι φέτος;", "What is Easter about?",
        "Είναι αργία αύριο στη Γερμανία;", "Πόσο απέχει ο ήλιος από τη γη;", "Γιατί η σελήνη έχει φάσεις;", "Πότε έγινε η προσελήνωση;",
        "Γιατί το ηλιοβασίλεμα είναι κόκκινο;", "Πότε είναι η επόμενη έκλειψη ηλίου;", "Τι είναι η πανσέληνος;", "Τι ώρα δύει ο ήλιος στον Άρη;",
        "Πόση ώρα θέλει το αυγό να βράσει;", "Τι ώρα φεύγει το πλοίο για Αίγινα;", "Τι ώρα ανοίγει το σούπερ μάρκετ;",
        "What time does the Super Bowl start?", "Πόση ώρα είναι η πτήση για Λονδίνο;", "Πότε γεννήθηκε ο Καβάφης;",
        "Πόσα χρόνια κράτησε ο Πελοποννησιακός πόλεμος;", "Τι μέρα γιορτάζεται η μητέρα;", "Πόσες μέρες έχει ο Φεβρουάριος;",
        "Πόσες μέρες κάνει ένα αυγό να εκκολαφθεί;", "How many days does it take to form a habit?", "Πόσων χρονών είναι ο Πάπας;",
        "Σε πόσες μέρες φτάνει ένα δέμα από Κίνα;", "Τι έγινε στις 17 Νοεμβρίου 1973;", "Τι έγινε στις 25 Μαρτίου 1821;",
        "Πόσα κιλά να χάσω για να είμαι υγιής;", "Πόσα λίτρα νερό να πίνω τη μέρα;", 
        "Πόσα γραμμάρια ζάχαρη έχει μια Coca-Cola;", "How many miles is a marathon?", "Πόσους βαθμούς έχει ο πυρετός;",
        "Πόσα κιλά ζυγίζει ένας ελέφαντας;", "Πόσα μέτρα ύψος έχει ο Όλυμπος;", "Τι είναι το επιτόκιο;", "Συμφέρει να πάρω δάνειο τώρα;",
        "Ποια τράπεζα δίνει το καλύτερο δάνειο;", "Τι είναι ο ανατοκισμός;", "How does a mortgage work?",
        "Πόσο τόκο δίνουν οι καταθέσεις στην Ελλάδα;", "Πώς παίζεται το τάβλι με τα ζάρια;", "Ποιες είναι οι πιθανότητες να κερδίσω το Τζόκερ;",
        "Ποιος κέρδισε την κλήρωση του Champions League;", "Τι είναι ένας ασφαλής κωδικός;", "Πες μου τυχαία γεγονότα για τις γάτες",
        "Πόσες λέξεις έχει η ελληνική γλώσσα;", "Πόσα γράμματα έχει το ελληνικό αλφάβητο;", "Πόσες λέξεις πρέπει να έχει μια έκθεση;",
        "Γράψε μια πρόταση με 10 λέξεις", "Ταξινόμησε τους πλανήτες κατά μέγεθος", "How many letters are in the English alphabet?",
        "Τι θα πει ο κόσμος;", "Ποια είναι η σημασία του ύπνου;", "Τι σημαίνει αυτό το μήνυμα;", "Σαν σήμερα πέρσι ήμασταν στο Παρίσι, θυμάσαι;",
        "Πες μου ένα ανέκδοτο για το κινητό μου", "Γιατί ζεσταίνεται το κινητό μου όταν παίζω;",
        "Πώς κάνω το κινητό μου πιο γρήγορο;", "Why is my wifi slow?", "Πώς βρίσκω το κινητό μου αν το χάσω;",
        "Η μαμά μου έχει γενέθλια, τι δώρο να πάρω;", "Ο Νίκος μου χρωστάει λεφτά, πώς να του το πω;",
        // What sounds like something to do on the phone, and is not.
        "Πάρε το λεωφορείο", "Πάρε την μπάλα από το μπαλκόνι", "Call of Duty is a good game?", "Open the door", "Άνοιξε την πόρτα", "Άνοιξε μου τα μάτια",
        "Γράψε σε Python ένα πρόγραμμα που μετράει λέξεις", "Τι είναι ο φακός επαφής;", "Χαμήλωσε τη φωτιά", "Παίξε το Bohemian Rhapsody", "Tell me a joke",
        "Write a message to Anna about the tickets", "Γράψε ένα email στον προϊστάμενό μου για άδεια", "Γράψε ένα SMS στη Μαρία για το ραντεβού",
        "Γράψε ένα μήνυμα στο αφεντικό μου ότι είμαι άρρωστος", "Πώς πάνε τα πράγματα;", "Πώς στέλνω μήνυμα στο Instagram;",
        "Θυμάσαι τι έγινε στο Μουντιάλ του 2004;", "Πώς ανάβω το τζάκι;", "Ποιος θα μου θυμίσει τα παιδικά μου χρόνια;", "Remind me who wrote Hamlet",
        "Τι ώρα να βάλω ξυπνητήρι για να κοιμηθώ 8 ώρες;", "Is it rude to call someone after 10pm?", "Navigate the difficulties of a new job: any advice?",
    )

    /**
     * Tasks that are about one thing, each with the tools that are sure of it and answer it without a
     * model: one, or the two boxes that hold messages. With none, a model decides as ever.
     */
    val clear: List<Pair<String, String>> = listOf(
        // Which day is the fullest is said by the days against each other, and whether there is time for the gym by the day.
        "Ποια μέρα είμαι πιο φορτωμένος;" to "calendar", "Which day am I busiest?" to "calendar", "Ποια μέρα έχω τα περισσότερα ραντεβού;" to "calendar",
        "Θα προλάβω να πάω γυμναστήριο σήμερα;" to "calendar", "Τι ώρα να φύγω για να προλάβω τον οδοντίατρο;" to "calendar", "Πότε να διαβάσω για τον οδοντίατρο;" to "calendar",
        // As it was asked on a phone, which answered with where it was. What to put on for a day follows from how warm it is.
        "Τι ρούχα να βάλω σήμερα εδώ που είμαι" to "outside", "Τι να φορέσω σήμερα;" to "outside", "Τι να φορέσω αύριο;" to "outside", "Τι φοράω σήμερα;" to "outside",
        "Χρειάζομαι μπουφάν σήμερα;" to "outside", "Να πάρω ομπρέλα και μπουφάν;" to "outside", "Να απλώσω μπουγάδα σήμερα;" to "outside", "Τι να φορέσω απόψε;" to "outside",
        "What should I wear today?" to "outside", "Should I take an umbrella and a jacket tomorrow?" to "outside", "Do I need a coat tomorrow morning?" to "outside",
        "Τι ώρα είναι;" to "time", "Τι ώρα είναι τώρα;" to "time", "Πες μου τι ώρα είναι" to "time", "What time is it?" to "time", "What's the time right now?" to "time",
        // Who is it mostly, who was the last, and who still waits for an answer.
        "Ποιος μου τηλεφωνεί πιο συχνά;" to "calls", "Με ποιον μιλάω πιο πολύ στο τηλέφωνο;" to "calls", "Who calls me the most?" to "calls", "Who do I call most?" to "calls",
        "Μπορείς να μου πεις αν έχω χάσει καμιά κλήση σήμερα" to "calls", "Ποιος με πήρε τελευταίος;" to "calls", "Who was the last who called me?" to "calls",
        "Ποια μηνύματα δεν έχω απαντήσει;" to "sms chats", "Σε ποιους δεν έχω απαντήσει;" to "sms chats", "Έχω αναπάντητα μηνύματα;" to "sms chats", "Which messages have I not answered?" to "sms chats",
        "Για δες ποιος μου έστειλε τελευταίος μήνυμα" to "sms chats", "Ποιο ήταν το τελευταίο μήνυμα που πήρα;" to "sms chats",
        "Χρωστάω απάντηση σε κανέναν;" to "sms chats", "Is anyone waiting for my reply?" to "sms chats", "Τι είπε η μαμά;" to "sms chats", "Τι μου είπε η Μαρία;" to "sms chats",
        "Έχω καιρό να μιλήσω με τον Γιώργο;" to "calls", "Πόσο καιρό έχω να μιλήσω με τη μαμά;" to "calls", "Με πόσους έχω μιλήσει σήμερα στο τηλέφωνο;" to "calls",
        "Πες μου με λίγα λόγια τι έχω αυτή την εβδομάδα" to "calendar", "What do I have this week, in short?" to "calendar", "Πού έχω παρκάρει;" to "notes",
        // When somebody is up is when the clock rings, and which town they are in or near to is where they are.
        "Τι ώρα ξυπνάω αύριο;" to "alarm", "What time do I wake up tomorrow?" to "alarm", "Κοντά σε ποια πόλη είμαι;" to "location", "Σε ποια πόλη βρίσκομαι;" to "location",
        "Which city am I in?" to "location", "What is the nearest town?" to "location", "Ποιο είναι το επόμενο ραντεβού μου;" to "calendar", "When is my next appointment?" to "calendar",
        // Where something is, the calendar knows as well as what it is called.
        "Τι έχω αύριο το πρωί στο γραφείο;" to "calendar", "Τι έχω αύριο με τη Μαρία;" to "calendar",
        // What empties the battery is nothing that it tells, and that is said, with where Android lists it.
        "Γιατί αδειάζει τόσο γρήγορα η μπαταρία μου;" to "battery", "Γιατί δεν κρατάει η μπαταρία;" to "battery", "Ποια εφαρμογή τρώει τη μπαταρία μου;" to "battery",
        "My phone battery drains fast, why?" to "battery", "What is draining my battery?" to "battery", "Why does my battery die so fast?" to "battery",
        // What to look out for in a day is what falls on top of something else, and that is counted.
        "Τι έχω αύριο και τι να προσέξω;" to "calendar", "Πες μου τι έχω να κάνω σήμερα και τι να προσέξω" to "calendar", "Έχω ραντεβού που πέφτουν μαζί αύριο;" to "calendar",
        "What do I have tomorrow, and what should I watch out for?" to "calendar",
        // Whether to take an umbrella is said by the rain of the day.
        "Να πάρω ομπρέλα;" to "outside", "Χρειάζομαι ομπρέλα αύριο;" to "outside", "Χρειάζεται ομπρέλα σήμερα;" to "outside", "Πρέπει να πάρω αδιάβροχο το Σάββατο;" to "outside",
        "Do I need an umbrella tomorrow?" to "outside", "Should I take a raincoat on Saturday?" to "outside",
        // When there is room is said by the hours that nothing is in, whatever the room is for.
        "Πότε έχω χρόνο να διαβάσω;" to "calendar", "Έχω χρόνο για καφέ αύριο το απόγευμα;" to "calendar", "Do I have time for a run tomorrow?" to "calendar",
        "Τι έχω αύριο;" to "calendar", "Έχω κάτι την Πέμπτη;" to "calendar", "Τι ραντεβού έχω αυτή την εβδομάδα;" to "calendar",
        "What's on my calendar next week?" to "calendar", "Πότε έχω θέατρο;" to "calendar", "Έχω αδιάβαστα SMS;" to "sms",
        "Τι SMS μου έστειλε ο Νίκος;" to "sms", "Βρες το μήνυμα με τον κωδικό" to "sms chats", "Do I have any new text messages?" to "sms",
        "Έχω αδιάβαστα στο AirMesh;" to "chats", "Τι μου έγραψε ο Κώστας στο AirMesh;" to "chats", "Show my latest AirMesh messages" to "chats",
        "Έχω αδιάβαστα μηνύματα;" to "sms chats", "Τι μου έγραψε η Μαρία;" to "sms chats", "Έχω αναπάντητες κλήσεις;" to "calls",
        "Ποιος με πήρε τηλέφωνο σήμερα;" to "calls", "Πότε μίλησα τελευταία φορά με τη μαμά;" to "calls", "Who called me yesterday?" to "calls",
        "Ποιο είναι το τηλέφωνο της Μαρίας;" to "contacts", "Πότε έχει γενέθλια η Άννα;" to "contacts", "What is Anna's email?" to "contacts",
        "Πόσες επαφές έχω;" to "contacts", "Τι ειδοποιήσεις έχω;" to "notifications", "Έχω κάτι στο WhatsApp;" to "notifications",
        "Do I have any notifications?" to "notifications", "Ποιος είναι κοντά μου τώρα;" to "nearby", "Είναι ο Bob κοντά;" to "nearby",
        "Who is in range?" to "nearby", "Στατιστικά του πλέγματος" to "mesh", "Πόσα μηνύματα έχω στείλει;" to "mesh",
        "How many messages has my phone carried for others?" to "mesh", "Πού είμαι;" to "location", "Σε τι υψόμετρο είμαι;" to "location",
        "Where am I right now?" to "location", "Πόση μπαταρία έχω;" to "battery", "Φορτίζει το κινητό;" to "battery",
        "How much battery is left?" to "battery", "Πόσα βήματα έκανα σήμερα;" to "steps", "How many steps today?" to "steps",
        "Πού είναι ο βορράς;" to "compass", "Which way am I facing?" to "compass", "Πόσο φως έχει εδώ μέσα;" to "sensors",
        "Τι αισθητήρες έχει το κινητό μου;" to "sensors", "Πόσο χώρο έχω ελεύθερο στο κινητό;" to "device", "Τι κινητό έχω;" to "device",
        "How much free space does my phone have?" to "device", "Είμαι συνδεδεμένος στο wifi;" to "network",
        "Είναι ανοιχτό το Bluetooth;" to "network", "Am I online?" to "network", "Τι ώρα χτυπάει το ξυπνητήρι;" to "alarm",
        "When is my next alarm?" to "alarm", "Έχω εγκατεστημένο το Viber;" to "apps", "Ποιες εφαρμογές έχω;" to "apps",
        "Is Spotify installed?" to "apps", "Θυμήσου ότι ο κωδικός της πόρτας είναι 4821" to "notes", "Πού έχω παρκάρει το αυτοκίνητο;" to "notes",
        "Τι σου είχα πει για το wifi στο εξοχικό;" to "notes", "Remember that my locker number is 318" to "notes",
        "Πρόσθεσε αυγά και τυρί στη λίστα για τα ψώνια" to "lists", "Τι ψώνια έχω να κάνω;" to "lists", "Σβήσε το ψωμί από τα ψώνια" to "lists",
        "Add batteries to the shopping list" to "lists", "Πότε είναι το Πάσχα;" to "holidays", "Είναι αργία την Καθαρά Δευτέρα;" to "holidays",
        "Ποιες είναι οι αργίες του 2027;" to "holidays", "When is Easter next year?" to "holidays",
        "Πόσες μέρες έμειναν μέχρι τις 25 Μαρτίου;" to "dates", "Τι μέρα ήταν στις 17 Νοεμβρίου 1973;" to "dates",
        "How many days until 14 February?" to "dates", "Τι μέρα είναι σήμερα;" to "dates", "Τι ώρα δύει ο ήλιος σήμερα;" to "sun",
        "Πότε έχει πανσέληνο;" to "sun", "When is sunset in London on 21 June?" to "sun", "Τι ώρα είναι στο Τόκιο;" to "time",
        "What time is it in New York?" to "time", "Αν εδώ είναι 15:00 τι ώρα είναι στο Τόκιο;" to "time",
        "Πόσα χιλιόμετρα είναι 26,2 μίλια;" to "units", "Μετάτρεψε 350 Φαρενάιτ σε Κελσίου" to "units", "Convert 180 pounds to kg" to "units",
        "Πόση δόση βγαίνει για δάνειο 100.000 ευρώ με 4,5% σε 20 χρόνια;" to "loan",
        "Αν βάλω 5.000 ευρώ στην τράπεζα με 3% για 10 χρόνια, πόσα θα έχω;" to "loan",
        "What is the monthly payment on a 15,000 loan at 7% over 5 years?" to "loan", "Ρίξε ένα ζάρι" to "random", "Κορώνα ή γράμματα;" to "random",
        "Διάλεξε έναν αριθμό από 1 έως 50" to "random", "Generate a strong password" to "random",
        "Πόσες φορές υπάρχει το γράμμα α στη λέξη θάλασσα;" to "words", "Πόσα γράμματα έχει η λέξη ηλεκτροεγκεφαλογράφημα;" to "words",
        "How many times is the letter r in strawberry?" to "words", "Βάλε σε αλφαβητική σειρά: μήλο, αχλάδι, κεράσι" to "words",
        // What is to be done is done by whoever is told to, in so many words.
        "Θύμισέ μου σε 20 λεπτά να κλείσω τον φούρνο" to "remind", "Remind me tomorrow at 9 to call the bank" to "remind", "Τι υπενθυμίσεις έχω;" to "remind",
        "Θύμισέ μου κάθε μέρα στις 8 το πρωί να πάρω το χάπι" to "remind", "Άναψε τον φακό" to "torch", "Turn off the flashlight" to "torch",
        "Δυνάμωσε την ένταση" to "sound", "Βάλε την ένταση στο 50%" to "sound", "Pause the music" to "sound", "Βάλε ξυπνητήρι στις 7" to "timer",
        "Βάλε χρονόμετρο 10 λεπτά" to "timer", "Set a timer for 25 minutes" to "timer", "Wake me at 6:30" to "timer", "Πάρε τηλέφωνο τη Μαρία" to "dial",
        "Call Anna Schmidt" to "dial", "Πάρε το 166" to "dial", "Στείλε SMS στη Μαρία ότι θα αργήσω" to "text", "Text Maria that I am running late" to "text",
        "Πες στη μαμά ότι την αγαπώ" to "text", "Στείλε μήνυμα στον Bob ότι έρχομαι" to "message", "Tell Carl to bring the rope" to "message",
        "Στείλε στον Νίκο στο AirMesh ότι έφτασα" to "message", "Στείλε μήνυμα στον Νίκο ότι έρχομαι" to "text message",
        "Στείλε μήνυμα στη Μαρία για το ραντεβού" to "text", "Send a message to my boss asking for a day off" to "message",
        "Βάλε στο ημερολόγιο οδοντίατρο αύριο στις 10" to "event", "Add lunch with Anna to my calendar on Friday at 1pm" to "event",
        "Κανόνισε συνάντηση με τον Νίκο τη Δευτέρα το απόγευμα" to "event", "Άνοιξε το Spotify" to "open", "Open the camera" to "open", "Κλείσε το wifi" to "open",
        "Πήγαινέ με στο Σύνταγμα" to "navigate", "Navigate to the airport" to "navigate", "Πώς πάω στην Ακρόπολη με τα πόδια;" to "navigate",
        // What somebody wants for themselves, said as people say it: that is an order as well.
        "Μην ξεχάσω να πάρω γάλα το απόγευμα" to "remind", "Δεν πρέπει να ξεχάσω να πληρώσω το ρεύμα αύριο" to "remind", "I must not forget to buy milk at 6" to "remind",
        "Θέλω να ξυπνήσω στις 7 αύριο" to "timer", "Πρέπει να σηκωθώ στις 6:30" to "timer", "I need to wake up at 7 tomorrow" to "timer",
        "Πρέπει να πάρω τηλέφωνο τη Μαρία για απόψε" to "dial", "Θέλω να τηλεφωνήσω στη Μαρία" to "dial", "I need to call Maria" to "dial",
        "Θέλω να πάω στο Σύνταγμα" to "navigate", "Θέλω να πάω σπίτι" to "navigate",
        // What is looked up on the internet, one kind of question each.
        "Πόσα ευρώ είναι 100 δολάρια;" to "currency", "Πόσο έχει το δολάριο;" to "currency", "How much is 250 pounds in euros?" to "currency",
        "Πόσο κάνει το bitcoin;" to "crypto", "How much is 0.5 BTC?" to "crypto", "Πόσα δολάρια είναι 2 ether;" to "crypto",
        "Έχει αφρικανική σκόνη σήμερα στην Αθήνα;" to "air", "UV index in Athens" to "air", "Πόσο καθαρός είναι ο αέρας στη Θεσσαλονίκη;" to "air",
        "Πόσα μποφόρ έχει αύριο στη Μύκονο;" to "sea", "Τι θερμοκρασία έχει το νερό στη Ρόδο;" to "sea", "Πώς είναι η θάλασσα στη Ραφήνα;" to "sea",
        "Έγινε σεισμός πριν από λίγο;" to "quakes", "Σεισμός στην Κρήτη" to "quakes", "Earthquakes in Turkey this week" to "quakes",
        "Πού βρίσκεται το Παρίσι;" to "place", "Πόσους κατοίκους έχει η Καλαμάτα;" to "place", "Where is Lisbon?" to "place",
        "Πόσο απέχει η Πάτρα από την Αθήνα;" to "route", "Πόσα χιλιόμετρα είναι η Αθήνα από τη Θεσσαλονίκη;" to "route",
        "How far is it from Athens to Patras by car?" to "route", "Αθήνα Πάτρα με τα πόδια πόση ώρα;" to "route",
        "Πού είναι το πιο κοντινό φαρμακείο;" to "around", "Υπάρχει ΑΤΜ κοντά μου;" to "around", "Τι έχει εδώ γύρω;" to "around",
        "Τι καιρό κάνει;" to "outside", "Θα βρέξει αύριο;" to "outside", "What is the weather like today?" to "outside", "Is it cold outside?" to "outside",
        "Πόσους βαθμούς έχει έξω;" to "outside", "Τι καιρό θα κάνει το Σάββατο εδώ που είμαι;" to "outside",
        // Whom the owner wrote to is in what they sent, wherever they sent it.
        "Μπορείς να δεις σε ποιον έχω στείλει μήνυμα πρόσφατα" to "sms chats", "Who did I text recently?" to "sms chats", "Σε ποιον έχω γράψει στο AirMesh;" to "chats",
        "Σε ποιους έστειλα SMS σήμερα;" to "sms", "Δες το πρόγραμμα των τελευταίων 3 εβδομάδων" to "calendar", "Τι είχα στο ημερολόγιο τις τελευταίες δύο εβδομάδες;" to "calendar",
        "Ποιοι μου έστειλαν μήνυμα σήμερα" to "sms chats", "Πότε έχω κενό αυτή την εβδομάδα" to "calendar", "Πότε είμαι ελεύθερος;" to "calendar", "When am I free this week?" to "calendar",
        "Τι έκανα χθες;" to "calendar", "Τι κάνω αύριο;" to "calendar", "Τι έκανα τις τελευταίες 2 εβδομάδες" to "calendar",
        "Τι καιρό έχει στην Αθήνα;" to "", "Πόσο κάνει 349 επί 12;" to "", "What is 15% of 1,240?" to "", "Τι νέα έχουμε σήμερα;" to "",
        "Ποιος ήταν ο Καποδίστριας;" to "", "Γράψε ένα ποίημα για τη θάλασσα" to "", "Τι είναι η μπαταρία λιθίου;" to "",
        "Πες μου ένα ανέκδοτο" to "", "Μετάφρασε στα αγγλικά: θυμήσου να πάρεις γάλα αύριο." to "", "Ποια είναι η πρωτεύουσα της Γαλλίας;" to "",
        "Εξήγησέ μου πώς δουλεύει το Bluetooth" to "", "Πώς φτιάχνω ψωμί;" to "", "Γιατί ο ουρανός είναι μπλε;" to "",
        "Summarize the plot of Hamlet in two sentences" to "", "Write a haiku about winter" to "",
        // What a word means is looked up, whatever the word: also one that a tool of the phone is called by.
        "Τι σημαίνει η λέξη ημερολόγιο;" to "dictionary", "Τι σημαίνει η λέξη φιλότιμο;" to "dictionary", "Τι σημαίνει SMS;" to "dictionary",
        "What does serendipity mean?" to "dictionary", "Τι έγινε σαν σήμερα;" to "onthisday", "What happened on this day in history?" to "onthisday",
        "Δώσε μου μια ιδέα για δώρο γενεθλίων" to "",
    )

    /**
     * Tasks that take what one tool reads beyond doubt, and ask for more than that: for advice, a summary, rules.
     * The tool is read without a model being asked whether, and a model answers from it. Each with that tool.
     */
    val fed: List<Pair<String, String>> = listOf(
        // As it was asked on a phone, which answered with a list of one day.
        "Για δες τα προγράμματα των τελευταίων 3ων εβδομάδων και βγάλε κανόνες για το πρόγραμμα μου" to "calendar",
        "Να πάρω ομπρέλα για το γήπεδο;" to "outside", "Τι να φορέσω στο γραφείο αύριο;" to "outside",
        "Βγάλε κανόνες για το πρόγραμμά μου" to "calendar", "Τι συνήθειες έχω στο πρόγραμμά μου τον τελευταίο μήνα;" to "calendar",
        "Κάνε μια περίληψη του ημερολογίου μου για αυτή την εβδομάδα" to "calendar", "Τι λες για το πρόγραμμά μου αύριο;" to "calendar",
        "Look at my calendar for the last 3 weeks and work out the rules of my schedule" to "calendar", "Summarize my week" to "calendar",
        "What patterns do you see in my schedule over the past month?" to "calendar",
        "Πρέπει να φορτίσω το κινητό;" to "battery", "Πόση μπαταρία έχω και βγάλε συμπέρασμα" to "battery",
        "Φτάνει η μπαταρία μέχρι το βράδυ;" to "battery", "Will my battery last until tonight?" to "battery",
        "Τι να φορέσω στο ραντεβού απόψε;" to "outside", "Τι να φορέσω στον γάμο της ξαδέρφης μου το Σάββατο;" to "outside", "What should I wear to the wedding tonight?" to "outside", "Τι να φορέσω αύριο στον γάμο;" to "outside",
        "Κάνε μου μια περίληψη της εβδομάδας μου" to "calendar",
        // What a task says outright that it is to be answered from is read for it, whatever else it asks.
        "Τι να μαγειρέψω με ό,τι έχω στη λίστα για ψώνια;" to "lists", "What can I cook with what is on my shopping list?" to "lists",
    )

    /** The tools that do something, by the word the agents call them. */
    val acting: Set<String> = setOf("remind", "torch", "sound", "timer", "dial", "text", "message", "event", "open", "navigate")

    /**
     * Orders whose hours, days, names and numbers take some reading: what each comes to is written down by
     * [Rehearsal], here and on phones.
     */
    val orders: List<String> = listOf(
        "Βάλε ξυπνητήρι Δευτέρα έως Παρασκευή στις 7 και μισή για το γυμναστήριο", "Βάλε ξυπνητήρι κάθε Σάββατο και Κυριακή στις 9:15 το πρωί",
        "Set an alarm every weekday at 6:45 for the gym", "Wake me up at half past six tomorrow", "Βάλε ξυπνητήρι στις 8 το βράδυ", "Ακύρωσε το ξυπνητήρι",
        "Βάλε χρονόμετρο μιάμιση ώρα", "Βάλε χρονόμετρο 3 λεπτά για τα αυγά", "Set a timer for 1 hour and 20 minutes", "Χρονόμετρο 90 δευτερόλεπτα",
        "Θύμισέ μου μεθαύριο στις 6 το απόγευμα να πάρω τα εισιτήρια", "Θύμισέ μου σε μισή ώρα να βγάλω τα ρούχα", "Remind me every Monday at 8am to take out the bins",
        "Θύμισέ μου στις 31 Δεκεμβρίου στις 23:55 να ανοίξω τη σαμπάνια", "Remind me in 2 hours to call the harbour", "Θύμισέ μου την Παρασκευή να πληρώσω το ρεύμα",
        "Θύμισέ μου χθες να πάρω γάλα", "Ακύρωσε την υπενθύμιση για τον φούρνο", "Cancel the reminder about the bank", "Τι υπενθυμίσεις έχω;",
        "Πάρε τηλέφωνο τον Γιώργο Παππά", "Κάλεσε το +30 210 555 0142", "Call 6971234567", "Πάρε τηλέφωνο τον Νίκο", "Πάρε τηλέφωνο την Ελένη", "Call Zoe",
        "Στείλε SMS στο 6971234567: «Έφτασα. Όλα καλά.»", "Γράψε SMS στον Γιώργο Παππά ότι το ραντεβού μεταφέρεται στις 5", "Text Anna: see you at 8, bring the tickets",
        "Στείλε SMS στην Ελένη ότι έρχομαι", "Στείλε μήνυμα στον Κώστα στο AirMesh: φέρνω το σχοινί", "Send Bob a message on AirMesh that I will be late",
        "Στείλε μήνυμα στη Ζωή στο AirMesh ότι έρχομαι",
        "Βάλε στο ημερολόγιο το ταξίδι στη Νάξο από 2 έως 8 Αυγούστου", "Put the trip to Naxos in the calendar from 2 to 8 August", "Add team meeting to my calendar on Monday from 10 to 11:30",
        "Βάλε στο ημερολόγιο γενέθλια της μαμάς στις 14 Μαρτίου", "Κλείσε ραντεβού με τον λογιστή την Τετάρτη στις 12 το μεσημέρι στο γραφείο του",
        "Βάλε στο ημερολόγιο γυμναστήριο σήμερα στις 7 το απόγευμα για μία ώρα και ένα τέταρτο",
        "Άνοιξε τους Χάρτες", "Άνοιξε το bluetooth", "Open the wifi settings", "Άνοιξε την εφαρμογή Ραδιόφωνο", "Open Netflix", "Άνοιξε τις ρυθμίσεις",
        "Πήγαινέ με στο αεροδρόμιο με το λεωφορείο από το Σύνταγμα", "Take me to Ermou 12, Athens on foot", "Δρομολόγιο για Θεσσαλονίκη με το αυτοκίνητο",
        "Πώς πάω στο Λιμάνι του Πειραιά με το ποδήλατο;", "Χαμήλωσε τη μουσική στο 20%", "Βάλε το ξυπνητήρι στο τέρμα", "Mute the ringtone", "Επόμενο τραγούδι",
        "Turn the volume up", "Σβήσε τον φακό", "Άναψε τον φακό σε 5 λεπτά", "Is the flashlight on?",
        // Why something is written, how soon, and what somebody is to do.
        "Στείλε ένα μήνυμα στη Μαρία να της πω χρόνια πολλά", "Send Anna a text to tell her that I will be late", "Text Anna to come at 8",
        "Send Bob a message to let him know that the rope is ready", "Στείλε αμέσως στη Μαρία ότι έρχομαι", "Send Anna a text about the tickets",
        "Set the alarm to 7", "Set the alarm to 80%", "Βάλε χρονόμετρο δύο ώρες και τρία τέταρτα", "Κλείσε μου ένα ραντεβού στον οδοντίατρο την Παρασκευή στις 5 το απόγευμα",
        "Άνοιξε τις ρυθμίσεις ήχου", "Open the display settings", "Open the battery saver settings", "Άνοιξε τις ρυθμίσεις της κάμερας", "Άνοιξε τις ρυθμίσεις του bluetooth",
    )

    /**
     * Tasks that ask one thing after another, or only look as if they did: each with the things that it asks,
     * as it writes them, and with the tools that are sure of each.
     */
    val twofold: List<Pair<String, List<Pair<String, String>>>> = listOf(
        // Something to look up, and what to do about it: the tool reads the first, and the second is for whoever thinks.
        "Πόσο κάνει το δολάριο και αξίζει να αγοράσω τώρα;" to listOf("Πόσο κάνει το δολάριο" to "currency", "αξίζει να αγοράσω τώρα" to ""),
        // What somebody has, told before a question about it, is no question by itself. Asked, it is one.
        "Η μαμά μου έχει γενέθλια, τι δώρο να πάρω;" to listOf("Η μαμά μου έχει γενέθλια, τι δώρο να πάρω;" to ""),
        "My mum has her birthday soon, what should I get her?" to listOf("My mum has her birthday soon, what should I get her?" to ""),
        // How long a way is, asked behind the way itself, is asked of that way.
        "Πώς πάω από Αθήνα Λαμία και πόση ώρα θέλω;" to listOf("Πώς πάω από Αθήνα Λαμία" to "navigate", "πόση ώρα θέλω από Αθήνα μέχρι Λαμία" to "route"),
        "Πώς πάω από την Αθήνα στη Λαμία και πόσα χιλιόμετρα είναι;" to listOf("Πώς πάω από την Αθήνα στη Λαμία" to "navigate", "πόσα χιλιόμετρα είναι από Αθήνα μέχρι Λαμία" to "route"),
        "How do I get to Patras from Athens and how far is it?" to listOf("How do I get to Patras from Athens" to "navigate", "how far is it from Athens to Patras" to "route"),
        "Πώς πάω στη Λαμία και πόση ώρα θέλω;" to listOf("Πώς πάω στη Λαμία" to "navigate", "πόση ώρα θέλω μέχρι Λαμία" to "route"),
        "Τι έχω αύριο και πόση ώρα θέλω;" to listOf("Τι έχω αύριο" to "calendar", "πόση ώρα θέλω" to ""),
        "Πότε έχει γενέθλια ο Νίκος, και τι ώρα είναι;" to listOf("Πότε έχει γενέθλια ο Νίκος" to "contacts", "τι ώρα είναι" to "time"),
        "Πόσο έχει το Bitcoin και να πουλήσω;" to listOf("Πόσο έχει το Bitcoin" to "crypto", "να πουλήσω" to ""),
        "Τι έχω αύριο και θα προλάβω το γυμναστήριο;" to listOf("Τι έχω αύριο" to "calendar", "θα προλάβω το γυμναστήριο" to ""),
        "Τι έχω αύριο και τι καιρό θα κάνει στην Αθήνα;" to listOf("Τι έχω αύριο" to "calendar", "τι καιρό θα κάνει στην Αθήνα" to ""),
        "Πόσες μέρες μέχρι τα Χριστούγεννα και πόσο κάνει 25 επί 4;" to listOf("Πόσες μέρες μέχρι τα Χριστούγεννα" to "dates", "πόσο κάνει 25 επί 4" to ""),
        "Πόση μπαταρία έχω και είμαι συνδεδεμένος στο wifi;" to listOf("Πόση μπαταρία έχω" to "battery", "είμαι συνδεδεμένος στο wifi" to "network"),
        "Τι ώρα είναι στο Τόκιο και πότε δύει ο ήλιος σήμερα;" to listOf("Τι ώρα είναι στο Τόκιο" to "time", "πότε δύει ο ήλιος σήμερα" to "sun"),
        "Πρόσθεσε γάλα και ψωμί στη λίστα για τα ψώνια" to listOf("Πρόσθεσε γάλα και ψωμί στη λίστα για τα ψώνια" to "lists"),
        "Add milk and bread to the shopping list and tell me the weather in Athens" to listOf("Add milk and bread to the shopping list" to "lists", "tell me the weather in Athens" to ""),
        "Βρες το μήνυμα με τον κωδικό και πες μου τι λέει" to listOf("Βρες το μήνυμα με τον κωδικό και πες μου τι λέει" to "sms chats"),
        "Θυμήσου ότι η Μαρία ρώτησε τι ώρα φεύγουμε και πότε γυρνάμε" to listOf("Θυμήσου ότι η Μαρία ρώτησε τι ώρα φεύγουμε και πότε γυρνάμε" to "notes"),
        "Σημείωσε ότι το ραντεβού είναι στις 5 και πες μου τι καιρό έχει στην Αθήνα" to listOf("Σημείωσε ότι το ραντεβού είναι στις 5" to "notes", "πες μου τι καιρό έχει στην Αθήνα" to ""),
        "Ρίξε ένα ζάρι και πες μου τι έφερε" to listOf("Ρίξε ένα ζάρι και πες μου τι έφερε" to "random"),
        "Τι έχω σήμερα και τι έχω αύριο;" to listOf("Τι έχω σήμερα" to "calendar", "τι έχω αύριο" to "calendar"),
        "Πόση μπαταρία έχω και είναι αρκετή για να δω μια ταινία;" to listOf("Πόση μπαταρία έχω" to "battery", "είναι αρκετή για να δω μια ταινία" to ""),
        "How much battery do I have, and what's on my calendar tomorrow?" to listOf("How much battery do I have" to "battery", "what's on my calendar tomorrow" to "calendar"),
        "What time is it in Tokyo? Also, when is Easter next year?" to listOf("What time is it in Tokyo" to "time", "when is Easter next year" to "holidays"),
        "Έχω αδιάβαστα μηνύματα; Ποιος με πήρε τηλέφωνο;" to listOf("Έχω αδιάβαστα μηνύματα" to "sms chats", "Ποιος με πήρε τηλέφωνο" to "calls"),
        "Διάλεξε στην τύχη: Άννα, Βασίλης ή Γιώργος" to listOf("Διάλεξε στην τύχη: Άννα, Βασίλης ή Γιώργος" to "random"),
        "Μέτρησε τις λέξεις: να ζει κανείς ή να μην ζει, τι είναι πιο ευγενικό" to listOf("Μέτρησε τις λέξεις: να ζει κανείς ή να μην ζει, τι είναι πιο ευγενικό" to "words"),
        "Πες μου, τι ώρα είναι στο Λονδίνο;" to listOf("Πες μου, τι ώρα είναι στο Λονδίνο;" to "time"),
        "Πού είμαι και πού είναι ο βορράς;" to listOf("Πού είμαι" to "location", "πού είναι ο βορράς" to "compass"),
        "Βρες το μήνυμα της Μαρίας, που μιλάει για το πάρτι" to listOf("Βρες το μήνυμα της Μαρίας, που μιλάει για το πάρτι" to "sms chats"),
        "Τι μου έγραψε η Μαρία και τι ώρα είναι το ραντεβού στον οδοντίατρο;" to listOf("Τι μου έγραψε η Μαρία" to "sms chats", "τι ώρα είναι το ραντεβού στον οδοντίατρο" to "calendar"),
        "Πόσα βήματα έκανα σήμερα, πόση μπαταρία έχω και τι ώρα χτυπάει το ξυπνητήρι;" to listOf("Πόσα βήματα έκανα σήμερα" to "steps", "πόση μπαταρία έχω" to "battery", "τι ώρα χτυπάει το ξυπνητήρι" to "alarm"),
        "Is Bob near and do I have unread messages?" to listOf("Is Bob near" to "nearby", "do I have unread messages" to "sms chats"),
        "Roll two dice and flip a coin" to listOf("Roll two dice" to "random", "flip a coin" to "random"),
        "Τι καιρό έχει στην Αθήνα και στη Θεσσαλονίκη;" to listOf("Τι καιρό έχει στην Αθήνα και στη Θεσσαλονίκη;" to ""),
        "Πόσο κάνει 17 επί 23 και 45 επί 12;" to listOf("Πόσο κάνει 17 επί 23 και 45 επί 12;" to ""),
        "Πες μου τι έχω αύριο" to listOf("Πες μου τι έχω αύριο" to "calendar"),
        "Δείξε μου τις σημειώσεις μου και τη λίστα με τα ψώνια" to listOf("Δείξε μου τις σημειώσεις μου και τη λίστα με τα ψώνια" to ""),
        "Who called me today and what did Maria write?" to listOf("Who called me today" to "calls", "what did Maria write" to "sms chats"),
        "Τι μέρα είναι σήμερα και τι ώρα είναι στη Νέα Υόρκη;" to listOf("Τι μέρα είναι σήμερα" to "dates", "τι ώρα είναι στη Νέα Υόρκη" to "time"),
        "Roll a die and tell me what it shows" to listOf("Roll a die and tell me what it shows" to "random"),
        "Τι έχω αύριο, και θύμισέ μου να πάρω γάλα" to listOf("Τι έχω αύριο" to "calendar", "θύμισέ μου να πάρω γάλα" to "remind"),
        "Άναψε τον φακό και πες μου πόση μπαταρία έχω" to listOf("Άναψε τον φακό" to "torch", "πες μου πόση μπαταρία έχω" to "battery"),
        // What somebody is to be reminded of, or told, may be two things: it is one reminder, and one message.
        "Θύμισέ μου στις 6 να πάρω τη μαμά και να αγοράσω ψωμί" to listOf("Θύμισέ μου στις 6 να πάρω τη μαμά και να αγοράσω ψωμί" to "remind"),
        "Στείλε μήνυμα στον Κώστα ότι θα φέρω ψωμί και γάλα" to listOf("Στείλε μήνυμα στον Κώστα ότι θα φέρω ψωμί και γάλα" to "message"),
        "Remind me at 5 to buy bread and call the bank" to listOf("Remind me at 5 to buy bread and call the bank" to "remind"),
        "Βάλε χρονόμετρο 10 λεπτά και άναψε τον φακό" to listOf("Βάλε χρονόμετρο 10 λεπτά" to "timer", "άναψε τον φακό" to "torch"),
        "Πόσα χιλιόμετρα είναι 26,2 μίλια και πόσα κιλά είναι 12 λίβρες;" to listOf("Πόσα χιλιόμετρα είναι 26,2 μίλια" to "units", "πόσα κιλά είναι 12 λίβρες" to "units"),
        "Convert 180 pounds to kg and 6 feet to metres" to listOf("Convert 180 pounds to kg and 6 feet to metres" to "units"),
        "Do I have any missed calls? And what's the weather like in Athens?" to listOf("Do I have any missed calls" to "calls", "what's the weather like in Athens" to ""),
        "Τι ώρα είναι στο Τόκιο, στο Λονδίνο και στη Νέα Υόρκη;" to listOf("Τι ώρα είναι στο Τόκιο, στο Λονδίνο και στη Νέα Υόρκη;" to "time"),
        "Γράψε ένα ποίημα για τη θάλασσα και πες μου πόση μπαταρία έχω" to listOf("Γράψε ένα ποίημα για τη θάλασσα" to "", "πες μου πόση μπαταρία έχω" to "battery"),
        "Πού είμαι; Τι ώρα δύει ο ήλιος;" to listOf("Πού είμαι" to "location", "Τι ώρα δύει ο ήλιος" to "sun"),
        "Έχω αναπάντητες κλήσεις και αδιάβαστα μηνύματα;" to listOf("Έχω αναπάντητες κλήσεις και αδιάβαστα μηνύματα;" to ""),
        "Τι σημαίνει η λέξη ημερολόγιο και πότε είναι το Πάσχα;" to listOf("Τι σημαίνει η λέξη ημερολόγιο" to "dictionary", "πότε είναι το Πάσχα" to "holidays"),
        // A place that was named before is named again where "there" stands for it.
        "Τι ώρα είναι στο Τόκιο και τι καιρό έχει εκεί;" to listOf("Τι ώρα είναι στο Τόκιο" to "time", "τι καιρό έχει στο Τόκιο" to ""),
        "What time is it in Tokyo and what's the weather like there?" to listOf("What time is it in Tokyo" to "time", "what's the weather like in Tokyo" to ""),
        "τι ώρα είναι στο τόκιο και τι καιρό έχει εκεί;" to listOf("τι ώρα είναι στο τόκιο" to "time", "τι καιρό έχει στο τόκιο" to ""),
        "Τι ώρα είναι στη Νέα Υόρκη και πότε ανατέλλει ο ήλιος εκεί;" to listOf("Τι ώρα είναι στη Νέα Υόρκη" to "time", "πότε ανατέλλει ο ήλιος στη Νέα Υόρκη" to "sun"),
        "Τι καιρό έχει στο Παρίσι; Τι ώρα είναι εκεί;" to listOf("Τι καιρό έχει στο Παρίσι" to "", "Τι ώρα είναι στο Παρίσι" to "time"),
        // Where no place was named, the two stay one thing, for a model to make out.
        "Πού είμαι και τι καιρό έχει εκεί;" to listOf("Πού είμαι και τι καιρό έχει εκεί;" to ""),
        // "Are there" names no place.
        "Do I have missed calls and are there any new messages?" to listOf("Do I have missed calls" to "calls", "are there any new messages" to "sms chats"),
        // What only says what to make of the thing before it is no thing of its own.
        "Για δες τα προγράμματα των τελευταίων 3ων εβδομάδων και βγάλε κανόνες για το πρόγραμμα μου" to
            listOf("Για δες τα προγράμματα των τελευταίων 3ων εβδομάδων και βγάλε κανόνες για το πρόγραμμα μου" to ""),
        "Πόση μπαταρία έχω και βγάλε συμπέρασμα" to listOf("Πόση μπαταρία έχω και βγάλε συμπέρασμα" to ""),
        "Look at my calendar for the last 3 weeks and work out the rules of my schedule" to listOf("Look at my calendar for the last 3 weeks and work out the rules of my schedule" to ""),
        // What is to be made of something else is: the news are not in the calendar.
        "Δείξε μου το ημερολόγιο αύριο και συνόψισε τα νέα" to listOf("Δείξε μου το ημερολόγιο αύριο" to "calendar", "συνόψισε τα νέα" to ""),
        "Πού είμαι και τι να φορέσω;" to listOf("Πού είμαι" to "location", "τι να φορέσω" to "outside"),
    )

    /**
     * What one verb asks of several tools: each with the tools that share it, and with what each of them is
     * asked, which is the task without the words of the others.
     */
    val shared: List<Pair<String, List<Pair<String, String>>>> = listOf(
        "Έχω αναπάντητες κλήσεις και αδιάβαστα μηνύματα;" to listOf("sms" to "Έχω αδιάβαστα μηνύματα;", "calls" to "Έχω αναπάντητες κλήσεις;", "chats" to "Έχω αδιάβαστα μηνύματα;"),
        "Έχω αναπάντητες κλήσεις ή μηνύματα;" to listOf("sms" to "Έχω μηνύματα;", "calls" to "Έχω αναπάντητες κλήσεις;", "chats" to "Έχω μηνύματα;"),
        "Έχω κλήσεις ή μηνύματα από τη Μαρία;" to listOf("sms" to "Έχω μηνύματα από τη Μαρία;", "calls" to "Έχω κλήσεις από τη Μαρία;"),
        "Έχω νέα μηνύματα ή αναπάντητες;" to listOf("sms" to "Έχω νέα μηνύματα;", "calls" to "Έχω αναπάντητες;", "chats" to "Έχω νέα μηνύματα;"),
        "Αναπάντητες κλήσεις και αδιάβαστα SMS" to listOf("sms" to "αδιάβαστα SMS", "calls" to "Αναπάντητες κλήσεις", "chats" to "αδιάβαστα"),
        "Δείξε μου τις τελευταίες κλήσεις και μηνύματα" to
            listOf("sms" to "Δείξε μου τις τελευταίες μηνύματα", "calls" to "Δείξε μου τις τελευταίες κλήσεις", "chats" to "Δείξε μου τις τελευταίες μηνύματα"),
        "Έχω κλήσεις, μηνύματα ή ειδοποιήσεις;" to
            listOf("sms" to "Έχω, μηνύματα;", "calls" to "Έχω κλήσεις;", "notifications" to "Έχω, μηνύματα ή ειδοποιήσεις;", "chats" to "Έχω, μηνύματα;"),
        "Δείξε μου τις σημειώσεις μου και τη λίστα με τα ψώνια" to listOf("notes" to "Δείξε μου τις σημειώσεις μου και τη με τα", "lists" to "Δείξε μου τις μου και τη λίστα με τα ψώνια"),
        "Πόση μπαταρία και χώρο έχω;" to listOf("battery" to "Πόση μπαταρία έχω;", "device" to "Πόση χώρο έχω;"),
        "Πόση μπαταρία και μνήμη έχει το κινητό;" to listOf("battery" to "Πόση μπαταρία έχει το κινητό;", "device" to "Πόση μνήμη έχει το κινητό;"),
        "Πόση μπαταρία έχω και βήματα σήμερα;" to listOf("battery" to "Πόση μπαταρία έχω;", "steps" to "Πόση έχω και βήματα σήμερα;"),
        "Έχω ξυπνητήρι και ραντεβού αύριο;" to listOf("calendar" to "Έχω ραντεβού αύριο;", "alarm" to "Έχω ξυπνητήρι αύριο;"),
        "Τι αργίες και γενέθλια έχει ο Ιανουάριος;" to listOf("contacts" to "Τι γενέθλια έχει ο Ιανουάριος;", "holidays" to "Τι αργίες έχει ο Ιανουάριος;"),
        "Do I have missed calls or unread messages?" to listOf("sms" to "Do I have unread messages?", "calls" to "Do I have missed calls?", "chats" to "Do I have unread messages?"),
        "Do I have any calls or texts from Maria?" to listOf("sms" to "Do I have any texts from Maria?", "calls" to "Do I have any calls from Maria?"),
        "Any new calls or messages?" to listOf("sms" to "Any new messages?", "calls" to "Any calls?", "chats" to "Any new messages?"),
        "Show me my notes and my shopping list" to listOf("notes" to "Show me my notes and my", "lists" to "Show me my my shopping list"),
        "How much battery and storage do I have?" to listOf("battery" to "How much battery do I have?", "device" to "How much storage do I have?"),
    )

    /** What names the things of two tools and is shared by nobody: one of them knows all of it, or none of them is asked. */
    val unshared: List<String> = listOf(
        "Σημείωσε ότι έχω ραντεβού και αναπάντητες κλήσεις",
        "Πρόσθεσε γάλα και ψωμί στη λίστα",
        "Έχω ραντεβού και γενέθλια αύριο;",
        "Τι έχω σήμερα και αύριο;",
        "Έχω μηνύματα και ειδοποιήσεις;",
        "Έχω μηνύματα από τη Μαρία και τον Κώστα;",
        "Πόσα βήματα και χιλιόμετρα έκανα σήμερα;",
        "Έχω Wi-Fi και Bluetooth ανοιχτά;",
        "Ρίξε ένα ζάρι και ένα κέρμα",
        "Πες μου την ώρα στο Τόκιο και στο Λονδίνο",
        "Πότε είναι το Πάσχα και η Καθαρά Δευτέρα;",
        "Ποια η διαφορά ανάμεσα σε SMS και κλήσεις;",
        "Τι είναι καλύτερο, η μπαταρία λιθίου ή το Wi-Fi 6;",
        "Η μπαταρία και η οθόνη του κινητού μου αντέχουν;",
        "Πόσο χώρο και μπαταρία έχει το iPhone 15;",
        "Έχω χώρο στο σπίτι για ένα πιάνο;",
        "Δεν έχω καλή μνήμη και ξεχνάω τα ραντεβού",
        "Στείλε μήνυμα στη Μαρία ότι έχω αναπάντητες κλήσεις",
        "What is the difference between a text message and a call?",
        "Which has better battery and storage, the Pixel or the iPhone?",
        "Write a message about my missed calls and my calendar",
    )
}
