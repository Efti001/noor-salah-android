package com.noorsalah.app.data

import java.time.LocalDate

object DuaRepository {
    val allDuas: List<DuaItem> = listOf(
        DuaItem(
            title = "Steadfastness in Prayer",
            arabic = "رَبِّ اجْعَلْنِي مُقِيمَ الصَّلَاةِ وَمِن ذُرِّيَّتِي ۚ رَبَّنَا وَتَقَبَّلْ دُعَاءِ",
            transliteration = "Rabbij-alni muqimas-salati wa min dhurriyyati, rabbana wa taqabbal du'a.",
            english = "My Lord, make me an establisher of prayer, and from my descendants. Our Lord, accept my supplication.",
            source = "Surah Ibrahim 14:40"
        ),
        DuaItem(
            title = "Good in Both Worlds",
            arabic = "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ",
            transliteration = "Rabbana atina fid-dunya hasanatan wa fil-akhirati hasanatan wa qina adhaban-nar.",
            english = "Our Lord, grant us good in this world and good in the Hereafter, and protect us from the punishment of the Fire.",
            source = "Surah Al-Baqarah 2:201"
        ),
        DuaItem(
            title = "Help in Worship",
            arabic = "اللَّهُمَّ أَعِنِّي عَلَى ذِكْرِكَ وَشُكْرِكَ وَحُسْنِ عِبَادَتِكَ",
            transliteration = "Allahumma a'inni 'ala dhikrika wa shukrika wa husni 'ibadatik.",
            english = "O Allah, help me to remember You, to give thanks to You, and to worship You in the best of manners.",
            source = "Sunan Abi Dawud 1522"
        ),
        DuaItem(
            title = "Firmness of Heart",
            arabic = "يَا مُقَلِّبَ الْقُلُوبِ ثَبِّتْ قَلْبِي عَلَى دِينِكَ",
            transliteration = "Ya muqallibal-qulubi thabbit qalbi 'ala dinik.",
            english = "O Turner of the hearts, keep my heart firm upon Your religion.",
            source = "Jami' at-Tirmidhi 2140"
        ),
        DuaItem(
            title = "Beneficial Knowledge & Provision",
            arabic = "اللَّهُمَّ إِنِّي أَسْأَلُكَ عِلْمًا نَافِعًا، وَرِزْقًا طَيِّبًا، وَعَمَلًا مُتَقَبَّلًا",
            transliteration = "Allahumma inni as'aluka 'ilman nafi'an, wa rizqan tayyiban, wa 'amalan mutaqabbalan.",
            english = "O Allah, I ask You for beneficial knowledge, pure provision, and deeds that are accepted.",
            source = "Sunan Ibn Majah 925"
        ),
        DuaItem(
            title = "Ease in Affairs",
            arabic = "رَبِّ اشْرَحْ لِي صَدْرِي وَيَسِّرْ لِي أَمْرِي",
            transliteration = "Rabbish-rah li sadri wa yassir li amri.",
            english = "My Lord, expand for me my chest and ease for me my task.",
            source = "Surah Taha 20:25-26"
        ),
        DuaItem(
            title = "Seeking Forgiveness",
            arabic = "رَبِّ اغْفِرْ لِي وَتُبْ عَلَيَّ إِنَّكَ أَنْتَ التَّوَّابُ الرَّحِيمُ",
            transliteration = "Rabbigh-fir li wa tub 'alayya innaka antat-tawwabur-rahim.",
            english = "My Lord, forgive me and accept my repentance, for You are the Ever-Accepting of repentance, the Most Merciful.",
            source = "Sunan Abi Dawud 1516"
        ),
        DuaItem(
            title = "Guidance & Contentment",
            arabic = "اللَّهُمَّ إِنِّي أَسْأَلُكَ الْهُدَى وَالتُّقَى وَالْعَفَافَ وَالْغِنَى",
            transliteration = "Allahumma inni as'alukal-huda wat-tuqa wal-'afafa wal-ghina.",
            english = "O Allah, I ask You for guidance, piety, chastity, and self-sufficiency.",
            source = "Sahih Muslim 2721"
        ),
        DuaItem(
            title = "Mercy & Right Guidance",
            arabic = "رَبَّنَا آتِنَا مِن لَّدُنكَ رَحْمَةً وَهَيِّئْ لَنَا مِنْ أَمْرِنَا رَشَدًا",
            transliteration = "Rabbana atina min ladunka rahmatan wa hayyi' lana min amrina rashada.",
            english = "Our Lord, grant us from Yourself mercy and prepare for us from our affair right guidance.",
            source = "Surah Al-Kahf 18:10"
        ),
        DuaItem(
            title = "Relief from Anxiety",
            arabic = "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنَ الْهَمِّ وَالْحَزَنِ، وَالْعَجْزِ وَالْكَسَلِ",
            transliteration = "Allahumma inni a'udhu bika minal-hammi wal-hazan, wal-'ajzi wal-kasal.",
            english = "O Allah, I seek refuge in You from worry and grief, and from helplessness and laziness.",
            source = "Sahih al-Bukhari 6369"
        )
    )

    fun duaForDate(date: LocalDate = LocalDate.now()): DuaItem {
        val index = Math.floorMod(date.dayOfYear - 1, allDuas.size)
        return allDuas[index]
    }
}
