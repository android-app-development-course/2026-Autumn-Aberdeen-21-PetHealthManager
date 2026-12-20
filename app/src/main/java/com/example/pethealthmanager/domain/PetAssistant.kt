package com.example.pethealthmanager.domain

import com.example.pethealthmanager.data.model.DEWORMING_KINDS
import com.example.pethealthmanager.data.model.HealthEntry
import com.example.pethealthmanager.data.model.HealthEntryType
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.model.Reminder
import com.example.pethealthmanager.data.model.ReminderKind
import com.example.pethealthmanager.i18n.AppLocale
import com.example.pethealthmanager.util.Dates
import java.util.Locale

/** Everything the assistant needs to answer about the currently selected pet. */
data class AssistantContext(
    val pet: Pet?,
    val entries: List<HealthEntry>,
    val reminders: List<Reminder>,
    val insights: CareInsights?,
    val now: Long = System.currentTimeMillis()
)

private enum class Severity { EMERGENCY, URGENT, OBSERVE }

private data class SymptomTopic(
    val keywords: List<String>,
    val severity: Severity,
    val entryTypes: Set<HealthEntryType> = emptySet(),
    val zhName: String,
    val enName: String,
    val zhAdvice: List<String>,
    val enAdvice: List<String>
)

private data class CareTopic(
    val keywords: List<String>,
    val zhTitle: String,
    val enTitle: String,
    val zh: List<String>,
    val en: List<String>
)

/**
 * Offline pet-care assistant. Answers come from a built-in knowledge base
 * (symptom triage and everyday care) and from the pet's own records on the
 * device. It never sends anything over the network; [AssistantPrompt] is used
 * separately when the user chooses an online provider.
 */
object PetAssistant {

    private const val DAY_MS = 86_400_000L

    private fun t(zh: String, en: String): String = if (AppLocale.chinese) zh else en

    private fun containsAny(text: String, keys: List<String>): Boolean =
        keys.any { text.contains(it) }

    fun answer(question: String, ctx: AssistantContext): String {
        val q = question.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return greeting(ctx)

        if (containsAny(q, REPORT_KEYS)) return withDisclaimer(healthReport(ctx), ctx)
        if (containsAny(q, WEIGHT_KEYS)) return withDisclaimer(weightReport(ctx), ctx)
        if (containsAny(q, VACCINE_KEYS)) return withDisclaimer(vaccineAnswer(ctx), ctx)
        if (containsAny(q, DEWORM_KEYS)) return withDisclaimer(dewormAnswer(ctx), ctx)
        if (containsAny(q, REMINDER_KEYS)) return withDisclaimer(reminderAnswer(ctx), ctx)
        if (containsAny(q, RECENT_KEYS)) return withDisclaimer(recentAnswer(ctx), ctx)

        SYMPTOMS.firstOrNull { containsAny(q, it.keywords) }?.let { topic ->
            return withDisclaimer(symptomAnswer(topic, ctx), ctx)
        }

        CARE.firstOrNull { containsAny(q, it.keywords) }?.let { topic ->
            val lines = if (AppLocale.chinese) topic.zh else topic.en
            val title = if (AppLocale.chinese) topic.zhTitle else topic.enTitle
            val body = buildString {
                appendLine("【$title】")
                lines.forEach { appendLine("• $it") }
            }
            return withDisclaimer(body, ctx)
        }

        if (containsAny(q, GREETING_KEYS)) return greeting(ctx)
        return fallback(ctx)
    }

    private val REPORT_KEYS = listOf(
        "健康吗", "健康评分", "健康报告", "健康状况", "健康情况", "健康状态", "健康概况", "健康摘要",
        "综合评估", "健康评估", "体检报告", "总结", "汇总", "概况", "档案",
        "health score", "health report", "health summary", "overall health", "how healthy",
        "health check", "summary", "overview"
    )
    private val WEIGHT_KEYS = listOf("体重", "weight", "变胖", "变瘦", "增重", "减肥", "瘦了", "胖了")
    private val VACCINE_KEYS = listOf("疫苗", "vaccine", "vaccination", "预防针", "接种", "打针", "rabies", "狂犬")
    private val DEWORM_KEYS = listOf("驱虫", "deworm", "worm", "跳蚤", "flea", "tick", "蜱虫", "体内外")
    private val REMINDER_KEYS = listOf("提醒", "reminder", "到期", "逾期", "待办", "due", "overdue", "护理计划", "计划")
    private val RECENT_KEYS = listOf(
        "最近记录", "最近的记录", "最近怎么样", "最近情况", "最近的状态", "最近的健康",
        "recent record", "recent history", "recent log", "what happened recently", "记录汇总"
    )
    private val GREETING_KEYS = listOf("你好", "您好", "嗨", "hello", "hi ", "hey", "在吗", "你是谁", "你能做什么", "help", "帮助")

    // ---- Symptom triage ----

