package com.example.onlinemusic

enum class UnifiedCulturalFilter(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val badgeTitle: String,
    val albumatyQueries: List<String>,
    val audiusQueries: List<String>,
    val hibaQueries: List<String>
) {
    ALL_MIXED(
        id = "all_mixed",
        labelAr = "الكل (ميكس متكامل)",
        labelEn = "All Unified Mix",
        badgeTitle = "Mixed Arabic & English",
        albumatyQueries = listOf("عمرو دياب", "تامر حسني", "طه سليمان", "أحمد سعد"),
        audiusQueries = listOf("afrobeats", "dance pop", "sudanese", "chill vibes"),
        hibaQueries = listOf("أم كلثوم", "عبد الحليم حافظ", "فيروز")
    ),
    ARABIC(
        id = "arabic",
        labelAr = "عربي",
        labelEn = "Arabic",
        badgeTitle = "Arabic",
        albumatyQueries = listOf("عمرو دياب", "تامر حسني", "أحمد سعد", "شيرين", "أنغام", "حماقي", "نانسي عجرم", "إليسا"),
        audiusQueries = listOf("arabic pop", "arabic mix"),
        hibaQueries = listOf("وردة", "فيروز")
    ),
    ENGLISH(
        id = "english",
        labelAr = "إنجليزي / أجنبي",
        labelEn = "English",
        badgeTitle = "English",
        albumatyQueries = emptyList(),
        audiusQueries = listOf("pop hits", "electronic dance", "r&b soul", "hip hop", "indie pop", "deep house"),
        hibaQueries = emptyList()
    ),
    OLDIES_CLASSICS(
        id = "oldies",
        labelAr = "كلاسيك وذكريات",
        labelEn = "Oldies / Classics",
        badgeTitle = "Oldies / ذكريات",
        albumatyQueries = listOf("أم كلثوم", "عبد الحليم حافظ", "فيروز", "وردة الجزائرية", "حميد الشاعري"),
        audiusQueries = listOf("80s classics", "90s hits", "retro oldies"),
        hibaQueries = listOf("أم كلثوم", "عبد الحليم", "وردة", "فريد الأطرش", "فيروز", "نجاة")
    ),
    SUDANESE_ARABIC(
        id = "sudanese",
        labelAr = "سوداني عربي",
        labelEn = "Sudanese",
        badgeTitle = "Sudanese",
        albumatyQueries = listOf("طه سليمان", "إنصاف فتحي", "حسين الصادق", "ندى القلعة", "محمد الوردي", "سيد خليفة"),
        audiusQueries = listOf("sudanese arabic", "sudan music", "khartoum"),
        hibaQueries = listOf("محمد الوردي", "سيد خليفة")
    ),
    SUDANESE_ENGLISH(
        id = "sudanese_en",
        labelAr = "سوداني إنجليزي",
        labelEn = "Sudanese English",
        badgeTitle = "Sudanese English",
        albumatyQueries = listOf("طه سليمان"),
        audiusQueries = listOf("sudanese", "khartoum beats", "sudan afro", "sudan hip hop", "nile groove"),
        hibaQueries = emptyList()
    ),
    AFRO_AFROBEAT(
        id = "afro",
        labelAr = "أفرو / Afrobeat",
        labelEn = "Afro / Afrobeat",
        badgeTitle = "Afro / Afrobeat",
        albumatyQueries = emptyList(),
        audiusQueries = listOf("afrobeats", "amapiano", "burna boy", "wizkid", "rema", "tems", "afro house", "davido"),
        hibaQueries = emptyList()
    ),
    MIXED_AR_EN(
        id = "mixed_ar_en",
        labelAr = "ميكس عربي وإنجليزي",
        labelEn = "Mixed Arabic & English",
        badgeTitle = "Mixed Arabic & English",
        albumatyQueries = listOf("عمرو دياب", "تامر حسني", "حماقي", "كايروكي", "طه سليمان"),
        audiusQueries = listOf("dance pop", "afrobeats", "deep house", "summer hits", "r&b chill"),
        hibaQueries = listOf("فيروز", "أم كلثوم")
    )
}

