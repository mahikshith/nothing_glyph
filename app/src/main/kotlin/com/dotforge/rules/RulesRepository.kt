package com.dotforge.rules

import com.dotforge.engine.Until
import com.dotforge.filter.Condition
import com.dotforge.filter.Field
import com.dotforge.filter.Group
import com.dotforge.filter.Match
import com.dotforge.filter.NamedList
import com.dotforge.filter.Op
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
private data class RulesFile(val version: Int = VERSION, val rules: List<Rule>, val lists: List<NamedList> = emptyList()) {
    companion object {
        const val VERSION = 7
    }
}

/** A rule as saved by version 2: fixed slots for apps, people and keywords. */
@Serializable
internal data class RuleV2(
    val id: String,
    val name: String = "New rule",
    val enabled: Boolean = true,
    val packages: List<String> = emptyList(),
    val people: List<String> = emptyList(),
    val starred: Boolean = false,
    val unknown: Boolean = false,
    val keywords: List<String> = emptyList(),
    val keywordMode: KeywordMode = KeywordMode.ANY,
    val regex: Boolean = false,
    val glyph: GlyphStyle = GlyphStyle.PULSE,
    val designId: String? = null,
    val until: Until = Until.READ,
    val priority: Int = 0,
    val soundUri: String? = null,
    val soundName: String? = null,
) {
    /**
     * The same rule in the filter engine: apps stay the rule's apps; people, starred and unknown senders (any
     * of them) become one group; keywords become "contains" (or "matches regex") conditions, all of them for
     * All, none of them for None.
     */
    fun migrate(): Rule {
        val words = keywords.map { it.trim() }.filter { it.isNotEmpty() }
        val op = if (regex) Op.REGEX else Op.CONTAINS
        val wordConditions = when {
            words.isEmpty() -> emptyList()
            keywordMode == KeywordMode.ANY -> listOf(Condition(Field.MESSAGE, op, words))
            keywordMode == KeywordMode.ALL -> words.map { Condition(Field.MESSAGE, op, listOf(it)) }
            regex -> listOf(Condition(Field.MESSAGE, Op.REGEX, words, not = true))
            else -> listOf(Condition(Field.MESSAGE, Op.NOT_CONTAINS, words))
        }
        val who = buildList {
            people.map { it.trim() }.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }?.let { add(Condition(Field.SENDER, Op.CONTAINS, it)) }
            if (starred) add(Condition.flag(Field.STARRED))
            if (unknown) add(Condition.flag(Field.CONTACT, yes = false))
        }
        val (conditions, groups) = when (who.size) {
            0 -> wordConditions to emptyList()
            1 -> (who + wordConditions) to emptyList()
            else -> wordConditions to listOf(Group(all = false, conditions = who))
        }
        return Rule(
            id = id, name = name, enabled = enabled, source = Source.APPS, packages = packages,
            match = Match(all = true, conditions = conditions, groups = groups),
            action = Action.SHOW, glyph = glyph, designId = designId, until = until, priority = priority,
            soundUri = soundUri, soundName = soundName,
        )
    }
}

/** A rule as saved by version 1 (a bare JSON array), read once to migrate. */
@Serializable
private data class LegacyRule(
    val id: String,
    val name: String = "Rule",
    val enabled: Boolean = true,
    val packages: List<String> = emptyList(),
    val senders: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val keywordMode: String = "ANY",
    val effect: String = "PULSE",
    val hold: Boolean = false,
    val suppress: Boolean = false,
) {
    fun migrate() = RuleV2(
        id = id,
        name = name,
        enabled = enabled,
        packages = packages,
        people = senders,
        keywords = keywords,
        keywordMode = KeywordMode.entries.firstOrNull { it.name == keywordMode } ?: KeywordMode.ANY,
        regex = keywordMode == "REGEX",
        glyph = when (effect) {
            "RING" -> GlyphStyle.RING
            "LETTER" -> GlyphStyle.LETTER
            "FLASH" -> GlyphStyle.FLASH
            "MARQUEE" -> GlyphStyle.NAME
            "SPARKLE" -> GlyphStyle.SPARKLE
            "CUSTOM" -> GlyphStyle.DESIGN
            else -> GlyphStyle.PULSE
        },
        until = if (hold) Until.READ else Until.TIMEOUT,
    )
}

