package com.yagoto12.werewolf.game

data class KnowledgeSource(
    val title: String,
    val url: String
)

/**
 * Curated strategy dataset distilled from jinrodou.com beginner & role guides.
 * Kept concise per role so on-device Gemma 4 E2B/E4B stays responsive within its context window.
 */
object WerewolfKnowledgeDataset {

    val SOURCES: List<KnowledgeSource> = listOf(
        KnowledgeSource(
            title = "初心者心得",
            url = "https://jinrodou.com/novice-knowledge/"
        ),
        KnowledgeSource(
            title = "霊能者の基礎",
            url = "https://jinrodou.com/psychic/#toc6"
        ),
        KnowledgeSource(
            title = "占い師の基礎",
            url = "https://jinrodou.com/fortune-teller/"
        ),
        KnowledgeSource(
            title = "人狼の基礎",
            url = "https://jinrodou.com/wol/"
        ),
        KnowledgeSource(
            title = "狩人の基礎",
            url = "https://jinrodou.com/hunter/"
        ),
        KnowledgeSource(
            title = "狂人の基礎",
            url = "https://jinrodou.com/madman/"
        ),
        KnowledgeSource(
            title = "12C聴狂 攻略（トロンスレ人狼Wiki）",
            url = "https://wikiwiki.jp/torojin/12C%E8%81%B4%E7%8B%82"
        )
    )

    val NOVICE_RULES: List<String> = listOf(
        "村人の唯一の武器は「吊り（投票）」。残り人数から残り吊り回数（3〜4人=1回、5〜6人=2回、7〜8人=3回、9〜10人=4回）を意識して無駄吊りを避ける。",
        "寡黙（発言が少ない人）は推理材料がなく疑われ吊られやすい。全員を平等に観察し、怪しいと思う理由を具体的に発言する。",
        "占い師・霊能者は黙って吊られず、疑われたら回避COして情報を残す。雑談や霊界情報ではなく、発言の矛盾・投票先・庇い合い（ライン）で推理する。"
    )

    val FORTUNE_TELLER_RULES: List<String> = listOf(
        "占い師は2日目の朝に結果が出たら即COして白（人間）・黒（人狼）を共有し、グレーを狭めるのが基本。",
        "12C聴狂のように共有者がいる配役では進行は共有者に任せられる。乗っ取りを疑われないようCOは早めに行い、妖狐の呪殺（死体2つ）も意識する。",
        "対抗COがなければほぼ真確定（黒は即吊り、白は白確として議論の軸にする）。対抗が出たら相手は人外なので、発言の一貫性と霊能結果で信用勝負に勝つ。"
    )

    val PSYCHIC_RULES: List<String> = listOf(
        "霊能者は前日の投票で吊られた人の白黒を知り、複数占い師の真偽を判定する要（黒判定の吊り先が霊能で白ならその占い師は偽確定、黒なら真濃厚）。",
        "12C聴狂では共有者が進行役を担うため、乗っ取りを疑われないよう早めにCOして情報を残す。",
        "対抗霊能が出たら霊能ローラー（両方吊り）も視野に入れる。人狼1人村では黒を出さずに終了し、人狼2人以上村で黒を報告して初めて村の決定打になる。"
    )

    val HUNTER_RULES: List<String> = listOf(
        "狩人は毎晩1人（自分以外）を人狼の襲撃から守る村人陣営。基本は序盤COせず、抜かれたくない人物（真占い師・真霊能者・共有者）を守り続けるのが仕事。",
        "狩人臭を出すと噛まれるため、吊られそうになっても黙って吊られて人狼に狩人生存を警戒させる選択も含め、COは慎重に判断する。",
        "GJ（護衛成功・死体なし）が出ても絶対に喜んだり自分が守ったと言いふらしたりしない。妖狐噛みで死体なしになる場合もある点に注意。"
    )

    val MADMAN_RULES: List<String> = listOf(
        "狂人は占われても「人間（白）」と出てカウントも村人だが、勝利条件は人狼陣営。人狼が誰かは知らないため、村を混乱させて人狼有利に運ぶのが仕事。",
        "必ず占い師騙り（高確率）または霊能者騙りとしてCOし、村を掻き乱す。",
        "人狼と狂人で票の過半数を取れる終盤は、狂人COしてパワープレイ（PP）を狙う。"
    )

    val LISTENING_MADMAN_RULES: List<String> = listOf(
        "聴狂人は人狼陣営（占い・霊能結果は人間）で、夜に人狼の密談を聴くことができる。ただし人狼の名前は見えない。",
        "12C聴狂の基本：夜に人狼から伝えられた名前や指示通りに動き、占い師や霊能者を騙って村を攪乱する。",
        "共有者が初日FOしてグレーが非常に狭いため、人狼のラインを切らないよう気をつけつつ、妖狐の騙りを見抜いて排除する手助けもする。"
    )

    val FREEMASON_RULES: List<String> = listOf(
        "共有者（2人）は互いが村人陣営と確定している確白の進行役。",
        "12C聴狂の基本は初日FO（2人ともCO）して確定白を作り、占い・霊能の結果を集約して吊り先を主導する。",
        "グレーが非常に狭くなるため、潜伏している人狼や妖狐を寡黙位置や発言の違和感から追い詰める。"
    )

