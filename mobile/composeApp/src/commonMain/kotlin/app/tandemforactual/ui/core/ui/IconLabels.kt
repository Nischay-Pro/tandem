package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.icon_choice_bank
import app.tandemforactual.ui.generated.resources.icon_choice_bike
import app.tandemforactual.ui.generated.resources.icon_choice_books
import app.tandemforactual.ui.generated.resources.icon_choice_brand_logo
import app.tandemforactual.ui.generated.resources.icon_choice_business
import app.tandemforactual.ui.generated.resources.icon_choice_car
import app.tandemforactual.ui.generated.resources.icon_choice_cash
import app.tandemforactual.ui.generated.resources.icon_choice_cat
import app.tandemforactual.ui.generated.resources.icon_choice_charity
import app.tandemforactual.ui.generated.resources.icon_choice_clothing
import app.tandemforactual.ui.generated.resources.icon_choice_coffee
import app.tandemforactual.ui.generated.resources.icon_choice_coins
import app.tandemforactual.ui.generated.resources.icon_choice_credit_card
import app.tandemforactual.ui.generated.resources.icon_choice_dental
import app.tandemforactual.ui.generated.resources.icon_choice_dining
import app.tandemforactual.ui.generated.resources.icon_choice_dog
import app.tandemforactual.ui.generated.resources.icon_choice_education
import app.tandemforactual.ui.generated.resources.icon_choice_electricity
import app.tandemforactual.ui.generated.resources.icon_choice_entertainment
import app.tandemforactual.ui.generated.resources.icon_choice_family
import app.tandemforactual.ui.generated.resources.icon_choice_fitness
import app.tandemforactual.ui.generated.resources.icon_choice_food
import app.tandemforactual.ui.generated.resources.icon_choice_fuel
import app.tandemforactual.ui.generated.resources.icon_choice_furniture
import app.tandemforactual.ui.generated.resources.icon_choice_games
import app.tandemforactual.ui.generated.resources.icon_choice_garden
import app.tandemforactual.ui.generated.resources.icon_choice_gift
import app.tandemforactual.ui.generated.resources.icon_choice_gifts
import app.tandemforactual.ui.generated.resources.icon_choice_groceries
import app.tandemforactual.ui.generated.resources.icon_choice_health
import app.tandemforactual.ui.generated.resources.icon_choice_home
import app.tandemforactual.ui.generated.resources.icon_choice_income
import app.tandemforactual.ui.generated.resources.icon_choice_insurance
import app.tandemforactual.ui.generated.resources.icon_choice_internet
import app.tandemforactual.ui.generated.resources.icon_choice_maintenance
import app.tandemforactual.ui.generated.resources.icon_choice_medicine
import app.tandemforactual.ui.generated.resources.icon_choice_money
import app.tandemforactual.ui.generated.resources.icon_choice_music
import app.tandemforactual.ui.generated.resources.icon_choice_other
import app.tandemforactual.ui.generated.resources.icon_choice_paycheck
import app.tandemforactual.ui.generated.resources.icon_choice_pet
import app.tandemforactual.ui.generated.resources.icon_choice_phone
import app.tandemforactual.ui.generated.resources.icon_choice_piggy_bank
import app.tandemforactual.ui.generated.resources.icon_choice_plants
import app.tandemforactual.ui.generated.resources.icon_choice_rent
import app.tandemforactual.ui.generated.resources.icon_choice_savings
import app.tandemforactual.ui.generated.resources.icon_choice_shopping
import app.tandemforactual.ui.generated.resources.icon_choice_study
import app.tandemforactual.ui.generated.resources.icon_choice_taxes
import app.tandemforactual.ui.generated.resources.icon_choice_train
import app.tandemforactual.ui.generated.resources.icon_choice_transit
import app.tandemforactual.ui.generated.resources.icon_choice_transport
import app.tandemforactual.ui.generated.resources.icon_choice_travel
import app.tandemforactual.ui.generated.resources.icon_choice_utilities
import app.tandemforactual.ui.generated.resources.icon_choice_wallet
import app.tandemforactual.ui.generated.resources.icon_choice_water
import app.tandemforactual.ui.generated.resources.icon_choice_work
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The translated name of a built-in symbol, found by the key it is saved under; null for keys Tandem does not ship. */
internal fun iconChoiceLabel(key: String): StringResource? = iconChoiceLabels[key.lowercase()]

