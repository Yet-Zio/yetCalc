package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yetzio.yetcalc.extension.Definitions
import yetzio.yetcalc.extension.calculate
import yetzio.yetcalc.tools.Ask
import yetzio.yetcalc.tools.Findable
import yetzio.yetcalc.tools.SavedTool
import yetzio.yetcalc.tools.TEMPLATES
import yetzio.yetcalc.tools.askWords
import yetzio.yetcalc.tools.customTool
import yetzio.yetcalc.tools.findTools
import yetzio.yetcalc.tools.parseTools
import yetzio.yetcalc.tools.wordList
import yetzio.yetcalc.tools.writeTools
import java.io.File

/** The texts of the app, read from the source because unit tests have no resources. */
fun resourceTexts(): (Int) -> String {
    val file = File("src/main/res/values/strings.xml").readText()
    val texts = Regex("<string name=\"(\\w+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(file)
        .associate { it.groupValues[1] to it.groupValues[2].replace("\\'", "'").replace("&lt;", "<").replace("&amp;", "&") }
    val names = R.string::class.java.fields.associate { it.getInt(null) to it.name }
    return { texts.getValue(names.getValue(it)) }
}

class ToolsTest {
    private val text = resourceTexts()
    private fun ask(comma: Boolean = false) = Ask(askWords(text), "$", comma, text)

    private fun check(sentence: String, id: String, first: String, vararg values: Pair<String, String>, comma: Boolean = false) {
        val asked = ask(comma).read(sentence)
        assertNotNull(sentence, asked)
        assertEquals(sentence, id, asked!!.tool.id)
        for ((name, value) in values) assertEquals("$sentence: $name", value, asked.values[name])
        assertEquals(sentence, first, asked.tool.calculate(asked.values, Definitions()).first().text)
    }

    @Test
    fun findsToolsByName() {
        val tools = TEMPLATES.map { Findable(it.id, text(it.name), text(it.description), wordList(text(it.words))) }
        val common = listOf(R.string.ask_hint_from, R.string.ask_hint_to, R.string.ask_hint_of, R.string.ask_hint_people, R.string.ask_hint_cost).flatMap { wordList(text(it)) } +
            askWords(text).math.filterValues { it.isEmpty() }.keys
        fun found(sentence: String) = findTools(sentence, tools, common)
        fun find(sentence: String) = found(sentence).tools
        // Every name finds its own tool, also in capital letters
        for (name in TEMPLATES.map { text(it.name) }) assertEquals(name, find(name.uppercase()).first().let { id -> text(TEMPLATES.first { it.id == id }.name) })
        for ((word, id) in listOf("tax" to "tax", "Discount" to "discount", "disc" to "discount", " tip " to "tip", "mortgage" to "loan", "bmi" to "bmi", "VAT" to "tax"))
            assertEquals(word, id, find(word).first())
        // Words inside of a question
        assertTrue("tip" in find("How much is the tip"))
        assertTrue("discount" in find("calculate a discount please"))
        assertEquals(false, found("How much is the tip").isSure)
        assertEquals(true, found("tip").isSure)
        // Small words alone are no reason to offer a tool
        for (other in listOf("volume of cuboid", "distance from earth to the moon", "surface of a ball", "weather tomorrow", "area for a circle"))
            assertEquals(other, emptyList<String>(), find(other))
        assertEquals(emptyList<String>(), find(""))
        assertEquals(emptyList<String>(), find("?!"))
        // Single words of a name, and questions with numbers
        assertEquals("fuel", find("fuel costs calculator for my holiday").first())
        assertEquals("energy", find("what does electricity cost me").first())
        assertTrue("discount" in find("Jacket for \$80, now 25% off"))
        assertEquals(false, found("tax 50").isSure)
        assertEquals(emptyList<String>(), find("12*7"))
        val more = tools + Findable("cylinder", "Volume of a cylinder")
        assertEquals("cylinder", findTools("cylinder volume calculator", more, common).tools.first())
        // A name of the user, with accents, and one in a language without spaces
        val own = listOf(Findable(1, "Café à deux"), Findable(2, "消費税の計算"))
        assertEquals(listOf(1), findTools("cafe", own).tools)
        assertEquals(listOf(2), findTools("税", own).tools)
    }

    @Test
    fun understandsMoney() {
        check("Jacket for $80, now 25% off", "discount", "60.00", "price" to "80", "off" to "25")
        check("Dinner was $96 plus 15% tip, shared by 3 friends", "tip", "36.80", "bill" to "96", "tip" to "15", "people" to "3")
        check("I bought it for $40 and sold it for $50", "margin", "10.00")
        assertNull(ask().read("A concert has 1200 seats and 850 are sold, how many are left"))
        check("20% tip on 64.50", "tip", "77.40", "bill" to "64.5", "tip" to "20", "people" to "1")
        check("Split 90 euros between three friends", "split", "30.00", "bill" to "90", "people" to "3")
        check("divide $1,200 between 5 people", "split", "240.00")
        check("30% off $80", "discount", "56.00", "off" to "30", "price" to "80")
        check("What does a 250 dollar jacket cost with a 15 percent discount?", "discount", "212.50")
        check("$49.99 plus 8.25% sales tax", "tax", "54.11")
        check("Loan of $250,000 at 6% for 30 years", "loan", "1498.88", "amount" to "250000", "rate" to "6", "years" to "30")
        check("mortgage 200k at 4.5 percent over 25 years", "loan", "1111.66", "amount" to "200000")
        check("Borrow 5000 at 7% interest for 18 months", "loan", "293.42", "years" to "1.5")
        check("Save $200 every month at 5% for 10 years", "savings", "31056.46", "start" to "0", "monthly" to "200")
        check("invest 10000 at 7% for 20 years", "savings", "40387.39", "start" to "10000", "monthly" to "0")
        check("bought for $40 and sold for $65, what is my profit", "margin", "25.00", "cost" to "40", "sale" to "65")
        check("I earn $25 per hour and work 38 hours a week", "wage", "4116.67", "wage" to "25", "hours" to "38")
        check("1.234,50 € mit 19% vat", "tax", "1469.06", comma = true)
    }

    @Test
    fun understandsOtherQuestions() {
        check("What percent is 30 out of 120", "share", "25.00", "part" to "30", "whole" to "120")
        check("percent change from 50 to 65", "change", "30.00", "before" to "50", "after" to "65")
        check("price went up from $80 to $92", "change", "15.00")
        check("If 3 apples cost $4.50 how much do 7 cost", "three", "10.50", "a" to "3", "b" to "7")
        check("fuel for 420 km at 6.5 l/100km and 1.80 per liter", "fuel", "49.14", "distance" to "420", "use" to "6.5", "price" to "1.8")
        check("gas for 300 miles with 30 mpg at $3.50", "fuel_us", "35.00")
        check("how long to drive 250 km at 100 km/h", "travel", "2")
        check("BMI for 70 kg and 175 cm", "bmi", "22.9")
        check("bmi 154 lbs 5 ft 9 in", "bmi_us", "22.7", "height" to "69")
        check("bmi 1.80 m 80 kg", "bmi", "24.7", "height" to "180")
        check("electricity for a 1500 watt heater 3 hours at 0.30", "energy", "41.06", "power" to "1500")
        check("recipe with 300 g flour for 4 servings, I need 10 servings", "recipe", "750.0", "old" to "4", "new" to "10")
    }

    @Test
    fun calculatesPlainSentences() {
        check("What is 15% of 80?", "percent", "12")
        for ((sentence, result) in mapOf("12 plus 30" to "42", "what is 7 times 8?" to "56", "square root of 2 squared" to "2", "100 divided by 8" to "12.5", "(3+4)*2" to "14", "2^10" to "1024")) {
            val asked = ask().read(sentence)
            assertNotNull(sentence, asked)
            assertEquals(sentence, result, asked!!.tool.calculate(asked.values, Definitions()).single().text)
        }
        for (nothing in listOf("", "hello", "12", "what is love", "12 34", "????", "tell me a joke about 3 cats")) assertNull(nothing, ask().read(nothing))
    }

    @Test
    fun templatesWork() {
        assertEquals(TEMPLATES.size, TEMPLATES.map { it.id }.distinct().size)
        for (template in TEMPLATES) {
            val tool = template.tool("$", text)
            assertTrue(template.id, tool.calculate(emptyMap(), Definitions()).all { it.text != null })
            val copy = parseTools(writeTools(listOf(SavedTool(tool, mapOf(tool.fields[0].name to "7", "other" to "1"))))).single()
            assertEquals(tool, copy.tool)
            assertEquals(mapOf(tool.fields[0].name to "7"), copy.values)
        }
        // Without interest
        val loan = TEMPLATES.first { it.id == "loan" }.tool("$", text)
        assertEquals("100.00", loan.calculate(mapOf("amount" to "1200", "rate" to "0", "years" to "1"), Definitions()).first().text)
        assertNull(TEMPLATES.first { it.id == "split" }.tool("$", text).calculate(mapOf("people" to "0"), Definitions()).first().text)
        assertNull(loan.calculate(mapOf("amount" to "x"), Definitions()).first().text)
    }

    @Test
    fun makesToolsFromFormulas() {
        val tool = customTool("Paint", "area = width*height\nLiters = area*coats/10")!!
        assertEquals(listOf("width", "height", "coats"), tool.fields.map { it.name })
        assertEquals(listOf("12", "2.4"), tool.calculate(mapOf("width" to "4", "height" to "3", "coats" to "2"), Definitions()).map { it.text })
        assertNotNull(customTool("Circle", "pi*r^2")!!.fields.single { it.name == "r" })
        assertNull(customTool("Empty", " \n "))
        // A formula with a mistake is refused when it is read back
        assertTrue(parseTools(writeTools(listOf(SavedTool(customTool("Wrong", "a*)b")!!, emptyMap())))).isEmpty())
        // The names of fields stay when the formula changes
        val changed = customTool("Paint", "area = width*height*2", old = tool.copy(fields = tool.fields.map { it.copy(label = "L ${it.name}") }))!!
        assertEquals(listOf("L width", "L height"), changed.fields.map { it.label })
        assertTrue(parseTools("{").isEmpty() && parseTools(null).isEmpty() && parseTools("[1,{},{\"tool\":3}]").isEmpty())
    }
}
