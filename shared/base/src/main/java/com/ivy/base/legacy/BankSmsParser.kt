package com.ivy.base.legacy

import android.util.Log
import com.google.mlkit.nl.entityextraction.EntityExtraction
import com.google.mlkit.nl.entityextraction.EntityExtractorOptions
import com.google.mlkit.nl.entityextraction.EntityExtractor
import com.google.mlkit.nl.entityextraction.EntityExtractionParams
import com.google.mlkit.nl.entityextraction.Entity
import com.google.mlkit.nl.entityextraction.MoneyEntity
import com.google.mlkit.nl.entityextraction.DateTimeEntity
import java.util.*
import java.util.regex.Pattern

/**
 * ML Kit powered SMS parser for extracting financial transaction information
 * Uses Google's Entity Extraction API for intelligent parsing with regex fallback
 */
object BankSmsParser {
    private const val TAG = "IvyWallet_BankSmsParser"

    private var englishEntityExtractor: EntityExtractor? = null
    private var arabicEntityExtractor: EntityExtractor? = null
    private var isEnglishModelDownloaded = false
    private var isArabicModelDownloaded = false
    
    data class BankTransaction(
        val bankName: String,
        val amount: Double,
        val currency: String,
        val transactionType: TransactionType,
        val accountNumber: String?,
        val merchant: String?,
        val date: Date,
        val balance: Double?,
        val originalMessage: String,
        val confidence: Float // 0.0 to 1.0
    )
    
    enum class TransactionType {
        DEBIT,
        CREDIT,
        TRANSFER,
        UNKNOWN
    }
    
    /**
     * Initialize ML Kit Entity Extractors for both English and Arabic
     */
    private fun initializeEntityExtractor(callback: (Boolean) -> Unit) {
        if ((englishEntityExtractor != null && isEnglishModelDownloaded) || 
            (arabicEntityExtractor != null && isArabicModelDownloaded)) {
            callback(true)
            return
        }
        
        var englishReady = false
        var arabicReady = false
        var englishFailed = false
        var arabicFailed = false
        
        fun checkCompletion() {
            if ((englishReady || englishFailed) && (arabicReady || arabicFailed)) {
                val success = englishReady || arabicReady
                Log.d(TAG, "🌍 ML Kit initialization complete - English: $englishReady, Arabic: $arabicReady")
                callback(success)
            }
        }
        
        // Initialize English Entity Extractor
        try {
            englishEntityExtractor = EntityExtraction.getClient(
                EntityExtractorOptions.Builder(EntityExtractorOptions.ENGLISH)
                    .build()
            )
            
            englishEntityExtractor?.downloadModelIfNeeded()
                ?.addOnSuccessListener {
                    isEnglishModelDownloaded = true
                    englishReady = true
                    Log.d(TAG, "✅ English ML Kit model downloaded successfully")
                    checkCompletion()
                }
                ?.addOnFailureListener { exception ->
                    englishFailed = true
                    Log.e(TAG, "❌ Failed to download English ML Kit model", exception)
                    checkCompletion()
                }
        } catch (e: Exception) {
            englishFailed = true
            Log.e(TAG, "❌ Failed to initialize English ML Kit Entity Extractor", e)
            checkCompletion()
        }
        
        // Initialize Arabic Entity Extractor
        try {
            arabicEntityExtractor = EntityExtraction.getClient(
                EntityExtractorOptions.Builder(EntityExtractorOptions.ARABIC)
                    .build()
            )
            
            arabicEntityExtractor?.downloadModelIfNeeded()
                ?.addOnSuccessListener {
                    isArabicModelDownloaded = true
                    arabicReady = true
                    Log.d(TAG, "✅ Arabic ML Kit model downloaded successfully")
                    checkCompletion()
                }
                ?.addOnFailureListener { exception ->
                    arabicFailed = true
                    Log.e(TAG, "❌ Failed to download Arabic ML Kit model", exception)
                    checkCompletion()
                }
        } catch (e: Exception) {
            arabicFailed = true
            Log.e(TAG, "❌ Failed to initialize Arabic ML Kit Entity Extractor", e)
            checkCompletion()
        }
    }
    
