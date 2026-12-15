package com.localify.app.domain.lyrics

/**
 * Kamus kanji kecil buatan sendiri (bukan salinan KANJIDIC/JMdict). Tiga tahap per posisi kanji:
 * 1. kata terdaftar terpanjang yang cocok (mis. 理想, 出会, 思い出);
 * 2. kanji tunggal: bacaan "kun" (pangkal kata bila diikuti okurigana, mis. 強→つよ + く) atau bacaan "on" bila
 *    kanji itu berdampingan dengan kanji lain (gabungan yang tidak terdaftar, mis. 愛情→あいじょう);
 * 3. kanji yang tidak dikenal dibiarkan apa adanya.
 *
 * Batas: tanpa analisis tata bahasa, jadi bacaan yang bergantung konteks hanya mendapat satu bacaan bawaan
 * (kecuali kata gabungannya terdaftar). Hasilnya perkiraan.
 *
 * Spasi disisipkan sebelum kanji yang mengikuti kana, sebagai perkiraan batas kata, agar romaji tidak menempel.
 */
object KanjiReadings : KanjiReader {

    /** [alt] dipakai menggantikan [kun] bila huruf sesudahnya termasuk [altNext] (mis. 出す→だ, 切ない→せつ). */
    private class Single(val kun: String?, val on: String?, val alt: String? = null, val altNext: String = "")

    /** Partikel yang dipisah dengan spasi bila langsung mengikuti kanji (は dibaca wa, へ dibaca e). */
    private const val PARTICLES = "がをはにでとのもへ"
    private const val RENYOU = "いきぎしじちにひびみりえけげせぜてでねへべめれ"
    private const val KANJI_BEFORE_GA = "上下広曲繋転"
    private const val KANJI_BEFORE_NI = "死生去"

    private fun isKanji(c: Char) = c in '一'..'鿿' || c == '々'
    private fun isKana(c: Char) = c in 'ぁ'..'ヿ'

