package com.dgbot

import java.util.Locale

object DuelRu {
    private val NAME_MAP = mapOf(
        "taunt" to "Провокация",
        "flight" to "Полёт",
        "flying" to "Полёт",
        "wave" to "Пробивание",
        "trample" to "Пробивание",
        "double" to "Двойная атака",
        "double attack" to "Двойная атака",
        "cleave" to "Буйство",
        "rampage" to "Буйство",
        "nerve" to "Выживание",
        "clutch" to "Выживание",
        "learn" to "Рост",
        "armor" to "Броня",
        "thorns" to "Шипы",
        "shield" to "Щит",
        "safe" to "Щит",
        "regen" to "Регенерация",
        "mend" to "Лечение",
        "leech" to "Вампиризм",
        "bloodlust" to "Жажда крови",
        "venom" to "Яд",
        "poison" to "Яд",
        "snow" to "Заморозка",
        "frostbite" to "Заморозка",
        "freeze" to "Заморозка",
        "mirror" to "Тишина",
        "silence" to "Тишина",
        "cognito" to "Мимик",
        "mimic" to "Мимик",
        "mind control" to "Контроль разума",
        "swap" to "Обмен",
        "charge" to "Заряд",
        "doom" to "Судный день",
        "doomsday" to "Судный день",
        "scout" to "Прозрение",
        "insight" to "Прозрение",
        "atomic" to "Атомная пушка",
        "atomic2" to "Атомная пушка II",
        "atomic3" to "Антимагия",
        "blast shield" to "Антимагия",
        "barb" to "Колючка",
        "spikes" to "Лес шипов",
        "forest of spikes" to "Лес шипов",
        "spike" to "Шип",
        "execute" to "Казнь",
        "sacrifice" to "Жертва",
        "sniper" to "Снайпер",
        "flame" to "Пламя",
        "rage" to "Ярость",
        "tidal" to "Прилив",
        "hardest" to "Экстрим",
        "chaos" to "Хаос",
        "rally" to "Сбор",
        "depress" to "Подавление",
        "delete" to "Удаление",
        "wind" to "Ветер",
        "ceasefire" to "Перемирие",
        "flurry" to "Шквал"
    )

    private val FALLBACK_DESC = mapOf(
        "taunt" to "Враги обязаны атаковать этого юнита первым.",
        "flight" to "Может бить соперника напрямую, игнорируя вражеских юнитов.",
        "wave" to "Лишний урон сверх HP цели переносится в соперника.",
        "double" to "Может атаковать дважды за один ход.",
        "cleave" to "Уничтожив вражеского юнита, может атаковать ещё раз.",
        "nerve" to "Один раз переживает смертельный удар с 1 HP.",
        "learn" to "Получает +1 к атаке после каждой атаки.",
        "armor" to "Получает меньше урона от атак.",
        "thorns" to "Наносит ответный урон атакующему юниту.",
        "regen" to "Восстанавливает себе HP каждый ход.",
        "mend" to "Лечит союзного юнита.",
        "leech" to "Восстанавливает тебе ❤ при нанесении урона.",
        "bloodlust" to "Временно усиливает атаку и HP до следующего хода.",
        "venom" to "Отравляет цель: она теряет по 1 HP в начале своего хода.",
        "snow" to "Замораживает врага — он пропускает атаку в следующий ход.",
        "mirror" to "Отключает способность выбранного вражеского юнита.",
        "cognito" to "Копирует атаку и HP вражеского юнита или переманивает его.",
        "swap" to "Меняет местами характеристики или эффекты юнитов.",
        "charge" to "Даёт дополнительную энергию или бонус к атаке.",
        "doom" to "Через несколько ходов уничтожает всех вражеских юнитов и себя.",
        "scout" to "При выходе на стол добирает карту из колоды.",
        "atomic" to "Улучшается в более мощную форму Атомной пушки.",
        "atomic2" to "Улучшается в финальную форму с защитой от заклинаний.",
        "atomic3" to "Заклинания не действуют на этого юнита.",
        "barb" to "Наносит урон юниту, который его атакует.",
        "spikes" to "Призывает токены Шипов на стол.",
        "execute" to "Добивает раненого вражеского юнита.",
        "sacrifice" to "Может пожертвовать другим твоим юнитом ради усиления.",
        "sniper" to "Наносит прямой урон выбранной цели при выходе.",
        "flame" to "Наносит урон врагам огнём.",
        "rage" to "Становится сильнее, когда получает урон.",
        "tidal" to "Накрывает вражескую сторону волной урона.",
        "hardest" to "Усиленный эффект за высокий ранг уровня.",
        "chaos" to "Атакует случайные цели с повышенной силой.",
        "rally" to "Даёт бонус к атаке остальным твоим юнитам.",
        "depress" to "Снижает атаку вражеского юнита до 0 до твоего след. хода.",
        "delete" to "Уничтожает юнита с атакой 4 или меньше.",
        "wind" to "Заставляет сбросить карты из руки.",
        "ceasefire" to "Запрещает всем юнитам атаковать в следующий ход."
    )