    private val SYMPTOMS: List<SymptomTopic> = listOf(
        SymptomTopic(
            keywords = listOf(
                "误食", "吃了巧克力", "吃巧克力", "巧克力", "葡萄", "洋葱", "大蒜", "木糖醇", "百合",
                "老鼠药", "农药", "毒物", "中毒", "poison", "chocolate", "grape", "raisin", "onion",
                "garlic", "xylitol", "lily", "antifreeze", "toxic"
            ),
            severity = Severity.EMERGENCY,
            zhName = "疑似误食有毒食物或物品",
            enName = "Possible poisoning",
            zhAdvice = listOf(
                "立即联系最近的宠物医院或急诊，说明误食物品、估计数量和误食时间。",
                "不要自行催吐，尤其是吞入尖锐物、腐蚀性液体或宠物已经精神沉郁时。",
                "带上包装或呕吐物样本，方便医生判断。",
                "猫误食百合、狗误食巧克力、葡萄、洋葱或木糖醇都可能危及生命，即使目前看起来正常也要尽快就诊。"
            ),
            enAdvice = listOf(
                "Call the nearest vet or emergency clinic now and describe what was eaten, roughly how much and when.",
                "Do not induce vomiting on your own, especially after sharp objects, corrosive liquids or if the pet is already dull.",
                "Bring the packaging or a sample of vomit so the vet can identify the substance.",
                "Lilies are dangerous for cats; chocolate, grapes, onions and xylitol are dangerous for dogs. Go to the vet even if the pet looks fine."
            )
        ),
        SymptomTopic(
            keywords = listOf("抽搐", "癫痫", "抽风", "seizure", "convulsion", "twitch", "fit"),
            severity = Severity.EMERGENCY,
            zhName = "抽搐 / 癫痫发作",
            enName = "Seizure",
            zhAdvice = listOf(
                "移开周围硬物，垫上软布，防止撞伤。",
                "不要把手或勺子放进宠物嘴里。",
                "记录发作持续了多久，条件允许时录一段视频给医生看。",
                "发作超过 2 分钟、连续发作或 24 小时内多次发作，请立即急诊；发作停止后也应尽快就医。"
            ),
            enAdvice = listOf(
                "Move hard objects away and put a soft blanket underneath to prevent injury.",
                "Never put your hand or a spoon into the pet's mouth.",
                "Time the seizure and record a short video for the vet if you can.",
                "Go to emergency care if it lasts over 2 minutes, repeats, or happens several times in 24 hours; see a vet soon after it stops."
            )
        ),
        SymptomTopic(
            keywords = listOf(
                "尿闭", "尿不出", "尿血", "血尿", "排尿困难", "尿频", "频繁蹲", "尿道",
                "urinary", "can't pee", "cannot urinate", "blood in urine", "straining to pee", "blocked cat"
            ),
            severity = Severity.EMERGENCY,
            entryTypes = setOf(HealthEntryType.URINE),
            zhName = "排尿异常 / 疑似尿闭",
            enName = "Urination problem",
            zhAdvice = listOf(
                "公猫尿闭是急症，可能在一两天内危及生命。",
                "留意是否频繁进出猫砂盆却没有尿、叫唤、反复舔舐尿道口。",
                "不要按压腹部，不要自行喂药。",
                "尽快送医，医生可能需要导尿和检查。"
            ),
            enAdvice = listOf(
                "A blocked urethra, especially in male cats, is an emergency that can become fatal within a day or two.",
                "Watch for repeated trips to the litter box with little or no urine, crying, or licking the urethra.",
                "Do not press the belly or give any medicine yourself.",
                "Go to the vet now; catheterisation and tests may be needed."
            )
        ),
        SymptomTopic(
            keywords = listOf(
                "呼吸困难", "喘不上气", "张嘴呼吸", "呼吸急促", "呼吸很快", "舌头发紫", "牙龈发白",
                "breathing", "gasping", "open mouth breathing", "blue gums", "pale gums", "breathless"
            ),
            severity = Severity.EMERGENCY,
            zhName = "呼吸困难",
            enName = "Breathing difficulty",
            zhAdvice = listOf(
                "保持安静，减少应激，不要强行喂水喂食。",
                "把宠物移到通风、凉爽的地方，解开胸背带。",
                "尽快送医；短鼻犬猫、肥胖或有心脏病的宠物风险更高。",
                "路上保持笼门关闭，避免宠物挣扎。"
            ),
            enAdvice = listOf(
                "Keep the pet calm and don't force water or food.",
                "Move to a cool, well-ventilated place and loosen any harness.",
                "Go to the vet now; flat-faced breeds, overweight pets and pets with heart disease are at higher risk.",
                "Keep the carrier closed on the way so the pet cannot struggle."
            )
        ),
        SymptomTopic(
            keywords = listOf("中暑", "热射病", "太热", "heatstroke", "heat stroke", "overheated"),
            severity = Severity.EMERGENCY,
            zhName = "中暑",
            enName = "Heatstroke",
            zhAdvice = listOf(
                "立即移到阴凉通风处。",
                "用常温水打湿全身，重点在腋下、腹股沟和脚垫，同时用风扇吹。",
                "不要用冰水或冰块直接敷，避免血管收缩。",
                "尽快送医，即使看起来恢复了也需要检查内脏情况。"
            ),
            enAdvice = listOf(
                "Move the pet to a shaded, ventilated place immediately.",
                "Wet the whole body with room-temperature water, especially armpits, groin and paw pads, and use a fan.",
                "Do not use ice water or ice packs directly.",
                "Go to the vet even if the pet seems to recover; internal damage can show up later."
            )
        ),
        SymptomTopic(
            keywords = listOf(
                "卡住", "噎住", "窒息", "吞了异物", "吞了玩具", "吞了骨头", "吞了袜子", "异物",
                "choking", "stuck", "swallowed a toy", "foreign body", "blocked throat"
            ),
            severity = Severity.EMERGENCY,
            zhName = "异物卡喉 / 疑似吞入异物",
            enName = "Choking or swallowed object",
            zhAdvice = listOf(
                "如果还能咳嗽、呼吸，不要盲目伸手抠喉咙，以免把异物推得更深。",
                "完全无法呼吸、牙龈发紫时，立即按宠物急救手法处理并马上送医。",
                "不要喂水或食物试图把异物冲下去。",
                "线绳类异物不要从嘴里拉，可能连带肠道一起受伤。"
            ),
            enAdvice = listOf(
                "If the pet can still cough and breathe, don't blindly reach into the throat; you may push the object deeper.",
                "If it cannot breathe at all or gums turn blue, start pet first-aid and go to the vet immediately.",
                "Do not give water or food to push the object down.",
                "Never pull string-like objects from the mouth; they can tear the intestines."
            )
        ),
        SymptomTopic(
            keywords = listOf("呕吐", "吐了", "吐黄水", "吐白沫", "干呕", "吐毛", "vomit", "throwing up", "threw up", "puke"),
            severity = Severity.URGENT,
            entryTypes = setOf(HealthEntryType.VOMIT),
            zhName = "呕吐",
            enName = "Vomiting",
            zhAdvice = listOf(
                "只吐了一次且之后精神、食欲正常，可以先禁食 6–12 小时（幼宠不超过 4–6 小时），期间少量多次给水。",
                "恢复进食后先喂清淡易消化的食物，少量多餐。",
                "出现以下情况请尽快就诊：呕吐物带血或呈咖啡色、一天呕吐 2–3 次以上、伴随腹泻/精神差/不吃东西、幼宠或疫苗不全。",
                "不要自行喂人用止吐药或止痛药。"
            ),
            enAdvice = listOf(
                "For a single vomit with normal energy and appetite afterwards, withhold food for 6–12 hours (no more than 4–6 hours for puppies and kittens) and offer small sips of water.",
                "Then reintroduce small, bland, easily digestible meals.",
                "See a vet soon if vomit contains blood or looks like coffee grounds, the pet vomits more than 2–3 times a day, has diarrhoea, is dull or refuses food, or is a young or under-vaccinated pet.",
                "Do not give human anti-vomiting or pain medicine."
            )
        ),
        SymptomTopic(
            keywords = listOf("腹泻", "拉稀", "软便", "拉肚子", "便血", "黑便", "diarrhea", "diarrhoea", "loose stool", "soft stool", "bloody stool"),
            severity = Severity.URGENT,
            entryTypes = setOf(HealthEntryType.STOOL),
            zhName = "腹泻 / 软便",
            enName = "Diarrhoea or loose stool",
            zhAdvice = listOf(
                "保证充足饮水，避免脱水；可以少量多次补充宠物电解质水。",
                "只是轻微软便一到两次、精神正常，可先喂 1–2 天清淡易消化食物并观察。",
                "便中带血或黑色柏油样、水样便超过 24 小时、伴随呕吐/发烧/精神差、幼宠或驱虫疫苗不全时，请尽快就诊。",
                "不要自行使用人用止泻药；留一份新鲜粪便样本给医生检查。"
            ),
            enAdvice = listOf(
                "Make sure the pet drinks enough; small frequent amounts of pet electrolyte water can help.",
                "For one or two mild soft stools with normal energy, feed bland food for 1–2 days and monitor.",
                "See a vet soon if there is blood or black tarry stool, watery diarrhoea lasts over 24 hours, or it comes with vomiting, fever or lethargy, or in young or under-vaccinated pets.",
                "Do not use human anti-diarrhoeal medicine; keep a fresh stool sample for the vet."
            )
        ),
        SymptomTopic(
            keywords = listOf("便秘", "拉不出来", "排便困难", "constipation", "can't poop", "straining to poop"),
            severity = Severity.OBSERVE,
            entryTypes = setOf(HealthEntryType.STOOL),
            zhName = "便秘 / 排便困难",
            enName = "Constipation",
            zhAdvice = listOf(
                "增加饮水量，可用湿粮、多个水碗或流动饮水器。",
                "适量增加运动和可溶性纤维（如宠物专用南瓜泥）。",
                "观察 24–48 小时；超过 48 小时不排便、频繁用力却排不出、呕吐或精神差时就诊。",
                "不要自行使用人类泻药或灌肠剂。"
            ),
            enAdvice = listOf(
                "Increase water intake with wet food, extra water bowls or a fountain.",
                "Add gentle exercise and soluble fibre such as plain pet-safe pumpkin.",
                "Monitor for 24–48 hours; see a vet if there is no stool for over 48 hours, repeated straining, vomiting or lethargy.",
                "Do not use human laxatives or enemas."
            )
        ),
        SymptomTopic(
            keywords = listOf("不吃", "食欲不振", "没胃口", "不吃饭", "厌食", "no appetite", "not eating", "won't eat", "refusing food"),
            severity = Severity.URGENT,
            entryTypes = setOf(HealthEntryType.MEAL),
            zhName = "食欲不振",
            enName = "Poor appetite",
            zhAdvice = listOf(
                "猫超过 24 小时完全不进食就可能出现脂肪肝，建议尽快就诊。",
                "狗超过 24–48 小时不进食，或同时有呕吐、腹泻、精神差时，也应就诊。",
                "先检查食物是否变质、最近是否换粮，以及环境、牙痛或应激因素。",
                "不要强行灌食，也不要喂人吃的食物。"
            ),
            enAdvice = listOf(
                "Cats that eat nothing for over 24 hours can develop fatty liver; see a vet promptly.",
                "Dogs that refuse food for over 24–48 hours, or have vomiting, diarrhoea or lethargy, should also be seen.",
                "Check for spoiled food, a recent food change, stress or dental pain.",
                "Do not force-feed or share human food."
            )
        ),
        SymptomTopic(
            keywords = listOf("没精神", "精神差", "嗜睡", "无力", "没力气", "懒洋洋", "lethargy", "lethargic", "tired", "weak", "sleeping a lot"),
            severity = Severity.URGENT,
            entryTypes = setOf(HealthEntryType.MEAL, HealthEntryType.WATER),
            zhName = "精神差 / 嗜睡",
            enName = "Lethargy",
            zhAdvice = listOf(
                "精神差常常是疼痛或疾病的第一信号。",
                "检查牙龈颜色（粉红为正常，苍白或发紫要紧急就诊）和呼吸频率。",
                "如果伴随呕吐、腹泻、不吃东西、呼吸急促，或超过 24 小时没有改善，请尽快就诊。",
                "幼宠和老年宠物病情变化快，更要重视。"
            ),
            enAdvice = listOf(
                "Lethargy is often the first sign of pain or illness.",
                "Check gum colour (pink is normal; pale or bluish needs emergency care) and breathing rate.",
                "See a vet soon if it comes with vomiting, diarrhoea, not eating, fast breathing, or lasts more than 24 hours.",
                "Young and senior pets can deteriorate quickly; take it seriously."
            )
        ),
        SymptomTopic(
            keywords = listOf("咳嗽", "打喷嚏", "流鼻涕", "鼻塞", "cough", "sneeze", "sneezing", "runny nose", "nasal"),
            severity = Severity.OBSERVE,
            zhName = "咳嗽 / 打喷嚏 / 流鼻涕",
            enName = "Coughing or sneezing",
            zhAdvice = listOf(
                "保持空气湿润清洁，避免烟雾、香水或灰尘刺激。",
                "多宠家庭先隔离，食盆水盆分开，勤洗手。",
                "观察精神和食欲；如果出现呼吸困难、张嘴呼吸、发烧、不吃东西，或症状持续超过 3 天，请就诊。",
                "不要自行喂人用感冒药，很多成分对猫狗有毒。"
            ),
            enAdvice = listOf(
                "Keep the air clean and humid; avoid smoke, perfume and dust.",
                "Separate the pet from others in a multi-pet home and use separate bowls.",
                "Watch energy and appetite; see a vet if breathing becomes difficult, the pet pants, has a fever, stops eating, or symptoms last over 3 days.",
                "Never give human cold medicine; many ingredients are toxic to cats and dogs."
            )
        ),
        SymptomTopic(
            keywords = listOf("瘙痒", "很痒", "掉毛", "脱毛", "红疹", "结痂", "皮屑", "癣", "猫癣", "itch", "scratch", "hair loss", "rash", "dandruff", "ringworm", "mites"),
            severity = Severity.OBSERVE,
            zhName = "皮肤瘙痒 / 掉毛 / 皮疹",
            enName = "Skin itching or hair loss",
            zhAdvice = listOf(
                "检查是否有跳蚤粪便（黑色小颗粒）、红肿、圆形脱毛或结痂。",
                "保持环境干燥清洁，按时做体外驱虫；定期梳理。",
                "不要使用人用药膏或人用洗发水，部分成分对宠物有毒。",
                "脱毛范围扩大、红肿化脓、持续抓挠影响睡眠，或家里其他宠物也出现症状时，请尽快就诊；部分皮肤病会传染，注意隔离和洗手。"
            ),
            enAdvice = listOf(
                "Look for flea dirt (tiny black specks), redness, round patches of hair loss or scabs.",
                "Keep the home dry and clean, stay on schedule with parasite prevention and brush regularly.",
                "Do not use human creams or shampoos; some ingredients are toxic to pets.",
                "See a vet if hair loss spreads, skin becomes red or oozing, scratching disturbs sleep, or other pets are affected; some skin conditions are contagious, so isolate and wash hands."
            )
        ),
        SymptomTopic(
            keywords = listOf("眼屎", "眼红", "眼睛肿", "流泪", "眯眼", "眼伤", "eye", "red eye", "eye discharge", "squinting", "tearing"),
            severity = Severity.URGENT,
            zhName = "眼睛红肿 / 分泌物 / 眯眼",
            enName = "Eye problem",
            zhAdvice = listOf(
                "用生理盐水或宠物专用洗眼液轻轻清洁眼周。",
                "佩戴伊丽莎白圈，防止抓挠或摩擦。",
                "不要使用人用眼药水。",
                "眯眼、角膜发白、明显疼痛或黄绿色分泌物增多时，请尽快就诊。"
            ),
            enAdvice = listOf(
                "Gently clean around the eye with saline or pet-safe eye wash.",
                "Use an Elizabeth collar to stop rubbing and scratching.",
                "Do not use human eye drops.",
                "See a vet soon if the pet squints, the eye looks cloudy, seems painful, or discharge turns yellow-green."
            )
        ),
        SymptomTopic(
            keywords = listOf("受伤", "流血", "出血", "跛", "一瘸一拐", "骨折", "摔", "撞伤", "bleeding", "limp", "lame", "fracture", "injury"),
            severity = Severity.URGENT,
            zhName = "外伤 / 出血 / 跛行",
            enName = "Injury, bleeding or limping",
            zhAdvice = listOf(
                "大量出血时用干净纱布持续压迫止血，并立即送医。",
                "疑似骨折时不要随意移动宠物，用硬板或厚毛巾托住后再搬运。",
                "轻微跛行可以先限制活动、观察 24 小时。",
                "不敢着地、明显肿胀、疼痛或伤口较深时请尽快就诊。"
            ),
            enAdvice = listOf(
                "For heavy bleeding, apply steady pressure with clean gauze and go to the vet immediately.",
                "If a fracture is suspected, do not move the pet carelessly; support it on a rigid board or thick towel first.",
                "For a mild limp, restrict activity and monitor for 24 hours.",
                "See a vet soon if the pet won't bear weight, has obvious swelling or pain, or has a deep wound."
            )
        ),
        SymptomTopic(
            keywords = listOf("口臭", "牙结石", "牙龈出血", "流口水", "牙痛", "牙齿", "bad breath", "dental", "gums", "drool", "tooth"),
            severity = Severity.OBSERVE,
            zhName = "口腔问题",
            enName = "Dental problem",
            zhAdvice = listOf(
                "检查牙龈是否红肿出血，牙齿表面是否有黄褐色牙结石。",
                "用软毛牙刷和宠物专用牙膏开始刷牙，从少量、短时间开始。",
                "不要使用人用牙膏。",
                "口臭突然加重、流口水、不吃硬食或面部肿胀时请就诊。"
            ),
            enAdvice = listOf(
                "Check for red or bleeding gums and yellow-brown tartar on the teeth.",
                "Start brushing with a soft brush and pet toothpaste, short and gentle sessions.",
                "Never use human toothpaste.",
                "See a vet if bad breath gets suddenly worse, the pet drools, avoids hard food or the face swells."
            )
        ),
        SymptomTopic(
            keywords = listOf("发抖", "颤抖", "弓背", "躲起来", "躲藏", "叫唤", "疼痛", "trembling", "shaking", "hiding", "in pain", "hunched"),
            severity = Severity.URGENT,
            zhName = "疑似疼痛 / 发抖 / 躲藏",
            enName = "Possible pain",
            zhAdvice = listOf(
                "躲藏、弓背、发抖、无故叫唤都可能是疼痛的表现。",
                "检查有无外伤、排尿困难、腹部胀痛或触碰时抗拒的部位。",
                "保持环境安静温暖，不要强行抱或按压。",
                "持续存在或伴随其他症状时，请尽快就诊。"
            ),
            enAdvice = listOf(
                "Hiding, a hunched back, trembling or crying can all be signs of pain.",
                "Check for wounds, trouble urinating, a swollen belly, or areas that hurt when touched.",
                "Keep the pet quiet and warm; don't force handling or press on sore areas.",
                "See a vet soon if it continues or comes with other symptoms."
            )
        ),
        SymptomTopic(
            keywords = listOf("耳朵", "甩头", "耳螨", "耳臭", "ear", "shaking head", "ear mite", "ear odor"),
            severity = Severity.OBSERVE,
            zhName = "耳朵不适",
            enName = "Ear problem",
            zhAdvice = listOf(
                "检查耳道是否红肿、有异味或有黑褐色分泌物。",
                "不要用棉签深入耳道，容易把分泌物推得更深或伤到鼓膜。",
                "可以用宠物专用洗耳液清洁外耳并擦干。",
                "频繁甩头、歪头、触碰疼痛或分泌物增多时请就诊。"
            ),
            enAdvice = listOf(
                "Check for redness, smell or dark brown discharge in the ear canal.",
                "Do not push cotton swabs deep into the ear; you can damage the eardrum or pack debris deeper.",
                "Use a pet-specific ear cleaner for the outer ear and wipe dry.",
                "See a vet if the pet shakes its head often, tilts its head, seems in pain, or discharge increases."
            )
        )
    )