    // Enhanced patterns for Arabic and multilingual currency detection
    private val currencyPatterns = listOf(
        // Standard English patterns
        Pattern.compile("(?i)\\b([A-Z]{3})\\s*([0-9,٠-٩]+\\.?[0-9٠-٩]*)\\b"),
        Pattern.compile("(?i)\\b([0-9,٠-٩]+\\.?[0-9٠-٩]*)\\s*([A-Z]{3})\\b"),
        
        // Currency symbols
        Pattern.compile("(?i)([\\$€£¥₹]|ج\\.م|ر\\.س|د\\.إ)\\s*([0-9,٠-٩]+\\.?[0-9٠-٩]*)"),
        Pattern.compile("(?i)([0-9,٠-٩]+\\.?[0-9٠-٩]*)\\s*([\\$€£¥₹]|ج\\.م|ر\\.س|د\\.إ)"),
        
        // Arabic currency names (enhanced)
        Pattern.compile("(?i)(جنيه|جنيها|جنيهات|درهم|دراهم|ريال|ريالات|دينار|دنانير|دولار|دولارات)\\s*([0-9,٠-٩]+\\.?[0-9٠-٩]*)"),
        Pattern.compile("(?i)([0-9,٠-٩]+\\.?[0-9٠-٩]*)\\s*(جنيه|جنيها|جنيهات|درهم|دراهم|ريال|ريالات|دينار|دنانير|دولار|دولارات)"),
        
        // Arabic "بمبلغ" (with amount) patterns - CRITICAL for CIB messages
        Pattern.compile("(?i)بمبلغ\\s*([0-9,٠-٩]+\\.?[0-9٠-٩]*)\\s*(جم|جنيه|جنيها|درهم|دراهم|ريال|دينار|دولار|[A-Z]{3})"),
        Pattern.compile("(?i)بمبلغ\\s*([0-9,٠-٩]+\\.?[0-9٠-٩]*)\\s*([A-Z]{3})"),
        
        // Arabic "مبلغ" (amount) patterns
        Pattern.compile("(?i)مبلغ\\s*([0-9,٠-٩]+\\.?[0-9٠-٩]*)\\s*(جم|جنيه|جنيها|درهم|دراهم|ريال|دينار|دولار|[A-Z]{3})"),
        
        // Arabic "قدره" (worth/amount) patterns
        Pattern.compile("(?i)قدره\\s*([0-9,٠-٩]+\\.?[0-9٠-٩]*)\\s*(جم|جنيه|جنيها|درهم|دراهم|ريال|دينار|دولار|[A-Z]{3})"),
        
        // Short Arabic currency codes (جم for EGP)
        Pattern.compile("(?i)([0-9,٠-٩]+\\.?[0-9٠-٩]*)\\s*(جم)\\b"),
        Pattern.compile("(?i)(جم)\\s*([0-9,٠-٩]+\\.?[0-9٠-٩]*)\\b"),
        
        // Mixed Arabic-English patterns
        Pattern.compile("(?i)([0-9,٠-٩]+\\.?[0-9٠-٩]*)\\s*(EGP|AED|SAR|USD|EUR)\\s*(?:جنيه|درهم|ريال|دولار)?"),
        Pattern.compile("(?i)(?:EGP|AED|SAR|USD|EUR)\\s*([0-9,٠-٩]+\\.?[0-9٠-٩]*)")
    )
    
    // Banking keywords for message validation
    private val bankingKeywords = listOf(
        // English
        "account", "card", "transaction", "balance", "bank", "atm", "pos",
        "payment", "transfer", "debit", "credit", "withdrawal", "deposit",
        "debited", "credited", "withdrawn", "paid", "spent", "charged",
        // Arabic
        "حساب", "بطاقة", "معاملة", "رصيد", "بنك", "صراف", "عملية", "تحويل",
        "حسابك", "بطاقتك", "رصيدك", "الرصيد", "البنك", "الصراف الآلي",
        "مخصوم", "مضاف", "مسحوب", "مودع", "مدفوع", "تم خصم", "تم سحب"
    )
    
