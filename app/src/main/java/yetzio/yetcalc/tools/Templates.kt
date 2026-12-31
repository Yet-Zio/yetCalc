package yetzio.yetcalc.tools

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import yetzio.yetcalc.R
import yetzio.yetcalc.extension.Tool
import yetzio.yetcalc.extension.ToolField
import yetzio.yetcalc.extension.ToolResult

/** A field of a template. Quantities of a sentence go to the field with the same [unit], or the one whose [hints] are next to them. */
class TemplateField(val name: String, @StringRes val label: Int, val default: String, val unit: AskUnit = AskUnit.PLAIN, @StringRes val hints: Int = 0)
class TemplateResult(@StringRes val label: Int, val expression: String, val unit: AskUnit = AskUnit.PLAIN, val decimals: Int? = 2, val name: String = "")

/** A tool that is part of the app. The [words] are what a sentence about it contains. */
class Template(
    val id: String, @StringRes val name: Int, @StringRes val description: Int, @StringRes val words: Int, @DrawableRes val icon: Int,
    val fields: List<TemplateField>, val results: List<TemplateResult>, val isImperial: Boolean? = null
) {
    fun tool(currency: String, text: (Int) -> String) = Tool(
        id, text(name), text(description),
        fields.map { ToolField(it.name, text(it.label), it.default, unit = it.unit.symbol(currency)) },
        results.map { ToolResult(text(it.label), it.expression, it.decimals, it.unit.symbol(currency), it.name) }
    )
}

private val MONEY = AskUnit.MONEY
private val PERCENT = AskUnit.PERCENT