    private fun symptomAnswer(topic: SymptomTopic, ctx: AssistantContext): String {
        val petName = ctx.pet?.name ?: t("你的宠物", "your pet")
        val severity = when (topic.severity) {
            Severity.EMERGENCY -> t("需要立即处理", "Act now")
            Severity.URGENT -> t("建议 24 小时内就诊", "See a vet within 24 hours")
            Severity.OBSERVE -> t("可先在家观察 24–48 小时", "Monitor at home for 24–48 hours")
        }
        val name = if (AppLocale.chinese) topic.zhName else topic.enName
        val advice = if (AppLocale.chinese) topic.zhAdvice else topic.enAdvice
        val sb = StringBuilder()
        sb.appendLine(t("【$name · $severity】", "[$name · $severity]"))
        sb.appendLine(t("针对 $petName：", "For $petName:"))
        advice.forEachIndexed { index, line -> sb.appendLine("${index + 1}. $line") }

        if (ctx.pet != null && topic.entryTypes.isNotEmpty()) {
            val recent = ctx.entries.filter {
                it.type in topic.entryTypes && it.occurredAt >= ctx.now - 7L * DAY_MS &&
                    (it.type != HealthEntryType.STOOL && it.type != HealthEntryType.URINE || it.isAbnormal || it.type == HealthEntryType.VOMIT)
            }
            if (recent.isNotEmpty()) {
                val latest = recent.maxOf { it.occurredAt }
                sb.appendLine()
                sb.appendLine(
                    t(
                        "记录提示：$petName 近 7 天有 ${recent.size} 条相关记录，最近一次在 ${Dates.formatDate(latest)}。就诊时可以把这段时间的记录给医生看。",
                        "From the records: $petName has ${recent.size} related entries in the last 7 days, most recently on ${Dates.formatDate(latest)}. Show these to the vet."
                    )
                )
            }
        }
        sb.appendLine()
        sb.appendLine(t("就诊时可以告诉医生：", "Useful to tell the vet:"))
        sb.appendLine(t("• 症状什么时候开始、出现了几次；", "• when symptoms started and how often they occur;"))
        sb.appendLine(t("• 精神、食欲、饮水、排便排尿有没有变化；", "• any change in energy, appetite, water intake, stool or urine;"))
        sb.appendLine(t("• 最近有没有换粮、驱虫、疫苗、误食或接触其他动物；", "• recent food changes, deworming, vaccines, possible ingestion or contact with other animals;"))
        sb.appendLine(t("• 目前是否在用药，以及有没有基础疾病。", "• current medicines and any existing health conditions."))
        return sb.toString().trim()
    }

