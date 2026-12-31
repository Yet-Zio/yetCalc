package yetzio.yetcalc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import yetzio.yetcalc.extension.Definitions
import yetzio.yetcalc.extension.calculate
import yetzio.yetcalc.model.LanguageModel
import yetzio.yetcalc.model.MODEL_OFFERS
import yetzio.yetcalc.model.ModelException
import yetzio.yetcalc.model.ModelFile
import yetzio.yetcalc.tools.readAnswer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ModelTest {
    private fun check(question: String, answer: String, result: String, vararg fields: String) {
        val asked = readAnswer(answer, question)
        assertNotNull(answer, asked)
        assertEquals(answer, result, asked!!.tool.calculate(asked.values, Definitions()).single().text)
        if (fields.isNotEmpty()) assertEquals(fields.toList(), asked.tool.fields.map { it.label })
    }

    @Test
    fun readsAnswers() {
        check("A box is 30 by 20 by 10 cm", "Volume = length * width * height; length = 30; width = 20; height = 10;", "6000", "Length", "Width", "Height")
        check("180 for 5 people", "Total owed = total cost / people; total cost = $180; people = 5", "36", "Total cost", "People")
        check("3 coffees a day for 2.5 dollars", "Yearly cost = 3 * 2.5 * 365", "2737.5")
        check("20% of 60 dollars", "Tip = cost * tip / 100; cost = 60; tip = 20%", "12")
        check("4 tickets for 35 and 12 for parking", "Total = tickets + parking; tickets = 4 * 35 = 140; parking = 12", "152")
        check("15 cm, 2 cm a week, 10 weeks", "Height = initial height + growth * weeks; initial height = 15; growth = 2; weeks = 10", "35")
        check("Half of 90 plus 12", "Result = (90 / 2) + 12; Result = 51", "57")
        check("340 books, 25 fit in one", "Number of boxes = 340 / 25; boxes = 13.6; 13 boxes.", "13.6")
        check("20% on 60 dollars", "Tip = 20% of 60; 20% = 0.20; 0.20 * 60 = 12.", "12")
        check("half of 1,200", "Half = number / 2; number = 1200", "600")
    }

    @Test
    fun refusesWrongAnswers() {
        val question = "A box is 30 by 20 by 10 cm"
        for (answer in listOf(
            "", "I do not know.", "The volume is 6000.", "Volume = 6000",
            // A number is missing, not used or invented
            "Area = length * width; length = 30; width = 20", "Area = length * width; length = 30; width = 20; height = 10",
            "Volume = a * b * c * d; a = 30; b = 20; c = 10; d = 77",
            "Volume = a * b * c * d; a = 30; b = 20; c = 10; d = 30",
            // A name without a value, a circle, no formula
            "Volume = a * b * c * size; a = 30; b = 20; c = 10", "Volume = a * 30; a = b * 20; b = a * 10", "Volume = 30 * 20 * 10 *", "Volume = 30 cm by 20 by 10"
        )) assertNull(answer, readAnswer(answer, question))
    }

    @Test
    fun answersQuestionsWithoutNumbers() {
        check("volume of cuboid", "Volume = length * width * height; length = 4; width = 5; height = 5", "100", "Length", "Width", "Height")
        check("volume of cuboid", "Volume = length * width * height", "1", "Length", "Width", "Height")
        check("volume of a cone", "Volume = pi * r^2 * h / 3; r = 3", "9.424777961", "R", "H")
        check("surface area of a cube", "Surface area of a cube = 6 * side²; side = 2.", "24", "Side")
        for (answer in listOf("Volume = 60", "The volume of a cuboid", "Volume = length * 77", "Energy = (mass * velocity) for the energy of motion")) assertNull(answer, readAnswer(answer, "volume of cuboid"))
    }

    @Test
    fun refusesOtherFiles() {
        val file = File.createTempFile("model", ".gguf")
        try {
            fun refuses(bytes: ByteArray) {
                file.writeBytes(bytes)
                assertThrows(ModelException::class.java) { ModelFile(file) }
            }
            refuses(ByteArray(0))
            refuses("This is a text and no model".toByteArray())
            fun header(tensors: Long, infos: Long) = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN).putInt(0x46554747).putInt(3).putLong(tensors).putLong(infos)
            refuses(header(1, 1).array())
            refuses(header(Long.MAX_VALUE, 0).array())
            // A name that is longer than the file
            refuses(header(1, 1).putLong(9_000_000).array())
            refuses(header(1, 1).putLong(-1).array())
        } finally {
            file.delete()
        }
    }

    @Test
    fun readsSmallNumbers() {
        assertEquals(1f, LanguageModel.half(0x3C00), 0f)
        assertEquals(-2f, LanguageModel.half(0xC000), 0f)
        assertEquals(65504f, LanguageModel.half(0x7BFF), 0f)
        assertEquals(5.9604645E-8f, LanguageModel.half(1), 0f)
    }

    @Test
    fun offersAreFixedVersions() {
        for (offer in MODEL_OFFERS) {
            assertEquals(offer.name, true, Regex("https://huggingface\\.co/[^/]+/[^/]+/resolve/[0-9a-f]{40}/[^/]+\\.gguf").matches(offer.address))
            assertEquals(offer.name, 64, offer.sha256.length)
        }
        assertEquals(MODEL_OFFERS.size, MODEL_OFFERS.map { it.name }.toSet().size)
    }
}