    private val debitKeywords = listOf(
        // English
        "debited", "withdrawn", "paid", "spent", "charged", "purchase", "bought",
        "debit", "payment", "transfer", "sent", "outgoing", "expense", "deducted",
        
        // Arabic - Debit/Outgoing
        "مخصوم", "مسحوب", "مدفوع", "محول", "خصم", "سحب", "دفع", "شراء",
        "تم خصم", "تم سحب", "تم دفع", "تم تحويل", "عملية سحب", "عملية خصم",
        "من حسابك", "من حسابكم", "من البطاقة", "من بطاقتك"  // "from your account"
    )
    
    private val creditKeywords = listOf(
        // English
        "credited", "deposited", "received", "refund", "credit", "incoming",
        "salary", "income", "cashback", "reward", "bonus", "added",
        
        // Arabic - Credit/Incoming
        "مضاف", "مودع", "مستلم", "راتب", "دخل", "رصيد", "إضافة", "إيداع",
        "تم إضافة", "تم إيداع", "تم استلام", "عملية إيداع", "عملية إضافة",
        "إلى حسابك", "إلى حسابكم", "في حسابك", "لحسابك",  // "to your account" - CRITICAL for CIB
        "تحويل لحظي", "تحويل فوري", "استلام تحويل"  // "instant transfer", "receiving transfer"
    )
    
    // Enhanced currency mapping with Arabic abbreviations and variations
    private val currencyMap = mapOf(
        // Standard currency codes
        "AED" to "AED", "USD" to "USD", "EUR" to "EUR", "GBP" to "GBP",
        "EGP" to "EGP", "SAR" to "SAR", "QAR" to "QAR", "KWD" to "KWD",
        "BHD" to "BHD", "OMR" to "OMR", "JOD" to "JOD", "INR" to "INR", "JPY" to "JPY",
        
        // Currency symbols
        "$" to "USD", "€" to "EUR", "£" to "GBP", "¥" to "JPY", "₹" to "INR",
        
        // Arabic currency symbols
        "د.إ" to "AED", "ج.م" to "EGP", "ر.س" to "SAR", "ر.ق" to "QAR",
        "د.ك" to "KWD", "د.ب" to "BHD", "ر.ع" to "OMR", "د.أ" to "JOD",
        
        // Arabic currency names (singular and plural)
        "درهم" to "AED", "دراهم" to "AED",
        "جنيه" to "EGP", "جنيها" to "EGP", "جنيهات" to "EGP",
        "ريال" to "SAR", "ريالات" to "SAR", "ريالا" to "SAR",
        "دينار" to "KWD", "دنانير" to "KWD",
        "دولار" to "USD", "دولارات" to "USD",
        
        // Arabic abbreviations (CRITICAL for CIB messages)
        "جم" to "EGP",  // Egyptian Pound abbreviation
        "د.م" to "MAD", // Moroccan Dirham
        "ل.س" to "SYP", // Syrian Pound
        "ل.ل" to "LBP"  // Lebanese Pound
    )
    
    /**
     * Parse SMS message using ML Kit Entity Extraction with regex fallback
     */
    fun parseMessage(sender: String, message: String): BankTransaction? {
        Log.d(TAG, "=== Parsing SMS Message with ML Kit ===")
        Log.d(TAG, "From: $sender")
        Log.d(TAG, "Message: $message")
        
        // Check if this looks like a banking message
        if (!isBankingMessage(message)) {
            Log.d(TAG, "❌ Not a banking message")
            return null
        }
        
        // Try ML Kit first, then fallback to regex
        return parseWithMLKit(sender, message) ?: parseWithRegex(sender, message)
    }
    