    // ---- Everyday care knowledge ----

    private val CARE: List<CareTopic> = listOf(
        CareTopic(
            keywords = listOf("洗澡", "bath", "shampoo", "grooming"),
            zhTitle = "洗澡频率",
            enTitle = "Bathing",
            zh = listOf(
                "室内猫通常不需要频繁洗澡，2–3 个月或更久一次即可，猫会自己清洁。",
                "狗一般 2–4 周洗一次，取决于毛种、皮肤状况和户外活动量。",
                "使用宠物专用香波和温水，洗后彻底吹干，尤其是双层毛和幼宠，避免着凉。",
                "接种疫苗后一周内、生病期间或皮肤有伤口时不要洗澡。"
            ),
            en = listOf(
                "Indoor cats rarely need a bath; every 2–3 months or less is enough because they groom themselves.",
                "Dogs usually need a bath every 2–4 weeks depending on coat, skin and outdoor activity.",
                "Use pet shampoo and warm water, and dry thoroughly, especially double-coated breeds and puppies or kittens.",
                "Skip baths within a week of vaccination, during illness or when the skin has wounds."
            )
        ),
        CareTopic(
            keywords = listOf("喂多少", "吃多少", "喂养", "喂食", "狗粮", "猫粮", "how much to feed", "feeding", "portion", "kibble"),
            zhTitle = "喂食量",
            enTitle = "Feeding amounts",
            zh = listOf(
                "参考粮袋上按体重和年龄标注的每日推荐量，并分成 2 餐（幼宠每天 3–4 餐）。",
                "根据体况调整：能摸到肋骨但看不到，从上往下看有腰线，说明体重合适。",
                "零食不超过每日总热量的 10%，不要喂餐桌食物。",
                "巧克力、葡萄和葡萄干、洋葱、大蒜、木糖醇、夏威夷果等对宠物有毒，绝对不能喂。"
            ),
            en = listOf(
                "Start from the daily amount on the food bag for your pet's weight and age, split into 2 meals (3–4 for puppies and kittens).",
                "Adjust by body condition: ribs easy to feel but not seen, and a visible waist from above.",
                "Keep treats under 10% of daily calories and avoid table scraps.",
                "Chocolate, grapes and raisins, onions, garlic, xylitol and macadamia nuts are toxic — never feed them."
            )
        ),
        CareTopic(
            keywords = listOf("换粮", "新粮", "food change", "switch food", "new food", "transition"),
            zhTitle = "换粮方法",
            enTitle = "Switching food",
            zh = listOf(
                "用 7 天左右逐步过渡：新粮比例 25% → 50% → 75% → 100%。",
                "过渡期间出现轻微软便可以放慢速度。",
                "如果出现明显腹泻、呕吐或不吃，暂停新粮并咨询兽医。",
                "换粮同时不要同时改变其他习惯（如环境、作息），方便判断原因。"
            ),
            en = listOf(
                "Transition over about 7 days: 25% new food, then 50%, 75% and finally 100%.",
                "Slow down if mild soft stool appears during the transition.",
                "Pause the new food and ask a vet if there is marked diarrhoea, vomiting or refusal to eat.",
                "Don't change other routines at the same time, so you can tell what caused any problem."
            )
        ),
        CareTopic(
            keywords = listOf("绝育", "结扎", "neuter", "spay"),
            zhTitle = "绝育",
            enTitle = "Neutering",
            zh = listOf(
                "猫和中小型犬一般在 6 月龄左右可以考虑绝育，大型犬可稍晚，具体听兽医评估。",
                "术前通常需要禁食禁水 6–8 小时，按医院要求执行。",
                "绝育可降低子宫蓄脓、乳腺肿瘤、睾丸疾病等风险，并减少发情、乱尿和游荡行为。",
                "手术风险和费用因年龄、体重和健康状况而异，术前可以和兽医详细沟通。"
            ),
            en = listOf(
                "Cats and small-to-medium dogs can usually be neutered around 6 months; large breeds a bit later. Ask your vet.",
                "Fasting food and water for about 6–8 hours before surgery is typical; follow your clinic's instructions.",
                "Neutering lowers the risk of pyometra, mammary tumours and testicular disease, and reduces roaming, spraying and heat behaviours.",
                "Risk and cost depend on age, weight and health; discuss them with your vet before surgery."
            )
        ),
        CareTopic(
            keywords = listOf("刷牙", "口腔护理", "brush teeth", "toothbrush", "oral care"),
            zhTitle = "口腔护理",
            enTitle = "Brushing teeth",
            zh = listOf(
                "理想情况每天刷牙，至少每周 2–3 次，使用宠物专用牙膏和软毛牙刷。",
                "先让宠物舔一点牙膏适应，再从门牙开始，每次时间短、多奖励。",
                "配合洁齿零食、洁牙玩具和定期口腔检查。",
                "如果牙龈红肿出血、口臭明显或牙结石很多，请预约兽医洁牙。"
            ),
            en = listOf(
                "Daily brushing is ideal; at least 2–3 times a week with pet toothpaste and a soft brush.",
                "Let the pet lick the toothpaste first, start with the front teeth, and keep sessions short with rewards.",
                "Add dental chews, chew toys and regular oral check-ups.",
                "Book a professional dental check if gums are red or bleeding, breath is foul or tartar is heavy."
            )
        ),
        CareTopic(
            keywords = listOf("喝水", "饮水", "不喝水", "water intake", "drinking", "how much water"),
            zhTitle = "饮水量",
            enTitle = "Water intake",
            zh = listOf(
                "猫每天大约需要每公斤体重 40–60 毫升水，狗约 50–60 毫升（包括食物中的水分）。",
                "可以用流动饮水器、多个水碗、在湿粮中加水来鼓励猫多喝水。",
                "每天换水并清洗水碗，水碗远离猫砂盆和食盆。",
                "饮水量突然明显增多或减少、尿量异常，都需要就诊检查。"
            ),
            en = listOf(
                "Cats need roughly 40–60 ml per kg of body weight a day; dogs about 50–60 ml per kg (including water in food).",
                "Try a fountain, extra bowls and water added to wet food to encourage drinking.",
                "Refresh water daily and keep bowls away from the litter box and food.",
                "A sudden big increase or decrease in drinking or urination needs a vet check."
            )
        ),
        CareTopic(
            keywords = listOf("应激", "搬家", "新环境", "害怕", "stress", "moving", "new home", "scared"),
            zhTitle = "应激与新环境",
            enTitle = "Stress and new environments",
            zh = listOf(
                "提供可以躲藏的空间、熟悉气味的毯子和固定作息。",
                "搬家或布置新家具时，先让宠物待在一个安静房间，再逐步探索。",
                "引入新宠物要循序渐进，先隔离、交换气味，再短时间见面。",
                "长时间不吃、过度舔毛、躲藏不出或乱排泄，可能是严重应激，请咨询兽医。"
            ),
            en = listOf(
                "Provide hiding places, a blanket with a familiar scent and a predictable routine.",
                "When moving or rearranging furniture, keep the pet in one quiet room first and let it explore gradually.",
                "Introduce a new pet slowly: separate them, swap scents, then allow short supervised meetings.",
                "Not eating for a long time, over-grooming, constant hiding or house-soiling may signal serious stress; ask a vet."
            )
        ),
        CareTopic(
            keywords = listOf("出行", "坐车", "坐飞机", "托运", "travel", "car ride", "flying", "flight"),
            zhTitle = "带宠物出行",
            enTitle = "Travelling with pets",
            zh = listOf(
                "使用航空箱或固定好的安全带，提前几周让宠物熟悉。",
                "行驶中不要让头伸出窗外，也不要让宠物在车内自由走动。",
                "长途每 2–3 小时停车休息、通风并提供少量水。",
                "容易晕车或焦虑的宠物可以提前咨询兽医；出行前确认疫苗、驱虫和芯片信息。"
            ),
            en = listOf(
                "Use a carrier or secured seatbelt harness and let the pet get used to it a few weeks ahead.",
                "Never let the pet ride with its head out of the window or loose in the car.",
                "On long trips, stop every 2–3 hours to rest, ventilate and offer a little water.",
                "Ask your vet in advance about motion sickness or anxiety; check vaccines, parasite prevention and microchip details before travelling."
            )
        ),
        CareTopic(
            keywords = listOf("老年", "年纪大", "senior", "old age", "elderly", "aging"),
            zhTitle = "老年宠物护理",
            enTitle = "Senior pet care",
            zh = listOf(
                "猫狗 7 岁以后建议每 6–12 个月体检一次：体格检查、血常规、生化、尿检，必要时加心脏和影像检查。",
                "关注体重、饮水量、排尿、食欲、关节活动和牙齿变化。",
                "保持适量低冲击运动，控制体重，提供防滑地垫和低边猫砂盆。",
                "任何突然的行为或食欲改变都值得检查，不要简单归因于“老了”。"
            ),
            en = listOf(
                "From about 7 years old, a check-up every 6–12 months: physical exam, blood count, biochemistry, urine test, and heart or imaging tests if needed.",
                "Watch weight, drinking, urination, appetite, joint movement and teeth.",
                "Keep gentle low-impact exercise, control weight, and add non-slip mats and a low-sided litter box.",
                "Any sudden change in behaviour or appetite deserves a check — don't just put it down to old age."
            )
        ),
        CareTopic(
            keywords = listOf("幼犬", "幼猫", "幼宠", "小奶猫", "小奶狗", "puppy", "kitten"),
            zhTitle = "幼宠护理",
            enTitle = "Puppy and kitten care",
            zh = listOf(
                "幼犬幼猫一般从 6–8 周龄开始接种核心疫苗，每 3–4 周一次，直到 16 周龄左右；狂犬疫苗通常 3 月龄后接种。",
                "体内驱虫通常从 2–3 周龄开始，之后按月进行到 6 月龄左右，具体听兽医安排。",
                "少食多餐（每天 3–4 次），使用幼宠专用粮，保证饮水。",
                "注意保暖，完成基础疫苗前避免去宠物密集的地方。"
            ),
            en = listOf(
                "Puppies and kittens usually start core vaccines at 6–8 weeks, repeated every 3–4 weeks until about 16 weeks; rabies is usually given after 3 months.",
                "Internal deworming often starts at 2–3 weeks and repeats monthly until about 6 months; follow your vet's plan.",
                "Feed 3–4 small meals a day of growth food and keep fresh water available.",
                "Keep them warm and avoid crowded pet areas until the basic vaccine course is complete."
            )
        ),
        CareTopic(
            keywords = listOf("拆家", "咬东西", "训练", "乱叫", "行为", "training", "chewing", "barking", "behaviour", "behavior"),
            zhTitle = "行为与训练",
            enTitle = "Behaviour and training",
            zh = listOf(
                "用正向奖励训练：做对了立刻奖励，比惩罚有效得多，不要体罚。",
                "提供足够的运动、嗅闻游戏和磨牙玩具，减少无聊导致的拆家。",
                "乱叫、乱尿前先排除疾病或应激原因，再调整环境和训练。",
                "持续的攻击、严重分离焦虑或自伤行为，建议咨询专业训练师或兽医行为门诊。"
            ),
            en = listOf(
                "Use positive reinforcement: reward immediately when the pet gets it right. It works far better than punishment — never hit.",
                "Provide enough exercise, sniffing games and chew toys to prevent boredom-driven destruction.",
                "Rule out illness or stress before treating barking or house-soiling as a behaviour problem.",
                "For ongoing aggression, severe separation anxiety or self-injury, ask a professional trainer or vet behaviour service."
            )
        ),
        CareTopic(
            keywords = listOf("分离焦虑", "独自在家", "separation anxiety", "alone at home", "home alone"),
            zhTitle = "分离焦虑",
            enTitle = "Separation anxiety",
            zh = listOf(
                "出门和回家时保持平静，不要大声告别或过度兴奋地打招呼。",
                "从几分钟的短暂离开开始，逐步延长，让宠物明白你会回来。",
                "离开时留下益智玩具、藏食玩具或可安全啃咬的物品。",
                "如果出现持续嚎叫、破坏门窗、自伤或长时间不吃，请咨询兽医或行为训练师。"
            ),
            en = listOf(
                "Keep departures and returns calm; don't make a big scene.",
                "Start with absences of a few minutes and build up slowly so the pet learns you come back.",
                "Leave puzzle toys, food toys or safe chews when you go out.",
                "If there is constant howling, damage to doors or windows, self-injury or not eating for long periods, ask a vet or behaviourist."
            )
        ),
        CareTopic(
            keywords = listOf("猫砂", "乱尿", "乱拉", "litter box", "litter", "peeing outside"),
            zhTitle = "猫砂盆管理",
            enTitle = "Litter box tips",
            zh = listOf(
                "猫砂盆数量建议为猫的数量加 1，每天至少铲屎 1–2 次，定期全部更换并清洗。",
                "放在安静、通风、容易到达的位置，远离食盆和水碗。",
                "猫砂盆要足够大，至少是猫身长的 1.5 倍。",
                "突然乱尿先排除泌尿道疾病和应激，尤其是公猫，请尽快就医检查。"
            ),
            en = listOf(
                "Have one litter box per cat plus one extra; scoop 1–2 times a day and replace and wash litter regularly.",
                "Place boxes in quiet, well-ventilated, easy-to-reach spots away from food and water.",
                "The box should be at least 1.5 times the length of the cat.",
                "Sudden house-soiling needs a vet check to rule out urinary disease and stress, especially in male cats."
            )
        ),
        CareTopic(
            keywords = listOf("体检", "检查", "check-up", "checkup", "health check", "annual exam"),
            zhTitle = "定期体检",
            enTitle = "Routine check-ups",
            zh = listOf(
                "健康成年宠物建议每年体检一次，老年宠物每 6–12 个月一次。",
                "常见项目包括体格检查、血常规、生化、尿检和粪检，必要时加影像或心脏检查。",
                "带去体检前整理好疫苗、驱虫、用药和近期症状记录，方便医生判断。",
                "可以在「健康 → 趋势 → 就诊摘要与导出」中导出 PDF 或 CSV。"
            ),
            en = listOf(
                "Healthy adult pets should have a yearly check-up; senior pets every 6–12 months.",
                "Typical tests: physical exam, blood count, biochemistry, urine and stool tests, plus imaging or heart tests if needed.",
                "Before the visit, collect vaccine, deworming, medication and recent symptom records for the vet.",
                "You can export a PDF or CSV from Health → Trends → Visit summary & export."
            )
        ),
        CareTopic(
            keywords = listOf("梳毛", "换毛", "毛球", "shedding", "brush", "hairball"),
            zhTitle = "梳毛与毛球",
            enTitle = "Brushing and hairballs",
            zh = listOf(
                "换毛季每天梳理一次，平时每周 2–3 次，可以减少掉毛和毛球。",
                "猫频繁吐毛球或干呕，可以增加饮水、使用化毛膏或化毛粮，并勤梳毛。",
                "如果持续干呕、呕吐或便秘，请就诊排除异物或肠道问题。",
                "不要给宠物剃光毛发来“降温”，容易晒伤和损伤毛囊。"
            ),
            en = listOf(
                "Brush daily during shedding season and 2–3 times a week otherwise to reduce loose hair and hairballs.",
                "For frequent hairballs, add water, use hairball paste or hairball-control food, and brush more often.",
                "See a vet if retching, vomiting or constipation continues, to rule out foreign bodies or gut problems.",
                "Don't shave a pet completely to 'cool it down'; it can cause sunburn and coat damage."
            )
        )
    )

