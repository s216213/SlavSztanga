package pl.cksslavia.slavsztanga.util

/**
 * Zawodnik w wielu grupach (1.9.1): API zwraca group_ids/group_names
 * (grupa główna pierwsza) obok group_id/group_name dla starszych
 * aplikacji. Helpery znoszą brak nowych pól (stara odpowiedź API).
 */
object AthleteGroups {
    /** Nazwy wszystkich grup, główna pierwsza, bez duplikatów. */
    fun names(groupNames: List<String>?, primaryName: String?): List<String> {
        val names = groupNames.orEmpty().filter { it.isNotBlank() }.toMutableList()
        val primary = primaryName?.takeIf { it.isNotBlank() }
        if (primary != null && primary !in names) names.add(0, primary)
        return names.distinct()
    }

    /** Etykieta do list: „Cały klub · 65 kg · U20" albo null. */
    fun label(groupNames: List<String>?, primaryName: String?): String? =
        names(groupNames, primaryName).takeIf { it.isNotEmpty() }?.joinToString(" · ")

    /** Przełączenie grupy w multi-wyborze; kolejność wyboru zostaje,
     *  pierwsza wybrana jest grupą główną. */
    fun toggle(selected: List<String>, groupId: String): List<String> =
        if (groupId in selected) selected - groupId else selected + groupId
}