    /**
     * Detect the primary language of the message
     */
    private fun detectLanguage(message: String): String {
        val arabicCharCount = message.count { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
        val totalChars = message.length
        val arabicRatio = if (totalChars > 0) arabicCharCount.toFloat() / totalChars else 0f
        
        // If more than 30% of characters are Arabic, consider it Arabic
        return if (arabicRatio > 0.3f) {
            Log.d(TAG, "🌍 Detected Arabic language (${(arabicRatio * 100).toInt()}% Arabic characters)")
            "ar"
        } else {
            Log.d(TAG, "🌍 Detected English language (${((1 - arabicRatio) * 100).toInt()}% non-Arabic characters)")
            "en"
        }
    }
    
    /**
     * Parse using ML Kit Entity Extraction (async callback version)
     * Note: ML Kit is asynchronous, so this method uses callbacks
     */
    fun parseWithMLKitAsync(sender: String, message: String, callback: (BankTransaction?) -> Unit) {
        // Check if any ML Kit model is ready
        if (!isEnglishModelDownloaded && !isArabicModelDownloaded) {
            Log.d(TAG, "⚠️ No ML Kit models ready, using regex fallback")
            callback(parseWithRegex(sender, message))
            return
        }
        
        try {
            val normalizedMessage = normalizeMessage(message)
            val detectedLanguage = detectLanguage(message) // Detect language from original message
            
            // Choose appropriate extractor based on detected language
            val extractor = when (detectedLanguage) {
                "ar" -> {
                    if (isArabicModelDownloaded) {
                        Log.d(TAG, "🇸🇦 Using Arabic ML Kit extractor")
                        arabicEntityExtractor
                    } else {
                        Log.d(TAG, "⚠️ Arabic model not ready, falling back to English")
                        englishEntityExtractor
                    }
                }
                else -> {
                    if (isEnglishModelDownloaded) {
                        Log.d(TAG, "🇺🇸 Using English ML Kit extractor")
                        englishEntityExtractor
                    } else {
                        Log.d(TAG, "⚠️ English model not ready, falling back to Arabic")
                        arabicEntityExtractor
                    }
                }
            }
            
            if (extractor == null) {
                Log.d(TAG, "❌ No suitable ML Kit extractor available, using regex")
                callback(parseWithRegex(sender, message))
                return
            }
            
            extractor.annotate(EntityExtractionParams.Builder(normalizedMessage).build())
                ?.addOnSuccessListener { entityAnnotations ->
                    Log.d(TAG, "🤖 ML Kit ($detectedLanguage) found ${entityAnnotations.size} entities")
                    
                    // Debug: Log all found entities
                    entityAnnotations.forEachIndexed { index, annotation ->
                        Log.d(TAG, "   Entity $index: ${annotation.annotatedText}")
                        annotation.entities.forEach { entity ->
                            Log.d(TAG, "     Type: ${entity.type}")
                            when (entity) {
                                is MoneyEntity -> {
                                    Log.d(TAG, "     Money - Integer: ${entity.integerPart}, Fractional: ${entity.fractionalPart}, Currency: ${entity.unnormalizedCurrency}")
                                }
                                is DateTimeEntity -> {
                                    Log.d(TAG, "     DateTime - Timestamp: ${entity.timestampMillis}")
                                }
                                else -> {
                                    Log.d(TAG, "     Other entity type: ${entity.javaClass.simpleName}")
                                }
                            }
                        }
                    }
                    
                    var extractedAmount: Double? = null
                    var extractedCurrency: String? = null
                    var extractedDate: Date ? = null
                    
                    // Process ML Kit entities
                    for (annotation in entityAnnotations) {
                        when (annotation.entities.firstOrNull()?.type) {
                            Entity.TYPE_MONEY -> {
                                val moneyEntity = annotation.entities.firstOrNull() as? MoneyEntity
                                moneyEntity?.let {
                                    // Properly calculate amount: fractionalPart is in cents (e.g., 50 for 0.50)
                                    val integerPart = it.integerPart.toDouble()
                                    val fractionalPart = it.fractionalPart.toDouble() / 100.0 // Convert cents to decimal
                                    extractedAmount = integerPart + fractionalPart
                                    extractedCurrency = it.unnormalizedCurrency ?: "USD"
                                    
                                    Log.d(TAG, "💰 ML Kit ($detectedLanguage) found money:")
                                    Log.d(TAG, "   Integer part: ${it.integerPart}")
                                    Log.d(TAG, "   Fractional part: ${it.fractionalPart} (cents)")
                                    Log.d(TAG, "   Calculated amount: $extractedAmount $extractedCurrency")
                                }
                            }
                            Entity.TYPE_DATE_TIME -> {
                                val dateEntity = annotation.entities.firstOrNull() as? DateTimeEntity
                                dateEntity?.let {
                                    extractedDate = Date(it.timestampMillis)
                                    Log.d(TAG, "📅 ML Kit ($detectedLanguage) found date: $extractedDate")
                                }
                            }
                        }
                    }
                    
                    // If ML Kit found money, create transaction
                    if (extractedAmount != null && extractedAmount!! > 0) {
                        val currency = extractedCurrency?.let { currencyMap[it] } ?: extractedCurrency ?: guessCurrencyFromContext(normalizedMessage)
                        val transactionType = determineTransactionType(normalizedMessage)
                        val accountNumber = extractAccountNumber(normalizedMessage)
                        val merchant = extractMerchant(normalizedMessage)
                        val balance = extractBalance(normalizedMessage)
                        val bankName = extractBankName(sender, normalizedMessage)
                        
                        val confidence = calculateConfidence(normalizedMessage,
                            extractedAmount!!, currency, transactionType) + 0.1f // ML Kit bonus
                        
                        Log.d(TAG, "✅ ML Kit parsing successful: $extractedAmount $currency (confidence: $confidence)")
                        
                        val transaction = BankTransaction(
                            bankName = "$bankName (ML Kit $detectedLanguage)",
                            amount = extractedAmount!!,
                            currency = currency,
                            transactionType = transactionType,
                            accountNumber = accountNumber,
                            merchant = merchant,
                            date = extractedDate ?: Date(),
                            balance = balance,
                            originalMessage = message,
                            confidence = confidence.coerceIn(0.0f, 1.0f)
                        )
                        
                        callback(transaction)
                    } else {
                        // ML Kit didn't find money with enhanced message, try original message
                        Log.d(TAG, "🔄 ML Kit didn't find money with enhanced message, trying original...")
                        
                        if (normalizedMessage != message) {
                            // Try with original message
                            extractor.annotate(EntityExtractionParams.Builder(message).build())
                                ?.addOnSuccessListener { originalAnnotations ->
                                    Log.d(TAG, "🔄 ML Kit with original message found ${originalAnnotations.size} entities")
                                    
                                    var originalAmount: Double? = null
                                    var originalCurrency: String? = null
                                    
                                    for (annotation in originalAnnotations) {
                                        when (annotation.entities.firstOrNull()?.type) {
                                            Entity.TYPE_MONEY -> {
                                                val moneyEntity = annotation.entities.firstOrNull() as? MoneyEntity
                                                moneyEntity?.let {
                                                    val integerPart = it.integerPart.toDouble()
                                                    val fractionalPart = it.fractionalPart.toDouble() / 100.0
                                                    originalAmount = integerPart + fractionalPart
                                                    originalCurrency = it.unnormalizedCurrency ?: "USD"
                                                    Log.d(TAG, "💰 ML Kit (original) found money: $originalAmount $originalCurrency")
                                                }
                                            }
                                        }
                                    }
                                    
                                    if (originalAmount != null && originalAmount!! > 0) {
                                        // Create transaction from original message parsing
                                        val currency = originalCurrency?.let { currencyMap[it] } ?: originalCurrency ?: guessCurrencyFromContext(message)
                                        val transactionType = determineTransactionType(message)
                                        val accountNumber = extractAccountNumber(message)
                                        val merchant = extractMerchant(message)
                                        val balance = extractBalance(message)
                                        val bankName = extractBankName(sender, message)
                                        
                                        val confidence = calculateConfidence(message, originalAmount!!, currency, transactionType) + 0.1f
                                        
                                        val transaction = BankTransaction(
                                            bankName = "$bankName (ML Kit $detectedLanguage-orig)",
                                            amount = originalAmount!!,
                                            currency = currency,
                                            transactionType = transactionType,
                                            accountNumber = accountNumber,
                                            merchant = merchant,
                                            date = Date(),
                                            balance = balance,
                                            originalMessage = message,
                                            confidence = confidence.coerceIn(0.0f, 1.0f)
                                        )
                                        
                                        callback(transaction)
                                    } else {
                                        // Both enhanced and original failed, use regex
                                        Log.d(TAG, "🔄 Both ML Kit attempts failed, using regex fallback")
                                        callback(parseWithRegex(sender, message))
                                    }
                                }
                                ?.addOnFailureListener {
                                    Log.d(TAG, "🔄 Original message ML Kit also failed, using regex fallback")
                                    callback(parseWithRegex(sender, message))
                                }
                        } else {
                            // Enhanced and original are the same, go to regex
                            Log.d(TAG, "🔄 ML Kit didn't find money entities, using regex fallback")
                            callback(parseWithRegex(sender, message))
                        }
                    }
                }
                ?.addOnFailureListener { exception ->
                    Log.e(TAG, "❌ ML Kit entity extraction failed", exception)
                    callback(parseWithRegex(sender, message))
                }
        } catch (e: Exception) {
            Log.e(TAG, "❌ ML Kit parsing error", e)
            callback(parseWithRegex(sender, message))
        }
    }
    
    /**
     * Parse using ML Kit Entity Extraction (synchronous fallback)
     * This method immediately falls back to regex since ML Kit is async
     */
    private fun parseWithMLKit(sender: String, message: String): BankTransaction? {
        // ML Kit is async, so we immediately fallback to regex for synchronous calls
        Log.d(TAG, "🔄 ML Kit is async, using regex for synchronous parsing")
        return null
    }
    
    /**
     * Parse using regex patterns (fallback method)
     */
    private fun parseWithRegex(sender: String, message: String): BankTransaction? {
        Log.d(TAG, "🔄 Using regex fallback parsing")
        
        val normalizedMessage = normalizeMessage(message)
        
        // Extract amount and currency using regex
        val (amount, currency) = extractAmountAndCurrency(normalizedMessage)
        if (amount == null) {
            Log.d(TAG, "❌ Could not extract amount with regex")
            return null
        }
        
        val transactionType = determineTransactionType(normalizedMessage)
        val accountNumber = extractAccountNumber(normalizedMessage)
        val merchant = extractMerchant(normalizedMessage)
        val balance = extractBalance(normalizedMessage)
        val bankName = extractBankName(sender, normalizedMessage)
        
        val confidence = calculateConfidence(normalizedMessage, amount, currency, transactionType)
        
        Log.d(TAG, "✅ Regex parsing successful: $amount $currency (confidence: $confidence)")
        
        return BankTransaction(
            bankName = bankName,
            amount = amount,
            currency = currency,
            transactionType = transactionType,
            accountNumber = accountNumber,
            merchant = merchant,
            date = Date(), // Current date as fallback
            balance = balance,
            originalMessage = message,
            confidence = confidence
        )
    }
    
    /**
     * Normalize message for better parsing (convert Arabic numerals, enhance for ML Kit)
     */
    private fun normalizeMessage(message: String): String {
        var normalized = message
        
        // Convert Arabic numerals to English
        val arabicToEnglish = mapOf(
            '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
            '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9'
        )
        
        arabicToEnglish.forEach { (arabic, english) ->
            normalized = normalized.replace(arabic, english)
        }
        
        // Enhance Arabic currency abbreviations for better ML Kit recognition
        val currencyEnhancements = mapOf(
            "جم" to "EGP", // Replace Arabic abbreviation with standard code
            "ج.م" to "EGP",
            "د.إ" to "AED", 
            "ر.س" to "SAR",
            "ر.ق" to "QAR",
            "د.ك" to "KWD",
            "د.ب" to "BHD",
            "ر.ع" to "OMR"
        )
        
        // Apply currency enhancements while preserving original for regex fallback
        var mlKitEnhanced = normalized
        currencyEnhancements.forEach { (arabic, standard) ->
            // Replace Arabic currency with standard code for ML Kit
            mlKitEnhanced = mlKitEnhanced.replace("\\b$arabic\\b".toRegex(), standard)
        }
        
        Log.d(TAG, "📝 Message normalization:")
        Log.d(TAG, "   Original: ${message.take(50)}...")
        Log.d(TAG, "   Normalized: ${normalized.take(50)}...")
        Log.d(TAG, "   ML Kit Enhanced: ${mlKitEnhanced.take(50)}...")
        
        return mlKitEnhanced
    }
    
    /**
     * Check if message looks like a banking SMS
     */
    private fun isBankingMessage(message: String): Boolean {
        val lowerMessage = message.lowercase()
        return bankingKeywords.any { keyword ->
            lowerMessage.contains(keyword.lowercase())
        }
    }
    
    /**
     * Extract amount and currency from message (enhanced for Arabic)
     */
    private fun extractAmountAndCurrency(message: String): Pair<Double?, String> {
        Log.d(TAG, "🔍 Extracting amount and currency from: ${message.take(100)}...")
        
        for ((index, pattern) in currencyPatterns.withIndex()) {
            val matcher = pattern.matcher(message)
            if (matcher.find()) {
                val group1 = matcher.group(1) ?: ""
                val group2 = matcher.group(2) ?: ""
                
                Log.d(TAG, "📊 Pattern $index matched: group1='$group1', group2='$group2'")
                
                // Enhanced currency detection including Arabic abbreviations
                val currencyRegex = Regex("[A-Z]{3}|[\\$€£¥₹]|ج\\.م|ر\\.س|د\\.إ|جنيه|جنيها|جنيهات|درهم|دراهم|ريال|ريالات|دينار|دنانير|دولار|دولارات|جم")
                
                val (currencyStr, amountStr) = if (group1.matches(currencyRegex)) {
                    group1 to group2
                } else {
                    group2 to group1
                }
                
                Log.d(TAG, "💰 Detected currency='$currencyStr', amount='$amountStr'")
                
                val amount = try {
                    amountStr.replace(",", "").replace("٬", "").toDouble() // Handle Arabic comma
                } catch (e: NumberFormatException) {
                    Log.d(TAG, "❌ Failed to parse amount: $amountStr")
                    null
                }
                
                if (amount != null && amount > 0) {
                    val currency = currencyMap[currencyStr] ?: currencyStr
                    Log.d(TAG, "✅ Successfully extracted: $amount $currency")
                    return amount to currency
                }
            }
        }
        
        Log.d(TAG, "❌ No amount found, guessing currency from context")
        return null to guessCurrencyFromContext(message)
    }
    
    /**
     * Determine transaction type from message content
     */
    private fun determineTransactionType(message: String): TransactionType {
        val lowerMessage = message.lowercase()
        
        return when {
            debitKeywords.any { lowerMessage.contains(it.lowercase()) } -> TransactionType.DEBIT
            creditKeywords.any { lowerMessage.contains(it.lowercase()) } -> TransactionType.CREDIT
            lowerMessage.contains("transfer") || lowerMessage.contains("تحويل") -> TransactionType.TRANSFER
            else -> TransactionType.UNKNOWN
        }
    }
    
    /**
     * Extract account number from message
     */
    private fun extractAccountNumber(message: String): String? {
        val accountPattern = Pattern.compile("(?i)(?:account|card|حساب|بطاقة)\\s*(?:number|no|رقم)?\\s*[*#]?([0-9]{4,})")
        val matcher = accountPattern.matcher(message)
        return if (matcher.find()) {
            matcher.group(1)?.takeLast(4) // Last 4 digits for privacy
        } else null
    }
    
    /**
     * Extract merchant name from message
     */
    private fun extractMerchant(message: String): String? {
        val merchantPatterns = listOf(
            Pattern.compile("(?i)(?:at|في)\\s+([A-Za-z0-9\\s]{3,20})(?:\\s+on|\\s+في|\\.|$)"),
            Pattern.compile("(?i)(?:merchant|متجر)\\s*:?\\s*([A-Za-z0-9\\s]{3,20})")
        )
        
        for (pattern in merchantPatterns) {
            val matcher = pattern.matcher(message)
            if (matcher.find()) {
                return matcher.group(1)?.trim()
            }
        }
        return null
    }
    
    /**
     * Extract balance from message
     */
    private fun extractBalance(message: String): Double? {
        val balancePattern = Pattern.compile("(?i)(?:balance|available|remaining|رصيد|متاح|متبقي)\\s*:?\\s*([0-9,]+\\.?[0-9]*)")
        val matcher = balancePattern.matcher(message)
        return if (matcher.find()) {
            try {
                matcher.group(1)?.replace(",", "")?.toDouble()
            } catch (e: NumberFormatException) {
                null
            }
        } else null
    }
    
    /**
     * Extract bank name from sender or message
     */
    private fun extractBankName(sender: String, message: String): String {
        // Try to extract from sender first
        val cleanSender = sender.replace(Regex("[^A-Za-z\\s]"), "").trim()
        if (cleanSender.isNotEmpty()) {
            return cleanSender
        }
        
        // Try to extract from message
        val bankPattern = Pattern.compile("(?i)(\\b[A-Za-z]{2,}\\s*(?:bank|بنك|مصرف)\\b)")
        val matcher = bankPattern.matcher(message)
        return if (matcher.find()) {
            matcher.group(1) ?: "Unknown Bank"
        } else "Unknown Bank"
    }
    
    /**
     * Guess currency from message context
     */
    private fun guessCurrencyFromContext(message: String): String {
        return when {
            message.contains("emirates", ignoreCase = true) || 
            message.contains("dubai", ignoreCase = true) ||
            message.contains("الإمارات", ignoreCase = true) ||
            message.contains("دبي", ignoreCase = true) -> "AED"
            
            message.contains("egypt", ignoreCase = true) ||
            message.contains("cairo", ignoreCase = true) ||
            message.contains("cib", ignoreCase = true) ||
            message.contains("مصر", ignoreCase = true) ||
            message.contains("القاهرة", ignoreCase = true) -> "EGP"
            
            message.contains("saudi", ignoreCase = true) ||
            message.contains("riyadh", ignoreCase = true) ||
            message.contains("السعودية", ignoreCase = true) -> "SAR"
            
            message.contains("qatar", ignoreCase = true) ||
            message.contains("قطر", ignoreCase = true) -> "QAR"
            
            else -> "USD"
        }
    }
    
    /**
     * Calculate confidence score for the parsing result
     */
    private fun calculateConfidence(message: String, amount: Double, currency: String, type: TransactionType): Float {
        var confidence = 0.5f // Base confidence
        
        // Increase confidence based on various factors
        if (amount > 0) confidence += 0.2f
        if (currency != "USD") confidence += 0.1f // Non-default currency suggests better parsing
        if (type != TransactionType.UNKNOWN) confidence += 0.1f
        if (message.contains(Regex("\\b[0-9]{4}\\b"))) confidence += 0.05f // Account number
        if (bankingKeywords.count { message.contains(it, ignoreCase = true) } > 2) confidence += 0.05f
        
        return confidence.coerceIn(0.0f, 1.0f)
    }
    
    /**
     * Initialize the parser (download ML Kit model)
     */
    fun initialize(callback: (Boolean) -> Unit = {}) {
        initializeEntityExtractor(callback)
    }
}