    // ---- Personalised answers from the pet's own records ----

    private fun insightsFor(ctx: AssistantContext): CareInsights? {
        val pet = ctx.pet ?: return null
        return ctx.insights ?: HealthInsights.compute(pet, ctx.entries, ctx.reminders, ctx.now)
    }

    private fun healthReport(ctx: AssistantContext): String {
        val pet = ctx.pet ?: return t(
            "还没有宠物档案。先在「宠物」页创建档案，我就能根据疫苗、驱虫、体重和症状记录给出健康概况。",
            "There is no pet profile yet. Create one in the Pets tab and I can summarise vaccines, deworming, weight and symptom records."
        )
        val ins = insightsFor(ctx) ?: return ""
        val sb = StringBuilder()
        sb.appendLine(t("${pet.name} 的健康概况", "${pet.name}'s health overview"))
        sb.appendLine(
            t(
                "• 健康评分：${ins.score.score}/100（${ins.score.band}）",
                "• Health score: ${ins.score.score}/100 (${ins.score.band})"
            )
        )
        sb.appendLine(
            t(
                "• 核心疫苗：${ins.vaccines.completed}/${ins.vaccines.total} 已完成",
                "• Core vaccines: ${ins.vaccines.completed}/${ins.vaccines.total} up to date"
            )
        )
        ins.vaccines.items.filter { !it.upToDate }.take(3).forEach { item ->
            sb.appendLine("  – ${item.name}：${item.status}（${item.detail}）")
        }
        val dew = ins.deworming
        sb.appendLine(
            t(
                "• 下次驱虫：${dew?.let { "${Dates.formatDate(it.nextDueAt)}（${Dates.dueText(it.nextDueAt)}）" } ?: "暂无进行中的驱虫提醒"}",
                "• Next deworming: ${dew?.let { "${Dates.formatDate(it.nextDueAt)} (${Dates.dueText(it.nextDueAt)})" } ?: "no active deworming reminder"}"
            )
        )
        val overdue = ctx.reminders.count { it.enabled && it.isOverdue(ctx.now) }
        sb.appendLine(t("• 逾期提醒：$overdue 条", "• Overdue reminders: $overdue"))
        sb.appendLine(
            t(
                "• 最近一次就诊：${ins.lastVisitAt?.let { Dates.formatDate(it) } ?: "暂无记录"}；近 12 个月就诊 ${ins.visitsLastYear} 次",
                "• Last vet visit: ${ins.lastVisitAt?.let { Dates.formatDate(it) } ?: "none recorded"}; ${ins.visitsLastYear} visit(s) in the last 12 months"
            )
        )
        val monthStart = ctx.now - 30L * DAY_MS
        val symptoms = ctx.entries.count {
            it.occurredAt >= monthStart && it.type.isSymptomType && (it.isAbnormal || it.type == HealthEntryType.VOMIT)
        }
        sb.appendLine(t("• 近 30 天症状事件：$symptoms 次", "• Symptom events in the last 30 days: $symptoms"))

        val weights = ctx.entries.filter { it.type == HealthEntryType.WEIGHT && it.amount != null }.sortedBy { it.occurredAt }
        if (weights.size >= 2) {
            val first = weights.first().amount!!
            val last = weights.last().amount!!
            val diff = last - first
            val pct = if (first > 0) (diff / first * 100) else 0.0
            val direction = when {
                diff > 0.05 -> t("上升", "up")
                diff < -0.05 -> t("下降", "down")
                else -> t("基本稳定", "stable")
            }
            sb.appendLine(
                t(
                    "• 体重记录：最近 ${weights.size} 次从 ${Dates.weightText(first)} 变为 ${Dates.weightText(last)}，$direction ${String.format(Locale.US, "%.1f", kotlin.math.abs(pct))}%",
                    "• Weight: over the last ${weights.size} readings, ${Dates.weightText(first)} → ${Dates.weightText(last)} ($direction ${String.format(Locale.US, "%.1f", kotlin.math.abs(pct))}%)"
                )
            )
        } else if (weights.size == 1) {
            sb.appendLine(t("• 体重记录：最近一次 ${Dates.weightText(weights.first().amount!!)}（${Dates.formatDate(weights.first().occurredAt)}）", "• Weight: latest ${Dates.weightText(weights.first().amount!!)} (${Dates.formatDate(weights.first().occurredAt)})"))
        } else if (pet.weightKg != null) {
            sb.appendLine(t("• 体重记录：暂无称重记录，档案体重 ${Dates.weightText(pet.weightKg)}", "• Weight: no weight entries yet, profile weight ${Dates.weightText(pet.weightKg)}"))
        } else {
            sb.appendLine(t("• 体重记录：暂无", "• Weight: none recorded"))
        }

        val weak = ins.score.parts.filter { it.points < it.max }.sortedBy { it.points - it.max }.take(2)
        if (weak.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine(t("可以改进的地方：", "Where to improve:"))
            weak.forEach { part -> sb.appendLine("• ${part.label}：${part.points}/${part.max}（${part.detail}）") }
        }
        return sb.toString().trim()
    }