val TEMPLATES = listOf(
    Template(
        "tip", R.string.tool_tip, R.string.tool_tip_about, R.string.ask_tip, R.drawable.round_volunteer_activism_24,
        listOf(
            TemplateField("bill", R.string.tool_bill, "50", MONEY, R.string.ask_hint_bill), TemplateField("tip", R.string.tool_tip_rate, "15", PERCENT, R.string.ask_tip),
            TemplateField("people", R.string.tool_people, "1", AskUnit.PEOPLE, R.string.ask_hint_people)
        ),
        listOf(
            TemplateResult(R.string.tool_each, "bill*(1+tip/100)/people", MONEY), TemplateResult(R.string.tool_tip_amount, "bill*tip/100", MONEY),
            TemplateResult(R.string.tool_total, "bill*(1+tip/100)", MONEY)
        )
    ),
    Template(
        "split", R.string.tool_split, R.string.tool_split_about, R.string.ask_split, R.drawable.ic_incomplete_circle_24,
        listOf(TemplateField("bill", R.string.tool_amount, "120", MONEY, R.string.ask_hint_bill), TemplateField("people", R.string.tool_people, "4", AskUnit.PEOPLE, R.string.ask_hint_people)),
        listOf(TemplateResult(R.string.tool_each, "bill/people", MONEY))
    ),
    Template(
        "discount", R.string.tool_discount, R.string.tool_discount_about, R.string.ask_discount, R.drawable.ic_percent_24,
        listOf(TemplateField("price", R.string.tool_price, "80", MONEY), TemplateField("off", R.string.tool_discount_rate, "20", PERCENT, R.string.ask_discount)),
        listOf(TemplateResult(R.string.tool_new_price, "price*(1-off/100)", MONEY), TemplateResult(R.string.tool_saved, "price*off/100", MONEY))
    ),
    Template(
        "tax", R.string.tool_tax, R.string.tool_tax_about, R.string.ask_tax, R.drawable.ic_text_snippet_24,
        listOf(TemplateField("price", R.string.tool_price_net, "100", MONEY), TemplateField("tax", R.string.tool_tax_rate, "19", PERCENT, R.string.ask_tax)),
        listOf(TemplateResult(R.string.tool_with_tax, "price*(1+tax/100)", MONEY), TemplateResult(R.string.tool_tax_amount, "price*tax/100", MONEY))
    ),
    Template(
        "loan", R.string.tool_loan, R.string.tool_loan_about, R.string.ask_loan, R.drawable.outline_home_24,
        listOf(
            TemplateField("amount", R.string.tool_amount, "20000", MONEY), TemplateField("rate", R.string.tool_interest_rate, "5", PERCENT, R.string.ask_hint_interest),
            TemplateField("years", R.string.tool_years, "5", AskUnit.YEAR)
        ),
        listOf(
            TemplateResult(R.string.tool_monthly, "pmt(rate/1200,years*12,amount)", MONEY, name = "monthly"),
            TemplateResult(R.string.tool_interest_total, "monthly*years*12-amount", MONEY), TemplateResult(R.string.tool_total, "monthly*years*12", MONEY)
        )
    ),
    Template(
        "savings", R.string.tool_savings, R.string.tool_savings_about, R.string.ask_savings, R.drawable.ic_area_chart_24,
        listOf(
            TemplateField("start", R.string.tool_start, "0", MONEY, R.string.ask_hint_start), TemplateField("monthly", R.string.tool_each_month, "100", MONEY, R.string.ask_hint_monthly),
            TemplateField("rate", R.string.tool_interest_rate, "3", PERCENT, R.string.ask_hint_interest), TemplateField("years", R.string.tool_years, "10", AskUnit.YEAR)
        ),
        listOf(
            TemplateResult(R.string.tool_saved_total, "start*(1+rate/1200)^(12*years)+if(rate=0,monthly*12*years,monthly*((1+rate/1200)^(12*years)-1)/(rate/1200))", MONEY, name = "total"),
            TemplateResult(R.string.tool_paid_in, "start+monthly*12*years", MONEY), TemplateResult(R.string.tool_interest_total, "total-start-monthly*12*years", MONEY)
        )
    ),
    Template(
        "percent", R.string.tool_percent, R.string.tool_percent_about, R.string.ask_percent, R.drawable.ic_percent_24,
        listOf(TemplateField("part", R.string.tool_percentage, "15", PERCENT), TemplateField("whole", R.string.tool_of, "80")),
        listOf(TemplateResult(R.string.tool_result, "whole*part/100", decimals = null))
    ),
    Template(
        "share", R.string.tool_share, R.string.tool_share_about, R.string.ask_share, R.drawable.ic_incomplete_circle_24,
        listOf(TemplateField("part", R.string.tool_part, "30"), TemplateField("whole", R.string.tool_of, "120", hints = R.string.ask_hint_of)),
        listOf(TemplateResult(R.string.tool_result, "part/whole*100", PERCENT))
    ),
    Template(
        "change", R.string.tool_change, R.string.tool_change_about, R.string.ask_change, R.drawable.ic_area_chart_24,
        listOf(TemplateField("before", R.string.tool_before, "50", hints = R.string.ask_hint_from), TemplateField("after", R.string.tool_after, "65", hints = R.string.ask_hint_to)),
        listOf(TemplateResult(R.string.tool_change_result, "(after-before)/before*100", PERCENT), TemplateResult(R.string.tool_difference, "after-before", decimals = null))
    ),
    Template(
        "three", R.string.tool_three, R.string.tool_three_about, R.string.ask_three, R.drawable.round_swap_horiz_24,
        listOf(TemplateField("a", R.string.tool_quantity, "3"), TemplateField("price", R.string.tool_costs, "4.50", MONEY), TemplateField("b", R.string.tool_new_quantity, "7")),
        listOf(TemplateResult(R.string.tool_result, "price/a*b", MONEY), TemplateResult(R.string.tool_one, "price/a", MONEY))
    ),
    Template(
        "margin", R.string.tool_margin, R.string.tool_margin_about, R.string.ask_margin, R.drawable.ic_bolt_24,
        listOf(TemplateField("cost", R.string.tool_cost, "60", MONEY, R.string.ask_hint_cost), TemplateField("sale", R.string.tool_sale, "100", MONEY, R.string.ask_hint_sale)),
        listOf(
            TemplateResult(R.string.tool_profit, "sale-cost", MONEY), TemplateResult(R.string.tool_margin_rate, "(sale-cost)/sale*100", PERCENT),
            TemplateResult(R.string.tool_markup, "(sale-cost)/cost*100", PERCENT)
        )
    ),
    Template(
        "wage", R.string.tool_wage, R.string.tool_wage_about, R.string.ask_wage, R.drawable.round_access_time_filled_24,
        listOf(TemplateField("wage", R.string.tool_hourly, "20", MONEY), TemplateField("hours", R.string.tool_hours_week, "40", AskUnit.HOUR)),
        listOf(
            TemplateResult(R.string.tool_per_month, "wage*hours*52/12", MONEY), TemplateResult(R.string.tool_per_year, "wage*hours*52", MONEY),
            TemplateResult(R.string.tool_per_week, "wage*hours", MONEY)
        )
    ),
    Template(
        "fuel", R.string.tool_fuel, R.string.tool_fuel_about, R.string.ask_fuel, R.drawable.ic_local_drink_24,
        listOf(
            TemplateField("distance", R.string.tool_distance, "300", AskUnit.KM), TemplateField("use", R.string.tool_consumption, "6.5", AskUnit.L100),
            TemplateField("price", R.string.tool_price_liter, "1.70", MONEY)
        ),
        listOf(TemplateResult(R.string.tool_costs, "distance*use/100*price", MONEY), TemplateResult(R.string.tool_needed_fuel, "distance*use/100", AskUnit.LITER)), false
    ),
    Template(
        "fuel_us", R.string.tool_fuel, R.string.tool_fuel_about, R.string.ask_fuel, R.drawable.ic_local_drink_24,
        listOf(
            TemplateField("distance", R.string.tool_distance, "200", AskUnit.MILE), TemplateField("mpg", R.string.tool_economy, "28", AskUnit.MPG),
            TemplateField("price", R.string.tool_price_gallon, "3.50", MONEY)
        ),
        listOf(TemplateResult(R.string.tool_costs, "distance/mpg*price", MONEY), TemplateResult(R.string.tool_needed_fuel, "distance/mpg", AskUnit.GALLON)), true
    ),
    Template(
        "travel", R.string.tool_travel, R.string.tool_travel_about, R.string.ask_travel, R.drawable.ic_speed_24,
        listOf(TemplateField("distance", R.string.tool_distance, "250", AskUnit.KM), TemplateField("speed", R.string.tool_speed, "100", AskUnit.KMH)),
        listOf(TemplateResult(R.string.tool_hours, "floor(distance/speed)", AskUnit.HOUR, 0), TemplateResult(R.string.tool_minutes, "frac(distance/speed)*60", AskUnit.MINUTE, 0)), false
    ),
    Template(
        "travel_us", R.string.tool_travel, R.string.tool_travel_about, R.string.ask_travel, R.drawable.ic_speed_24,
        listOf(TemplateField("distance", R.string.tool_distance, "150", AskUnit.MILE), TemplateField("speed", R.string.tool_speed, "60", AskUnit.MPH)),
        listOf(TemplateResult(R.string.tool_hours, "floor(distance/speed)", AskUnit.HOUR, 0), TemplateResult(R.string.tool_minutes, "frac(distance/speed)*60", AskUnit.MINUTE, 0)), true
    ),
    Template(
        "bmi", R.string.tool_bmi, R.string.tool_bmi_about, R.string.ask_bmi, R.drawable.ic_monitor_weight_24,
        listOf(TemplateField("weight", R.string.tool_weight, "70", AskUnit.KG), TemplateField("height", R.string.tool_height, "175", AskUnit.CM)),
        listOf(
            TemplateResult(R.string.tool_bmi, "weight/(height/100)^2", decimals = 1), TemplateResult(R.string.tool_bmi_low, "18.5*(height/100)^2", AskUnit.KG, 1),
            TemplateResult(R.string.tool_bmi_high, "25*(height/100)^2", AskUnit.KG, 1)
        ), false
    ),
    Template(
        "bmi_us", R.string.tool_bmi, R.string.tool_bmi_about, R.string.ask_bmi, R.drawable.ic_monitor_weight_24,
        listOf(TemplateField("weight", R.string.tool_weight, "155", AskUnit.LB), TemplateField("height", R.string.tool_height, "69", AskUnit.INCH)),
        listOf(
            TemplateResult(R.string.tool_bmi, "weight*0.45359237/(height*0.0254)^2", decimals = 1),
            TemplateResult(R.string.tool_bmi_low, "18.5*(height*0.0254)^2/0.45359237", AskUnit.LB, 1), TemplateResult(R.string.tool_bmi_high, "25*(height*0.0254)^2/0.45359237", AskUnit.LB, 1)
        ), true
    ),
    Template(
        "energy", R.string.tool_energy, R.string.tool_energy_about, R.string.ask_energy, R.drawable.ic_energy_24,
        listOf(
            TemplateField("power", R.string.tool_power, "100", AskUnit.WATT), TemplateField("hours", R.string.tool_hours_day, "5", AskUnit.HOUR),
            TemplateField("price", R.string.tool_price_kwh, "0.30", MONEY)
        ),
        listOf(
            TemplateResult(R.string.tool_per_month, "power/1000*hours*price*365/12", MONEY), TemplateResult(R.string.tool_per_year, "power/1000*hours*price*365", MONEY),
            TemplateResult(R.string.tool_energy_year, "power/1000*hours*365", AskUnit.KWH, 0)
        )
    ),
    Template(
        "recipe", R.string.tool_recipe, R.string.tool_recipe_about, R.string.ask_recipe, R.drawable.ic_ingredients_24,
        listOf(
            TemplateField("amount", R.string.tool_amount, "250", AskUnit.GRAM), TemplateField("old", R.string.tool_portions_old, "4", AskUnit.PEOPLE, R.string.ask_hint_from),
            TemplateField("new", R.string.tool_portions_new, "6", AskUnit.PEOPLE, R.string.ask_hint_to)
        ),
        listOf(TemplateResult(R.string.tool_result, "amount/old*new", decimals = 1))
    )
)
