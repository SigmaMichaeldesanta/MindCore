package com.mindcore.oss.ocr

/**
 * Lightweight local regex scanner to flag screenshots containing OTPs, 16-digit payment cards,
 * or CVV/PIN prompts before automatic cloud upload.
 */
object SensitiveContentDetector {
    private val otpForwardRegex = Regex(
        """(?i)\b(otp|one[- ]time[- ]password|verification code|auth code|security code)\b.{0,30}\b\d{4,8}\b"""
    )
    private val otpReverseRegex = Regex(
        """(?i)\b\d{4,8}\b.{0,24}\b(is your otp|otp|verification code|one[- ]time)\b"""
    )
    private val card16DigitRegex = Regex(
        """\b(?:\d{4}[-\s]?){3}\d{4}\b"""
    )
    private val cvvPinRegex = Regex(
        """(?i)\b(cvv|cvc|atm pin|upi pin|card pin|pin number)\b(?:\s*[:#=-]?\s*\d{3,6})?"""
    )

    fun containsSensitiveContent(ocrText: String): Boolean {
        if (ocrText.isBlank()) return false
        return otpForwardRegex.containsMatchIn(ocrText) ||
            otpReverseRegex.containsMatchIn(ocrText) ||
            card16DigitRegex.containsMatchIn(ocrText) ||
            cvvPinRegex.containsMatchIn(ocrText)
    }
}
