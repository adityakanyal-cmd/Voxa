package com.aditya.Voxa

import android.content.Context

object RoastLibrary {

    private const val PREFS_NAME = "voicelock_roast_bag_prefs"
    private const val KEY_NEXT_IS_HINGLISH = "cycle_next_is_hinglish"

    private const val BAG_MORNING = "bag_morning_snooze_v3"
    private const val BAG_CHECK_IN = "bag_check_in_relapse_v3"
    private const val BAG_DAYTIME = "bag_daytime_reality_v3"
    private const val BAG_BEDTIME = "bag_bedtime_nudge_v3"
    private const val BAG_ALL = "bag_all_roasts_v3"

    // 1A. Morning / Snooze — English (25)
    val MORNING_SNOOZE_EN: List<String> = listOf(
        "Oh, five more minutes? Bold strategy from someone who's already running out of excuses.",
        "You really fought the alarm for three rounds just to end up in the exact same miserable spot — late.",
        "Congratulations. Your pillow just won another championship without even breaking a sweat.",
        "You didn't just silence the alarm; you gently tucked your ambitions back under the blanket.",
        "The confidence you had setting this alarm last night was genuinely inspiring. Shame you killed that guy at sunrise.",
        "Every snooze is a tiny resignation letter to the person you promised to become.",
        "Imagine getting outsmarted every single morning by a piece of memory foam.",
        "I hope the dream was worth being the exact same person you swore you wouldn't be this year.",
        "Ah yes, the classic 'I'll just close my eyes for a second' speedrun straight into regret.",
        "Your alarm worked harder this morning than you have all week.",
        "You spoke the wake-up phrase like you're a warrior. Spoiler: warriors don't negotiate with cotton sheets.",
        "That wasn't a power nap. That was you forfeiting the morning on easy mode.",
        "Somewhere out there, the version of you who woke up on time is embarrassed to share a name with you.",
        "Do you hear that silence? That's your goals quietly unsubscribing.",
        "You begged me to lock this alarm with your voice because you didn't trust yourself. Smart move — you were right not to.",
        "Fascinating how tired you are for someone whose biggest cardio yesterday was unlocking a phone.",
        "Snoozing won't fix your sleep schedule, your grades, or your life — it just delays the panic.",
        "At this point, stop setting alarms for productivity and start setting them for comedic relief.",
        "I admire your loyalty to the mattress. If only you were half that committed to your own future.",
        "You really heard 'wake up' and treated it like an optional software update.",
        "Remember that speech you gave yourself at midnight about 'locking in'? Yeah, neither does your bed.",
        "You're not 'not a morning person.' You're just allergic to keeping promises to yourself.",
        "The sun didn't even ask for overtime, yet somehow you're the one exhausted doing nothing.",
        "Look at you — finally vertical. Someone call the news, history has been made.",
        "First thing you did today was break a promise you made to yourself eight hours ago. Strong start."
    )

    // 1B. Morning / Snooze — Hinglish (13)
    val MORNING_SNOOZE_HINGLISH: List<String> = listOf(
        "Bas 5 minute aur? Bhai tere '5 minute' mein logon ke career set ho jaate hain.",
        "Raat ko 2 baje jo tu 'kal se life change karunga' bol raha tha, us bande ko subah hote hi maar diya tune.",
        "Wah sher! Ek takiye aur kambal se haar gaya, aur sapne dekh raha hai duniya jeetne ke.",
        "Alarm band karke khud ko hero mat samajh, tu bas apni zindagi ko snooze pe daal raha hai.",
        "Teri neend toh badi mehengi hai bhai — roz subah tere sapno ka khoon karke poori hoti hai.",
        "Voice-lock isliye lagaya tha kyunki tujhe khud pe bharosa nahi tha. Sahi kiya, bharosa karne layak hai bhi nahi.",
        "Subah uthna tujhse hota nahi, aur plan bana rakha hai billionaire banne ka. Wah bete wah.",
        "Aankh khul gayi? Shukriya! Ab zara dekh le duniya aage nikal gayi aur tu abhi bhi bed pe pada hai.",
        "Snooze button tera sabse bada dushman nahi hai — teri khud ki aukaat se zyada aalas hai.",
        "Gharwale sochte hain ladka mehnat kar raha hai, aur yahan ladka razai ke saath toxic relationship mein hai.",
        "Itna thak kaise jaata hai bhai tu? Kal poora din bas reels scroll karke haath dukh gaye kya?",
        "Tu alarm se nahi jeeta, alarm ne tujhse haar maan li ki iska kuch nahi ho sakta.",
        "Din ka pehla kaam hi khud se kiya hua vaada todna tha. Bahut badhiya shuruat hai, lage raho."
    )

