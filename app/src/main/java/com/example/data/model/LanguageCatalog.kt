package com.example.data.model

object LanguageCatalog {

    val regions = listOf(
        "All",
        "Popular",
        "Buddhist & Ancient",
        "South Asian",
        "European",
        "East & SE Asian",
        "Middle East & Africa",
        "Americas & Pacific"
    )

    val builtInLanguages: List<LanguageOption> = listOf(
        // Buddhist & Ancient Scripts (including Pali subtypes requested by user)
        LanguageOption("pali_devanagari", "Pali", "Devanagari — Buddhist Script", "पालि", "hi-IN", "Buddhist & Ancient", isAncientOrSpecial = true),
        LanguageOption("pali_roman", "Pali", "Roman IAST — Tipitaka", "Pāḷi", "en-IN", "Buddhist & Ancient", isAncientOrSpecial = true),
        LanguageOption("pali_sinhala", "Pali", "Sinhala Script", "පාලි", "si-LK", "Buddhist & Ancient", isAncientOrSpecial = true),
        LanguageOption("pali_myanmar", "Pali", "Myanmar Script", "ပါဠိ", "my-MM", "Buddhist & Ancient", isAncientOrSpecial = true),
        LanguageOption("pali_thai", "Pali", "Thai Script", "บาลี", "th-TH", "Buddhist & Ancient", isAncientOrSpecial = true),
        LanguageOption("sanskrit_devanagari", "Sanskrit", "Classical Devanagari", "संस्कृतम्", "sa-IN", "Buddhist & Ancient", isAncientOrSpecial = true),
        LanguageOption("sanskrit_vedic", "Sanskrit", "Vedic / Roman IAST", "Saṃskṛtam", "sa-IN", "Buddhist & Ancient", isAncientOrSpecial = true),
        LanguageOption("tibetan_classical", "Tibetan", "Classical Buddhist", "བོད་སྐད", "bo-CN", "Buddhist & Ancient", isAncientOrSpecial = true),
        LanguageOption("latin_classical", "Latin", "Classical / Ecclesiastical", "Latina", "la", "Buddhist & Ancient", isAncientOrSpecial = true),
        LanguageOption("greek_ancient", "Greek", "Ancient / Koine", "Ἀρχαία Ἑλληνική", "el-GR", "Buddhist & Ancient", isAncientOrSpecial = true),
        LanguageOption("hebrew_biblical", "Hebrew", "Biblical / Classical", "עִבְרִית מִקְרָאִית", "he-IL", "Buddhist & Ancient", isAncientOrSpecial = true),
        LanguageOption("aramaic_syriac", "Aramaic", "Syriac Script", "ܐܪܡܝܐ", "ar", "Buddhist & Ancient", isAncientOrSpecial = true),

        // Popular Global Languages & Subtypes
        LanguageOption("en_us", "English", "US", "English", "en-US", "Popular"),
        LanguageOption("en_uk", "English", "UK", "English (UK)", "en-GB", "Popular"),
        LanguageOption("en_in", "English", "Indian", "English (IN)", "en-IN", "Popular"),
        LanguageOption("en_au", "English", "Australian", "English (AU)", "en-AU", "Popular"),
        LanguageOption("hi_std", "Hindi", "Standard", "हिन्दी", "hi-IN", "Popular"),
        LanguageOption("hi_hinglish", "Hindi", "Hinglish Conversational", "Hinglish", "hi-IN", "Popular"),
        LanguageOption("hi_bhojpuri", "Hindi", "Bhojpuri Dialect", "भोजपुरी", "hi-IN", "South Asian"),
        LanguageOption("hi_awadhi", "Hindi", "Awadhi / Maithili", "अवधी", "hi-IN", "South Asian"),
        LanguageOption("es_es", "Spanish", "Spain / Castilian", "Español", "es-ES", "Popular"),
        LanguageOption("es_mx", "Spanish", "Mexico / Latin America", "Español (MX)", "es-MX", "Popular"),
        LanguageOption("es_ar", "Spanish", "Rioplatense Argentina", "Español (AR)", "es-AR", "Americas & Pacific"),
        LanguageOption("fr_fr", "French", "France", "Français", "fr-FR", "Popular"),
        LanguageOption("fr_ca", "French", "Québécois Canada", "Français (CA)", "fr-CA", "Americas & Pacific"),
        LanguageOption("zh_cn", "Chinese", "Mandarin Simplified", "中文 (简体)", "zh-CN", "Popular"),
        LanguageOption("zh_tw", "Chinese", "Mandarin Traditional", "中文 (繁體)", "zh-TW", "East & SE Asian"),
        LanguageOption("zh_yue", "Chinese", "Cantonese", "廣東話", "yue-Hant-HK", "East & SE Asian"),
        LanguageOption("ar_msa", "Arabic", "Modern Standard", "العربية", "ar-SA", "Popular"),
        LanguageOption("ar_eg", "Arabic", "Egyptian Dialect", "مصري", "ar-EG", "Middle East & Africa"),
        LanguageOption("ar_gulf", "Arabic", "Gulf / Khaleeji", "خليجي", "ar-AE", "Middle East & Africa"),
        LanguageOption("ar_lev", "Arabic", "Levantine", "شامي", "ar-LB", "Middle East & Africa"),
        LanguageOption("ja_std", "Japanese", "Standard Tokyo", "日本語", "ja-JP", "Popular"),
        LanguageOption("ja_kansai", "Japanese", "Kansai-ben", "関西弁", "ja-JP", "East & SE Asian"),
        LanguageOption("ko_std", "Korean", "Standard Seoul", "한국어", "ko-KR", "Popular"),
        LanguageOption("de_de", "German", "Germany Standard", "Deutsch", "de-DE", "Popular"),
        LanguageOption("de_ch", "German", "Swiss German", "Schwiizerdütsch", "de-CH", "European"),
        LanguageOption("pt_br", "Portuguese", "Brazilian", "Português (BR)", "pt-BR", "Popular"),
        LanguageOption("pt_pt", "Portuguese", "European", "Português (PT)", "pt-PT", "European"),
        LanguageOption("ru_std", "Russian", "Standard", "Русский", "ru-RU", "Popular"),

        // South Asian Languages & Subtypes
        LanguageOption("mr_std", "Marathi", "Standard / Puneri", "मराठी", "mr-IN", "South Asian"),
        LanguageOption("mr_varhadi", "Marathi", "Varhadi / Vidarbha", "वऱ्हाडी", "mr-IN", "South Asian"),
        LanguageOption("mr_malvani", "Marathi", "Malvani / Konkani", "मालवणी", "mr-IN", "South Asian"),
        LanguageOption("bn_in", "Bengali", "India / Kolkata", "বাংলা", "bn-IN", "South Asian"),
        LanguageOption("bn_bd", "Bengali", "Bangladesh / Dhaka", "বাংলা (BD)", "bn-BD", "South Asian"),
        LanguageOption("ta_in", "Tamil", "India Standard", "தமிழ்", "ta-IN", "South Asian"),
        LanguageOption("ta_lk", "Tamil", "Sri Lankan Tamil", "தமிழ் (LK)", "ta-LK", "South Asian"),
        LanguageOption("te_std", "Telugu", "Andhra / Telangana", "తెలుగు", "te-IN", "South Asian"),
        LanguageOption("gu_std", "Gujarati", "Standard", "ગુજરાતી", "gu-IN", "South Asian"),
        LanguageOption("kn_std", "Kannada", "Standard", "ಕನ್ನಡ", "kn-IN", "South Asian"),
        LanguageOption("ml_std", "Malayalam", "Standard", "മലയാളം", "ml-IN", "South Asian"),
        LanguageOption("pa_gurmukhi", "Punjabi", "Gurmukhi (India)", "ਪੰਜਾਬੀ", "pa-IN", "South Asian"),
        LanguageOption("pa_shahmukhi", "Punjabi", "Shahmukhi (Pakistan)", "پنجابی", "pa-PK", "South Asian"),
        LanguageOption("ur_std", "Urdu", "Standard Nastaliq", "اردو", "ur-PK", "South Asian"),
        LanguageOption("or_std", "Odia", "Standard", "ଓଡ଼ିଆ", "or-IN", "South Asian"),
        LanguageOption("as_std", "Assamese", "Standard", "অসমীয়া", "as-IN", "South Asian"),
        LanguageOption("ne_std", "Nepali", "Standard", "नेपाली", "ne-NP", "South Asian"),
        LanguageOption("si_std", "Sinhala", "Standard", "සිංහල", "si-LK", "South Asian"),
        LanguageOption("sd_std", "Sindhi", "Devanagari / Arabic", "سنڌي", "sd-IN", "South Asian"),
        LanguageOption("ks_std", "Kashmiri", "Standard", "کٲشُر", "ks-IN", "South Asian"),
        LanguageOption("kok_std", "Konkani", "Goan Devanagari", "कोंकणी", "kok-IN", "South Asian"),
        LanguageOption("doi_std", "Dogri", "Standard", "डोगरी", "doi-IN", "South Asian"),
        LanguageOption("mni_std", "Manipuri", "Meiteilon", "মৈতৈলোন্", "mni-IN", "South Asian"),
        LanguageOption("sat_std", "Santali", "Ol Chiki", "ᱥᱟᱱᱛᱟᱲᱤ", "sat-IN", "South Asian"),
        LanguageOption("ps_std", "Pashto", "Standard", "پښتو", "ps-AF", "South Asian"),
        LanguageOption("dv_std", "Dhivehi", "Maldivian", "ދިވެހި", "dv-MV", "South Asian"),

        // European Languages
        LanguageOption("it_std", "Italian", "Standard", "Italiano", "it-IT", "European"),
        LanguageOption("nl_nl", "Dutch", "Netherlands", "Nederlands", "nl-NL", "European"),
        LanguageOption("nl_be", "Dutch", "Flemish Belgium", "Vlaams", "nl-BE", "European"),
        LanguageOption("pl_std", "Polish", "Standard", "Polski", "pl-PL", "European"),
        LanguageOption("uk_std", "Ukrainian", "Standard", "Українська", "uk-UA", "European"),
        LanguageOption("tr_std", "Turkish", "Standard", "Türkçe", "tr-TR", "European"),
        LanguageOption("el_mod", "Greek", "Modern", "Ελληνικά", "el-GR", "European"),
        LanguageOption("sv_std", "Swedish", "Standard", "Svenska", "sv-SE", "European"),
        LanguageOption("no_nb", "Norwegian", "Bokmål", "Norsk", "nb-NO", "European"),
        LanguageOption("da_std", "Danish", "Standard", "Dansk", "da-DK", "European"),
        LanguageOption("fi_std", "Finnish", "Standard", "Suomi", "fi-FI", "European"),
        LanguageOption("cs_std", "Czech", "Standard", "Čeština", "cs-CZ", "European"),
        LanguageOption("sk_std", "Slovak", "Standard", "Slovenčina", "sk-SK", "European"),
        LanguageOption("hu_std", "Hungarian", "Standard", "Magyar", "hu-HU", "European"),
        LanguageOption("ro_std", "Romanian", "Standard", "Română", "ro-RO", "European"),
        LanguageOption("bg_std", "Bulgarian", "Standard", "Български", "bg-BG", "European"),
        LanguageOption("hr_std", "Croatian", "Standard", "Hrvatski", "hr-HR", "European"),
        LanguageOption("sr_std", "Serbian", "Cyrillic / Latin", "Српски", "sr-RS", "European"),
        LanguageOption("sl_std", "Slovenian", "Standard", "Slovenščina", "sl-SI", "European"),
        LanguageOption("ca_std", "Catalan", "Standard", "Català", "ca-ES", "European"),
        LanguageOption("eu_std", "Basque", "Euskara", "Euskara", "eu-ES", "European"),
        LanguageOption("gl_std", "Galician", "Standard", "Galego", "gl-ES", "European"),
        LanguageOption("ga_std", "Irish", "Gaeilge", "Gaeilge", "ga-IE", "European"),
        LanguageOption("cy_std", "Welsh", "Cymraeg", "Cymraeg", "cy-GB", "European"),
        LanguageOption("is_std", "Icelandic", "Standard", "Íslenska", "is-IS", "European"),
        LanguageOption("lt_std", "Lithuanian", "Standard", "Lietuvių", "lt-LT", "European"),
        LanguageOption("lv_std", "Latvian", "Standard", "Latviešu", "lv-LV", "European"),
        LanguageOption("et_std", "Estonian", "Standard", "Eesti", "et-EE", "European"),
        LanguageOption("sq_std", "Albanian", "Standard", "Shqip", "sq-AL", "European"),
        LanguageOption("mk_std", "Macedonian", "Standard", "Македонски", "mk-MK", "European"),
        LanguageOption("ka_std", "Georgian", "Standard", "ქართული", "ka-GE", "European"),
        LanguageOption("hy_std", "Armenian", "Eastern / Western", "Հայերեն", "hy-AM", "European"),

        // East & Southeast Asian
        LanguageOption("th_std", "Thai", "Central Standard", "ไทย", "th-TH", "East & SE Asian"),
        LanguageOption("vi_north", "Vietnamese", "Northern Hanoi", "Tiếng Việt", "vi-VN", "East & SE Asian"),
        LanguageOption("vi_south", "Vietnamese", "Southern Saigon", "Tiếng Việt (Nam)", "vi-VN", "East & SE Asian"),
        LanguageOption("id_std", "Indonesian", "Bahasa Indonesia", "Bahasa Indonesia", "id-ID", "East & SE Asian"),
        LanguageOption("ms_std", "Malay", "Bahasa Melayu", "Bahasa Melayu", "ms-MY", "East & SE Asian"),
        LanguageOption("tl_std", "Filipino", "Tagalog", "Tagalog", "fil-PH", "East & SE Asian"),
        LanguageOption("ceb_std", "Cebuano", "Bisaya", "Cebuano", "ceb-PH", "East & SE Asian"),
        LanguageOption("my_std", "Burmese", "Myanmar Standard", "မြန်မာဘာသာ", "my-MM", "East & SE Asian"),
        LanguageOption("km_std", "Khmer", "Cambodian", "ខ្មែរ", "km-KH", "East & SE Asian"),
        LanguageOption("lo_std", "Lao", "Standard", "ລາວ", "lo-LA", "East & SE Asian"),
        LanguageOption("mn_std", "Mongolian", "Khalkha Cyrillic", "Монгол", "mn-MN", "East & SE Asian"),
        LanguageOption("jv_std", "Javanese", "Standard", "Basa Jawa", "jv-ID", "East & SE Asian"),
        LanguageOption("su_std", "Sundanese", "Standard", "Basa Sunda", "su-ID", "East & SE Asian"),

        // Middle East & Africa
        LanguageOption("fa_ir", "Persian", "Farsi (Iran)", "فارسی", "fa-IR", "Middle East & Africa"),
        LanguageOption("fa_af", "Persian", "Dari (Afghanistan)", "دری", "fa-AF", "Middle East & Africa"),
        LanguageOption("he_mod", "Hebrew", "Modern Israeli", "עברית", "he-IL", "Middle East & Africa"),
        LanguageOption("ku_std", "Kurdish", "Kurmanji / Sorani", "Kurdî", "ku-TR", "Middle East & Africa"),
        LanguageOption("az_std", "Azerbaijani", "Standard", "Azərbaycan", "az-AZ", "Middle East & Africa"),
        LanguageOption("kk_std", "Kazakh", "Standard", "Қазақ тілі", "kk-KZ", "Middle East & Africa"),
        LanguageOption("uz_std", "Uzbek", "Latin / Cyrillic", "Oʻzbekcha", "uz-UZ", "Middle East & Africa"),
        LanguageOption("sw_std", "Swahili", "East African", "Kiswahili", "sw-KE", "Middle East & Africa"),
        LanguageOption("am_std", "Amharic", "Ethiopian", "አማርኛ", "am-ET", "Middle East & Africa"),
        LanguageOption("yo_std", "Yoruba", "Standard", "Yorùbá", "yo-NG", "Middle East & Africa"),
        LanguageOption("ig_std", "Igbo", "Standard", "Igbo", "ig-NG", "Middle East & Africa"),
        LanguageOption("ha_std", "Hausa", "Standard", "Hausa", "ha-NG", "Middle East & Africa"),
        LanguageOption("zu_std", "Zulu", "isiZulu", "isiZulu", "zu-ZA", "Middle East & Africa"),
        LanguageOption("xh_std", "Xhosa", "isiXhosa", "isiXhosa", "xh-ZA", "Middle East & Africa"),
        LanguageOption("af_std", "Afrikaans", "South African", "Afrikaans", "af-ZA", "Middle East & Africa"),
        LanguageOption("so_std", "Somali", "Standard", "Soomaali", "so-SO", "Middle East & Africa"),
        LanguageOption("rw_std", "Kinyarwanda", "Rwanda", "Ikinyarwanda", "rw-RW", "Middle East & Africa"),
        LanguageOption("mg_std", "Malagasy", "Madagascar", "Malagasy", "mg-MG", "Middle East & Africa"),

        // Americas & Pacific
        LanguageOption("ht_std", "Haitian Creole", "Kreyòl Ayisyen", "Kreyòl", "ht-HT", "Americas & Pacific"),
        LanguageOption("qu_std", "Quechua", "Andean", "Runasimi", "qu-PE", "Americas & Pacific"),
        LanguageOption("gn_std", "Guarani", "Paraguayan", "Avañe'ẽ", "gn-PY", "Americas & Pacific"),
        LanguageOption("mi_std", "Maori", "Te Reo Māori", "Māori", "mi-NZ", "Americas & Pacific"),
        LanguageOption("haw_std", "Hawaiian", "ʻŌlelo Hawaiʻi", "ʻŌlelo Hawaiʻi", "haw-US", "Americas & Pacific"),
        LanguageOption("sm_std", "Samoan", "Gagana Samoa", "Samoa", "sm-WS", "Americas & Pacific")
    )

