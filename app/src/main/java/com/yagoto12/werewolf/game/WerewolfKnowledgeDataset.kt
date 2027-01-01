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
        )
    )

    val NOVICE_RULES: List<String> = listOf(
        "村人の唯一の武器は「吊り（投票）」。残り人数から残り吊り回数（3〜4人=1回、5〜6人=2回、7〜8人=3回、9〜10人=4回）を意識して無駄吊りを避ける。",
        "寡黙（発言が少ない人）は推理材料がなく疑われ吊られやすい。全員を平等に観察し、怪しいと思う理由を具体的に発言する。",
        "占い師・霊能者は黙って吊られず、疑われたら回避COして情報を残す。雑談や霊界情報ではなく、発言の矛盾・投票先・庇い合い（ライン）で推理する。"
    )

    val FORTUNE_TELLER_RULES: List<String> = listOf(
        "占い師は2日目の朝に結果が出たら即COして白（人間）・黒（人狼）を共有し、グレーを狭めるのが基本。",
        "対抗COがなければほぼ真確定（黒は即吊り、白は白確として議論の軸にする）。対抗が出たら相手は人外なので、発言の一貫性と霊能結果で信用勝負に勝つ。"
    )

    val PSYCHIC_RULES: List<String> = listOf(
        "霊能者は前日の投票で吊られた人の白黒を知り、複数占い師の真偽を判定する要（黒判定の吊り先が霊能で白ならその占い師は偽確定、黒なら真濃厚）。",
        "COタイミングは状況次第：①対抗霊能が出たら即対抗CO ②偽占い師から黒を出されたら即回避CO ③白進行や潜伏死による乗っ取り防止が必要なら早めにCO ④狩人がいて黒を吊った場面では、即COして護衛を求めるか潜伏して翌朝結果と共にCOするか判断する。",
        "対抗霊能が出たら霊能ローラー（両方吊り）も視野に入れる。人狼1人村では黒を出さずに終了し、人狼2人以上村で黒を報告して初めて村の決定打になる。"
    )

    val HUNTER_RULES: List<String> = listOf(
        "狩人は毎晩1人（自分以外）を人狼の襲撃から守る村人陣営。基本は序盤COせず、重要人物（真占い師・真霊能者・白確）を守り続けるのが仕事。",
        "狩人臭を出すと噛まれるため、吊られそうになっても黙って吊られて人狼に狩人生存を警戒させる選択も含め、COは慎重に判断する。",
        "GJ（護衛成功・死体なし）が出ても絶対に喜んだり自分が守ったと言いふらしたりしない。護衛成功した相手は人狼ではないと心の中で覚えておく。"
    )

    val MADMAN_RULES: List<String> = listOf(
        "狂人は占われても「人間（白）」と出てカウントも村人だが、勝利条件は人狼陣営。人狼が誰かは知らないため、村を混乱させて人狼有利に運ぶのが仕事。",
        "必ず占い師騙り（高確率）または霊能者騙りとしてCOし、村を掻き乱す。",
        "人狼と狂人で票の過半数を取れる終盤は、狂人COしてパワープレイ（PP）を狙う。"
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
        "夜の襲撃優先度：①真占い師（狩人の護衛に注意）→ ②真霊能者（嘘や仲間ライン露見の防止）→ ③白確プレイヤーやパン屋 → ④鋭く多弁な村人 → ⑤グレー。",
        "少人数・人狼1人村は吊り回数が少ないため、潜伏してグレー勝負を抜けるか、状況を見て稀に占い師と嘘をつく（騙り）か見極める。"
    )

    fun buildPromptKnowledge(role: Role? = null, config: GameConfig? = null): String {
        val rules = mutableListOf<String>()
        rules.addAll(NOVICE_RULES)

        when (role) {
            Role.SEER -> rules.addAll(FORTUNE_TELLER_RULES)
            Role.PSYCHIC -> rules.addAll(PSYCHIC_RULES)
            Role.HUNTER -> rules.addAll(HUNTER_RULES)
            Role.BAKER -> rules.addAll(BAKER_RULES)
            Role.MADMAN -> rules.addAll(MADMAN_RULES)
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
                    rules.add("狩人は序盤COせずに重要役職を守る。死体なし（GJ）が起きたら狩人が生きているサイン。")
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
        sb.append("【人狼道データセット＆基本セオリー】\n")
        rules.forEachIndexed { idx, rule ->
            sb.append("${idx + 1}. $rule\n")
        }
        return sb.toString().trim()
    }
}