data class MoodCategory(
    val id: String,
    val title: String,
    val searchTerms: List<String>,
    val excludedTerms: List<String> = emptyList(),
    val preferredArtists: List<String> = emptyList(),
    val evidence: List<String> = emptyList(),
    val requiredEvidence: List<String> = emptyList(),
    val audiusSearchTerms: List<String> = emptyList(),
    val hibaSearchTerms: List<String> = emptyList()
) {
    fun matches(title: String): Boolean = isAllowed(title)

    fun isAllowed(title: String): Boolean {
        if (excludedTerms.isEmpty()) return true
        val normTitle = normalize(title)
        return excludedTerms.none { term -> normTitle.contains(normalize(term)) }
    }

    private fun normalize(text: String): String = text.lowercase()
        .replace(Regex("[أإآ]"), "ا")
        .replace("ة", "ه")
        .replace("ى", "ي")
        .replace(Regex("[ًٌٍَُِّْ]"), "")
        .trim()

    companion object {
        val entries = listOf(
            // New Unified Linux-Matched Quick-Selection Moods & Categories
            MoodCategory(
                id = "party",
                title = "Party / حفلة",
                searchTerms = listOf(
                    "اليوم الحلو", "اختياراتي", "وسع وسع", "اماكن السهر",
                    "عمرو دياب", "تامر حسني", "حماقي", "احمد سعد", "روبي", "نانسي عجرم", "طه سليمان"
                ),
                preferredArtists = listOf("احمد سعد", "عمرو دياب", "حماقي", "تامر حسني", "نانسي عجرم", "روبي", "طه سليمان"),
                excludedTerms = listOf("حزين", "جرح", "دموع", "فراق", "موجوع", "وداع"),
                audiusSearchTerms = listOf("party dance", "club hits", "afrobeats party", "dance pop"),
                hibaSearchTerms = listOf("حفلة", "رقص")
            ),
            MoodCategory(
                id = "birthday",
                title = "Birthday / عيد ميلاد",
                searchTerms = listOf(
                    "كل سنة وانت طيب", "سنة حلوة يا جميل", "انزل يا جميل", "عيد ميلاد",
                    "وليد توفيق", "حمادة هلال", "نانسي عجرم", "تامر حسني",
                    "حسين الجسمي", "راغب علامة"
                ),
                preferredArtists = listOf("وليد توفيق", "حمادة هلال", "نانسي عجرم", "تامر حسني"),
                excludedTerms = listOf("حزين", "دموع", "فراق", "موجوع", "وداع", "جرح", "خيانة"),
                audiusSearchTerms = listOf("birthday party", "celebration upbeat", "happy dance"),
                hibaSearchTerms = listOf("انزل يا جميل", "عيد ميلاد")
            ),
            MoodCategory(
                id = "wedding",
                title = "Wedding / أفراح",
                searchTerms = listOf(
                    "محمود الليثي", "حكيم", "رضا البحراوي", "احمد سعد",
                    "بنت الجيران", "سعد الصغير", "حسين الجسمي", "ندى القلعة", "زفة", "أفراح"
                ),
                preferredArtists = listOf("محمود الليثي", "حكيم", "احمد سعد", "حسين الجسمي", "سعد الصغير", "ندى القلعة"),
                excludedTerms = listOf("حزين", "دموع", "فراق", "موجوع", "وداع"),
                audiusSearchTerms = listOf("wedding party", "celebration dance", "arabic wedding"),
                hibaSearchTerms = listOf("أفراح", "مبروك")
            ),
            MoodCategory(
                id = "relaxed",
                title = "Relaxed / رايقة",
                searchTerms = listOf(
                    "كاظم الساهر", "أنغام", "أصالة", "شيرين", "فضل شاكر",
                    "فيروز", "كايروكي", "حمزة نمرة", "عبادي الجوهر"
                ),
                preferredArtists = listOf("كاظم الساهر", "أنغام", "شيرين", "فضل شاكر", "فيروز", "حمزة نمرة"),
                excludedTerms = listOf("مهرجان", "زفة", "شاكوش", "بيكا", "صاصا"),
                audiusSearchTerms = listOf("chill vibes", "relaxed acoustic", "lofi chill", "afro chill"),
                hibaSearchTerms = listOf("فيروز", "هادئة")
            ),
            MoodCategory(
                id = "calm",
                title = "Calm / هادئة",
                searchTerms = listOf(
                    "عمر خيرت", "سكن الليل", "اعطني الناي", "كلمات ماجدة الرومي",
                    "عبير نعمة", "فايا يونان", "ماجدة الرومي", "فيروز", "موسيقى هادئة"
                ),
                preferredArtists = listOf("عمر خيرت", "ماجدة الرومي", "عبير نعمة", "فايا يونان", "فيروز"),
                excludedTerms = listOf("مهرجان", "رقص", "زفة", "شعبي", "وسع وسع"),
                audiusSearchTerms = listOf("ambient calm", "peaceful piano", "acoustic chillout"),
                hibaSearchTerms = listOf("فيروز", "ماجدة الرومي", "عمر خيرت")
            ),
            MoodCategory(
                id = "romantic",
                title = "Romantic",
                searchTerms = listOf(
                    "اجمل احساس", "حالة حب", "تملي معاك", "معاك قلبي",
                    "مليون احبك", "يا غايب", "فضل شاكر", "اليسا", "وائل كفوري", "تامر عاشور", "رامي صبري"
                ),
                preferredArtists = listOf("اليسا", "عمرو دياب", "فضل شاكر", "وائل كفوري", "رامي صبري", "حماقي"),
                excludedTerms = listOf("مهرجان", "خيانة", "وداع", "حمو بيكا", "صاصا"),
                audiusSearchTerms = listOf("romantic love songs", "r&b slow jam", "acoustic love"),
                hibaSearchTerms = listOf("عبد الحليم حافظ", "نجاة الصغيرة", "وردة")
            ),
            MoodCategory(
                id = "late_night",
                title = "Late Night / نص الليل",
                searchTerms = listOf(
                    "انا لحبيبي", "سالتك حبيبي", "زيديني عشقا", "كل القصايد",
                    "تامر عاشور", "شيرين", "أنغام", "محمد منير", "كاظم الساهر", "مروان خوري", "فضل شاكر"
                ),
                preferredArtists = listOf("فيروز", "كاظم الساهر", "تامر عاشور", "شيرين", "فضل شاكر", "أنغام"),
                excludedTerms = listOf("مهرجان", "رقص", "زفة", "شعبي", "وسع وسع"),
                audiusSearchTerms = listOf("late night vibes", "midnight synthwave", "deep house chill"),
                hibaSearchTerms = listOf("أم كلثوم", "عبد الحليم")
            ),
            MoodCategory(
                id = "energetic",
                title = "Energetic",
                searchTerms = listOf(
                    "احمد سعد", "ويجز", "مروان بابلو", "عفروتو",
                    "شارموفرز", "حماقي", "كايروكي", "مروان موسى"
                ),
                preferredArtists = listOf("احمد سعد", "ويجز", "مروان بابلو", "حماقي", "شارموفرز"),
                excludedTerms = listOf("حزين", "نوم", "دموع", "فراق"),
                audiusSearchTerms = listOf("high energy edm", "festival banger", "afrobeat hype"),
                hibaSearchTerms = listOf("حماس")
            ),
            MoodCategory(
                id = "workout",
                title = "Workout",
                searchTerms = listOf(
                    "دورك جاي", "بطل عالم", "مروان بابلو", "مروان موسى",
                    "عفروتو", "ويجز", "احمد سعد", "كايروكي"
                ),
                preferredArtists = listOf("ويجز", "مروان بابلو", "مروان موسى", "عفروتو"),
                excludedTerms = listOf("حزين", "نوم", "دموع", "فراق"),
                audiusSearchTerms = listOf("workout gym", "cardio power", "phonk workout", "hip hop workout"),
                hibaSearchTerms = emptyList()
            ),
            MoodCategory(
                id = "lounge",
                title = "Lounge",
                searchTerms = listOf(
                    "حمزة نمرة", "سعاد ماسي", "عزيز مرقة", "فيروز", "كايروكي", "عمر خيرت"
                ),
                preferredArtists = listOf("حمزة نمرة", "سعاد ماسي", "عزيز مرقة", "فيروز"),
                excludedTerms = listOf("مهرجان", "زفة", "شعبي"),
                audiusSearchTerms = listOf("lounge deep house", "cafe chillout", "nu jazz lounge", "afro house lounge"),
                hibaSearchTerms = listOf("فيروز")
            ),
            MoodCategory(
                id = "road_trip",
                title = "Road Trip",
                searchTerms = listOf(
                    "كايروكي", "بسرح واتوه", "روما", "ديسكو مصر",
                    "شارموفرز", "مسار اجباري", "عمرو دياب", "محمد منير", "حمزة نمرة"
                ),
                preferredArtists = listOf("كايروكي", "عمرو دياب", "ديسكو مصر", "شارموفرز", "محمد منير", "حمزة نمرة"),
                excludedTerms = listOf("نوم", "زفة", "موال"),
                audiusSearchTerms = listOf("road trip driving", "summer sunset drive", "indie pop drive", "afrobeats cruise"),
                hibaSearchTerms = listOf("محمد منير")
            ),
            MoodCategory(
                id = "oldies",
                title = "Oldies / ذكريات",
                searchTerms = listOf(
                    "ام كلثوم", "عبد الحليم حافظ", "وردة الجزائرية", "فريد الاطرش",
                    "محمد عبد الوهاب", "فيروز", "نجاة الصغيرة", "حميد الشاعري", "ايهاب توفيق", "محمد الوردي"
                ),
                preferredArtists = listOf("ام كلثوم", "عبد الحليم حافظ", "وردة الجزائرية", "فيروز", "حميد الشاعري", "محمد الوردي"),
                excludedTerms = listOf("مهرجان", "راب", "صاصا", "بيكا"),
                audiusSearchTerms = listOf("80s classics", "90s hits", "retro oldies", "golden oldies"),
                hibaSearchTerms = listOf("أم كلثوم", "عبد الحليم حافظ", "وردة", "فريد الأطرش", "فيروز")
            ),
            MoodCategory(
                id = "sudanese",
                title = "Sudanese / سوداني",
                searchTerms = listOf(
                    "طه سليمان", "انصاف فتحي", "حسين الصادق", "ندى القلعة",
                    "محمد الوردي", "سيد خليفة", "أغاني سودانية", "سوداني"
                ),
                preferredArtists = listOf("طه سليمان", "انصاف فتحي", "حسين الصادق", "ندى القلعة", "محمد الوردي", "سيد خليفة"),
                audiusSearchTerms = listOf("sudanese", "khartoum", "sudan afro", "nile groove"),
                hibaSearchTerms = listOf("محمد الوردي", "سيد خليفة")
            ),
            MoodCategory(
                id = "afro",
                title = "Afro / Afrobeat",
                searchTerms = listOf("طه سليمان", "محمد منير", "شارموفرز"),
                preferredArtists = listOf("طه سليمان", "محمد منير"),
                audiusSearchTerms = listOf("afrobeats", "amapiano", "burna boy", "wizkid", "rema", "tems", "afro house", "davido"),
                hibaSearchTerms = emptyList()
            ),
            // Existing Android MoodCategory IDs preserved for backward compatibility and unit tests
            MoodCategory(
                id = "sad",
                title = "حزين",
                searchTerms = listOf(
                    "هيجيلي موجوع", "بقول عادي", "كده يا قلبي", "اتنسيت",
                    "فاضي شوية", "خليني ذكرى", "غريبة الناس", "ياريتك فاهمني",
                    "اكتبلك تعهد", "نسيانك صعب", "رحلة عمري", "تامر عاشور",
                    "شيرين", "مسلم", "احمد كامل", "مصطفى كامل"
                ),
                preferredArtists = listOf("تامر عاشور", "شيرين", "مسلم", "احمد كامل", "مصطفى كامل", "وائل جسار", "انغام", "ادم"),
                excludedTerms = listOf(
                    "مهرجان", "فرح", "رقص", "زفة", "سنة حلوة", "اليوم الحلو", "وسع وسع", "عيد ميلاد", "دلعنا"
                ),
                audiusSearchTerms = listOf("sad acoustic", "heartbreak ballad")
            ),
            MoodCategory(
                id = "happy",
                title = "سعادة وبهجة",
                searchTerms = listOf(
                    "اليوم الحلو", "اختياراتي", "وسع وسع", "يا انا يا لا",
                    "اماكن السهر", "حلو المكان", "هدلعني", "هرمون السعادة",
                    "يا ستار", "ادرينالين", "صح صح", "بالبنط العريض",
                    "بشرة خير", "دلعنا", "حته تانيه", "محمود العسيلي"
                ),
                preferredArtists = listOf("احمد سعد", "عمرو دياب", "حماقي", "تامر حسني", "نانسي عجرم", "حسين الجسمي", "روبي"),
                excludedTerms = listOf(
                    "حزين", "جرح", "دموع", "فراق", "موجوع", "وداع", "خيانة", "بكاء", "اتنسيت", "مات"
                ),
                audiusSearchTerms = listOf("happy upbeat", "feel good pop", "afrobeats happy")
            ),
            MoodCategory(
                id = "drive",
                title = "قيادة وسفر",
                searchTerms = listOf(
                    "كايروكي", "بسرح واتوه", "روما", "ديسكو مصر",
                    "شارموفرز", "مسار اجباري", "توليت", "مروان موسى",
                    "امير عيد", "البخت", "عيش بشوقك", "ويجز"
                ),
                preferredArtists = listOf("كايروكي", "امير عيد", "ديسكو مصر", "شارموفرز", "مسار اجباري", "توليت", "ويجز"),
                excludedTerms = listOf("نوم", "سنة حلوة", "زفة", "موال"),
                audiusSearchTerms = listOf("night drive", "road trip")
            ),
            MoodCategory(
                id = "midnight",
                title = "هدوء منتصف الليل",
                searchTerms = listOf(
                    "انا لحبيبي", "سالتك حبيبي", "زيديني عشقا", "كل القصايد",
                    "اواخر الشتا", "مشاعر", "عبادي الجوهر", "كاظم الساهر",
                    "مروان خوري", "فضل شاكر", "وائل كفوري", "عبد المجيد عبد الله"
                ),
                preferredArtists = listOf("فيروز", "كاظم الساهر", "مروان خوري", "فضل شاكر", "اليسا", "عبادي الجوهر", "وائل كفوري"),
                excludedTerms = listOf("مهرجان", "رقص", "زفة", "شعبي", "وسع وسع", "حمو بيكا", "شاكوش", "صاصا"),
                audiusSearchTerms = listOf("midnight chill", "late night lofi")
            ),
            MoodCategory(
                id = "sleep",
                title = "نوم واسترخاء",
                searchTerms = listOf(
                    "عمر خيرت", "سكن الليل", "اعطني الناي", "كلمات ماجدة الرومي",
                    "عبير نعمة", "فايا يونان", "جوليا بطرس", "لو على قلبي",
                    "ماجدة الرومي", "فيروز", "موسيقى هادئة"
                ),
                preferredArtists = listOf("عمر خيرت", "ماجدة الرومي", "عبير نعمة", "فايا يونان", "جوليا بطرس", "فيروز"),
                excludedTerms = listOf("مهرجان", "رقص", "زفة", "شعبي", "وسع وسع", "حمو بيكا", "شاكوش", "صاصا", "دبكة"),
                audiusSearchTerms = listOf("sleep ambient", "calm piano")
            ),
            MoodCategory(
                id = "dance",
                title = "أفراح ورقص",
                searchTerms = listOf(
                    "محمود الليثي", "حكيم", "رضا البحراوي", "حسن شاكوش",
                    "بنت الجيران", "عمر كمال", "بوسي اه يا دنيا", "عبد الباسط حمودة",
                    "عصام صاصا", "سعد الصغير", "فارس كرم", "حلاوة روح"
                ),
                preferredArtists = listOf("محمود الليثي", "حكيم", "رضا البحراوي", "حسن شاكوش", "عمر كمال", "سعد الصغير"),
                excludedTerms = listOf("حزين", "دموع", "فراق", "موجوع", "وداع", "اتنسيت"),
                audiusSearchTerms = listOf("dance club", "wedding party")
            ),
            MoodCategory(
                id = "romance",
                title = "رومانسية",
                searchTerms = listOf(
                    "اجمل احساس", "حالة حب", "تملي معاك", "معاك قلبي",
                    "مليون احبك", "يا غايب", "تيجي نتراهن", "حبه جنة",
                    "على بالي", "ما بلاش", "ماجد المهندس", "رامي صبري"
                ),
                preferredArtists = listOf("اليسا", "عمرو دياب", "ماجد المهندس", "رامي صبري", "وائل جسار", "حماقي"),
                excludedTerms = listOf("مهرجان", "خيانة", "وداع", "حمو بيكا", "صاصا", "شاكوش"),
                audiusSearchTerms = listOf("romantic love", "r&b love")
            ),
            MoodCategory(
                id = "sport",
                title = "رياضة وحماس",
                searchTerms = listOf(
                    "دورك جاي", "بطل عالم", "مروان بابلو", "مروان موسى",
                    "عفروتو", "ويجز", "عصام صاصا", "حماسة",
                    "كايروكي", "حسن شاكوش", "ابيوسف", "الجوكر"
                ),
                preferredArtists = listOf("ويجز", "مروان بابلو", "مروان موسى", "عفروتو", "ابيوسف", "الجوكر"),
                excludedTerms = listOf("حزين", "نوم", "دموع", "فراق", "موجوع", "خليني ذكرى"),
                audiusSearchTerms = listOf("workout gym", "energetic edm")
            ),
            MoodCategory(
                id = "new",
                title = "أحدث الإصدارات",
                searchTerms = listOf(
                    "عمرو دياب", "تامر حسني", "احمد سعد", "تامر عاشور",
                    "شيرين", "انغام", "حماقي", "اليسا",
                    "رامي صبري", "اصالة", "ويجز", "توليت", "بهاء سلطان"
                ),
                preferredArtists = listOf("توليت", "احمد سعد", "عمرو دياب", "تامر عاشور", "رامي صبري")
            ),
            MoodCategory(
                id = "trending",
                title = "ترند الآن",
                searchTerms = listOf(
                    "احمد سعد", "تامر عاشور", "توليت", "الشامي",
                    "عمرو دياب", "ويجز", "عصام صاصا", "رضا البحراوي",
                    "شيرين", "سيلاوي", "رحمة رياض", "بهاء سلطان", "مسلم"
                ),
                preferredArtists = listOf("الشامي", "سيلاوي", "توليت", "احمد سعد", "عصام صاصا", "مسلم")
            ),
            MoodCategory(
                id = "classic",
                title = "قديم وطرب أصيل",
                searchTerms = listOf(
                    "ام كلثوم", "عبد الحليم حافظ", "وردة الجزائرية", "فريد الاطرش",
                    "محمد عبد الوهاب", "فايزة احمد", "نجاة الصغيرة", "شادية",
                    "جورج وسوف", "ميادة الحناوي", "صباح فخري", "وديع الصافي"
                ),
                preferredArtists = listOf("ام كلثوم", "عبد الحليم حافظ", "وردة الجزائرية", "فريد الاطرش", "محمد عبد الوهاب", "صباح فخري"),
                excludedTerms = listOf("مهرجان", "راب", "ويجز", "صاصا", "بيكا"),
                hibaSearchTerms = listOf("أم كلثوم", "عبد الحليم حافظ", "وردة", "فريد الأطرش")
            ),
            MoodCategory(
                id = "mawawil",
                title = "مواويل",
                searchTerms = listOf(
                    "موال", "رضا البحراوي", "عبد الباسط حمودة", "طارق الشيخ",
                    "جورج وسوف", "احمد عدوية", "حكيم", "وديع الصافي",
                    "صباح فخري", "محمد رشدي", "بهاء سلطان"
                ),
                preferredArtists = listOf("احمد عدوية", "طارق الشيخ", "عبد الباسط حمودة", "محمد رشدي", "جورج وسوف", "صباح فخري")
            ),
            MoodCategory(
                id = "classic-eg",
                title = "قديم • مصري",
                searchTerms = listOf(
                    "ام كلثوم", "عبد الحليم حافظ", "محمد عبد الوهاب", "شادية",
                    "نجاة الصغيرة", "فايزة احمد", "سيد مكاوي", "محمد فوزي",
                    "محمد قنديل", "محرم فؤاد", "هاني شاكر", "علي الحجار"
                ),
                preferredArtists = listOf("ام كلثوم", "عبد الحليم حافظ", "سيد مكاوي", "محمد فوزي", "شادية"),
                excludedTerms = listOf("مهرجان", "راب", "ويجز", "صاصا", "بيكا")
            ),
            MoodCategory(
                id = "classic-gulf",
                title = "قديم • خليجي",
                searchTerms = listOf(
                    "طلال مداح", "محمد عبده", "عبادي الجوهر", "عبد الكريم عبد القادر",
                    "ابو بكر سالم", "خالد عبد الرحمن", "عبد المجيد عبد الله", "راشد الماجد",
                    "نبيل شعيل", "عبد الله الرويشد", "احلام", "حسين الجسمي"
                ),
                preferredArtists = listOf("طلال مداح", "محمد عبده", "عبادي الجوهر", "ابو بكر سالم", "خالد عبد الرحمن"),
                excludedTerms = listOf("مهرجان", "راب", "صاصا", "بيكا")
            ),
            MoodCategory(
                id = "classic-levant",
                title = "قديم • شامي",
                searchTerms = listOf(
                    "فيروز", "وديع الصافي", "صباح فخري", "جورج وسوف",
                    "ملحم بركات", "زكي ناصيف", "نصري شمس الدين", "ميادة الحناوي",
                    "فهد بلان", "نهاد طربيه", "صباح", "عاصي الحلاني"
                ),
                preferredArtists = listOf("وديع الصافي", "صباح فخري", "ملحم بركات", "زكي ناصيف", "فيروز"),
                excludedTerms = listOf("مهرجان", "صاصا", "بيكا")
            ),
            MoodCategory(
                id = "classic-iraqi",
                title = "قديم • عراقي",
                searchTerms = listOf(
                    "كاظم الساهر", "ناظم الغزالي", "ياس خضر", "سعدون جابر",
                    "فؤاد سالم", "داخل حسن", "حسين نعمة", "الهام المدفعي",
                    "حاتم العراقي", "قحطان العطار", "ماجد المهندس"
                ),
                preferredArtists = listOf("ناظم الغزالي", "ياس خضر", "سعدون جابر", "كاظم الساهر", "الهام المدفعي"),
                excludedTerms = listOf("مهرجان", "صاصا", "بيكا")
            ),
            MoodCategory(
                id = "classic-maghreb",
                title = "قديم • مغاربي",
                searchTerms = listOf(
                    "وردة الجزائرية", "الشاب خالد", "الشاب حسني", "عبد الهادي بلخياط",
                    "نعيمة سميح", "لطفي بوشناق", "ذكرى", "صابر الرباعي",
                    "سميرة سعيد", "الشاب مامي"
                ),
                preferredArtists = listOf("الشاب حسني", "الشاب خالد", "عبد الهادي بلخياط", "لطفي بوشناق", "وردة الجزائرية"),
                excludedTerms = listOf("مهرجان", "صاصا", "بيكا")
            ),
            MoodCategory(
                id = "mawawil-eg",
                title = "مواويل • مصري",
                searchTerms = listOf(
                    "موال", "رضا البحراوي", "عبد الباسط حمودة", "احمد عدوية",
                    "طارق الشيخ", "محمد رشدي", "حكيم", "بهاء سلطان", "سعد الصغير"
                ),
                preferredArtists = listOf("رضا البحراوي", "عبد الباسط حمودة", "طارق الشيخ", "احمد عدوية", "محمد رشدي")
            ),
            MoodCategory(
                id = "mawawil-gulf",
                title = "مواويل • خليجي",
                searchTerms = listOf(
                    "طلال مداح", "محمد عبده", "خالد عبد الرحمن", "عبادي الجوهر",
                    "ابو بكر سالم", "ماجد المهندس", "راشد الماجد", "رابح صقر", "عبد المجيد عبد الله"
                ),
                preferredArtists = listOf("محمد عبده", "طلال مداح", "خالد عبد الرحمن", "رابح صقر")
            ),
            MoodCategory(
                id = "mawawil-levant",
                title = "مواويل • شامي",
                searchTerms = listOf(
                    "وديع الصافي", "صباح فخري", "جورج وسوف", "ملحم بركات",
                    "فهد بلان", "معين شريف", "ناصيف زيتون", "ملحم زين", "عاصي الحلاني"
                ),
                preferredArtists = listOf("وديع الصافي", "صباح فخري", "ملحم زين", "معين شريف")
            ),
            MoodCategory(
                id = "mawawil-iraqi",
                title = "مواويل • عراقي",
                searchTerms = listOf(
                    "حاتم العراقي", "ياس خضر", "كاظم الساهر", "سعدون جابر",
                    "داخل حسن", "حسام الرسام", "ماجد المهندس", "نور الزين", "رحمة رياض"
                ),
                preferredArtists = listOf("حاتم العراقي", "ياس خضر", "سعدون جابر", "نور الزين")
            ),
            MoodCategory(
                id = "mawawil-maghreb",
                title = "مواويل • مغاربي",
                searchTerms = listOf(
                    "الشاب حسني", "الشاب خالد", "لطفي بوشناق", "عبد الهادي بلخياط",
                    "صابر الرباعي", "ذكرى", "الشاب مامي", "وردة الجزائرية"
                ),
                preferredArtists = listOf("الشاب حسني", "لطفي بوشناق", "عبد الهادي بلخياط", "صابر الرباعي")
            )
        )
    }
}
