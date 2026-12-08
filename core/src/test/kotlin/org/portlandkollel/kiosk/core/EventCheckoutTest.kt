package org.portlandkollel.kiosk.core

import org.junit.Assert.*
import org.junit.Test

class EventCheckoutTest {
    private val donation = EventCheckout.DEFAULT_CHOICES[0]
    private val programming = EventCheckout.DEFAULT_CHOICES[1]
    private val lulav = EventCheckout.DEFAULT_CHOICES[2]

    @Test fun feeIsAddedToTheDonationLineAndLinesAddUpToTheCharge() {
        val lines = listOf(OrderLine(donation, 5400), OrderLine(programming, 3600), OrderLine(lulav, 6500))
        val charged = EventCheckout.charge(lines, coverFee = true, fees = FeePolicy())
        // (155.00 + 0.15) / 0.974 = 159.29.. -> 159.30, so the fee is 4.30 on the donation line.
        assertEquals(15930L, charged.sumOf { it.cents })
        assertEquals(5830L, charged[0].cents); assertEquals(430L, charged[0].feeCents)
        assertEquals(3600L, charged[1].cents); assertEquals(0L, charged[1].feeCents)
        assertEquals(6500L, charged[2].cents)
    }

    @Test fun feeGoesToTheFirstDonationLineEvenWhenItIsNotFirst() {
        val charged = EventCheckout.charge(listOf(OrderLine(lulav, 6500), OrderLine(donation, 1800)), true, FeePolicy())
        assertEquals(0L, charged[0].feeCents); assertTrue(charged[1].feeCents > 0)
    }

    @Test fun noFeeOfferWithoutADonationLine() {
        val lines = listOf(OrderLine(lulav, 6500))
        assertFalse(EventCheckout.canCoverFee(lines))
        assertThrows(IllegalArgumentException::class.java) { EventCheckout.charge(lines, true, FeePolicy()) }
        assertEquals(6500L, EventCheckout.charge(lines, false, FeePolicy()).single().cents)
    }

    @Test fun ordersAreValidated() {
        assertThrows(IllegalArgumentException::class.java) { EventCheckout.validate(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { EventCheckout.validate(listOf(OrderLine(donation, 0))) }
        assertThrows(IllegalArgumentException::class.java) { EventCheckout.validate(List(11) { OrderLine(donation, 100) }) }
        assertThrows(IllegalArgumentException::class.java) { EventCheckout.validate(listOf(OrderLine(donation, 600_000), OrderLine(lulav, 600_000))) }
        EventCheckout.validate(listOf(OrderLine(EventCheckout.DEFAULT_CHOICES[3], 500, "Raffle ticket")))
    }

    @Test fun choicesAreValidated() {
        EventCheckout.validateChoices(EventCheckout.DEFAULT_CHOICES, 0)
        assertThrows(IllegalArgumentException::class.java) { EventCheckout.validateChoices(emptyList(), 0) }
        assertThrows(IllegalArgumentException::class.java) { EventCheckout.validateChoices(EventCheckout.DEFAULT_CHOICES, 9) }
        assertThrows(IllegalArgumentException::class.java) { EventCheckout.validateChoices(listOf(donation, donation.copy(product = "X")), 0) }
        assertThrows(IllegalArgumentException::class.java) { CheckoutChoice("Purim", "").validate() }
    }

    @Test fun squareNoteNamesKindsOnly() {
        assertEquals("Kiosk donation", EventCheckout.squareNote(null))
        val charged = EventCheckout.charge(listOf(OrderLine(donation, 1800), OrderLine(lulav, 6500)), false, FeePolicy())
        assertEquals("Kiosk: Donation, Lulav & Etrog", EventCheckout.squareNote(charged))
        assertEquals("Kiosk donation", EventCheckout.squareNote(charged.take(1)))
    }
}
