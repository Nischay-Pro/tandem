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
internal fun iconChoiceLabel(key: String): StringResource? =
    when (key.lowercase()) {
        "bank" -> Res.string.icon_choice_bank
        "bike" -> Res.string.icon_choice_bike
        "books" -> Res.string.icon_choice_books
        "business" -> Res.string.icon_choice_business
        "car" -> Res.string.icon_choice_car
        "cash" -> Res.string.icon_choice_cash
        "cat" -> Res.string.icon_choice_cat
        "charity" -> Res.string.icon_choice_charity
        "clothing" -> Res.string.icon_choice_clothing
        "coffee" -> Res.string.icon_choice_coffee
        "coins" -> Res.string.icon_choice_coins
        "credit-card" -> Res.string.icon_choice_credit_card
        "dental" -> Res.string.icon_choice_dental
        "dining" -> Res.string.icon_choice_dining
        "dog" -> Res.string.icon_choice_dog
        "education" -> Res.string.icon_choice_education
        "electricity" -> Res.string.icon_choice_electricity
        "entertainment" -> Res.string.icon_choice_entertainment
        "family" -> Res.string.icon_choice_family
        "fitness" -> Res.string.icon_choice_fitness
        "food" -> Res.string.icon_choice_food
        "fuel" -> Res.string.icon_choice_fuel
        "furniture" -> Res.string.icon_choice_furniture
        "games" -> Res.string.icon_choice_games
        "garden" -> Res.string.icon_choice_garden
        "gift" -> Res.string.icon_choice_gift
        "gifts" -> Res.string.icon_choice_gifts
        "groceries" -> Res.string.icon_choice_groceries
        "health" -> Res.string.icon_choice_health
        "home" -> Res.string.icon_choice_home
        "income" -> Res.string.icon_choice_income
        "insurance" -> Res.string.icon_choice_insurance
        "internet" -> Res.string.icon_choice_internet
        "maintenance" -> Res.string.icon_choice_maintenance
        "medicine" -> Res.string.icon_choice_medicine
        "money" -> Res.string.icon_choice_money
        "music" -> Res.string.icon_choice_music
        "other" -> Res.string.icon_choice_other
        "paycheck" -> Res.string.icon_choice_paycheck
        "pet" -> Res.string.icon_choice_pet
        "phone" -> Res.string.icon_choice_phone
        "piggy-bank" -> Res.string.icon_choice_piggy_bank
        "plants" -> Res.string.icon_choice_plants
        "rent" -> Res.string.icon_choice_rent
        "savings" -> Res.string.icon_choice_savings
        "shopping" -> Res.string.icon_choice_shopping
        "study" -> Res.string.icon_choice_study
        "taxes" -> Res.string.icon_choice_taxes
        "train" -> Res.string.icon_choice_train
        "transit" -> Res.string.icon_choice_transit
        "transport" -> Res.string.icon_choice_transport
        "travel" -> Res.string.icon_choice_travel
        "utilities" -> Res.string.icon_choice_utilities
        "wallet" -> Res.string.icon_choice_wallet
        "water" -> Res.string.icon_choice_water
        "work" -> Res.string.icon_choice_work
        else -> null
    }

/** What to call a saved symbol on screen: its translated name, or a brand logo, or the saved key itself. */
@Composable
internal fun iconChoiceText(key: String): String =
    when {
        isTheSvgIconChoice(key) -> stringResource(Res.string.icon_choice_brand_logo)
        else -> iconChoiceLabel(key)?.let { stringResource(it) } ?: key
    }