    // 2A. 15-Minute Check-In / Relapse — English (25)
    val CHECK_IN_RELAPSE_EN: List<String> = listOf(
        "15 minutes later check: are you actually up, or just staring at the ceiling like a buffering video?",
        "Quick audit — feet on the floor, or are you horizontally negotiating with your conscience again?",
        "Don't lie to the notification. Lying to yourself is already taking up most of your schedule.",
        "If you went back to sleep, I'm not even mad. Just disappointed in an extraordinarily predictable way.",
        "Checking in: did you wash your face, or did you just rotate to the cold side of the pillow?",
        "I gave you 15 minutes to prove you meant it. Please tell me you didn't turn this into a crime scene.",
        "Still upright? Or did gravity magically triple the second I stopped screaming?",
        "Just checking if you're building a life right now or slowly marinating in your blanket.",
        "Reminder: thinking about getting up while lying flat doesn't actually burn calories or count as effort.",
        "If you're still in bed reading this, your phone officially has more discipline than your spine.",
        "Fifteen minutes gone. What do you have to show for it — a real morning or a warm indent in the mattress?",
        "Be honest: are you getting ready, or scrolling with one eye shut hoping time freezes?",
        "Your future self sent me to ask one question: 'Really? Again?'",
        "At this exact moment, someone with half your potential is already awake and taking your spot.",
        "If you tapped 'Still in Bed,' don't worry — nobody expected a plot twist anyway.",
        "Notice how warm and cozy your bed feels right now? That's comfort quietly charging interest on your regrets.",
        "Quick pulse check: did you defeat the blanket, or did it just fold you back inside?",
        "I stopped ringing because I respected you. Don't make me regret giving you basic human trust.",
        "If you're scrolling reels horizontally right now, you didn't wake up — you just relocated your coma.",
        "Checking in before noon catches you lacking. Stand up before the guilt kicks in too hard.",
        "Your day didn't ruin itself. It just took notes from the last 15 minutes.",
        "Imagine installing an anti-snooze voice-lock app just to outsmart it by doing literally nothing afterward.",
        "Stand up. The ceiling hasn't changed since yesterday, and neither will your results if you stay down.",
        "Fifteen minutes of momentum or fifteen minutes of excuses — pick which character you're playing today.",
        "If you closed your eyes 'just to rest,' congratulations — you just played yourself in HD."
    )

    // 2B. 15-Minute Check-In / Relapse — Hinglish (13)
    val CHECK_IN_RELAPSE_HINGLISH: List<String> = listOf(
        "15 minute ho gaye bhai — sach bata, uth gaya ya phir se chhat ko ghoor ke overthinking chal rahi hai?",
        "Notification se jhooth bol lega, par jab result aayega tab kisko muh dikhayega?",
        "Agar abhi bhi bed pe leta hai na, toh bhai seedha bol de — 'mujhe average hi rehna hai.'",
        "Kambal ki garmi badi achhi lag rahi hogi na? Wahi aaram aage jaake sabse bada regret banega.",
        "15 minute pehle bade josh mein phrase bola tha. Ab kya hua, hawa nikal gayi?",
        "Ek aankh khol ke phone chala raha hai na? Isko uthna nahi, neend ka premium version kehte hain.",
        "Tera future self upar se dekh raha hai aur soch raha hai — 'yaar isko thodi si sharam kyun nahi aati?'",
        "Jis time tu yahan karwat badal raha hai, usi time koi aur teri seat aur tera sapna leke bhaag raha hai.",
        "Agar tu 'Still in Bed' dabane wala hai toh surprise mat hona — mujhe waise bhi tujhse zero umeed thi.",
        "Itna high-tech voice alarm lagaya aur phir bhi bed se nahi uth paaya? Technology bhi sharma gayi bhai.",
        "Lete-lete sochne se life set hoti toh tu ab tak top pe hota. Uth ja ab!",
        "15 minute barbaad kar diye aur abhi toh din shuru bhi nahi hua. Kya mast speedrun chal raha hai failure ka.",
        "Paani maar muh pe aur khada ho ja — chhat pe tera career nahi chipka hua hai."
    )

