package com.fasaldrishti.app.ui.screens.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fasaldrishti.app.data.local.LocalChatManager
import com.fasaldrishti.app.domain.model.AiApiKeyException
import com.fasaldrishti.app.domain.model.ChatMessage
import com.fasaldrishti.app.domain.repository.DiseaseRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isAiTyping: Boolean = false,
    val contextInfo: String? = null,
    val currentSessionId: String = "general",
    val selectedLanguage: String = "English"
)

class ChatViewModel(
    private val diseaseRepository: DiseaseRepository,
    private val localChatManager: LocalChatManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ChatUiState(selectedLanguage = localChatManager.getPreferredLanguage())
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()
    private var activeAiJob: kotlinx.coroutines.Job? = null

    fun setResponseLanguage(lang: String) {
        localChatManager.savePreferredLanguage(lang)
        val currentMessages = _uiState.value.messages
        val sessionId = _uiState.value.currentSessionId
        val cleanContext = _uiState.value.contextInfo

        // If this session has not yet had any user interaction (only the 1 initial greeting),
        // update the greeting to match the newly selected language instantly!
        if (currentMessages.size == 1 && !currentMessages[0].isUser) {
            val newGreeting = if (cleanContext != null) {
                ChatMessage(
                    id = currentMessages[0].id,
                    text = buildContextGreeting(cleanContext, lang),
                    isUser = false
                )
            } else {
                ChatMessage(
                    id = currentMessages[0].id,
                    text = buildGeneralGreeting(lang),
                    isUser = false
                )
            }
            val updated = listOf(newGreeting)
            _uiState.value = _uiState.value.copy(
                selectedLanguage = lang,
                messages = updated
            )
            localChatManager.saveMessages(sessionId, updated)
        } else {
            _uiState.value = _uiState.value.copy(selectedLanguage = lang)
        }
    }

    private fun extractSoilCropName(cleanContext: String?): String? {
        if (cleanContext.isNullOrBlank()) return null
        val match = Regex(
            pattern = "farming guide.*\\bfor\\s+(.+?)\\s+in my soil type",
            option = RegexOption.IGNORE_CASE
        ).find(cleanContext)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    fun initContext(context: String?) {
        val decoded = context?.trim()

        val (sessionId, cleanContext) = if (decoded?.startsWith("__session__:") == true) {
            val payload = decoded.removePrefix("__session__:")
            val directSessionId = payload.substringBefore("|").trim().ifBlank { "general" }
            val displayTitle = payload.substringAfter("|", missingDelimiterValue = "").trim()
                .takeIf { it.isNotBlank() && directSessionId != "general" }
            directSessionId to displayTitle
        } else {
            val stripped = decoded?.removePrefix("Condition: ")?.trim()
            val soilCropName = extractSoilCropName(stripped)
            val derivedSessionId = when {
                soilCropName != null ->
                    "soil_crop_" + soilCropName.lowercase().replace(Regex("[^a-z0-9_]"), "_").take(32)
                !stripped.isNullOrBlank() ->
                    "plant_" + stripped.lowercase().replace(Regex("[^a-z0-9_]"), "_").take(40)
                else ->
                    "general"
            }
            derivedSessionId to stripped
        }

        val savedMessages = localChatManager.loadMessages(sessionId)
        val currentLang = _uiState.value.selectedLanguage

        if (savedMessages.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(
                contextInfo = cleanContext,
                currentSessionId = sessionId,
                messages = savedMessages
            )
        } else {
            val initialMessage = if (cleanContext != null) {
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    text = buildContextGreeting(cleanContext, currentLang),
                    isUser = false
                )
            } else {
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    text = buildGeneralGreeting(currentLang),
                    isUser = false
                )
            }
            val initialList = listOf(initialMessage)
            _uiState.value = _uiState.value.copy(
                contextInfo = cleanContext,
                currentSessionId = sessionId,
                messages = initialList
            )
            localChatManager.saveMessages(sessionId, initialList)
        }
    }

    private fun buildContextGreeting(cleanContext: String, language: String): String {
        val soilCropName = extractSoilCropName(cleanContext)
        if (soilCropName != null) {
            return buildSoilCropGreeting(soilCropName, language)
        }
        val lang = language.lowercase()
        return when {
            lang.contains("bengali") || lang.contains("বাংলা") -> {
                "নমস্কার কিষাণ ভাই! 🙏 আমি আপনার **$cleanContext** এর ডায়াগনস্টিক রিপোর্ট লোড করেছি।\n\nআমি আপনাকে বিশেষভাবে সাহায্য করতে পারি:\n• 🧪 প্রতি লিটার জলে ছত্রাকনাশক/কীটনাশকের সঠিক ডোজ\n• 🌿 জৈব ও দেশি প্রতিকার\n• ⏳ ফসল তোলার সময় ও সেরে ওঠার দিন\n• 🌧️ আবহাওয়া অনুযায়ী স্প্রে করার সতর্কতা\n\nএই ফসলের রোগ সম্পর্কে আপনি কী জানতে চান?"
            }
            lang.contains("hindi") || lang.contains("हिन्दी") -> {
                "नमस्ते किसान भाई! 🙏 मैंने आपकी **$cleanContext** की डायग्नोस्टिक रिपोर्ट लोड कर ली है।\n\nमैं आपकी विशेष रूप से सहायता कर सकता हूँ:\n• 🧪 प्रति लीटर पानी में फफूंदनाशक/कीटनाशक की सही खुराक\n• 🌿 जैविक एवं देसी उपचार\n• ⏳ फसल कटाई अंतराल (PHI) और सुधार का समय\n• 🌧️ मौसम अनुसार छिड़काव सावधानियां\n\nआप इस फसल की स्थिति के बारे में क्या जानना चाहते हैं?"
            }
            lang.contains("hinglish") -> {
                "Namaste Kisan Bhai! 🙏 Maine aapki **$cleanContext** ki diagnostic report load kar li hai.\n\nMain aapki in baaton me madad kar sakta hoon:\n• 🧪 Prati liter paani me dawai ka sahi spray dose\n• 🌿 Organic aur desi upaay\n• ⏳ Paudha theek hone ka samay\n• 🌧️ Mausam anusar spray ki savdhaniyan\n\nAap is bimari ke bare me kya puchna chahte hain?"
            }
            lang.contains("marathi") || lang.contains("मराठी") -> {
                "नमस्कार शेतकरी बंधू! 🙏 मी तुमच्या **$cleanContext** चा रोग निदान अहवाल लोड केला आहे.\n\nमी तुम्हाला मदत करू शकतो:\n• 🧪 प्रति लिटर पाण्यासाठी औषधाचे अचूक प्रमाण\n• 🌿 सेंद्रिय व जैविक उपाय\n• ⏳ पीक बरे होण्याचा कालावधी\n• 🌧️ हवामानानुसार फवारणीची काळजी\n\nतुम्हाला या पिकाबद्दल काय विचारायचे आहे?"
            }
            lang.contains("punjabi") || lang.contains("ਪੰਜਾਬੀ") -> {
                "ਸਤਿ ਸ੍ਰੀ ਅਕਾਲ ਕਿਸਾਨ ਵੀਰੋ! 🙏 ਮੈਂ ਤੁਹਾਡੀ **$cleanContext** ਦੀ ਰਿਪੋਰਟ ਲੋਡ ਕਰ ਲਈ ਹੈ।\n\nਮੈਂ ਤੁਹਾਡੀ ਮਦਦ ਕਰ ਸਕਦਾ ਹਾਂ:\n• 🧪 ਪ੍ਰਤੀ ਲੀਟਰ ਪਾਣੀ ਵਿੱਚ ਦਵਾਈ ਦੀ ਸਹੀ ਖੁਰਾਕ\n• 🌿 ਜੈਵਿਕ ਅਤੇ ਦੇਸੀ ਇਲਾਜ\n• ⏳ ਠੀਕ ਹੋਣ ਦਾ ਸਮਾਂ\n• 🌧️ ਮੌਸਮ ਅਨੁਸਾਰ ਛਿੜਕਾਅ ਸਾਵਧਾਨੀਆਂ\n\nਤੁਸੀਂ ਇਸ ਬਾਰੇ ਕੀ ਪੁੱਛਣਾ ਚਾਹੁੰਦੇ ਹੋ?"
            }
            lang.contains("gujarati") || lang.contains("ગુજરાતી") -> {
                "નમસ્તે ખેડૂત મિત્ર! 🙏 મેં તમારા **$cleanContext** નો રિપોર્ટ લોડ કર્યો છે.\n\nહું તમને મદદ કરી શકું છું:\n• 🧪 પ્રતિ લીટર પાણીમાં દવાનો સાચો ડોઝ\n• 🌿 ઓર્ગેનિક અને દેશી ઉપચાર\n• ⏳ પાક સુધારણાનો સમયગાળો\n• 🌧️ હવામાન મુજબ છંટકાવની સાવચેતી\n\nતમે આ પાક વિશે શું જાણવા માંગો છો?"
            }
            lang.contains("telugu") || lang.contains("తెలుగు") -> {
                "నమస్కారం రైతు సోదరులారా! 🙏 నేను మీ **$cleanContext** నివేదికను లోడ్ చేసాను.\n\nనేను మీకు సహాయం చేయగలను:\n• 🧪 లీటరు నీటికి మందు సరైన మోతాదు\n• 🌿 సేంద్రీయ మరియు సహజ నివారణలు\n• ⏳ పంట కోలుకునే సమయం\n• 🌧️ వాతావరణ ఆధారిత జాగ్రత్తలు\n\nఈ పంట గురించి మీరు ఏమి తెలుసుకోవాలనుకుంటున్నారు?"
            }
            lang.contains("tamil") || lang.contains("தமிழ்") -> {
                "வணக்கம் விவசாய தோழரே! 🙏 உங்கள் **$cleanContext** அறிக்கை ஏற்றப்பட்டது.\n\nநான் உங்களுக்கு உதவ முடியும்:\n• 🧪 சரியான மருந்து அளவு\n• 🌿 இயற்கை வைத்தியம்\n• ⏳ பயிர் மீட்கும் காலம்\n• 🌧️ தெளிக்கும் முன்னெச்சரிக்கைகள்\n\nநீங்கள் என்ன கேட்க விரும்புகிறீர்கள்?"
            }
            else -> {
                "Hello Farmer! I have loaded your diagnostic report for **$cleanContext**.\n\nI can assist you specifically with:\n• Exact fungicide / pesticide spray dosages per liter water\n• Non-toxic organic & bio-remedies\n• Pre-harvest interval (PHI) & recovery timeline\n• Weather-based spray precautions\n\nWhat would you like to know about this crop condition?"
            }
        }
    }

    private fun buildSoilCropGreeting(cropName: String, language: String): String {
        val lang = language.lowercase()
        return when {
            lang.contains("bengali") || lang.contains("বাংলা") -> {
                "নমস্কার কিষাণ ভাই! 🌱 আপনার মাটির ধরন অনুযায়ী **$cropName** চাষের সম্পূর্ণ গাইড চালু করা হয়েছে।\n\nআমি আপনাকে সাহায্য করতে পারি:\n• 🌱 জমি তৈরি ও বীজ বপনের সঠিক সময়\n• 🧪 NPK সার প্রয়োগের সময়সূচি (বেসাল ও টপ ড্রেসিং)\n• 💧 সেচ ব্যবস্থাপনা ও জৈব সার\n• 🛡️ রোগ-পোকা প্রতিরোধ ও ফলন বৃদ্ধির টিপস\n\n$cropName চাষ সম্পর্কে আপনি কী জানতে চান?"
            }
            lang.contains("hindi") || lang.contains("हिन्दी") -> {
                "नमस्ते किसान भाई! 🌱 आपकी मिट्टी के अनुसार **$cropName** की खेती की पूरी गाइड शुरू कर दी गई है।\n\nमैं आपकी सहायता कर सकता हूँ:\n• 🌱 खेत की तैयारी और बुवाई का सही समय\n• 🧪 NPK खाद का पूरा शेड्यूल (बेसल व टॉप ड्रेसिंग)\n• 💧 सिंचाई प्रबंधन और जैविक खाद\n• 🛡️ कीट-रोग बचाव और अधिक उपज के टिप्स\n\n$cropName की खेती के बारे में आप क्या जानना चाहते हैं?"
            }
            lang.contains("hinglish") -> {
                "Namaste Kisan Bhai! 🌱 Aapki mitti ke hisaab se **$cropName** ki poori farming guide shuru ho gayi hai.\n\nMain aapki madad kar sakta hoon:\n• 🌱 Khet ki taiyari aur buwai ka sahi samay\n• 🧪 NPK khad ka poora schedule (basal & top dressing)\n• 💧 Sinchai management aur organic khad\n• 🛡️ Rog-keet bachav aur zyada paidawar ke tips\n\n$cropName ki kheti ke bare me aap kya janna chahte hain?"
            }
            lang.contains("marathi") || lang.contains("मराठी") -> {
                "नमस्कार शेतकरी बंधू! 🌱 तुमच्या मातीनुसार **$cropName** शेतीचे संपूर्ण मार्गदर्शन सुरू केले आहे.\n\nमी तुम्हाला मदत करू शकतो:\n• 🌱 जमीन मशागत व पेरणीची योग्य वेळ\n• 🧪 NPK खतांचे वेळापत्रक\n• 💧 पाणी व्यवस्थापन आणि सेंद्रिय खते\n• 🛡️ कीड-रोग प्रतिबंध व अधिक उत्पादन टिप्स\n\n$cropName शेतीबद्दल तुम्हाला काय विचारायचे आहे?"
            }
            lang.contains("punjabi") || lang.contains("ਪੰਜਾਬੀ") -> {
                "ਸਤਿ ਸ੍ਰੀ ਅਕਾਲ ਕਿਸਾਨ ਵੀਰੋ! 🌱 ਤੁਹਾਡੀ ਮਿੱਟੀ ਅਨੁਸਾਰ **$cropName** ਦੀ ਖੇਤੀ ਗਾਈਡ ਸ਼ੁਰੂ ਹੋ ਗਈ ਹੈ।\n\nਮੈਂ ਤੁਹਾਡੀ ਮਦਦ ਕਰ ਸਕਦਾ ਹਾਂ:\n• 🌱 ਖੇਤ ਦੀ ਤਿਆਰੀ ਤੇ ਬਿਜਾਈ ਦਾ ਸਹੀ ਸਮਾਂ\n• 🧪 NPK ਖਾਦ ਦਾ ਪੂਰਾ ਸ਼ਡਿਊਲ\n• 💧 ਸਿੰਚਾਈ ਪ੍ਰਬੰਧਨ ਤੇ ਜੈਵਿਕ ਖਾਦ\n• 🛡️ ਬਿਮਾਰੀ ਤੋਂ ਬਚਾਅ ਤੇ ਵੱਧ ਝਾੜ ਦੇ ਟਿਪਸ\n\nਤੁਸੀਂ $cropName ਬਾਰੇ ਕੀ ਜਾਣਨਾ ਚਾਹੁੰਦੇ ਹੋ?"
            }
            lang.contains("gujarati") || lang.contains("ગુજરાતી") -> {
                "નમસ્તે ખેડૂત મિત્ર! 🌱 તમારી જમીન મુજબ **$cropName** ની સંપૂર્ણ ખેતી ગાઈડ શરૂ કરી છે.\n\nહું તમને મદદ કરી શકું છું:\n• 🌱 જમીનની તૈયારી અને વાવણીનો યોગ્ય સમય\n• 🧪 NPK ખાતરનું સંપૂર્ણ શેડ્યૂલ\n• 💧 પિયત વ્યવસ્થાપન અને ઓર્ગેનિક ખાતર\n• 🛡️ રોગ-જીવાત નિયંત્રણ અને વધુ ઉત્પાદન ટિપ્સ\n\nતમે $cropName વિશે શું જાણવા માંગો છો?"
            }
            lang.contains("telugu") || lang.contains("తెలుగు") -> {
                "నమస్కారం రైతు సోదరులారా! 🌱 మీ నేల ఆధారంగా **$cropName** సాగు పూర్తి గైడ్ ప్రారంభమైంది.\n\nనేను మీకు సహాయం చేయగలను:\n• 🌱 నేల తయారీ & విత్తే సరైన సమయం\n• 🧪 NPK ఎరువుల షెడ్యూల్\n• 💧 నీటి యాజమాన్యం & సేంద్రీయ ఎరువులు\n• 🛡️ తెగుళ్ల నివారణ & అధిక దిగుబడి చిట్కాలు\n\n$cropName సాగు గురించి మీరు ఏమి తెలుసుకోవాలనుకుంటున్నారు?"
            }
            lang.contains("tamil") || lang.contains("தமிழ்") -> {
                "வணக்கம் விவசாய தோழரே! 🌱 உங்கள் மண் வகைக்கு ஏற்ப **$cropName** சாகுபடி வழிகாட்டி தொடங்கப்பட்டுள்ளது.\n\nநான் உங்களுக்கு உதவ முடியும்:\n• 🌱 நிலத் தயாரிப்பு & விதைக்கும் நேரம்\n• 🧪 NPK உர அட்டவணை\n• 💧 நீர் மேலாண்மை & இயற்கை உரம்\n• 🛡️ பூச்சி-நோய் கட்டுப்பாடு & அதிக மகசூல் குறிப்புகள்\n\n$cropName சாகுபடி பற்றி நீங்கள் என்ன கேட்க விரும்புகிறீர்கள்?"
            }
            else -> {
                "Hello Farmer! I have started your dedicated **$cropName** farming guide based on your soil type.\n\nI can help you with:\n• Land preparation, seed rate & ideal sowing window\n• Complete NPK fertilizer schedule (basal & top dressing)\n• Irrigation management & organic soil enrichment\n• Pest/disease prevention & high-yield best practices\n\nWhat would you like to know about growing $cropName?"
            }
        }
    }

    private fun buildGeneralGreeting(language: String): String {
        val lang = language.lowercase()
        return when {
            lang.contains("bengali") || lang.contains("বাংলা") -> {
                "নমস্কার কিষাণ ভাই! 🌾 আমি আপনার ২৪x৭ ডিজিটাল কৃষি পরামর্শদাতা (ফসল উপদেষ্টা)।\n\nআমাকে জিজ্ঞাসা করুন:\n• 🌿 ফসলের রোগ নির্ণয় ও প্রতিকার\n• 🧪 এনপিকে সার গণনা ও মাটির স্বাস্থ্য\n• 🌾 মান্ডি দর ও ফসলের সঠিক সময়\n• 🏛️ পিএম-কিষাণ ও সরকারি কৃষি যোজনা\n\nআপনি মাইক 🎙️ ট্যাপ করে বাংলায় কথা বলেও প্রশ্ন করতে পারেন!"
            }
            lang.contains("hindi") || lang.contains("हिन्दी") -> {
                "नमस्ते किसान भाई! 🌾 मैं आपका 24x7 डिजिटल कृषि सलाहकार (फसल सलाहकार) हूँ।\n\nमुझसे पूछें:\n• 🌿 फसल रोग निदान और रोकथाम\n• 🧪 NPK खाद गणना और मिट्टी का स्वास्थ्य\n• 🌾 मंडी भाव और फसल कटाई का सही समय\n• 🏛️ पीएम-किसान और सरकारी कृषि योजनाएं\n\nआप माइक 🎙️ दबाकर अपनी भाषा में बोलकर भी सवाल पूछ सकते हैं!"
            }
            lang.contains("hinglish") -> {
                "Namaste Kisan Bhai! 🌾 Main aapka 24x7 Digital Agronomist (Fasal Salahkar) hoon.\n\nMujhse puchein:\n• 🌿 Fasal bimari ka ilaj aur roktham\n• 🧪 NPK khad calculator aur mitti ki jaanch\n• 🌾 Mandi bhav aur kheti ke tips\n• 🏛️ PM-Kisan aur sarkari yojanaen\n\nAap mic 🎙️ dabakar bolkar bhi sawal puch sakte hain!"
            }
            else -> {
                "Hello Farmer! I am your 24x7 Digital Agronomist (Fasal Drishti AI Advisor).\n\nAsk me anything about:\n• Crop disease diagnosis & prevention\n• NPK fertilizer calculation & soil health\n• Market rates & best harvest timings\n• PM-KISAN & government agriculture schemes\n\nYou can also tap the mic to ask queries in English or your regional language!"
            }
        }
    }

    fun retryFailedMessage(failedMessageId: String, query: String) {
        if (_uiState.value.isAiTyping) return
        val sessionId = _uiState.value.currentSessionId
        val filtered = _uiState.value.messages.filterNot { it.id == failedMessageId }
        _uiState.value = _uiState.value.copy(messages = filtered, isAiTyping = true)
        localChatManager.saveMessages(sessionId, filtered)

        executeAiAdvisory(query)
    }

    fun sendMessage(
        userText: String,
        imageUri: String? = null,
        base64Image: String? = null,
        imageUris: List<String> = emptyList(),
        base64Images: List<String> = emptyList()
    ) {
        if (_uiState.value.isAiTyping) return
        val sessionId = _uiState.value.currentSessionId
        val allUris = if (imageUris.isNotEmpty()) imageUris else if (!imageUri.isNullOrBlank()) listOf(imageUri) else emptyList()
        val allBase64 = if (base64Images.isNotEmpty()) base64Images else if (!base64Image.isNullOrBlank()) listOf(base64Image) else emptyList()

        val currentLang = _uiState.value.selectedLanguage.lowercase()
        val displayUserText = if (userText.isBlank() && allUris.isNotEmpty()) {
            when {
                currentLang.contains("bengali") || currentLang.contains("বাংলা") -> "🌾 অনুগ্রহ করে এই ফসলের পাতার ছবিটি পরীক্ষা করে রোগ, লক্ষণ ও স্প্রে ওষুধের সঠিক মাত্রা জানান।"
                currentLang.contains("hindi") || currentLang.contains("हिन्दी") -> "🌾 कृपया इस फसल/पत्ते की फोटो देखकर बीमारी का नाम, लक्षण और छिड़काव की सही दवा व मात्रा बताएं।"
                currentLang.contains("hinglish") -> "🌾 Kripya is fasal ki photo dekhkar bimari, lakshan aur spray dawai ki sahi matra batayein."
                currentLang.contains("marathi") || currentLang.contains("मराठी") -> "🌾 कृपया या पिकाच्या फोटोचे परीक्षण करून रोग, लक्षणे आणि फवारणी औषधांचे प्रमाण सांगा."
                else -> "🌾 Please analyze this crop photo and provide complete diagnosis, symptoms, and exact spray dosages."
            }
        } else userText

        val query = if (userText.isBlank() && allUris.isNotEmpty()) {
            if (allUris.size > 1) {
                "Please thoroughly analyze these ${allUris.size} attached crop photos. Identify the crop species, detect any disease/pest/deficiency, and provide a full 5-section agronomic report with exact chemical spray dosages (per L and per 15L tank) and organic remedies."
            } else {
                "Please thoroughly analyze this attached crop photo. Identify the crop, diagnose any disease or pest, and provide a complete 5-section agronomic advisory with exact chemical dosages per litre and per 15L tank, organic remedies, and recovery timeline."
            }
        } else userText

        if (query.isBlank() && allUris.isEmpty()) return

        val userMessage = ChatMessage(
            id = UUID.randomUUID().toString(),
            text = displayUserText,
            isUser = true,
            imageUri = allUris.firstOrNull(),
            imageUris = allUris
        )

        val updatedMessages = _uiState.value.messages + userMessage
        _uiState.value = _uiState.value.copy(messages = updatedMessages, isAiTyping = true)
        localChatManager.saveMessages(sessionId, updatedMessages)

        executeAiAdvisory(query, allBase64)
    }

    private fun executeAiAdvisory(query: String, base64Images: List<String> = emptyList()) {
        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            delay(500)
            val sessionId = _uiState.value.currentSessionId
            val primaryClass = _uiState.value.contextInfo ?: "General Crop Query"
            val currentLang = _uiState.value.selectedLanguage
            val recentHistory = _uiState.value.messages.dropLast(1).takeLast(6)
            val result = diseaseRepository.askAiAdvisory(
                primaryClass = primaryClass,
                confidence = 0.94f,
                query = query,
                language = currentLang,
                base64Image = base64Images.firstOrNull(),
                base64Images = base64Images,
                conversationHistory = recentHistory
            )

            result.onSuccess { aiReplyText ->
                val aiMessage = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    text = aiReplyText,
                    isUser = false
                )
                val finalList = _uiState.value.messages + aiMessage
                _uiState.value = _uiState.value.copy(
                    messages = finalList,
                    isAiTyping = false
                )
                localChatManager.saveMessages(sessionId, finalList)
            }.onFailure { err ->
                val isApiKeyErr = err is AiApiKeyException
                val errorText = if (isApiKeyErr) {
                    "Aapki Custom AI Key expire ya galat ho sakti hai. Kripya Settings ➔ AI Engine me jakar nayi key dalein ya Default Engine chunein."
                } else {
                    "Unable to connect to AI engines due to network or quota limit. Please try again shortly."
                }

                val aiErrorMessage = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    text = errorText,
                    isUser = false,
                    isError = true,
                    isApiKeyError = isApiKeyErr,
                    failedQuery = query
                )
                val finalList = _uiState.value.messages + aiErrorMessage
                _uiState.value = _uiState.value.copy(
                    messages = finalList,
                    isAiTyping = false
                )
                localChatManager.saveMessages(sessionId, finalList)
            }
        }
    }

    fun clearChat() {
        activeAiJob?.cancel()
        activeAiJob = null
        val sessionId = _uiState.value.currentSessionId
        val cleanContext = _uiState.value.contextInfo
        val currentLang = _uiState.value.selectedLanguage
        localChatManager.clearChat(sessionId)

        val freshGreeting = if (cleanContext != null) {
            ChatMessage(
                id = UUID.randomUUID().toString(),
                text = buildContextGreeting(cleanContext, currentLang),
                isUser = false
            )
        } else {
            ChatMessage(
                id = UUID.randomUUID().toString(),
                text = buildGeneralGreeting(currentLang),
                isUser = false
            )
        }
        val initialList = listOf(freshGreeting)
        _uiState.value = _uiState.value.copy(messages = initialList, isAiTyping = false)
        localChatManager.saveMessages(sessionId, initialList)
    }
}
