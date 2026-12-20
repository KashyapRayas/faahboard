package com.upiaudio

/**
 * Decides whether an SMS is a completed UPI transaction, and which way the money went.
 * Pure Kotlin with no Android types, so it is covered by plain JVM unit tests.
 */
object UpiParser {

    enum class Direction { SENT, RECEIVED }

    /** [ref] is the UPI reference number (12 digits), when the SMS has one. */
    data class Txn(val direction: Direction, val amount: String?, val ref: String? = null)

    sealed class Result {
        data class Match(val txn: Txn) : Result()
        data class NoMatch(val reason: String) : Result()
    }

    // Words that mark the message as being about UPI at all. A UPI handle (name@okaxis) counts,
    // an email address (support@bank.com) does not.
    private val upiMarker = Regex("""\bupi\b|\bvpa\b|[a-z0-9._-]{2,}@[a-z]{2,}\b(?!\.)""")

    // Messages that mention UPI but are not a completed payment.
    private val notATransaction = Regex(
        """\botp\b|one[ -]time password|verification code|""" +
            """\brequest(?:ed|ing)?\b|collect request|""" +
            """\bwill be (?:debited|credited)\b|\bis due\b|\bdue on\b|""" +
            """\bfailed\b|\bdeclined\b|\bunsuccessful\b|\bmandate (?:created|registered|set ?up)\b"""
    )

    private val sentWords = Regex(
        """\bdebited\b|\bdebit\b|\bsent\b|\bpaid\b|\bspent\b|\btransferred\b|\bwithdrawn\b|\bdr\.?(?=\s)"""
    )
    private val receivedWords = Regex(
        """\bcredited\b|\breceived\b|\bdeposited\b|\bcr\.?(?=\s)"""
    )

    private val amountWithCurrency =
        Regex("""(?:\brs\.?|\binr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")
    private val amountAfterBy =
        Regex("""\b(?:debited|credited) by\s+([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")

    /**
     * "Ref 6345…", "UPI Ref No 6345…", "Refno 6345…", "UPI:6345…", "RRN 6345…", "UTR 6345…".
     * Digits running into "@" are a phone-number UPI ID ("UPI 9876543210@ybl"), not a reference.
     */
    private val reference =
        Regex("""\b(?:upi\s*)?(?:ref(?:erence)?\.?\s*(?:no\.?|number)?|rrn|utr|txn\s*id|upi)\s*[:#.-]?\s*([0-9]{9,})(?![0-9@])""")

    /** Bank and UPI senders in India use letter headers such as "VM-HDFCBK"; people use numbers. */
    fun looksLikeBankSender(sender: String?): Boolean =
        sender != null && sender.any { it.isLetter() }

    fun parse(sender: String?, body: String, bankSendersOnly: Boolean = true): Result {
        val text = body.lowercase()

        if (bankSendersOnly && !looksLikeBankSender(sender)) {
            return Result.NoMatch("Sender \"${sender ?: "unknown"}\" is a phone number, not a bank ID")
        }
        if (!upiMarker.containsMatchIn(text)) {
            return Result.NoMatch("No UPI / VPA mention")
        }
        notATransaction.find(text)?.let {
            return Result.NoMatch("Looks like an OTP, request, reminder or failed payment (\"${it.value}\")")
        }

        val sent = sentWords.find(text)
        val received = receivedWords.find(text)
        // Many debit alerts also say "<payee> credited", so the word that comes first wins.
        val direction = when {
            sent != null && received != null ->
                if (sent.range.first <= received.range.first) Direction.SENT else Direction.RECEIVED
            sent != null -> Direction.SENT
            received != null -> Direction.RECEIVED
            else -> return Result.NoMatch("UPI mentioned, but no debit/credit wording")
        }

        val amount = (amountWithCurrency.find(text) ?: amountAfterBy.find(text))
            ?.groupValues?.get(1)?.trimEnd('.', ',')

        val ref = reference.find(text)?.groupValues?.get(1)

        return Result.Match(Txn(direction, amount, ref))
    }
}