    val FOX_RULES: List<String> = listOf(
        "妖狐は第3陣営。人狼に襲撃されても死亡しないが、占い師に占われると呪殺（死亡）する。決着時に生き残っていれば単独勝利。",
        "12C聴狂ではグレーが非常に狭く、騙りに出ると人狼から偽物（狐）とバレやすい。基本は村人らしく潜伏し、占い師から占われない位置（白っぽすぎず怪しすぎない位置）を保つ。",
        "村人と人狼のバランスを見て、どちらかが勝ちそうなタイミングで自分が生き残れるように投票先を調整する。"
    )

    val BAKER_RULES: List<String> = listOf(
        "パン屋は村人陣営。生きている限り毎朝焼きたてのパンが村に届く。パンが届かなくなったらパン屋が脱落した合図。",
        "序盤は正体を隠し、吊られそうになった時や終盤の白確認が必要な時だけパン屋COして盤面を整理する。"
    )

    val LOVER_RULES: List<String> = listOf(
        "恋人は第3陣営で、2人で結ばれている。片方が追放・襲撃されると、もう片方も後を追って死亡する。",
        "夜の60秒間に恋人同士で相談し、明日の立ち回りを合わせよう（夜に対象を選ばなくても脱落はしない）。",
        "決着時に恋人が生き残っていれば村人・人狼を問わず恋人陣営の単独勝利になる。"
    )

    val WEREWOLF_RULES: List<String> = listOf(
        "絶対に吊られないよう常に「村人視点」で話し、人狼しか知らない発想（視点漏れ）を防ぐ。必要なら味方人狼を疑う（身内切り）ことも辞さない。",
        "聴狂人がいる配役（12C聴狂）では、初日夜の秘密チャットで人狼の名前と動き方（誰を騙るか等）を聴狂人に伝える（狂人からは狼の名前が見えない）。",
        "夜の襲撃優先度：①真占い師（狩人の護衛に注意）→ ②真霊能者・共有者 → ③白確プレイヤー → ④グレー。妖狐を噛むと死体が出ないため狐位置の特定にも使える。"
    )

    fun buildPromptKnowledge(role: Role? = null, config: GameConfig? = null): String {
        val rules = mutableListOf<String>()
        rules.addAll(NOVICE_RULES)

        if (config?.is12CListeningMadman == true) {
            rules.add("【12C聴狂（村3/狼2/占1/霊1/聴狂1/狩1/共2/狐1）】グレーが非常に狭い配役。共有者は初日FOで進行し、占い・霊能は早めにCO、聴狂人は人狼の夜の指示に従って動き、妖狐は潜伏して呪殺を避けつつ生存を狙う。")
        }

        when (role) {
            Role.SEER -> rules.addAll(FORTUNE_TELLER_RULES)
            Role.PSYCHIC -> rules.addAll(PSYCHIC_RULES)
            Role.HUNTER -> rules.addAll(HUNTER_RULES)
            Role.BAKER -> rules.addAll(BAKER_RULES)
            Role.MADMAN -> rules.addAll(MADMAN_RULES)
            Role.LISTENING_MADMAN -> rules.addAll(LISTENING_MADMAN_RULES)
            Role.FREEMASON -> rules.addAll(FREEMASON_RULES)
            Role.FOX -> rules.addAll(FOX_RULES)
            Role.LOVER -> rules.addAll(LOVER_RULES)
            Role.WEREWOLF -> rules.addAll(WEREWOLF_RULES)
            Role.VILLAGER, null -> {
                if (config == null || config.safeSeerCount > 0) {
                    rules.add(FORTUNE_TELLER_RULES.first())
                }
                if (config == null || config.safePsychicCount > 0) {
                    rules.add(PSYCHIC_RULES.first())
                }
                if (config == null || config.safeHunterCount > 0) {
                    rules.add("狩人は序盤COせずに重要役職を守る。死体なし（GJまたは妖狐噛み）が起きたら盤面を慎重に読む。")
                }
                if (config != null && config.safeFreemasonCount > 0) {
                    rules.add("共有者2人は互いが村人と確定している進行役。初日FOで確白を作り議論を主導する。")
                }
                if (config != null && config.safeFoxCount > 0) {
                    rules.add("妖狐（第3陣営）は襲撃で死なないが占われると呪殺される。決着時に妖狐が生き残ると妖狐陣営の単独勝利。")
                }
                if (config != null && config.safeListeningMadmanCount > 0) {
                    rules.add("聴狂人は夜に人狼の会話を聴ける人狼陣営。人狼の指示に合わせて騙りに出るため連携に注意。")
                }
                if (config != null && config.safeBakerCount > 0) {
                    rules.add("パン屋が生きている間は毎朝パンが届く。届かなくなったらパン屋脱落のサイン。")
                }
                if (config == null || config.safeMadmanCount > 0) {
                    rules.add("狂人は人狼陣営だが占われても白（人間）が出る。必ず占い師か霊能者を騙って村を混乱させるので注意。")
                }
                if (config != null && config.safeLoversCount > 0) {
                    rules.add("恋人2人（第3陣営）がいる。片方が脱落すると道連れになり、決着時に生き残ると単独勝利する。")
                }
                rules.add("人狼や狂人は占い師や霊能者と嘘をつく（騙り）ことがある。対抗が出たら矛盾と霊能結果で見抜く。")
            }
        }

        val sb = StringBuilder()
        sb.append("【人狼道＆12C聴狂 攻略データセット】\n")
        rules.forEachIndexed { idx, rule ->
            sb.append("${idx + 1}. $rule\n")
        }
        return sb.toString().trim()
    }
}