    private fun vaccineAnswer(ctx: AssistantContext): String {
        val sb = StringBuilder()
        sb.appendLine(t("【疫苗要点】", "[Vaccination basics]"))
        sb.appendLine(t("• 幼犬、幼猫一般从 6–8 周龄开始接种核心疫苗，每 3–4 周一次，直到 16 周龄左右；狂犬疫苗通常在 3 月龄后接种。", "• Puppies and kittens usually start core vaccines at 6–8 weeks, repeated every 3–4 weeks until about 16 weeks; rabies is usually given from 3 months."))
        sb.appendLine(t("• 成年后按疫苗种类每年或每 1–3 年加强一次，具体间隔请遵循兽医建议和疫苗说明书。", "• Adults get boosters yearly or every 1–3 years depending on the vaccine; follow your vet's advice and the vaccine label."))
        sb.appendLine(t("• 接种后一周内尽量避免洗澡、剧烈运动和换环境，少数宠物会有短暂精神差或食欲下降。", "• Avoid baths, intense exercise and big changes for about a week after vaccination; mild tiredness or reduced appetite can happen briefly."))
        val pet = ctx.pet
        if (pet != null) {
            val vac = ctx.reminders.filter { it.kind == ReminderKind.VACCINE }.sortedBy { it.nextDueAt }
            sb.appendLine()
            sb.appendLine(t("${pet.name} 的疫苗提醒：", "${pet.name}'s vaccine reminders:"))
            if (vac.isEmpty()) {
                sb.appendLine(t("• 暂无疫苗提醒，可以在「提醒」页用「自动生成护理计划」一键添加。", "• No vaccine reminders yet. Use Smart care plan on the Reminders tab to add them."))
            } else {
                vac.forEach { reminder ->
                    val last = reminder.lastDoneAt?.let { t("，上次 ${Dates.formatDate(it)}", ", last done ${Dates.formatDate(it)}") } ?: ""
                    sb.appendLine("• ${reminder.title}：${Dates.formatDate(reminder.nextDueAt)}（${Dates.dueText(reminder.nextDueAt)}$last）")
                }
            }
            val ins = insightsFor(ctx)
            val pending = ins?.vaccines?.items?.filter { !it.upToDate }.orEmpty()
            if (pending.isNotEmpty()) {
                sb.appendLine(t("• 尚未完成：", "• Not up to date: ") + pending.joinToString(t("、", ", ")) { "${it.name}（${it.detail}）" })
            }
        }
        return sb.toString().trim()
    }