private val iconChoiceLabels =
    mapOf(
        "bank" to Res.string.icon_choice_bank,
        "bike" to Res.string.icon_choice_bike,
        "books" to Res.string.icon_choice_books,
        "business" to Res.string.icon_choice_business,
        "car" to Res.string.icon_choice_car,
        "cash" to Res.string.icon_choice_cash,
        "cat" to Res.string.icon_choice_cat,
        "charity" to Res.string.icon_choice_charity,
        "clothing" to Res.string.icon_choice_clothing,
        "coffee" to Res.string.icon_choice_coffee,
        "coins" to Res.string.icon_choice_coins,
        "credit-card" to Res.string.icon_choice_credit_card,
        "dental" to Res.string.icon_choice_dental,
        "dining" to Res.string.icon_choice_dining,
        "dog" to Res.string.icon_choice_dog,
        "education" to Res.string.icon_choice_education,
        "electricity" to Res.string.icon_choice_electricity,
        "entertainment" to Res.string.icon_choice_entertainment,
        "family" to Res.string.icon_choice_family,
        "fitness" to Res.string.icon_choice_fitness,
        "food" to Res.string.icon_choice_food,
        "fuel" to Res.string.icon_choice_fuel,
        "furniture" to Res.string.icon_choice_furniture,
        "games" to Res.string.icon_choice_games,
        "garden" to Res.string.icon_choice_garden,
        "gift" to Res.string.icon_choice_gift,
        "gifts" to Res.string.icon_choice_gifts,
        "groceries" to Res.string.icon_choice_groceries,
        "health" to Res.string.icon_choice_health,
        "home" to Res.string.icon_choice_home,
        "income" to Res.string.icon_choice_income,
        "insurance" to Res.string.icon_choice_insurance,
        "internet" to Res.string.icon_choice_internet,
        "maintenance" to Res.string.icon_choice_maintenance,
        "medicine" to Res.string.icon_choice_medicine,
        "money" to Res.string.icon_choice_money,
        "music" to Res.string.icon_choice_music,
        "other" to Res.string.icon_choice_other,
        "paycheck" to Res.string.icon_choice_paycheck,
        "pet" to Res.string.icon_choice_pet,
        "phone" to Res.string.icon_choice_phone,
        "piggy-bank" to Res.string.icon_choice_piggy_bank,
        "plants" to Res.string.icon_choice_plants,
        "rent" to Res.string.icon_choice_rent,
        "savings" to Res.string.icon_choice_savings,
        "shopping" to Res.string.icon_choice_shopping,
        "study" to Res.string.icon_choice_study,
        "taxes" to Res.string.icon_choice_taxes,
        "train" to Res.string.icon_choice_train,
        "transit" to Res.string.icon_choice_transit,
        "transport" to Res.string.icon_choice_transport,
        "travel" to Res.string.icon_choice_travel,
        "utilities" to Res.string.icon_choice_utilities,
        "wallet" to Res.string.icon_choice_wallet,
        "water" to Res.string.icon_choice_water,
        "work" to Res.string.icon_choice_work,
    )

/** What to call a saved symbol on screen: its translated name, or a brand logo, or the saved key itself. */
@Composable
internal fun iconChoiceText(key: String): String =
    when {
        isTheSvgIconChoice(key) -> stringResource(Res.string.icon_choice_brand_logo)
        else -> iconChoiceLabel(key)?.let { stringResource(it) } ?: key
    }
