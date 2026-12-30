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
        )
    )

    val NOVICE_RULES: List<String> = listOf(
        "村人の唯一の武器は「吊り（投票）」。残り人数から残り吊り回数（3〜4人=1回、5〜6人=2回、7〜8人=3回）を意識して無駄吊りを避ける。",
        "寡黙（発言が少ない人）は推理材料がなく疑われ吊られやすい。全員を平等に観察し、怪しいと思う理由を具体的に発言する。",
        "占い師・霊能者は黙って吊られず、疑われたら回避COして情報を残す。雑談や霊界情報ではなく、発言の矛盾・投票先・庇い合い（ライン）で推理する。"
    )

    val FORTUNE_TELLER_RULES: List<String> = listOf(
        "占い師は2日目の朝に結果が出たら即COして白（人間）・黒（人狼）を共有し、グレーを狭めるのが基本。",
        "対抗COがなければほぼ真確定（黒は即吊り、白は白確として議論の軸にする）。対抗が出たら相手は人狼なので、発言の一貫性と霊能結果で信用勝負に勝つ。"
    )

    val PSYCHIC_RULES: List<String> = listOf(
        "霊能者は前日の投票で吊られた人の白黒を知り、複数占い師の真偽を判定する要（黒判定の吊り先が霊能で白ならその占い師は偽確定、黒なら真濃厚）。",
        "潜伏して噛まれると人狼に霊能を乗っ取られる危険が大きいため、2日目の朝は早めに霊能COして前日の吊り先の結果を即報告する。",
        "対抗霊能が出たら人外を炙り出せており、霊能ローラー（両方吊り）も視野に入れる。人狼2人村で黒を1回見つけたら残り人狼1人を意識して進行する。"
    )

    val WEREWOLF_RULES: List<String> = listOf(
        "絶対に吊られないよう常に「村人視点」で話し、人狼しか知らない発想（視点漏れ）を防ぐ。必要なら味方人狼を疑う（身内切り）ことも辞さない。",
        "夜の襲撃優先度：①真占い師 → ②真霊能者（嘘や仲間ライン露見の防止）→ ③白確プレイヤー（グレーを狭めないため）→ ④鋭く多弁な村人 → ⑤グレー。",
        "少人数・人狼1人村は吊り回数が少ないため、潜伏してグレー勝負を抜けるか、状況を見て稀に占い師と嘘をつく（騙り）か見極める。"
    )

    fun buildPromptKnowledge(role: Role? = null, config: GameConfig? = null): String {
        val rules = mutableListOf<String>()
        rules.addAll(NOVICE_RULES)

        when (role) {
            Role.SEER -> rules.addAll(FORTUNE_TELLER_RULES)
            Role.PSYCHIC -> rules.addAll(PSYCHIC_RULES)
            Role.WEREWOLF -> rules.addAll(WEREWOLF_RULES)
            Role.VILLAGER, null -> {
                if (config == null || config.safeSeerCount > 0) {
                    rules.add(FORTUNE_TELLER_RULES.first())
                }
                if (config == null || config.safePsychicCount > 0) {
                    rules.add(PSYCHIC_RULES.first())
                }
                rules.add("人狼は稀に占い師と嘘をつく（騙り）こともある。対抗が出たら矛盾と霊能結果で見抜く。")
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