    private fun dewormAnswer(ctx: AssistantContext): String {
        val sb = StringBuilder()
        sb.appendLine(t("【驱虫要点】", "[Deworming basics]"))
        sb.appendLine(t("• 体内驱虫：成年猫狗通常每 1–3 个月一次；经常外出、吃生食或接触其他动物的宠物建议更频繁。", "• Internal deworming: adult cats and dogs usually every 1–3 months; more often for pets that go outside, eat raw food or meet other animals."))
        sb.appendLine(t("• 体外驱虫（跳蚤、蜱虫、螨虫）：通常每月一次，具体按产品说明。", "• External parasite control (fleas, ticks, mites): usually monthly; follow the product label."))
        sb.appendLine(t("• 幼宠一般从 2–3 周龄开始，按月驱虫到 6 月龄左右。", "• Puppies and kittens often start at 2–3 weeks and are treated monthly until about 6 months."))
        sb.appendLine(t("• 不同产品适用年龄和体重不同，请不要把狗用驱虫药用在猫身上；滴剂使用后避免宠物舔舐。", "• Products differ by age and weight. Never use dog parasite medicine on cats, and stop pets licking spot-on products."))
        val pet = ctx.pet
        if (pet != null) {
            val dew = ctx.reminders.filter { it.enabled && it.kind in DEWORMING_KINDS }.sortedBy { it.nextDueAt }
            sb.appendLine()
            sb.appendLine(t("${pet.name} 的驱虫提醒：", "${pet.name}'s deworming reminders:"))
            if (dew.isEmpty()) {
                sb.appendLine(t("• 暂无进行中的驱虫提醒，可以在「提醒」页添加体内/体外驱虫提醒。", "• No active deworming reminders. Add internal or external ones on the Reminders tab."))
            } else {
                dew.forEach { reminder ->
                    val last = reminder.lastDoneAt?.let { t("，上次 ${Dates.formatDate(it)}", ", last done ${Dates.formatDate(it)}") } ?: t("，尚无完成记录", ", no dose recorded yet")
                    sb.appendLine("• ${reminder.title}：${Dates.formatDate(reminder.nextDueAt)}（${Dates.dueText(reminder.nextDueAt)}$last）")
                }
            }
        }
        return sb.toString().trim()
    }

    private fun reminderAnswer(ctx: AssistantContext): String {
        val petName = ctx.pet?.name ?: t("你的宠物", "your pet")
        if (ctx.reminders.isEmpty()) {
            return t(
                "$petName 目前还没有提醒。可以在「提醒」页点击「自动生成护理计划」，按物种、年龄和记录生成疫苗、驱虫和体检提醒。",
                "$petName has no reminders yet. On the Reminders tab, tap Auto-generate plan to create vaccine, deworming and check-up reminders from species, age and records."
            )
        }
        val sb = StringBuilder()
        sb.appendLine(t("$petName 的提醒（共 ${ctx.reminders.size} 条）：", "Reminders for $petName (${ctx.reminders.size}):"))
        ctx.reminders.sortedBy { it.nextDueAt }.take(8).forEach { reminder ->
            val status = when {
                !reminder.enabled -> t("已暂停", "paused")
                reminder.isOverdue(ctx.now) -> t("已逾期", "overdue")
                else -> Dates.dueText(reminder.nextDueAt)
            }
            sb.appendLine("• ${reminder.title} · ${Dates.formatDate(reminder.nextDueAt)} · $status · ${reminder.intervalText()}")
        }
        if (ctx.reminders.size > 8) {
            sb.appendLine(t("……还有 ${ctx.reminders.size - 8} 条，请到「提醒」页查看。", "…and ${ctx.reminders.size - 8} more on the Reminders tab."))
        }
        val overdue = ctx.reminders.count { it.enabled && it.isOverdue(ctx.now) }
        if (overdue > 0) {
            sb.appendLine(t("有 $overdue 条已逾期，建议尽快处理。", "$overdue reminder(s) are overdue — deal with them soon."))
        }
        return sb.toString().trim()
    }

    private fun weightReport(ctx: AssistantContext): String {
        val pet = ctx.pet ?: return t("还没有宠物档案，暂时无法分析体重。", "No pet profile yet, so there is no weight to analyse.")
        val weights = ctx.entries.filter { it.type == HealthEntryType.WEIGHT && it.amount != null }.sortedBy { it.occurredAt }
        val sb = StringBuilder()
        sb.appendLine(t("${pet.name} 的体重情况", "${pet.name}'s weight"))
        if (weights.isEmpty()) {
            sb.appendLine(
                if (pet.weightKg != null) {
                    t("• 档案体重：${Dates.weightText(pet.weightKg)}，但还没有称重记录。", "• Profile weight: ${Dates.weightText(pet.weightKg)}, but no weight entries yet.")
                } else {
                    t("• 还没有体重记录。", "• No weight recorded yet.")
                }
            )
            sb.appendLine(t("建议每 1–2 周在固定时间称重一次，并在「健康」页记录体重。", "Weigh at the same time every 1–2 weeks and log it on the Health tab."))
            return sb.toString().trim()
        }
        val latest = weights.last()
        sb.appendLine(t("• 最近体重：${Dates.weightText(latest.amount!!)}（${Dates.formatDate(latest.occurredAt)}）", "• Latest weight: ${Dates.weightText(latest.amount!!)} (${Dates.formatDate(latest.occurredAt)})"))
        if (weights.size >= 2) {
            val first = weights.first()
            val diff = latest.amount!! - first.amount!!
            val pct = if (first.amount!! > 0) diff / first.amount!! * 100 else 0.0
            val change = when {
                diff > 0.05 -> t("增加了 ${Dates.weightText(kotlin.math.abs(diff))}（${String.format(Locale.US, "%.1f", pct)}%）", "gained ${Dates.weightText(kotlin.math.abs(diff))} (${String.format(Locale.US, "%.1f", pct)}%)")
                diff < -0.05 -> t("减少了 ${Dates.weightText(kotlin.math.abs(diff))}（${String.format(Locale.US, "%.1f", kotlin.math.abs(pct))}%）", "lost ${Dates.weightText(kotlin.math.abs(diff))} (${String.format(Locale.US, "%.1f", kotlin.math.abs(pct))}%)")
                else -> t("基本稳定", "roughly stable")
            }
            sb.appendLine(t("• 对比 ${weights.size} 次记录中的第一次（${Dates.weightText(first.amount!!)}，${Dates.formatDate(first.occurredAt)}）：$change。", "• Compared with the first of ${weights.size} readings (${Dates.weightText(first.amount!!)}, ${Dates.formatDate(first.occurredAt)}): $change."))
            if (kotlin.math.abs(pct) >= 10.0) {
                sb.appendLine(t("• 体重变化超过 10%，建议咨询兽医，尤其是非计划性的体重下降。", "• A change of 10% or more deserves a vet check, especially unplanned weight loss."))
            } else if (kotlin.math.abs(pct) >= 5.0) {
                sb.appendLine(t("• 体重变化接近或超过 5%，建议继续观察并在 2–4 周内复称；持续下降请就诊。", "• A change around or above 5% is worth watching and re-weighing in 2–4 weeks; see a vet if it keeps dropping."))
            } else {
                sb.appendLine(t("• 近期体重变化不大，保持定期称重即可。", "• Weight has been fairly steady; keep weighing regularly."))
            }
        }
        sb.appendLine(t("提示：单次称重可能有误差，连续多次的趋势更有参考价值。", "Tip: a single reading can vary; the trend across several readings matters more."))
        return sb.toString().trim()
    }

    private fun recentAnswer(ctx: AssistantContext): String {
        val petName = ctx.pet?.name ?: t("你的宠物", "your pet")
        if (ctx.entries.isEmpty()) {
            return t(
                "$petName 还没有健康记录。可以在「健康」页记录进食、饮水、排便、体重、疫苗、就诊等。",
                "$petName has no health records yet. Log meals, water, stool, weight, vaccines and visits on the Health tab."
            )
        }
        val sb = StringBuilder()
        sb.appendLine(t("$petName 最近的健康记录：", "Recent records for $petName:"))
        ctx.entries.sortedByDescending { it.occurredAt }.take(8).forEach { entry ->
            val amount = if (entry.amount != null && entry.type.unit != null) " ${Dates.amountText(entry.amount)} ${entry.type.unit}" else ""
            val abnormal = if (entry.isAbnormal) t("（异常）", " (abnormal)") else ""
            sb.appendLine("• ${Dates.formatDateTime(entry.occurredAt)} · ${entry.type.label}$amount$abnormal")
        }
        if (ctx.entries.size > 8) {
            sb.appendLine(t("……共 ${ctx.entries.size} 条记录，完整的可以在「健康」页查看或导出。", "…${ctx.entries.size} records in total; see or export them on the Health tab."))
        }
        return sb.toString().trim()
    }