/**
 * Rules and named lists, saved as JSON in app storage: `{"version":4,"rules":[...],"lists":[...]}`.
 *
 * Migrations run once on load and keep every setting:
 * - version 1 (a bare array) and version 2 (apps / people / keywords slots) rules become filter-engine rules;
 * - the old spam filter's settings ([legacySpam]: words, patterns, unknown senders, allowed senders) become
 *   the spam rules and the "Spam words" and "Allowed senders" lists;
 * - version 4 adds the "Progress bars" rule (Show progress, any app), so progress rings keep working;
 * - version 5 switches the default spam protections on (spam list, contacts and repeat callers allowed);
 * - version 6 (the Alerts redesign) adds Reminders & to-dos and the phone moments (all off), makes the old
 *   "Calls" preset the Phone calls row, and turns a rule's extra sound into "Custom tune".
 * Safe to call from any thread.
 */
class RulesRepository(private val file: File, private val legacySpam: SpamSettings? = null) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
    private val lock = Any()

    private val initial = load()
    private val _rules = MutableStateFlow(initial.rules)
    val rules: StateFlow<List<Rule>> = _rules.asStateFlow()
    private val _lists = MutableStateFlow(initial.lists)
    val lists: StateFlow<List<NamedList>> = _lists.asStateFlow()

    /** A new rules file: the presets, with the old spam filter's settings when there are any to keep. */
    private fun fresh(): RulesFile {
        if (legacySpam?.let { it.enabled || it.allowedSenders.isNotEmpty() } != true) {
            return RulesFile(rules = RuleEngine.presets(), lists = RuleEngine.presetLists())
        }
        val migrated = fromV2(emptyList())
        return migrated.copy(rules = RuleEngine.presets().filterNot(RuleEngine::isSpamRule) + migrated.rules).also(::write)
    }

    private fun fromV2(old: List<RuleV2>): RulesFile {
        val spam = legacySpam
        val spamRules = RuleEngine.spamPresets(
            spamWords = spam?.enabled == true && spam.keywords.isNotEmpty(),
            unknown = spam?.enabled == true && spam.blockUnknown,
            patterns = spam?.patterns.orEmpty(),
            words = spam?.keywords?.takeIf { it.isNotEmpty() } ?: SpamSettings.DEFAULT_KEYWORDS,
            patternsOn = spam?.enabled == true && spam.patterns.isNotEmpty(),
        )
        val lists = RuleEngine.presetLists(allowed = spam?.allowedSenders.orEmpty())
        return RulesFile(rules = old.map { it.migrate() } + spamRules, lists = lists)
    }

    /** Version 4 added the "Show progress" action; its preset keeps progress rings for every app, as before. */
    private fun withProgress(f: RulesFile): RulesFile =
        if (f.rules.any { it.id == RuleEngine.PROGRESS_PRESET }) f.copy(version = RulesFile.VERSION)
        else f.copy(version = RulesFile.VERSION, rules = f.rules + RuleEngine.progressPreset())

    /**
     * Version 5 turns the default spam protections on (the community spam list, contacts and repeat callers
     * allowed), adding any that were deleted; the user's own prefix and word rules are left as they are.
     */
    private fun withSpamOn(f: RulesFile): RulesFile {
        val ids = RuleEngine.DEFAULT_PROTECTIONS
        val presets = RuleEngine.spamPresets().filter { it.id in ids }
        val kept = f.rules.map { r -> if (r.id in ids) r.copy(enabled = true) else r }
        return f.copy(version = RulesFile.VERSION, rules = kept + presets.filter { p -> kept.none { it.id == p.id } })
    }

    /** Version 6: reminders, phone moments, the Phone calls row, sound modes. */
    private fun withAlerts(f: RulesFile): RulesFile {
        val have = f.rules.map { it.id }.toSet()
        val rules = f.rules.map { r ->
            var x = r
            if (x.soundUri != null && x.sound == SoundMode.APP) x = x.copy(sound = SoundMode.CUSTOM)
            if (x.id == SimpleRules.PHONE_CALLS) x = x.copy(name = "Phone calls")
            x
        }
        val added = (listOf(SimpleRules.reminders()) + SimpleRules.moments()).filterNot { it.id in have }
        return f.copy(version = RulesFile.VERSION, rules = rules + added)
    }

    /**
     * Version 7: "Spam words" was a switch over the "Spam words" list; it becomes an ordinary block rule with
     * the list's words ("Messages that mention: …"), on or off as it was. The old filter's patterns keep working
     * as their own rule. The list itself stays, in case a rule uses it.
     */
    private fun withSpamWordsRule(f: RulesFile): RulesFile {
        val old = f.rules.firstOrNull { it.id == RuleEngine.SPAM_WORDS_RULE }
        if (old == null || SimpleRules.pattern(old) != null) return f.copy(version = RulesFile.VERSION)
        val words = f.lists.firstOrNull { it.name.equals(RuleEngine.SPAM_WORDS, ignoreCase = true) }?.entries?.filter { it.isNotBlank() }
            ?.takeIf { it.isNotEmpty() } ?: SpamSettings.DEFAULT_KEYWORDS
        val patterns = old.match.allConditions.filter { it.op == Op.REGEX }.flatMap { it.cleanValues }
        val replaced = RuleEngine.spamWordsRule(words, old.enabled)
        val extra = patterns.takeIf { it.isNotEmpty() && f.rules.none { r -> r.id == RuleEngine.SPAM_PATTERNS_RULE } }?.let {
            Rule(
                id = RuleEngine.SPAM_PATTERNS_RULE, name = "Spam patterns", enabled = old.enabled, source = Source.APPS,
                match = Match(conditions = listOf(Condition(Field.MESSAGE, Op.REGEX, it))), action = Action.SPAM,
            )
        }
        return f.copy(version = RulesFile.VERSION, rules = f.rules.map { if (it.id == old.id) replaced else it } + listOfNotNull(extra))
    }

    private fun load(): RulesFile {
        if (!file.exists()) return fresh()
        val loaded = com.dotforge.device.SafeFile.read(file) { text ->
            val element = json.parseToJsonElement(text)
            if (element is JsonArray) {
                withSpamWordsRule(withAlerts(withProgress(fromV2(json.decodeFromJsonElement(ListSerializer(LegacyRule.serializer()), element).filterNot { it.suppress }.map { it.migrate() }))))
                    .also(::write)
            } else {
                val version = element.jsonObject["version"]?.jsonPrimitive?.int ?: RulesFile.VERSION
                when {
                    version < 3 -> {
                        val old = element.jsonObject["rules"]?.let { json.decodeFromJsonElement(ListSerializer(RuleV2.serializer()), it) }.orEmpty()
                        withSpamWordsRule(withAlerts(withProgress(fromV2(old)))).also(::write)
                    }
                    version == 3 -> withSpamWordsRule(withAlerts(withSpamOn(withProgress(json.decodeFromJsonElement(RulesFile.serializer(), element))))).also(::write)
                    version == 4 -> withSpamWordsRule(withAlerts(withSpamOn(json.decodeFromJsonElement(RulesFile.serializer(), element)))).also(::write)
                    version == 5 -> withSpamWordsRule(withAlerts(json.decodeFromJsonElement(RulesFile.serializer(), element))).also(::write)
                    version == 6 -> withSpamWordsRule(clean(json.decodeFromJsonElement(RulesFile.serializer(), element))).also(::write)
                    else -> clean(json.decodeFromJsonElement(RulesFile.serializer(), element))
                }
            }
        } ?: return fresh()
        return loaded
    }

    /** "Call live" was a phone moment for a while before release: Phone calls covers it. */
    private fun clean(f: RulesFile) = f.copy(rules = f.rules.filterNot { it.id == "moment-call" })

    private fun write(f: RulesFile) {
        runCatching { com.dotforge.device.SafeFile.write(file, json.encodeToString(RulesFile.serializer(), f)) }
    }

    private fun save(rules: List<Rule> = _rules.value, lists: List<NamedList> = _lists.value) = synchronized(lock) {
        _rules.value = rules
        _lists.value = lists
        write(RulesFile(rules = rules, lists = lists))
    }

    /** Replaces the rule with the same id, or adds a new one at the top. */
    fun upsert(rule: Rule) = synchronized(lock) {
        val list = _rules.value.toMutableList()
        val i = list.indexOfFirst { it.id == rule.id }
        if (i >= 0) list[i] = rule else list.add(0, rule)
        save(rules = list)
    }

    fun delete(id: String) = synchronized(lock) { save(rules = _rules.value.filterNot { it.id == id }) }

    /** Presets that are not in the list. */
    fun missingPresets(): List<Rule> {
        val have = _rules.value.map { it.id }.toSet()
        return RuleEngine.presets().filterNot { it.id in have }
    }

    /** Adds back [presets] (default: every missing one) at the end. */
    fun addPresets(presets: List<Rule> = missingPresets()) = synchronized(lock) {
        val have = _rules.value.map { it.id }.toSet()
        val names = _lists.value.map { it.name.lowercase() }.toSet()
        save(
            rules = _rules.value + presets.filterNot { it.id in have },
            lists = _lists.value + RuleEngine.presetLists().filterNot { it.name.lowercase() in names },
        )
    }

    /** Makes sure the preset [id] is there and switched on (Allow / Always block from the Spam log use it). */
    fun ensurePreset(id: String) = synchronized(lock) {
        val have = _rules.value.firstOrNull { it.id == id }
        when {
            have == null -> RuleEngine.presets().firstOrNull { it.id == id }?.let { addPresets(listOf(it.copy(enabled = true))) }
            !have.enabled -> upsert(have.copy(enabled = true))
            else -> Unit
        }
    }

    fun list(name: String): NamedList? = _lists.value.firstOrNull { it.name.equals(name, ignoreCase = true) }

    /** Replaces (or adds) the list called [list].name; [oldName] renames, and rules that use it follow. */
    fun putList(list: NamedList, oldName: String? = null) = synchronized(lock) {
        val key = (oldName ?: list.name).lowercase()
        val lists = _lists.value.filterNot { it.name.lowercase() == key || it.name.equals(list.name, ignoreCase = true) } + list
        val rules = if (oldName != null && !oldName.equals(list.name, ignoreCase = true)) {
            _rules.value.map { r -> r.copy(match = renameList(r.match, oldName, list.name)) }
        } else _rules.value
        save(rules, lists.sortedBy { it.name.lowercase() })
    }

    /**
     * Deletes the list [name] at once and returns it, for Undo ([putList] puts it back exactly). Rules that use
     * it keep pointing at it; until it is back, those conditions match nothing ([com.dotforge.filter.FilterEngine]).
     */
    fun deleteList(name: String): NamedList? = synchronized(lock) {
        val gone = list(name)
        save(lists = _lists.value.filterNot { it.name.equals(name, ignoreCase = true) })
        gone
    }

    /** The rules with a condition on the list [name] ("Used by 2 rules"). */
    fun listUsers(name: String): List<Rule> = usersOf(_rules.value, name)

    /** What [restorePresets] added, so Undo can take exactly that away again. */
    data class Restored(val rules: List<Rule>, val lists: List<NamedList>)

    /**
     * Adds back the missing ones of [presets] with the missing lists they use (Restore starter rules), and says
     * what came back.
     */
    fun restorePresets(presets: List<Rule>): Restored = synchronized(lock) {
        val have = _rules.value.map { it.id }.toSet()
        val rules = presets.filterNot { it.id in have }
        val used = rules.flatMap { r -> r.match.allConditions.mapNotNull { it.list } }.map { it.lowercase() }.toSet()
        val names = _lists.value.map { it.name.lowercase() }.toSet()
        val lists = RuleEngine.presetLists().filter { it.name.lowercase() in used && it.name.lowercase() !in names }
        save(rules = _rules.value + rules, lists = (_lists.value + lists).sortedBy { it.name.lowercase() })
        Restored(rules, lists)
    }

    /** Undo of [restorePresets]: the rules and lists it added go again. */
    fun undoRestore(r: Restored) = synchronized(lock) {
        val ids = r.rules.map { it.id }.toSet()
        val names = r.lists.map { it.name.lowercase() }.toSet()
        save(rules = _rules.value.filterNot { it.id in ids }, lists = _lists.value.filterNot { it.name.lowercase() in names })
    }

    /** Adds [entry] to the list [name] (made when missing) and takes it off [removeFrom]. */
    fun addToList(name: String, entry: String, removeFrom: String? = null) = synchronized(lock) {
        val e = entry.trim()
        if (e.isEmpty()) return@synchronized
        val lists = _lists.value.map { l ->
            when {
                l.name.equals(name, ignoreCase = true) -> l.copy(entries = l.entries.filterNot { it.equals(e, ignoreCase = true) } + e)
                removeFrom != null && l.name.equals(removeFrom, ignoreCase = true) -> l.copy(entries = l.entries.filterNot { it.equals(e, ignoreCase = true) })
                else -> l
            }
        }
        save(lists = if (lists.any { it.name.equals(name, ignoreCase = true) }) lists else lists + NamedList(name, listOf(e)))
    }

    companion object {
        /** The rules in [rules] with a condition on the list [name]. */
        fun usersOf(rules: List<Rule>, name: String): List<Rule> =
            rules.filter { r -> r.match.allConditions.any { it.list?.equals(name, ignoreCase = true) == true } }
    }

    private fun renameList(m: Match, from: String, to: String): Match {
        fun c(x: Condition) = if (x.list?.equals(from, ignoreCase = true) == true) x.copy(list = to) else x
        return m.copy(conditions = m.conditions.map(::c), groups = m.groups.map { g -> g.copy(conditions = g.conditions.map(::c)) })
    }
}