    private val RULES: List<Pair<Regex, String>> = listOf(
        rx("An enemy unit's attack becomes 0 until your next turn") to "Атака врага становится 0 до твоего след. хода",
        rx("A unit's attack becomes 0 until your next turn") to "Атака юнита становится 0 до твоего след. хода",
        rx("Your other units have \\+(\\d+) attack") to "Другие твои юниты получают +\$1 к атаке",
        rx("Your other units gain \\+(\\d+) attack") to "Другие твои юниты получают +\$1 к атаке",
        rx("Deal (\\d+) damage to all enemy units and the enemy player") to "Наносит \$1 урона всем врагам и сопернику",
        rx("Deal (\\d+) damage to all enemy units") to "Наносит \$1 урона всем вражеским юнитам",
        rx("Deal (\\d+) damage to all other units") to "Наносит \$1 урона всем остальным юнитам",
        rx("Deal (\\d+) damage to all units") to "Наносит \$1 урона всем юнитам",
        rx("Deal (\\d+) damage to a random enemy unit") to "Наносит \$1 урона случайному врагу",
        rx("Deal (\\d+) damage to an enemy unit") to "Наносит \$1 урона вражескому юниту",
        rx("Deal (\\d+) damage to a friendly unit") to "Наносит \$1 урона союзному юниту",
        rx("Deal (\\d+) damage to a unit") to "Наносит \$1 урона выбранному юниту",
        rx("Deal (\\d+) damage to the enemy player") to "Наносит \$1 урона сопернику",
        rx("Deal (\\d+) damage to the attacker") to "Наносит \$1 урона атакующему",
        rx("Deals? (\\d+) damage") to "Наносит \$1 урона",
        rx("Give all friendly units \\+(\\d+) attack and \\+(\\d+) HP") to "Даёт всем союзникам +\$1 к атаке и +\$2 HP",
        rx("Give all your units \\+(\\d+) attack and \\+(\\d+) HP") to "Даёт всем твоим юнитам +\$1 к атаке и +\$2 HP",
        rx("Give a friendly unit \\+(\\d+) attack and \\+(\\d+) HP") to "Даёт союзнику +\$1 к атаке и +\$2 HP",
        rx("Give a unit \\+(\\d+) attack and \\+(\\d+) HP") to "Даёт юниту +\$1 к атаке и +\$2 HP",
        rx("Give a friendly unit \\+(\\d+)/\\+(\\d+)") to "Даёт союзнику +\$1/+\$2",
        rx("Give a unit \\+(\\d+)/\\+(\\d+)") to "Даёт юниту +\$1/+\$2",
        rx("Give a friendly unit \\+(\\d+) attack") to "Даёт союзнику +\$1 к атаке",
        rx("Give a unit \\+(\\d+) attack") to "Даёт юниту +\$1 к атаке",
        rx("Give a friendly unit \\+(\\d+) HP") to "Даёт союзнику +\$1 HP",
        rx("Give a unit \\+(\\d+) HP") to "Даёт юниту +\$1 HP",
        rx("Gains? \\+(\\d+) attack and \\+(\\d+) HP") to "Получает +\$1 к атаке и +\$2 HP",
        rx("Gains? \\+(\\d+) attack") to "Получает +\$1 к атаке",
        rx("Gains? \\+(\\d+) HP") to "Получает +\$1 HP",
        rx("Gain (\\d+) energy") to "Даёт +\$1 энергии",
        rx("Restore (\\d+) Life Points?") to "Восстанавливает \$1 ❤ игроку",
        rx("Restore (\\d+) HP") to "Восстанавливает \$1 HP",
        rx("Heals? (\\d+) HP") to "Лечит \$1 HP",
        rx("Draw (\\d+) cards?") to "Берёт \$1 карт.",
        rx("Discard (\\d+) cards?") to "Сбрось \$1 карт.",
        rx("Destroy an enemy unit with (\\d+) or less attack") to "Уничтожает врага с атакой \$1 или меньше",
        rx("Destroy a unit with (\\d+) or less attack") to "Уничтожает юнита с атакой \$1 или меньше",
        rx("Destroy another friendly unit") to "Уничтожает другого твоего юнита",
        rx("Destroy all enemy units") to "Уничтожает всех вражеских юнитов",
        rx("Destroy all units") to "Уничтожает всех юнитов",
        rx("Destroy an enemy unit") to "Уничтожает вражеского юнита",
        rx("Destroy a unit") to "Уничтожает юнита",
        rx("Silence an enemy unit") to "Отключает способность вражеского юнита",
        rx("Silence a unit") to "Отключает способность юнита",
        rx("Freeze all enemy units") to "Замораживает всех вражеских юнитов",
        rx("Freeze an enemy unit") to "Замораживает вражеского юнита",
        rx("Freeze a unit") to "Замораживает юнита",
        rx("Poison an enemy unit") to "Отравляет вражеского юнита",
        rx("Poison a unit") to "Отравляет юнита",
        rx("Hits freeze enemies") to "Атаки замораживают врагов",
        rx("Frozen units can't attack on their owner's next turn") to "Замороженные пропускают след. ход",
        rx("Must be attacked first") to "Враги обязаны бить этого юнита первым",
        rx("Enemies must attack this unit first") to "Враги обязаны бить этого юнита первым",
        rx("Can attack the enemy player directly") to "Может бить соперника напрямую через стол",
        rx("Can attack directly") to "Может бить соперника напрямую",
        rx("Can attack twice per turn") to "Может атаковать дважды за ход",
        rx("Excess damage carries over to the enemy player") to "Лишний урон сверх HP идёт в соперника",
        rx("Takes (\\d+) less damage") to "Получает на \$1 меньше урона",
        rx("Blocks the next (\\d+) hits?") to "Блокирует след. удары (\$1)",
        rx("Blocks the next hit") to "Блокирует следующий удар",
        rx("(?:Cannot|Can't) be targeted by spells") to "Заклинания не действуют на этого юнита",
        rx("Immune to spells") to "Заклинания не действуют на этого юнита",
        rx("Survives (?:fatal|lethal) damage once with 1 HP") to "Один раз переживает смертельный удар с 1 HP",
        rx("When played:") to "При выходе:",
        rx("When destroyed:") to "После гибели:",
        rx("When attacked:") to "Когда атакуют:",
        rx("When it attacks:|On attack:") to "При атаке:",
        rx("When it kills a unit:|After killing a unit:") to "При убийстве юнита:",
        rx("At the start of your turn:") to "В начале твоего хода:",
        rx("At the end of your turn:") to "В конце твоего хода:",
        rx("until your next turn") to "до твоего след. хода",
        rx("until its owner's next turn") to "до след. хода владельца",
        rx("until its next turn") to "до след. хода",
        rx("until the end of (?:the|this) turn") to "до конца хода",
        rx("this turn") to "на этот ход",
        rx("and freeze it") to "и замораживает его",
        rx("and freezes it") to "и замораживает его",
        rx("and poison it") to "и отравляет его",
        rx("and silence it") to "и отключает его способность",
        rx("can't attack on their owner's next turn") to "не может атаковать в след. ход владельца",
        rx("can't attack on its next turn") to "не может атаковать в след. ход",
        rx("can't attack") to "не может атаковать"
    )

    private val ENG_WORD = Regex("[A-Za-z]{3,}")

    private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    fun name(key: String, rawName: String): String {
        val k = key.trim().lowercase(Locale.ROOT)
        val n = rawName.trim().lowercase(Locale.ROOT)
        return NAME_MAP[k] ?: NAME_MAP[n] ?: rawName.ifBlank { key }
    }

    fun desc(key: String, rawText: String): String {
        val k = key.trim().lowercase(Locale.ROOT)
        val src = rawText.trim()
        if (src.isEmpty()) return FALLBACK_DESC[k].orEmpty()
        var out = src
        for ((re, rep) in RULES) {
            out = re.replace(out, rep)
        }
        val engCount = ENG_WORD.findAll(out).count {
            val w = it.value.uppercase(Locale.ROOT)
            w != "ATK" && w != "HOLO" && w != "UNIT" && w != "SPELL"
        }
        if (engCount >= 2) {
            val fb = FALLBACK_DESC[k]
            if (fb != null) return fb
        }
        return out
    }
}