    // 3A. Daytime Reality Checks — English (25)
    val DAYTIME_REALITY_EN: List<String> = listOf(
        "Half the day is already gone. How's that 'new me' schedule holding up — still in beta?",
        "Just a casual reminder that saying 'I'll start tomorrow' is basically a subscription you forget to cancel.",
        "You have the exact same 24 hours as everyone you envy, minus the part where you actually use them.",
        "Screen time checks are going to hurt worse than this notification ever could.",
        "Don't worry about failing today. You're doing an amazing job avoiding even starting.",
        "Busy doing nothing all afternoon and somehow still wondering why you feel behind?",
        "You don't need more motivation. You need to stop lying to yourself with pretty to-do lists.",
        "Remember how serious you sounded when you made that plan? Wild how fast fiction expires.",
        "If procrastinating were an Olympic sport, you'd still arrive late to claim the medal.",
        "Quick reality check: scrolling past successful people isn't technically 'research.'",
        "Your potential is sitting in the corner collecting dust while you debate taking a nap.",
        "Every hour you waste right now has to be paid back later — with panic and zero sleep.",
        "You call it 'taking a short break.' The clock calls it a missing three-hour crime.",
        "At this rate, the only streak you're protecting is letting yourself down.",
        "Not saying you're wasting the day, just noting the day is filing a complaint for neglect.",
        "Funny how you always have energy for distractions, yet somehow your goals put you to sleep.",
        "That deadline isn't nervous about you. Honestly, it's pretty confident it's going to win.",
        "Imagine explaining your afternoon to the version of you five years from now. Awkward, right?",
        "Hope whatever you're distracting yourself with pays rent, because it's living full-time in your schedule.",
        "You wanted a strict alarm app to fix your discipline. Plot twist: you're still the bottleneck.",
        "Take a deep breath, look at what you actually finished today, and try not to laugh.",
        "Comfort is addictive. Look at how easily you traded a productive afternoon for literally nothing.",
        "Waiting until you 'feel like it'? Bold plan — people retire waiting for that feeling.",
        "You're not overwhelmed by the work. You're overwhelmed by the pile of times you said 'later.'",
        "Just checking in: are you making progress, or just intensely imagining yourself making progress?"
    )

    // 3B. Daytime Reality Checks — Hinglish (12)
    val DAYTIME_REALITY_HINGLISH: List<String> = listOf(
        "Aadha din nikal gaya bhai. Tera woh 'aaj phod dunga' wala schedule kahan dafan kar diya?",
        "Sabke paas wahi 24 ghante hain — bas farq itna hai ki tu unhe reels aur bahanon pe uda raha hai.",
        "Tera screen time dekh ke tera future bhi kone mein baith ke ro raha hoga.",
        "'Kal se pakka' bolte-bolte aadha saal nikal gaya. Ab agle janam ka wait kar raha hai kya?",
        "Tu break nahi le raha bhai, tu apni zindagi se chhutti leke baitha hai.",
        "Kya lagta hai, motivational reels like karne se success ghar pe delivery ho jayegi?",
        "Kaam karne ka 'mood' aane ka wait kar raha hai? Log budhe ho jaate hain us mood ke intezaar mein.",
        "Badi-badi baatein, zero execution. Bhai tu apna khud ka sabse bada scam hai.",
        "Jo kaam abhi taal raha hai na, wahi raat ko 1 baje panic attack ban ke wapas aayega.",
        "Aaj kya ukhaad liya ab tak? Ek second ruk ke soch — aur hansna mat.",
        "Tujhe lagta hai tere paas bahut time hai. Galatfehmi hai bhai, sabse mehengi wali.",
        "Distraction ke liye full energy hai, aur apne goals ke naam pe neend aa jaati hai. Wah kya baat hai."
    )