    fun allLanguages(customEntries: List<String> = emptyList()): List<LanguageOption> {
        val parsedCustom = customEntries.mapIndexedNotNull { idx, raw ->
            val parts = raw.split("|")
            if (parts.isEmpty() || parts[0].isBlank()) return@mapIndexedNotNull null
            val name = parts[0].trim()
            val subtype = parts.getOrNull(1)?.trim().orEmpty()
            val region = parts.getOrNull(2)?.trim().orEmpty().ifBlank { "Popular" }
            LanguageOption(
                id = "custom_${idx}_${name.lowercase().replace(" ", "_")}",
                name = name,
                subtype = subtype,
                nativeScript = name,
                bcp47 = "en-US",
                region = region,
                isCustom = true
            )
        }
        return builtInLanguages + parsedCustom
    }

    fun search(
        query: String,
        region: String = "All",
        customEntries: List<String> = emptyList()
    ): List<LanguageOption> {
        val base = allLanguages(customEntries)
        val trimmed = query.trim().lowercase()
        return base.filter { lang ->
            val regionMatch = region == "All" || lang.region.equals(region, ignoreCase = true)
            val queryMatch = trimmed.isEmpty() ||
                lang.name.lowercase().contains(trimmed) ||
                lang.subtype.lowercase().contains(trimmed) ||
                lang.nativeScript.lowercase().contains(trimmed) ||
                lang.region.lowercase().contains(trimmed) ||
                (trimmed.contains("paali") && lang.name.equals("Pali", ignoreCase = true)) ||
                (trimmed.contains("buddha") && lang.region == "Buddhist & Ancient")
            regionMatch && queryMatch
        }
    }

    fun findByDisplayName(displayName: String, customEntries: List<String> = emptyList()): LanguageOption {
        val all = allLanguages(customEntries)
        return all.firstOrNull {
            it.displayName.equals(displayName, ignoreCase = true) ||
                it.name.equals(displayName, ignoreCase = true)
        } ?: all.first { it.id == "en_us" }
    }
}