    private fun greeting(ctx: AssistantContext): String {
        val pet = ctx.pet
        val sb = StringBuilder()
        sb.appendLine(t("你好！我是宠物健康助手，可以帮你做这些事：", "Hello! I'm the pet health assistant. I can help with:"))
        sb.appendLine(t("• 症状初步评估，例如「呕吐怎么办」「拉肚子怎么处理」；", "• early symptom triage, e.g. \"what should I do about vomiting?\";"))
        sb.appendLine(t("• 日常护理问答，例如「多久驱虫一次」「怎么换粮」；", "• everyday care questions, e.g. \"how often should I deworm?\" or \"how do I switch food?\";"))
        sb.appendLine(t("• 根据宠物档案生成健康摘要，例如「我的宠物健康吗」「下次疫苗什么时候」。", "• a summary from your pet's records, e.g. \"how healthy is my pet?\" or \"when is the next vaccine?\"."))
        if (pet != null) {
            sb.appendLine()
            sb.appendLine(t("当前宠物：${pet.name}（${pet.species.label}）。直接输入问题就可以开始。", "Current pet: ${pet.name} (${pet.species.label}). Just type your question to start."))
        }
        return sb.toString().trim()
    }

    private fun fallback(ctx: AssistantContext): String {
        val sb = StringBuilder()
        sb.appendLine(t("我暂时没有理解这个问题。可以换个说法，或者试试下面这些：", "I didn't quite understand that. Try rephrasing, or ask one of these:"))
        sb.appendLine(t("• 我的宠物健康吗？", "• How healthy is my pet?"))
        sb.appendLine(t("• 呕吐 / 腹泻 / 不吃东西怎么办？", "• What should I do about vomiting, diarrhoea or not eating?"))
        sb.appendLine(t("• 疫苗什么时候打？多久驱虫一次？", "• When are vaccines due? How often should I deworm?"))
        sb.appendLine(t("• 最近体重怎么样？", "• What is my pet's recent weight trend?"))
        ctx.pet?.let { sb.appendLine(t("（当前宠物：${it.name}）", "(Current pet: ${it.name})")) }
        return sb.toString().trim()
    }

    private fun withDisclaimer(body: String, ctx: AssistantContext): String {
        val note = t(
            "以上内容仅供参考，不能替代兽医诊断。如症状严重、持续，或宠物精神食欲明显变差，请尽快联系兽医。",
            "For reference only — this does not replace a veterinary diagnosis. If symptoms are severe, persist, or your pet stops eating or becomes lethargic, contact a vet promptly."
        )
        return "$body\n\n———\n$note"
    }
}

/**
 * Builds the de-identified text sent to an online AI provider.
 * Pet names, owner accounts, microchip numbers, phone numbers, emails,
 * ID numbers and other long digit strings never leave the device.
 */
object AssistantPrompt {

    private val email = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+")
    private val idCard = Regex("(?<!\\d)\\d{17}[\\dXx](?!\\d)")
    private val phone = Regex("(?<!\\d)1[3-9]\\d{9}(?!\\d)")
    private val longDigits = Regex("\\d{6,}")

    private fun t(zh: String, en: String): String = if (AppLocale.chinese) zh else en

    fun system(): String = if (AppLocale.chinese) {
        "你是一名谨慎的宠物健康助手，只提供一般性护理建议和就诊前准备，不做确诊。回答使用简体中文纯文本，用短横线或数字分点，不要使用 Markdown 符号（如 **、#、反引号），控制在 300 字以内。不要推荐人用药物或剂量。如果情况可能紧急，先提醒主人立即就医。回答末尾必须加上：以上内容仅供参考，不能替代兽医诊断。"
    } else {
        "You are a cautious pet health assistant. Give general care advice and pre-visit preparation only; never diagnose. Reply in English in plain text with short bullet points under 200 words; do not use Markdown symbols such as **, # or backticks. Never suggest human medicines or doses. If the situation may be urgent, tell the owner to see a vet immediately. End every answer with: For reference only — not a substitute for veterinary diagnosis."
    }

    fun user(question: String, ctx: AssistantContext): String {
        val sb = StringBuilder()
        val pet = ctx.pet
        if (pet != null) {
            sb.appendLine(t("宠物信息（已去标识化）：", "Pet profile (de-identified):"))
            val breed = pet.breed.takeIf { it.isNotBlank() }?.let { ", ${deidentify(it)}" }.orEmpty()
            sb.appendLine("- " + t("物种", "Species") + ": ${pet.species.name.lowercase(Locale.ROOT)}$breed")
            val neutered = pet.neutered?.let { if (it) t("是", "yes") else t("否", "no") } ?: t("未知", "unknown")
            sb.appendLine("- " + t("性别/绝育", "Sex / neutered") + ": ${pet.gender.name.lowercase(Locale.ROOT)} / $neutered")
            pet.birthDate?.let { sb.appendLine("- " + t("年龄", "Age") + ": ${Dates.ageText(it)}") }
            val weight = ctx.entries.firstOrNull { it.type == HealthEntryType.WEIGHT && it.amount != null }?.amount ?: pet.weightKg
            weight?.let { sb.appendLine("- " + t("体重", "Weight") + ": ${Dates.weightText(it)}") }
            if (pet.allergies.isNotBlank()) {
                sb.appendLine("- " + t("过敏史", "Allergies") + ": ${deidentify(pet.allergies)}")
            }
            val ins = ctx.insights ?: HealthInsights.compute(pet, ctx.entries, ctx.reminders, ctx.now)
            val deworm = ins.deworming?.let {
                t("下次驱虫 ${Dates.formatDate(it.nextDueAt)}。", "next deworming ${Dates.formatDate(it.nextDueAt)}.")
            } ?: t("暂无驱虫提醒。", "no deworming reminder.")
            sb.appendLine(
                t(
                    "健康摘要：评分 ${ins.score.score}/100（${ins.score.band}），核心疫苗 ${ins.vaccines.completed}/${ins.vaccines.total} 已完成，$deworm",
                    "Health summary: score ${ins.score.score}/100 (${ins.score.band}), core vaccines ${ins.vaccines.completed}/${ins.vaccines.total} up to date, $deworm"
                )
            )
        } else {
            sb.appendLine(t("没有宠物档案。", "No pet profile available."))
        }

        if (ctx.reminders.isNotEmpty()) {
            sb.appendLine(t("提醒：", "Reminders:"))
            ctx.reminders.sortedBy { it.nextDueAt }.take(8).forEach { reminder ->
                val dose = if (reminder.dose.isNotBlank()) ", ${deidentify(reminder.dose)}" else ""
                sb.appendLine("- ${deidentify(reminder.title)} (${reminder.kind.name.lowercase(Locale.ROOT)}): ${Dates.formatDate(reminder.nextDueAt)} ${Dates.dueText(reminder.nextDueAt)}$dose")
            }
        }

        val recent = ctx.entries.sortedByDescending { it.occurredAt }.take(12)
        if (recent.isNotEmpty()) {
            sb.appendLine(t("最近记录：", "Recent records:"))
            recent.forEach { entry ->
                val line = StringBuilder("- ${Dates.formatDateTime(entry.occurredAt)} ${entry.type.name.lowercase(Locale.ROOT)}")
                if (entry.amount != null && entry.type.unit != null) {
                    line.append(" ${Dates.amountText(entry.amount)} ${entry.type.unit}")
                }
                if (entry.isAbnormal) line.append(" [abnormal]")
                val note = deidentify(entry.note).take(60)
                if (note.isNotBlank()) line.append(": $note")
                sb.appendLine(line)
            }
        }

        sb.appendLine()
        sb.appendLine(t("主人问题：", "Owner's question: ") + deidentify(question))
        return sb.toString().trim()
    }

    fun deidentify(text: String): String {
        if (text.isBlank()) return ""
        var out = email.replace(text, "[email]")
        out = idCard.replace(out, "[id]")
        out = phone.replace(out, "[phone]")
        out = longDigits.replace(out, "[number]")
        return out
    }
}
