package org.portlandkollel.kiosk.core

/**
 * Event checkout: staff build an order of several lines (Donation, Programming, Lulav & Etrog, ...) and the payer pays
 * the total with ONE card payment. Each line becomes its own row on the QuickBooks import tab, all with the same
 * receipt number, so QuickBooks imports one sales receipt (one deposit) with several lines.
 *
 * [product] and [qbClass] must match QuickBooks names exactly; [donation] marks the tax-deductible kind (only those
 * lines are a gift; the others are purchases); [askDescription] shows an optional short description box ("Other").
 */
data class CheckoutChoice(val label: String, val product: String, val qbClass: String = "", val donation: Boolean = false, val askDescription: Boolean = false) {
    fun validate() {
        fun plain(text: String, max: Int) = text.length <= max && text.none { it.isISOControl() }
        require(label.isNotBlank() && plain(label, 40)) { "Each choice needs a name (up to 40 letters)." }
        require(product.isNotBlank() && plain(product, 100)) { "Each choice needs its QuickBooks Product/Service." }
        require(plain(qbClass, 100)) { "Please shorten the QuickBooks class." }
    }
}

/** [cents] is what the payer chose for this line, before any covered card fee. */
data class OrderLine(val choice: CheckoutChoice, val cents: Long, val description: String = "")

/** One final line as charged and recorded: [cents] includes the covered card fee on the donation line that carries it. */
data class ChargedLine(val choice: CheckoutChoice, val cents: Long, val description: String, val feeCents: Long)

object EventCheckout {
    const val MAX_LINES = 10
    const val MAX_CHOICES = 12
    /** Owner's starting list (Dec 2026). Staff can edit it, add seasonal choices and change the default. */
    val DEFAULT_CHOICES = listOf(
        CheckoutChoice("Donation", "Local Donation:Tablet Donation", "Local Donation", donation = true),
        CheckoutChoice("Programming", "Programming"),
        CheckoutChoice("Lulav & Etrog", "Lulav & Etrog", "Lulav & Etrog"),
        CheckoutChoice("Other", "Other Income", askDescription = true),
    )

    fun validateChoices(choices: List<CheckoutChoice>, defaultIndex: Int) {
        require(choices.isNotEmpty() && choices.size <= MAX_CHOICES) { "Keep between 1 and $MAX_CHOICES choices." }
        choices.forEach { it.validate() }
        require(choices.map { it.label.trim().lowercase() }.toSet().size == choices.size) { "Two choices have the same name." }
        require(defaultIndex in choices.indices) { "Pick a default choice." }
    }

    /** Sum of the lines as the payer chose them (no card fee). */
    fun subtotal(lines: List<OrderLine>) = lines.sumOf { it.cents }

    /** The covered card fee can only be offered when at least one line is a donation (it is folded into that line). */
    fun canCoverFee(lines: List<OrderLine>) = lines.any { it.choice.donation && it.cents > 0 }

    fun validate(lines: List<OrderLine>, policy: DonationPolicy = DonationPolicy()) {
        require(lines.isNotEmpty() && lines.size <= MAX_LINES) { "An order has 1 to $MAX_LINES lines." }
        lines.forEach {
            require(it.cents > 0) { "Every line needs an amount." }
            it.choice.validate()
            require(it.description.length <= 100 && it.description.none { c -> c.isISOControl() }) { "Please shorten the description." }
        }
        policy.validate(subtotal(lines))
    }

    /**
     * Final lines with the covered fee added to the first donation line. The fee is computed on the whole order so
     * the Kollel receives the full subtotal after the card processor's fee. The lines always add up to the charge.
     */
    fun charge(lines: List<OrderLine>, coverFee: Boolean, fees: FeePolicy, policy: DonationPolicy = DonationPolicy()): List<ChargedLine> {
        validate(lines, policy)
        val fee = if (coverFee) { require(canCoverFee(lines)) { "The card fee is added to a donation line." }; fees.coverFor(subtotal(lines)) } else 0L
        val carrier = if (fee > 0) lines.indexOfFirst { it.choice.donation } else -1
        val charged = lines.mapIndexed { index, line ->
            val extra = if (index == carrier) fee else 0L
            ChargedLine(line.choice, line.cents + extra, line.description.trim(), extra)
        }
        policy.validate(charged.sumOf { it.cents })
        return charged
    }

    /** Short, non-personal note shown on the payment in Square (no donor names or emails). */
    fun squareNote(lines: List<ChargedLine>?): String {
        if (lines == null || lines.size == 1 && lines[0].choice.donation) return "Kiosk donation"
        return ("Kiosk: " + lines.joinToString(", ") { it.choice.label }).take(200)
    }
}
