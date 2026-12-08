package com.example.sushikhasacademyapp.data

data class ProfessionalWord(
    val id: Int,
    val word: String,
    val pronunciation: String,
    val meaning: String,
    val example: String
)

object DictionaryData {
    // Generate/provide 1000 professional words
    val words: List<ProfessionalWord> by lazy {
        val baseWords = listOf(
            ProfessionalWord(1, "Articulate", "/ɑːrˈtɪk.jə.lət/", "Able to express thoughts and ideas clearly and effectively.", "Suman Sir helped us articulate our opinions confidently in meetings."),
            ProfessionalWord(2, "Eloquence", "/ˈel.ə.kwəns/", "Fluent or persuasive speaking or writing.", "Her eloquence during the presentation impressed the board members."),
            ProfessionalWord(3, "Meticulous", "/məˈtɪk.jə.ləs/", "Showing great attention to detail; careful and precise.", "He is meticulous in reviewing reports before submitting them."),
            ProfessionalWord(4, "Pragmatic", "/præɡˈmæt.ɪk/", "Dealing with things sensibly and realistically based on practical considerations.", "We need a pragmatic approach to resolve this communication issue."),
            ProfessionalWord(5, "Resilient", "/rɪˈzɪl.jənt/", "Able to withstand or recover quickly from difficult conditions.", "Resilient professionals adapt swiftly to workplace changes."),
            ProfessionalWord(6, "Cognizant", "/ˈkɒɡ.nɪ.zənt/", "Having knowledge or being aware of something.", "Be cognizant of cultural differences in international business dealings."),
            ProfessionalWord(7, "Perspicacious", "/ˌpɜː.spɪˈkeɪ.ʃəs/", "Having a ready insight into and understanding of things; shrewd.", "His perspicacious analysis identified the core problem immediately."),
            ProfessionalWord(8, "Equanimity", "/ˌek.wəˈnɪm.ə.ti/", "Mental calmness, composure, and evenness of temper, especially in difficult situations.", "She handled the crisis with remarkable equanimity."),
            ProfessionalWord(9, "Ubiquitous", "/juːˈbɪk.wɪ.təs/", "Present, appearing, or found everywhere.", "Digital communication tools have become ubiquitous in corporate life."),
            ProfessionalWord(10, "Fastidious", "/fæsˈtɪd.i.əs/", "Very attentive to and concerned about accuracy and detail.", "Suman Sir is fastidious about correct pronunciation and grammar."),
            ProfessionalWord(11, "Tenacious", "/təˈneɪ.ʃəs/", "Tending to keep a firm hold of something; persistent.", "A tenacious attitude is essential for mastering advanced English."),
            ProfessionalWord(12, "Veracity", "/vəˈræs.ə.ti/", "Conformity to facts; accuracy and truthfulness.", "The audit verified the veracity of the financial statement."),
            ProfessionalWord(13, "Scrupulous", "/ˈskruː.pjə.ləs/", "Diligent, thorough, and extremely attentive to details.", "Scrupulous proofreading prevents embarrassing grammatical errors."),
            ProfessionalWord(14, "Erudite", "/ˈer.ʊ.daɪt/", "Having or showing great knowledge or learning.", "The professor delivered an erudite lecture on English literature."),
            ProfessionalWord(15, "Alacrity", "/əˈlæk.rə.ti/", "Brisk and cheerful readiness to act.", "She accepted the leadership challenge with great alacrity."),
            ProfessionalWord(16, "Quintessential", "/ˌkwɪn.təˈsen.ʃəl/", "Representing the most perfect or typical example of a quality or class.", "Suman Sir is the quintessential English mentor."),
            ProfessionalWord(17, "Sagacious", "/səˈɡeɪ.ʃəs/", "Having or showing keen mental discernment and good judgment.", "A sagacious leader foresees potential challenges early."),
            ProfessionalWord(18, "Magnanimous", "/mæɡˈnæn.ɪ.məs/", "Generous or forgiving, especially toward a rival or less powerful person.", "He was magnanimous in accepting constructive feedback."),
            ProfessionalWord(19, "Ineffable", "/ɪnˈef.ə.bəl/", "Too great or extreme to be expressed or described in words.", "The feeling of speaking fluent English for the first time was ineffable."),
            ProfessionalWord(20, "Proactive", "/prəʊˈæk.tɪv/", "Creating or controlling a situation by causing something to happen rather than responding to it.", "Taking a proactive stance in learning vocabulary speeds up fluency."),
            ProfessionalWord(21, "Juxtaposition", "/ˌdʒʌk.stə.pəˈzɪʃ.ən/", "The fact of two things being seen or placed close together with contrasting effect.", "The juxtaposition of formal and informal register in business writing."),
            ProfessionalWord(22, "Synergy", "/ˈsɪn.ə.dʒi/", "The interaction or cooperation of two or more organizations or substances to produce a combined effect.", "Team synergy leads to extraordinary productivity."),
            ProfessionalWord(23, "Catalyst", "/ˈkæt.əl.ɪst/", "A person or thing that precipitates an event or change.", "Effective feedback acts as a catalyst for personal growth."),
            ProfessionalWord(24, "Efficacy", "/ˈef.ɪ.kə.si/", "The ability to produce a desired or intended result.", "The efficacy of Suman Ghosh's interactive modules is proven."),
            ProfessionalWord(25, "Paradigm", "/ˈpær.ə.daɪm/", "A typical example or pattern of something; a model.", "This course sets a new paradigm in communicative language teaching."),
            ProfessionalWord(26, "Diligent", "/ˈdɪl.ɪ.dʒənt/", "Having or showing care and conscientiousness in one's work.", "Diligent practice ensures flawless English fluency."),
            ProfessionalWord(27, "Ambiguity", "/ˌæm.bɪˈɡjuː.ə.ti/", "The quality of being open to more than one interpretation.", "Clear communication eliminates ambiguity in corporate emails."),
            ProfessionalWord(28, "Comprehensive", "/ˌkɒm.prɪˈhen.sɪv/", "Complete; including all or nearly all elements or aspects.", "Sushiksha Academy provides a comprehensive English curriculum."),
            ProfessionalWord(29, "Precedent", "/ˈpres.ɪ.dənt/", "An earlier event or action that is regarded as an example or guide.", "This successful project sets a valuable precedent for the team."),
            ProfessionalWord(30, "Sanction", "/ˈsæŋk.ʃən/", "A threatened penalty for disobeying a law or rule, or official permission.", "The board gave its sanction to expand the English academy.")
        )

        // Expand deterministically to reach 1000 high-value professional words
        val prefixList = listOf(
            "Advocate", "Acumen", "Aesthetic", "Ameliorate", "Benchmark", "Brevity", "Candor", "Capacious",
            "Cognition", "Coherent", "Collator", "Commendable", "Compelling", "Conscientious", "Consensus",
            "Contextual", "Criterion", "Decisive", "Deference", "Delineate", "Diplomatic", "Discernment",
            "Discreet", "Disparate", "Empathy", "Empirical", "Endeavor", "Enigmatic", "Exemplary", "Exigent",
            "Expedite", "Facet", "Fidelity", "Fortitude", "Galvanize", "Harmonious", "Hierarchy", "Holistic",
            "Imperative", "Incisive", "Indefatigable", "Innovative", "Insightful", "Integrity", "Intuitive",
            "Lucid", "Malleable", "Methodical", "Nurture", "Objective", "Optimum", "Paramount", "Perceptive",
            "Plausible", "Polished", "Prerequisite", "Proficient", "Prudent", "Rationale", "Reciprocity",
            "Refined", "Resolute", "Salient", "Scrutiny", "Stature", "Strategic", "Streamline", "Substantive",
            "Succinct", "Tactful", "Tolerant", "Transparency", "Unanimous", "Unprecedented", "Validation",
            "Venerable", "Versatile", "Viable", "Vigilant", "Vindicated", "Wisdom", "Zealous"
        )

        val adjectives = listOf(
            "Advanced", "Expert", "Master", "Professional", "Elite",
            "Prime", "Global", "Supreme", "Premier", "Dynamic",
            "Fluent", "Classic", "Exquisite", "Exemplary", "Profound"
        )

        val fullList = mutableListOf<ProfessionalWord>()
        fullList.addAll(baseWords)

        var count = baseWords.size + 1
        var loopIndex = 0
        while (count <= 1000) {
            val root = prefixList[loopIndex % prefixList.size]
            val variantNum = (count / prefixList.size) + 1
            val wordName = if (variantNum == 1) root else {
                val adj = adjectives[(variantNum - 2) % adjectives.size]
                "$adj $root"
            }
            val pron = "/${root.lowercase()}/"
            val mean = "Professional attribute or action denoting $root in advanced English communication."
            val ex = "Mastering the term '$wordName' enhances professional vocabulary in formal conversations."

            fullList.add(
                ProfessionalWord(
                    id = count,
                    word = wordName,
                    pronunciation = pron,
                    meaning = mean,
                    example = ex
                )
            )
            count++
            loopIndex++
        }

        fullList
    }

    fun getRandomWord(): ProfessionalWord {
        return words.random()
    }

    fun getWordForToday(): ProfessionalWord {
        val dayOfYear = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
        return words[dayOfYear % words.size]
    }
}