    override fun toKana(text: String): String {
        val sb = StringBuilder(text.length * 2)
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            if (!isKanji(c)) {
                sb.append(c)
                i++
                continue
            }
            val prev = if (i > 0) text[i - 1] else null
            val separate = prev != null && (isKana(prev) || (prev.code < 128 && prev.isLetterOrDigit()))
            var reading: String? = null
            var end = i
            var fromSingle = false
            for (len in minOf(MAX_WORD, n - i) downTo 2) {
                val r = WORDS[text.substring(i, i + len)] ?: continue
                reading = r
                end = i + len
                break
            }
            if (reading == null) {
                val single = SINGLES[c]
                if (single == null) {
                    sb.append(c)
                    i++
                    continue
                }
                val next = text.getOrNull(i + 1)
                val compound = (prev != null && isKanji(prev)) || (next != null && isKanji(next))
                reading = when {
                    compound -> single.on ?: single.kun
                    single.alt != null && next != null && next in single.altNext -> single.alt
                    else -> single.kun ?: single.on
                }
                if (reading == null) {
                    sb.append(c)
                    i++
                    continue
                }
                end = i + 1
                fromSingle = true
            }
            // Kata kerja majemuk (追い求める, 立ち向かう): pangkal kanji yang diikuti okurigana dan didahului bentuk-i/e
            // tidak dipisah, sedangkan kata benda sesudah kana tetap dipisah (ない 理想).
            val after0 = text.getOrNull(end)
            val joinsVerbStem = fromSingle && prev != null && prev in RENYOU &&
                after0 != null && isKana(after0) && after0 !in PARTICLES
            if (separate && !joinsVerbStem) sb.append(' ')
            sb.append(reading)
            i = end
            val after = text.getOrNull(i) ?: continue
            if (after in PARTICLES && !isOkurigana(c, fromSingle, after)) {
                sb.append(' ').append(if (after == 'は') 'わ' else if (after == 'へ') 'え' else after)
                i++
                val following = text.getOrNull(i)
                if (following != null && following.isLetterOrDigit() && !isKanji(following) && following !in PARTICLES) {
                    sb.append(' ')
                }
            } else if (after.code < 128 && after.isLetterOrDigit()) {
                sb.append(' ')
            }
        }
        return sb.toString()
    }

    /** Kanji tunggal yang biasanya diikuti okurigana berawalan partikel (上がる, 死に): jangan dipisah. */
    private fun isOkurigana(kanji: Char, fromSingle: Boolean, after: Char): Boolean =
        fromSingle && ((after == 'が' && kanji in KANJI_BEFORE_GA) || (after == 'に' && kanji in KANJI_BEFORE_NI))

    private val WORDS: Map<String, String> = """
        今日=きょう
        昨日=きのう
        明日=あした
        毎日=まいにち
        今夜=こんや
        今朝=けさ
        今年=ことし
        去年=きょねん
        来年=らいねん
        今更=いまさら
        一人=ひとり
        二人=ふたり
        三人=さんにん
        大人=おとな
        子供=こども
        友達=ともだち
        恋人=こいびと
        彼女=かのじょ
        彼方=かなた
        貴方=あなた
        貴女=あなた
        自分=じぶん
        自由=じゆう
        自身=じしん
        他人=たにん
        何故=なぜ
        何処=どこ
        何度=なんど
        世界=せかい
        世の中=よのなか
        時間=じかん
        時代=じだい
        時々=ときどき
        人々=ひとびと
        様々=さまざま
        色々=いろいろ
        日々=ひび
        永遠=えいえん
        未来=みらい
        過去=かこ
        現在=げんざい
        現実=げんじつ
        理想=りそう
        感情=かんじょう
        記憶=きおく
        思い出=おもいで
        想い出=おもいで
        運命=うんめい
        奇跡=きせき
        約束=やくそく
        孤独=こどく
        笑顔=えがお
        夢中=むちゅう
        無限=むげん
        心配=しんぱい
        大丈夫=だいじょうぶ
        大切=たいせつ
        大事=だいじ
        大好き=だいすき
        本当=ほんとう
        本気=ほんき
        最初=さいしょ
        最後=さいご
        最期=さいご
        最高=さいこう
        一番=いちばん
        一緒=いっしょ
        一瞬=いっしゅん
        一度=いちど
        一つ=ひとつ
        二つ=ふたつ
        三つ=みっつ
        全部=ぜんぶ
        全て=すべて
        絶対=ぜったい
        普通=ふつう
        特別=とくべつ
        自然=しぜん
        当然=とうぜん
        必要=ひつよう
        必ず=かならず
        勇気=ゆうき
        元気=げんき
        天気=てんき
        空気=くうき
        気持ち=きもち
        気配=けはい
        気付=きづ
        言葉=ことば
        景色=けしき
        歌声=うたごえ
        足跡=あしあと
        青空=あおぞら
        星空=ほしぞら
        夜空=よぞら
        夜明け=よあけ
        夕焼け=ゆうやけ
        朝日=あさひ
        夕日=ゆうひ
        花びら=はなびら
        花束=はなたば
        雨音=あまおと
        笑い声=わらいごえ
        泣き顔=なきがお
        心臓=しんぞう
        鼓動=こどう
        呼吸=こきゅう
        微笑み=ほほえみ
        不安=ふあん
        不思議=ふしぎ
        無理=むり
        無駄=むだ
        無力=むりょく
        無数=むすう
        変化=へんか
        成長=せいちょう
        努力=どりょく
        挑戦=ちょうせん
        勝利=しょうり
        敗北=はいぼく
        平和=へいわ
        傷付=きずつ
        傷跡=きずあと
        過ち=あやまち
        想像=そうぞう
        理由=りゆう
        理解=りかい
        意味=いみ
        意識=いしき
        人生=じんせい
        生命=せいめい
        生活=せいかつ
        生まれ=うまれ
        愛しい=いとしい
        愛おしい=いとおしい
        出会=であ
        似合=にあ
        追い掛=おいか
        追い駆=おいか
        見詰=みつ
        振り向=ふりむ
        立ち止=たちど
        目覚=めざ
        夜中=よなか
        真夜中=まよなか
        真実=しんじつ
        本物=ほんもの
        偽物=にせもの
        運命的=うんめいてき
        今夜=こんや
        明け方=あけがた
        毎朝=まいあさ
        毎晩=まいばん
        永久=えいきゅう
        瞬間=しゅんかん
        笑い=わらい
        悲しみ=かなしみ
        喜び=よろこび
        痛み=いたみ
        苦しみ=くるしみ
        幸せ=しあわせ
        不幸=ふこう
        希望=きぼう
        絶望=ぜつぼう
        勇敢=ゆうかん
        自己=じこ
        他者=たしゃ
        存在=そんざい
        証=あかし
        絆=きずな
        翼=つばさ
        瞳=ひとみ
        扉=とびら
        櫻=さくら
        桜=さくら
        今=いま
        交差=こうさ
        関係=かんけい
        理性=りせい
        距離=きょり
        平行線=へいこうせん
        平行=へいこう
        立ち向か=たちむか
        追い求め=おいもとめ
        振り払=ふりはら
        飛び越え=とびこえ
        振り返=ふりかえ
        動き出=うごきだ
        馴れ合=なれあ
        慣れ合=なれあ
        抑えこ=おさえこ
        捨て去=すてさ
        抱き締=だきし
        駆け出=かけだ
        走り出=はしりだ
        歩き出=あるきだ
        泣き出=なきだ
        笑い合=わらいあ
        見つめ=みつめ
        見つけ=みつけ
        遠ざか=とおざか
        触れ=ふれ
        許さ=ゆるさ
        護る=まもる
        誇らせ=ほこらせ
        叶え=かなえ
    """.trimIndent().lineSequence()
        .filter { '=' in it }
        .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }

    private val MAX_WORD: Int = WORDS.keys.maxOf { it.length }

    private val SINGLES: Map<Char, Single> = """
        一:ひと|いち
        二:ふた|に
        三:み|さん
        四:よん|し
        五:いつ|ご
        六:む|ろく
        七:なな|しち
        八:や|はち
        九:ここの|きゅう
        十:とお|じゅう
        百:ひゃく|ひゃく
        千:せん|せん
        万:まん|まん
        人:ひと|じん
        子:こ|し
        女:おんな|じょ
        男:おとこ|だん
        父:ちち|ふ
        母:はは|ぼ
        友:とも|ゆう
        君:きみ|くん
        私:わたし|し
        僕:ぼく|ぼく
        俺:おれ|おれ
        彼:かれ|ひ
        誰:だれ|すい
        何:なに|か
        自:みずか|じ
        分:わ|ぶん
        皆:みな|かい
        我:われ|が
        手:て|しゅ
        目:め|もく
        口:くち|こう
        耳:みみ|じ
        足:あし|そく
        頭:あたま|とう
        顔:かお|がん
        胸:むね|きょう
        背:せ|はい
        指:ゆび|し
        髪:かみ|はつ
        涙:なみだ|るい
        声:こえ|せい
        心:こころ|しん
        体:からだ|たい
        身:み|しん
        血:ち|けつ
        魂:たましい|こん
        命:いのち|めい
        愛:あい|あい
        恋:こい|れん
        夢:ゆめ|む
        想:おも|そう
        思:おも|し
        考:かんが|こう
        感:かん|かん
        情:なさ|じょう
        信:しん|しん
        願:ねが|がん
        祈:いの|き
        希:のぞ|き
        望:のぞ|ぼう
        期:き|き
        待:ま|たい
        求:もと|きゅう
        探:さが|たん
        見:み|けん
        聞:き|ぶん
        聴:き|ちょう
        言:い|げん
        話:はな|わ
        語:かた|ご
        歌:うた|か
        叫:さけ|きょう
        笑:わら|しょう
        泣:な|きゅう
        怒:おこ|ど
        悲:かな|ひ
        喜:よろこ|き
        楽:たの|らく
        苦:くる|く
        痛:いた|つう
        優:やさ|ゆう
        強:つよ|きょう
        弱:よわ|じゃく
        深:ふか|しん
        浅:あさ|せん
        高:たか|こう
        低:ひく|てい
        長:なが|ちょう
        短:みじか|たん
        広:ひろ|こう
        狭:せま|きょう
        大:おお|だい
        小:ちい|しょう
        太:ふと|たい
        細:ほそ|さい
        重:おも|じゅう
        軽:かる|けい
        早:はや|そう
        遅:おそ|ち
        近:ちか|きん
        遠:とお|えん
        新:あたら|しん
        古:ふる|こ
        若:わか|じゃく
        白:しろ|はく
        黒:くろ|こく
        赤:あか|せき
        青:あお|せい
        蒼:あお|そう
        紅:くれない|こう
        金:かね|きん
        銀:ぎん|ぎん
        色:いろ|しょく
        美:うつく|び
        醜:みにく|しゅう
        暗:くら|あん
        明:あか|めい
        光:ひかり|こう
        闇:やみ|あん
        影:かげ|えい
        輝:かがや|き
        熱:あつ|ねつ
        冷:つめ|れい
        暖:あたた|だん
        温:あたた|おん
        寒:さむ|かん
        暑:あつ|しょ
        涼:すず|りょう
        空:そら|くう
        海:うみ|かい
        山:やま|さん
        川:かわ|せん
        河:かわ|か
        森:もり|しん
        林:はやし|りん
        木:き|もく
        花:はな|か
        草:くさ|そう
        葉:は|よう
        風:かぜ|ふう
        雨:あめ|う
        雪:ゆき|せつ
        雲:くも|うん
        星:ほし|せい
        月:つき|げつ
        日:ひ|にち
        陽:ひ|よう
        夜:よる|や
        朝:あさ|ちょう
        昼:ひる|ちゅう
        夕:ゆう|せき
        春:はる|しゅん
        夏:なつ|か
        秋:あき|しゅう
        冬:ふゆ|とう
        年:とし|ねん
        時:とき|じ
        間:あいだ|かん
        今:いま|こん
        未:いま|み
        来:く|らい
        去:さ|きょ
        過:す|か
        先:さき|せん
        後:あと|ご
        前:まえ|ぜん
        上:うえ|じょう|あ:がげ
        下:した|か|さ:がげ
        中:なか|ちゅう
        外:そと|がい
        内:うち|ない
        右:みぎ|う
        左:ひだり|さ
        東:ひがし|とう
        西:にし|せい
        南:みなみ|なん
        北:きた|ほく
        道:みち|どう
        街:まち|がい
        町:まち|ちょう
        家:いえ|か
        部:へ|ぶ
        屋:や|おく
        窓:まど|そう
        壁:かべ|へき
        橋:はし|きょう
        駅:えき|えき
        国:くに|こく
        世:よ|せ
        界:かい|かい
        地:ち|ち
        天:てん|てん
        神:かみ|しん
        行:い|こう|おこな:う
        帰:かえ|き
        戻:もど|れい
        走:はし|そう
        歩:ある|ほ
        飛:と|ひ
        跳:は|ちょう
        泳:およ|えい
        乗:の|じょう
        降:ふ|こう
        登:のぼ|とう
        進:すす|しん
        止:と|し
        立:た|りつ
        座:すわ|ざ
        寝:ね|しん
        起:お|き
        眠:ねむ|みん
        生:い|せい
        死:し|し
        殺:ころ|さつ
        消:き|しょう
        残:のこ|ざん
        失:うしな|しつ
        奪:うば|だつ
        守:まも|しゅ
        救:すく|きゅう
        助:たす|じょ
        壊:こわ|かい
        切:き|せつ|せつ:な
        繋:つな|けい
        結:むす|けつ
        離:はな|り
        別:わか|べつ
        会:あ|かい
        出:で|しゅつ|だ:さしす
        入:はい|にゅう|い:れ
        開:ひら|かい
        閉:と|へい
        始:はじ|し
        終:お|しゅう
        続:つづ|ぞく
        変:か|へん
        越:こ|えつ
        超:こ|ちょう
        追:お|つい
        逃:に|とう
        振:ふ|しん
        払:はら|ふつ
        届:とど|かい
        傷:きず|しょう
        抱:だ|ほう
        握:にぎ|あく
        掴:つか|かく
        触:ふ|しょく
        譲:ゆず|じょう
        慣:な|かん
        合:あ|ごう
        似:に|じ
        叶:かな|きょう
        咲:さ|しょう
        散:ち|さん
        揺:ゆ|よう
        流:なが|りゅう
        溢:あふ|いつ
        満:み|まん
        響:ひび|きょう
        鳴:な|めい
        描:えが|びょう
        書:か|しょ
        読:よ|どく
        知:し|ち
        忘:わす|ぼう
        覚:おぼ|かく
        選:えら|せん
        決:き|けつ
        迷:まよ|めい
        悩:なや|のう
        気:き|き
        持:も|じ
        受:う|じゅ
        与:あた|よ
        渡:わた|と
        返:かえ|へん
        動:うご|どう
        争:あらそ|そう
        戦:たたか|せん
        勝:か|しょう
        負:ま|ふ
        敗:やぶ|はい
        遊:あそ|ゆう
        眺:なが|ちょう
        踊:おど|よう
        作:つく|さく
        創:つく|そう
        使:つか|し
        役:やく|やく
        育:そだ|いく
        老:お|ろう
        病:やまい|びょう
        呼:よ|こ
        付:つ|ふ
        掛:か|かい
        駆:か|く
        詰:つ|きつ
        向:む|こう
        覚:おぼ|かく
        理:り|り
        現:あらわ|げん
        実:み|じつ
        真:ま|しん
        偽:いつわ|ぎ
        嘘:うそ|きょ
        本:ほん|ほん
        当:あ|とう
        全:すべ|ぜん
        同:おな|どう
        違:ちが|い
        他:ほか|た
        特:とく|とく
        通:とお|つう
        事:こと|じ
        物:もの|ぶつ
        所:ところ|しょ
        場:ば|じょう
        方:かた|ほう
        由:ゆえ|ゆう
        意:い|い
        味:あじ|み
        答:こた|とう
        問:と|もん
        謎:なぞ|めい
        力:ちから|りょく
        技:わざ|ぎ
        術:すべ|じゅつ
        運:はこ|うん
        奇:き|き
        跡:あと|せき
        約:やく|やく
        束:たば|そく
        永:なが|えい
        瞬:またた|しゅん
        孤:こ|こ
        独:ひと|どく
        寂:さび|じゃく
        静:しず|せい
        平:たい|へい
        和:なご|わ
        幸:しあわ|こう
        福:ふく|ふく
        不:ふ|ふ
        無:な|む
        有:あ|ゆう
        然:しか|ぜん
        的:てき|てき
        化:か|か
        者:もの|しゃ
        達:たち|たつ
        瞳:ひとみ|どう
        翼:つばさ|よく
        絆:きずな|はん
        証:あかし|しょう
        桜:さくら|おう
        扉:とびら|ひ
        着:つ|ちゃく
        捨:す|しゃ
        許:ゆる|きょ
        護:まも|ご
        誇:ほこ|こ
        様:よう|よう
        関:かん|かん
        係:かか|けい
        馴:な|じゅん
        抑:おさ|よく
        性:せい|せい
        線:せん|せん
        距:きょ|きょ
        差:さ|さ
        交:か|こう
    """.trimIndent().lineSequence()
        .filter { ':' in it }
        .associate { line ->
            val key = line.substringBefore(':').trim().single()
            val parts = line.substringAfter(':').trim().split('|')
            // Kolom ketiga opsional "bacaan:huruf-sesudah", mis. 出:で|しゅつ|だ:さしす
            val alt = parts.getOrNull(2)?.takeIf { ':' in it }
            key to Single(
                parts.getOrNull(0)?.takeIf { it.isNotEmpty() },
                parts.getOrNull(1)?.takeIf { it.isNotEmpty() },
                alt?.substringBefore(':'),
                alt?.substringAfter(':').orEmpty()
            )
        }
}
