package app.tandemforactual.ui.feature.household

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.Household
import app.tandemforactual.data.planning.HouseholdPerson
import app.tandemforactual.ui.core.MAX_PEOPLE
import app.tandemforactual.ui.core.MAX_PERSON_NAME_LENGTH
import app.tandemforactual.ui.core.PERCENT

internal class PersonDraft(
    val id: String,
    name: String,
    share: String,
) {
    var name by mutableStateOf(name)
    var share by mutableStateOf(share)
}

/** The household setup being edited: people, account owners and shared categories. */
internal class HouseholdDraft private constructor(
    people: List<PersonDraft>,
    owners: Map<String, String>,
    shared: Set<String>,
) {
    val people = mutableStateListOf<PersonDraft>().apply { addAll(people) }
    val owners = mutableStateMapOf<String, String>().apply { putAll(owners) }
    val shared = mutableStateListOf<String>().apply { addAll(shared.sorted()) }

    /** Shares are all left blank for an even split, or add up to 100%. */
    val sharesValid: Boolean
        get() = people.all { it.share.isBlank() } || people.sumOf { it.share.toIntOrNull() ?: 0 } == 100

    val valid: Boolean get() = people.size >= 2 && sharesValid

    fun add() {
        people.add(PersonDraft(build().nextPersonId(), "", ""))
    }

    fun remove(person: PersonDraft) {
        people.remove(person)
        owners.entries.removeAll { it.value == person.id }
    }

    /** Makes [personId] the owner of [accountId], or makes the account joint when it is blank. */
    fun setOwner(
        accountId: String,
        personId: String,
    ) {
        if (personId.isBlank()) owners.remove(accountId) else owners[accountId] = personId
    }

    /** Fills in names from Actual's user directory while every name is still blank. */
    fun suggestNames(names: List<String>) {
        if (people.any { it.name.isNotBlank() }) return
        names.take(MAX_PEOPLE).forEachIndexed { index, name ->
            if (index >= people.size) add()
            people[index].name = name.take(MAX_PERSON_NAME_LENGTH)
        }
    }

    fun build(): Household =
        Household(
            people.map { HouseholdPerson(it.id, it.name.trim(), it.share.toIntOrNull()?.coerceIn(0, PERCENT) ?: 0) },
            owners.filterValues { owner -> people.any { it.id == owner } },
            shared.toSet(),
        )

    companion object {
        fun from(household: Household?): HouseholdDraft =
            household?.let { saved ->
                HouseholdDraft(
                    saved.people.map {
                        PersonDraft(
                            it.id,
                            it.name,
                            it.sharePercent
                                .takeIf { share -> share > 0 }
                                ?.toString()
                                .orEmpty(),
                        )
                    },
                    saved.accountOwners,
                    saved.sharedCategoryIds,
                )
            } ?: HouseholdDraft(listOf(PersonDraft("p1", "", ""), PersonDraft("p2", "", "")), emptyMap(), emptySet())
    }
}