    // 4A. Bedtime Nudges — English (25)
    val BEDTIME_NUDGE_EN: List<String> = listOf(
        "Put the phone down. Whatever you're watching at this hour isn't funnier than your face at 6 AM.",
        "Setting a 6 AM alarm while still staring at a bright screen is pure dark comedy.",
        "Go to sleep. Staying up late won't magically add hours to your day — it just murders tomorrow's brain.",
        "You're not a 'night owl.' You're just avoiding tomorrow's responsibilities by sacrificing sleep.",
        "Reminder: tomorrow's you is currently writing a very angry letter to tonight's you.",
        "Close the app. You've already seen the end of the internet twice today.",
        "Bold of you to plan an early morning while actively sabotaging your own nervous system.",
        "One more video? Sure — let's see how loudly you regret that when my siren goes off.",
        "Sleep now, or spend tomorrow yawning through problems you created tonight.",
        "The night doesn't owe you 'revenge bedtime.' Your sleep debt just wants its money back.",
        "You're scrolling like the algorithm is about to hand you the meaning of life. It won't. Sleep.",
        "Every minute you stay awake right now is a direct donation to tomorrow's snooze count.",
        "Don't pretend you're 'winding down' with your thumb doing marathons on the screen.",
        "Your future self doesn't need a miracle tomorrow morning — just a functioning body that slept tonight.",
        "Turn it off. Nothing good happens after midnight except bad decisions and worse alarms.",
        "You know you're going to hate me when I ring. Do us both a favor and go to sleep now.",
        "Fascinating how you're exhausted all day, then magically gain superpowers the second it's bedtime.",
        "If you don't sleep soon, tomorrow's morning wake-up phrase is going to sound like a hostage tape.",
        "Plug in the charger, lock the screen, and stop pretending you have anything urgent left to scroll.",
        "Sleep is free, effortless, and literally fixes half your mood — naturally you refuse to take it.",
        "Remember this exact moment tomorrow morning when you're begging for five more minutes.",
        "You're negotiating with bedtime like you didn't already lose this exact fight last night.",
        "Good night — and please stop writing checks your sleep-deprived morning self has to bounce.",
        "Rest now so you have zero excuses left when the alarm calls your bluff.",
        "Phone down. Lights off. Let tomorrow's version of you wake up sharp instead of tragic."
    )

    // 4B. Bedtime Nudges — Hinglish (12)
    val BEDTIME_NUDGE_HINGLISH: List<String> = listOf(
        "Phone rakh de bhai. Raat ko 11 baje jo tu dekh raha hai, usse zyada funny subah teri shakal lagne wali hai.",
        "Subah 6 baje ka alarm laga ke raat bhar screen ghoorna — isse kehte hain khud ki barbadi ka live telecast.",
        "Tu koi 'night owl' nahi hai bhai, tu bas kal ki zimmedariyon se bhaag raha hai.",
        "Bas ek aur reel? Haan dekh le, subah jab siren bajega tab yahi reel yaad karke rona.",
        "So ja ab. Internet khatam nahi hone wala, par teri kal ki poori productivity zaroor khatam ho jayegi.",
        "Abhi har minute jo tu jaag raha hai, woh seedha kal subah ke snooze account mein jama ho raha hai.",
        "Raat ko 12 baje achanak life sudharne ka josh aata hai, aur subah 7 baje wahi josh mar jaata hai. So ja chupchap.",
        "Kal wala tu abhi se tujhe gaaliyan de raha hai is harkat ke liye. Phone side mein rakh.",
        "Neend muft hai, sukoon deti hai, dimaag theek karti hai — tabhi toh tujhe bilkul pasand nahi.",
        "Charger laga, screen lock kar, aur sone ki acting nahi, asli mein so ja.",
        "Din bhar mara-mara phirta hai aur raat hote hi tere andar ka Batman jaag jaata hai. Band kar phone!",
        "So ja bhai, warna kal subah wake-up phrase bolte waqt awaaz kisi zombie jaisi niklegi."
    )

    // Combined Pools (150 Total: 100 English + 50 Hinglish)
    val MORNING_SNOOZE: List<String> = MORNING_SNOOZE_EN + MORNING_SNOOZE_HINGLISH
    val CHECK_IN_RELAPSE: List<String> = CHECK_IN_RELAPSE_EN + CHECK_IN_RELAPSE_HINGLISH
    val DAYTIME_REALITY: List<String> = DAYTIME_REALITY_EN + DAYTIME_REALITY_HINGLISH
    val BEDTIME_NUDGE: List<String> = BEDTIME_NUDGE_EN + BEDTIME_NUDGE_HINGLISH

    private val ALL_EN: List<String> =
        MORNING_SNOOZE_EN + CHECK_IN_RELAPSE_EN + DAYTIME_REALITY_EN + BEDTIME_NUDGE_EN
    private val ALL_HINGLISH: List<String> =
        MORNING_SNOOZE_HINGLISH + CHECK_IN_RELAPSE_HINGLISH + DAYTIME_REALITY_HINGLISH + BEDTIME_NUDGE_HINGLISH

    val ALL_ROASTS: List<String> = ALL_EN + ALL_HINGLISH

    fun nextMorningRoast(context: Context): String =
        drawAlternating(context, BAG_MORNING, MORNING_SNOOZE_EN, MORNING_SNOOZE_HINGLISH)

    fun nextCheckInRoast(context: Context): String =
        drawAlternating(context, BAG_CHECK_IN, CHECK_IN_RELAPSE_EN, CHECK_IN_RELAPSE_HINGLISH)

    fun nextDaytimeRoast(context: Context): String =
        drawAlternating(context, BAG_DAYTIME, DAYTIME_REALITY_EN, DAYTIME_REALITY_HINGLISH)

    fun nextBedtimeRoast(context: Context): String =
        drawAlternating(context, BAG_BEDTIME, BEDTIME_NUDGE_EN, BEDTIME_NUDGE_HINGLISH)

    fun nextAnyRoast(context: Context): String =
        drawAlternating(context, BAG_ALL, ALL_EN, ALL_HINGLISH)

    fun resetHistory(context: Context) {
        prefs(context).edit().clear().apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Strictly alternates: English -> Hinglish -> English -> Hinglish across all roasts,
     * drawing from separate zero-repeat shuffle bags for each language.
     */
    private fun drawAlternating(
        context: Context,
        baseKey: String,
        englishPool: List<String>,
        hinglishPool: List<String>
    ): String {
        val p = prefs(context)
        val useHinglish = p.getBoolean(KEY_NEXT_IS_HINGLISH, false)

        val chosen = if (useHinglish && hinglishPool.isNotEmpty()) {
            drawFromBag(context, "${baseKey}_hi", hinglishPool)
        } else {
            drawFromBag(context, "${baseKey}_en", englishPool)
        }

        // Flip language for the next notification
        p.edit().putBoolean(KEY_NEXT_IS_HINGLISH, !useHinglish).apply()
        return chosen
    }

    /**
     * Shuffle-bag selector: serves every roast in [pool] once in random order
     * before reshuffling, avoiding back-to-back repeats across cycle boundaries.
     */
    private fun drawFromBag(context: Context, bagKey: String, pool: List<String>): String {
        if (pool.isEmpty()) return "Wake up before your regrets do."
        val p = prefs(context)
        val lastKey = "${bagKey}_last"

        val savedRaw = p.getString(bagKey, "").orEmpty()
        val remaining = savedRaw
            .split(',')
            .mapNotNull { it.toIntOrNull() }
            .filter { it in pool.indices }
            .toMutableList()

        val lastIndex = p.getInt(lastKey, -1)

        if (remaining.isEmpty()) {
            remaining.addAll(pool.indices.shuffled())
            if (remaining.size > 1 && remaining.first() == lastIndex) {
                val swapIdx = remaining.removeAt(0)
                remaining.add(swapIdx)
            }
        }

        val chosenIndex = remaining.removeAt(0)
        p.edit()
            .putString(bagKey, remaining.joinToString(","))
            .putInt(lastKey, chosenIndex)
            .apply()

        return pool[chosenIndex]
    }
}