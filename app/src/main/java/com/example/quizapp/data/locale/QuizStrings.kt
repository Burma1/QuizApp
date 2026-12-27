package com.example.quizapp.data.locale

import com.example.quizapp.data.model.AppLanguage

object QuizStrings {
    fun yourProgressTitle(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Ваш прогресс"
        AppLanguage.EN -> "Your progress"
        AppLanguage.ES -> "Tu progreso"
    }

    fun library(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Библиотека"
        AppLanguage.EN -> "Library"
        AppLanguage.ES -> "Biblioteca"
    }

    fun homeTab(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Главная"
        AppLanguage.EN -> "Home"
        AppLanguage.ES -> "Inicio"
    }

    fun createModule(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Создать модуль"
        AppLanguage.EN -> "Create Module"
        AppLanguage.ES -> "Crear Módulo"
    }

    fun aiTutor(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Репетитор"
        AppLanguage.EN -> "AI Tutor"
        AppLanguage.ES -> "Tutor IA"
    }

    fun stillLearning(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Еще учу"
        AppLanguage.EN -> "Still learning"
        AppLanguage.ES -> "En proceso"
    }

    fun know(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Знаю"
        AppLanguage.EN -> "Know it"
        AppLanguage.ES -> "Ya lo sé"
    }

    fun nextQuestion(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Следующий вопрос"
        AppLanguage.EN -> "Next Question"
        AppLanguage.ES -> "Siguiente pregunta"
    }

    fun settingsTitle(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Настройки"
        AppLanguage.EN -> "Settings"
        AppLanguage.ES -> "Ajustes"
    }

    fun languageLabel(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Язык приложения"
        AppLanguage.EN -> "App Language"
        AppLanguage.ES -> "Idioma de la app"
    }

    fun aiProfilesTitle(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Профили ИИ"
        AppLanguage.EN -> "AI Profiles"
        AppLanguage.ES -> "Perfiles de IA"
    }

    fun addAiProfileButton(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Добавить профиль ИИ"
        AppLanguage.EN -> "Add AI Profile"
        AppLanguage.ES -> "Añadir perfil de IA"
    }

    fun profileNameLabel(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Название профиля"
        AppLanguage.EN -> "Profile Name"
        AppLanguage.ES -> "Nombre del perfil"
    }

    fun apiKeyLabel(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "API Ключ"
        AppLanguage.EN -> "API Key"
        AppLanguage.ES -> "Clave API"
    }

    fun chatCopy(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Копировать"
        AppLanguage.EN -> "Copy"
        AppLanguage.ES -> "Copiar"
    }

    fun chatRegenerate(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Сгенерировать новый ответ"
        AppLanguage.EN -> "Regenerate response"
        AppLanguage.ES -> "Generar nueva respuesta"
    }

    fun chatEdit(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Изменить"
        AppLanguage.EN -> "Edit"
        AppLanguage.ES -> "Editar"
    }

    fun chatCopied(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Скопировано"
        AppLanguage.EN -> "Copied"
        AppLanguage.ES -> "Copiado"
    }

    fun chatEditingMessage(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Редактирование сообщения"
        AppLanguage.EN -> "Editing message"
        AppLanguage.ES -> "Editando mensaje"
    }

    fun chatCancelEdit(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Отменить редактирование"
        AppLanguage.EN -> "Cancel editing"
        AppLanguage.ES -> "Cancelar edición"
    }

    fun chatHint(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Напишите сообщение, поздоровайтесь или задайте вопрос..."
        AppLanguage.EN -> "Type a message, say hello, or ask a question..."
        AppLanguage.ES -> "Escribe un mensaje, saluda o haz una pregunta..."
    }

    fun themeSystem(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Системная"
        AppLanguage.EN -> "System"
        AppLanguage.ES -> "Sistema"
    }

    fun themeLight(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Светлая"
        AppLanguage.EN -> "Light"
        AppLanguage.ES -> "Claro"
    }

    fun themeDark(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Тёмная"
        AppLanguage.EN -> "Dark"
        AppLanguage.ES -> "Oscuro"
    }

    fun get(lang: AppLanguage): StringResources = when (lang) {
        AppLanguage.RU -> StringResources()
        AppLanguage.EN -> StringResources(
            appName = "QuizApp",
            searchHint = "Search modules and terms...",
            searchBack = "Back",
            searchClear = "Clear",
            searchPromptTitle = "Find a module or a term",
            searchPromptHint = "Search by a module's title, category or description, or by a word on a card",
            searchModulesSection = "Modules",
            searchCardsSection = "Cards",
            searchNothingFound = "Nothing found",
            searchNothingFoundHint = "Check the spelling or try a different word",
            sortTitle = "Sort",
            sortNameAsc = "Alphabet: first letter to last",
            sortNameDesc = "Alphabet: last letter to first",
            sortCreatedOldest = "Created: oldest first",
            sortCreatedNewest = "Created: newest first",
            sortModifiedOldest = "Modified: oldest first",
            sortModifiedNewest = "Modified: newest first",
            createdOn = "Created",
            modifiedOn = "Modified",
            jumpBackIn = "Continue studying",
            questionsCompleted = "completed",
            continueBtn = "Continue",
            recentsTitle = "Recent",
            nextUpTitle = "Recommended modules",
            needsReviewTitle = "Needs review",
            homeTab = "Home",
            createModule = "Create",
            libraryTab = "Library",
            flashcardsMode = "Flashcards",
            learnMode = "Learn",
            testMode = "Test",
            aiTutor = "AI Tutor",
            magicNotes = "Magic Notes",
            scanFromPhoto = "From Photo (AI)",
            importExportCards = "Import / Export",
            cardsCount = "terms",
            authorPrefix = "Author",
            stillLearning = "Still learning",
            knowCard = "Know",
            tapToFlip = "Tap card to flip",
            termLabel = "TERM",
            definitionLabel = "DEFINITION",
            shuffleCards = "Shuffle",
            orderSequential = "Order: sequential",
            learnModeMixed = "Mixed",
            learnModeWritten = "Written",
            learnModeDictation = "Dictation",
            dictationReplay = "Replay",
            dictationLanguage = "Voice language",
            dictationNoVoice = "No voice available, so the text is shown.",
            dictationImageOnly = "A picture cannot be read aloud, so it is shown.",
            studyMenu = "Study options",
            directionTermToDefinition = "Term → definition",
            directionDefinitionToTerm = "Definition → term",
            directionBoth = "Both ways",
            restartConfirmTitle = "Start over?",
            restartConfirmText = "Your place in this session will be reset.",
            cancelLabel = "Cancel",
            chooseCorrectDefinition = "Choose the correct definition",
            typeDefinitionHint = "Type the definition...",
            writeTermPrompt = "Type the term (reinforcing words from the block):",
            writeDefinitionPrompt = "Type the definition:",
            orderShuffled = "Order: shuffled",
            autoPlay = "Auto-play",
            chooseCorrectAnswer = "Choose the correct term",
            typeAnswerHint = "Type the term...",
            checkAnswer = "Check",
            dontKnow = "Don't know",
            correctFeedback = "Correct!",
            incorrectFeedback = "Needs review",
            correctAnswerIs = "Correct answer",
            nextQuestion = "Continue",
            testResultsTitle = "Test Results",
            submitTest = "Submit Test",
            scoreLabel = "Score",
            trueOrFalse = "True or False",
            trueLabel = "True",
            falseLabel = "False",
            magicNotesSubtitle = "Turn lecture notes into flashcards",
            simplifyBtn = "Simplify",
            saveAsModule = "Save as module",
            aiChatTitle = "QuizApp AI Tutor",
            aiChatPlaceholder = "Ask a question or request flashcards...",
            sendBtn = "Send",
            settingsTitle = "Settings",
            languageLabel = "Interface Language",
            themeModeLabel = "Appearance (MD3)",
            themeSystem = "System",
            themeLight = "Light",
            themeDark = "Dark",
            colorThemeLabel = "Material 3 Color Palette",
            colorThemeSubtitle = "Follows system dynamic colors by default",
            appColorTitle = "App color",
            appColorDefault = "Green (default)",
            appColorPreview = "Preview",
            appColorApply = "Apply",
            appColorReset = "Reset",
            appColorCancel = "Cancel",
            colorSystem = "Dynamic (System)",
            colorIndigo = "Indigo",
            colorOcean = "Ocean",
            colorEmerald = "Emerald",
            colorViolet = "Violet",
            colorRose = "Rose",
            yourProgressTitle = "Your progress",
            yourProgressDesc = "Progress is based on your last two study sessions for each term across all modes.",
            notStudiedLabel = "Not studied",
            learningLabel = "Learning",
            masteredLabel = "Mastered",
            needsReviewLabel = "Needs review",
            studyUnlearnedBtn = "Review unlearned",
            classicCardsTitle = "Cards without blocks",
            classicCardsSubtitle = "All cards in a row, Anki schedule unchanged",
            showTutorTitle = "Show “Tutor” on the home screen",
            showTutorSubtitle = "The AI tutor card",
            appearanceTitle = "Appearance",
            appearanceSubtitle = "Colour and background",
            amoledTitle = "AMOLED black",
            amoledSubtitle = "Fully black app background",
            previewAddTerm = "Add a term to the module",
            study = EnStudyStrings,
            extraPromptLabel = "Addition to the prompt (optional)",
            extraPromptHint = "For example: reply briefly, give examples.",
            aiNewService = "New service",
            aiProvider = "Provider",
            aiCustomProvider = "Custom",
            aiApiType = "API type",
            serverAddress = "Custom server address",
            serverAddressHint = "Optional. Include the API version.",
            serverInsecure = "Not encrypted: the key and chats can be intercepted.",
            serverKeyNotice = "The key of this profile will be sent to this address.",
            serverReset = "Reset",
            importIntoExisting = "Import into an existing module",
            importIntoTitle = "Import into…",
            importSearch = "Search modules",
            importNoModules = "No modules found",
            importCards = "Cards",
            importAction = "Import",
            importAdded = "Added",
            importDuplicates = "Duplicates skipped",
            importPhotos = "Photos added to existing cards",
            unansweredLabel = "Unanswered",
            allTermsTab = "All",
            originalOrder = "Original",
            byStatusOrder = "By status",
            aiProfilesTitle = "AI Profiles",
            addProfileBtn = "Add Profile",
            editProfileTitle = "Edit Profile",
            newProfileTitle = "New AI Profile",
            profileNameLabel = "Profile Name",
            providerLabel = "AI Provider",
            apiKeyLabel = "API Key",
            modelIdLabel = "Model",
            fetchModelsBtn = "Load Models",
            createModuleTitle = "New Study Module",
            generateWithAi = "Generate with AI",
            photoScannerSubtitle = "Take a photo of notes or textbook",
            importFromTextHint = "JSON or CSV / Tab-separated",
            exportModuleBtn = "Export",
            termsInModule = "Terms",
            greatJob = "Great job!",
            restartBtn = "Restart",
            reviewCardsWord = "Cards",
            reviewModulesWord = "Modules",
            reviewStartAll = "Review now",
            reviewEmptyTitle = "All caught up",
            reviewEmptySubtitle = "No cards are due for review right now.",
            reviewNextDue = "Next review in",
            reviewSessionTitle = "Review",
            reviewHowEasy = "How well did you remember?",
            gradeAgainLabel = "Again",
            gradeHardLabel = "Hard",
            gradeGoodLabel = "Good",
            gradeEasyLabel = "Easy",
            categoryNewLabel = "New",
            categoryLearningLabel = "Learning",
            categoryDueLabel = "Due",
            categoryWaitingLabel = "Scheduled",
            reviewModuleBtn = "Review due cards",
            reviewModuleHint = "Cards whose review time has come",
            practiceUnlearnedBtn = "Practice unlearned",
            practiceUnlearnedHint = "All cards not mastered yet — any time, off schedule"
        )
        AppLanguage.ES -> StringResources(
            appName = "QuizApp",
            searchHint = "Buscar módulos y términos...",
            searchBack = "Atrás",
            searchClear = "Borrar",
            searchPromptTitle = "Busca un módulo o un término",
            searchPromptHint = "Busca por título, categoría o descripción del módulo, o por una palabra de una tarjeta",
            searchModulesSection = "Módulos",
            searchCardsSection = "Tarjetas",
            searchNothingFound = "No se encontró nada",
            searchNothingFoundHint = "Revisa la ortografía o prueba otra palabra",
            sortTitle = "Ordenar",
            sortNameAsc = "Alfabeto: de la primera a la última letra",
            sortNameDesc = "Alfabeto: de la última a la primera letra",
            sortCreatedOldest = "Creación: más antiguos primero",
            sortCreatedNewest = "Creación: más recientes primero",
            sortModifiedOldest = "Modificación: más antiguos primero",
            sortModifiedNewest = "Modificación: más recientes primero",
            createdOn = "Creado",
            modifiedOn = "Modificado",
            jumpBackIn = "Continuar estudiando",
            questionsCompleted = "completado",
            continueBtn = "Continuar",
            recentsTitle = "Recientes",
            nextUpTitle = "Módulos recomendados",
            needsReviewTitle = "Necesitan repaso",
            homeTab = "Inicio",
            createModule = "Crear",
            libraryTab = "Biblioteca",
            flashcardsMode = "Tarjetas",
            learnMode = "Aprender",
            testMode = "Prueba",
            aiTutor = "Tutor IA",
            magicNotes = "Apuntes Mágicos",
            scanFromPhoto = "Desde Foto (IA)",
            importExportCards = "Importar / Exportar",
            cardsCount = "términos",
            authorPrefix = "Autor",
            stillLearning = "Aprendiendo",
            knowCard = "Lo sé",
            tapToFlip = "Toca para voltear",
            termLabel = "TÉRMINО",
            definitionLabel = "DEFINICIÓN",
            shuffleCards = "Mezclar",
            orderSequential = "Orden: secuencial",
            learnModeMixed = "Mixto",
            learnModeWritten = "Escrito",
            learnModeDictation = "Dictado",
            dictationReplay = "Repetir",
            dictationLanguage = "Idioma de voz",
            dictationNoVoice = "No hay voz disponible, así que se muestra el texto.",
            dictationImageOnly = "Una imagen no se puede leer, así que se muestra.",
            studyMenu = "Opciones de estudio",
            directionTermToDefinition = "Término → definición",
            directionDefinitionToTerm = "Definición → término",
            directionBoth = "En ambos sentidos",
            restartConfirmTitle = "¿Empezar de nuevo?",
            restartConfirmText = "Se perderá tu posición en esta sesión.",
            cancelLabel = "Cancelar",
            chooseCorrectDefinition = "Elige la definición correcta",
            typeDefinitionHint = "Escribe la definición...",
            writeTermPrompt = "Escribe el término (repaso de las palabras del bloque):",
            writeDefinitionPrompt = "Escribe la definición:",
            orderShuffled = "Orden: aleatorio",
            autoPlay = "Auto-reproducir",
            chooseCorrectAnswer = "Elige el término correcto",
            typeAnswerHint = "Escribe la respuesta...",
            checkAnswer = "Comprobar",
            dontKnow = "No lo sé",
            correctFeedback = "¡Correcto!",
            incorrectFeedback = "Para repasar",
            correctAnswerIs = "Respuesta correcta",
            nextQuestion = "Continuar",
            testResultsTitle = "Resultados",
            submitTest = "Finalizar prueba",
            scoreLabel = "Puntuación",
            trueOrFalse = "Verdadero o Falso",
            trueLabel = "Verdadero",
            falseLabel = "Falso",
            magicNotesSubtitle = "Convierte apuntes en tarjetas",
            simplifyBtn = "Simplificar",
            saveAsModule = "Guardar como módulo",
            aiChatTitle = "Tutor IA QuizApp",
            aiChatPlaceholder = "Haz una pregunta...",
            sendBtn = "Enviar",
            settingsTitle = "Ajustes",
            languageLabel = "Idioma",
            themeModeLabel = "Tema (MD3)",
            themeSystem = "Sistema",
            themeLight = "Claro",
            themeDark = "Oscuro",
            colorThemeLabel = "Paleta de colores Material 3",
            colorThemeSubtitle = "Por defecto sigue los colores del sistema",
            appColorTitle = "Color de la app",
            appColorDefault = "Verde (predeterminado)",
            appColorPreview = "Vista previa",
            appColorApply = "Aplicar",
            appColorReset = "Restablecer",
            appColorCancel = "Cancelar",
            colorSystem = "Dinámico (Sistema)",
            colorIndigo = "Índigo",
            colorOcean = "Océano",
            colorEmerald = "Esmeralda",
            colorViolet = "Violeta",
            colorRose = "Rosa",
            yourProgressTitle = "Tu progreso",
            yourProgressDesc = "El progreso se basa en las dos últimas sesiones de estudio de cada término.",
            notStudiedLabel = "No estudiado",
            learningLabel = "Aprendiendo",
            masteredLabel = "Dominado",
            needsReviewLabel = "Repasar",
            studyUnlearnedBtn = "Repasar no aprendidos",
            classicCardsTitle = "Tarjetas sin bloques",
            classicCardsSubtitle = "Todas seguidas, sin cambiar el calendario Anki",
            showTutorTitle = "Mostrar «Tutor» en inicio",
            showTutorSubtitle = "La tarjeta del tutor de IA",
            appearanceTitle = "Apariencia",
            appearanceSubtitle = "Color y fondo",
            amoledTitle = "Negro AMOLED",
            amoledSubtitle = "Fondo de la app totalmente negro",
            previewAddTerm = "Añadir término al módulo",
            study = EsStudyStrings,
            extraPromptLabel = "Añadido al prompt (opcional)",
            extraPromptHint = "Por ejemplo: responde breve y con ejemplos.",
            aiNewService = "Nuevo servicio",
            aiProvider = "Proveedor",
            aiCustomProvider = "Propio",
            aiApiType = "Tipo de API",
            serverAddress = "Dirección de servidor propia",
            serverAddressHint = "Opcional. Incluye la versión de la API.",
            serverInsecure = "Sin cifrado: la clave y los chats pueden interceptarse.",
            serverKeyNotice = "La clave de este perfil se enviará a esta dirección.",
            serverReset = "Borrar",
            importIntoExisting = "Importar a un módulo existente",
            importIntoTitle = "Importar a…",
            importSearch = "Buscar módulos",
            importNoModules = "No se encontraron módulos",
            importCards = "Tarjetas",
            importAction = "Importar",
            importAdded = "Añadidas",
            importDuplicates = "Duplicados omitidos",
            importPhotos = "Fotos añadidas a las existentes",
            unansweredLabel = "Sin respuesta",
            allTermsTab = "Todos",
            originalOrder = "Original",
            byStatusOrder = "Por estado",
            aiProfilesTitle = "Perfiles de IA",
            addProfileBtn = "Añadir perfil",
            editProfileTitle = "Editar perfil",
            newProfileTitle = "Nuevo perfil IA",
            profileNameLabel = "Nombre",
            providerLabel = "Proveedor IA",
            apiKeyLabel = "Clave API",
            modelIdLabel = "Modelo",
            fetchModelsBtn = "Cargar modelos",
            createModuleTitle = "Nuevo Módulo",
            generateWithAi = "Generar con IA",
            photoScannerSubtitle = "Sube una foto de tus apuntes",
            importFromTextHint = "JSON o CSV",
            exportModuleBtn = "Exportar",
            termsInModule = "Términos",
            greatJob = "¡Excelente trabajo!",
            restartBtn = "Reiniciar",
            reviewCardsWord = "Tarjetas",
            reviewModulesWord = "Módulos",
            reviewStartAll = "Repasar ahora",
            reviewEmptyTitle = "Todo al día",
            reviewEmptySubtitle = "No hay tarjetas pendientes de repaso.",
            reviewNextDue = "Próximo repaso en",
            reviewSessionTitle = "Repaso",
            reviewHowEasy = "¿Qué tan bien lo recordaste?",
            gradeAgainLabel = "Otra vez",
            gradeHardLabel = "Difícil",
            gradeGoodLabel = "Bien",
            gradeEasyLabel = "Fácil",
            categoryNewLabel = "Nuevas",
            categoryLearningLabel = "Aprendiendo",
            categoryDueLabel = "Pendientes",
            categoryWaitingLabel = "Programadas",
            reviewModuleBtn = "Repasar pendientes",
            reviewModuleHint = "Tarjetas cuyo repaso ya toca",
            practiceUnlearnedBtn = "Practicar no aprendidas",
            practiceUnlearnedHint = "Todas las tarjetas aún no dominadas — cuando quieras, fuera del plan"
        )
    }

    fun tutorThinking(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Репетитор думает…"
        AppLanguage.EN -> "Tutor is thinking…"
        AppLanguage.ES -> "El tutor está pensando…"
    }

    fun tutorThinkingAttempt(lang: AppLanguage, attempt: Int) = when (lang) {
        AppLanguage.RU -> "Репетитор думает (попытка $attempt)"
        AppLanguage.EN -> "Tutor is thinking (attempt $attempt)"
        AppLanguage.ES -> "El tutor está pensando (intento $attempt)"
    }

    fun tutorWorking(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Работаю…"
        AppLanguage.EN -> "Working…"
        AppLanguage.ES -> "Trabajando…"
    }

    fun anotherModel(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Другая модель"
        AppLanguage.EN -> "Another model"
        AppLanguage.ES -> "Otro modelo"
    }

    fun modelIdLabel(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "ID модели"
        AppLanguage.EN -> "Model ID"
        AppLanguage.ES -> "ID del modelo"
    }

    fun modelIdSupporting(lang: AppLanguage) = when (lang) {
        AppLanguage.RU -> "Впишите точный ID модели из документации провайдера"
        AppLanguage.EN -> "Enter the exact model ID from the provider's documentation"
        AppLanguage.ES -> "Escribe el ID exacto del modelo de la documentación del proveedor"
    }

    fun selectModelAction(lang: AppLanguage, count: Int) = when (lang) {
        AppLanguage.RU -> "Выбрать ($count) ▼"
        AppLanguage.EN -> "Select ($count) ▼"
        AppLanguage.ES -> "Elegir ($count) ▼"
    }
}

data class StringResources(
    val appName: String = "QuizApp",
    val searchHint: String = "Поиск модулей, тем, терминов...",
    val searchBack: String = "Назад",
    val searchClear: String = "Очистить",
    val searchPromptTitle: String = "Найдите модуль или термин",
    val searchPromptHint: String = "Ищите по названию, категории и описанию модуля или по слову на карточке",
    val searchModulesSection: String = "Модули",
    val searchCardsSection: String = "Карточки",
    val searchNothingFound: String = "Ничего не найдено",
    val searchNothingFoundHint: String = "Проверьте написание или попробуйте другое слово",
    val sortTitle: String = "Сортировка",
    val sortNameAsc: String = "Алфавит: от первой буквы к последней",
    val sortNameDesc: String = "Алфавит: от последней буквы к первой",
    val sortCreatedOldest: String = "Создание: сначала старые",
    val sortCreatedNewest: String = "Создание: сначала новые",
    val sortModifiedOldest: String = "Изменение: сначала старые",
    val sortModifiedNewest: String = "Изменение: сначала новые",
    val createdOn: String = "Создан",
    val modifiedOn: String = "Изменён",
    val jumpBackIn: String = "Продолжить учебу",
    val questionsCompleted: String = "пройдено",
    val continueBtn: String = "Продолжить",
    val recentsTitle: String = "Недавние",
    val nextUpTitle: String = "Рекомендуемые модули",
    val needsReviewTitle: String = "Требуют повторения",
    val homeTab: String = "Главная",
    val createModule: String = "Создать",
    val libraryTab: String = "Библиотека",
    val flashcardsMode: String = "Карточки",
    val learnMode: String = "Заучивание",
    val testMode: String = "Тест",
    val aiTutor: String = "Репетитор",
    val magicNotes: String = "Конспект с ИИ",
    val scanFromPhoto: String = "Из фото (ИИ)",
    val importExportCards: String = "Импорт / Экспорт",
    val cardsCount: String = "терминов",
    val authorPrefix: String = "Автор",
    val stillLearning: String = "Еще учу",
    val knowCard: String = "Знаю",
    val tapToFlip: String = "Нажмите на карточку, чтобы перевернуть",
    val termLabel: String = "ТЕРМИН",
    val definitionLabel: String = "ОПРЕДЕЛЕНИЕ",
    val shuffleCards: String = "Перемешать",
    val orderSequential: String = "Порядок: по порядку",
    val learnModeMixed: String = "Обычный",
    val learnModeWritten: String = "Письменно",
    val learnModeDictation: String = "Диктант",
    val dictationReplay: String = "Повторить",
    val dictationLanguage: String = "Язык озвучки",
    val dictationNoVoice: String = "Нет голоса для озвучки, поэтому текст показан.",
    val dictationImageOnly: String = "Картинку нельзя озвучить, поэтому она показана.",
    val studyMenu: String = "Настройки режима",
    val directionTermToDefinition: String = "Термин → определение",
    val directionDefinitionToTerm: String = "Определение → термин",
    val directionBoth: String = "В обе стороны",
    val restartConfirmTitle: String = "Начать заново?",
    val restartConfirmText: String = "Текущее место в сессии будет сброшено.",
    val cancelLabel: String = "Отмена",
    val chooseCorrectDefinition: String = "Выберите правильное определение",
    val typeDefinitionHint: String = "Введите определение...",
    val writeTermPrompt: String = "Введите термин на клавиатуре (закрепление слов из блока):",
    val writeDefinitionPrompt: String = "Введите определение на клавиатуре:",
    val orderShuffled: String = "Порядок: вперемешку",
    val autoPlay: String = "Автовоспроизведение",
    val chooseCorrectAnswer: String = "Выберите правильный термин",
    val typeAnswerHint: String = "Введите термин...",
    val checkAnswer: String = "Проверить",
    val dontKnow: String = "Не знаю",
    val correctFeedback: String = "Верно! Отличная работа",
    val incorrectFeedback: String = "Нужно повторить",
    val correctAnswerIs: String = "Правильный ответ",
    val nextQuestion: String = "Продолжить",
    val testResultsTitle: String = "Результаты теста",
    val submitTest: String = "Завершить и проверить тест",
    val scoreLabel: String = "Ваш результат",
    val trueOrFalse: String = "Верно или Неверно",
    val trueLabel: String = "Верно",
    val falseLabel: String = "Неверно",
    val magicNotesSubtitle: String = "Создайте конспект и карточки из текста",
    val simplifyBtn: String = "Упростить текст",
    val saveAsModule: String = "Сохранить как модуль",
    val aiChatTitle: String = "ИИ-Репетитор QuizApp",
    val aiChatPlaceholder: String = "Спросите репетитора или попросите создать карточки...",
    val sendBtn: String = "Отправить",
    val settingsTitle: String = "Настройки",
    val languageLabel: String = "Язык интерфейса",
    val themeModeLabel: String = "Тема оформления (Material 3)",
    val themeSystem: String = "Системная",
    val themeLight: String = "Светлая",
    val themeDark: String = "Темная",
    val colorThemeLabel: String = "Цветовая палитра Material 3",
    val colorThemeSubtitle: String = "По умолчанию следует за системными цветами",
    val appColorTitle: String = "Цвет приложения",
    val appColorDefault: String = "Зелёный (по умолчанию)",
    val appColorPreview: String = "Предпросмотр",
    val appColorApply: String = "Применить",
    val appColorReset: String = "Сбросить",
    val appColorCancel: String = "Отмена",
    val colorSystem: String = "Динамическая (Система)",
    val colorIndigo: String = "Индиго",
    val colorOcean: String = "Океан",
    val colorEmerald: String = "Изумруд",
    val colorViolet: String = "Фиолетовый",
    val colorRose: String = "Розовый",
    val yourProgressTitle: String = "Ваш прогресс",
    val yourProgressDesc: String = "Прогресс формируется на основе двух последних сеансов изучения каждого термина во всех режимах.",
    val notStudiedLabel: String = "Не изучено",
    val learningLabel: String = "Изучено",
    val masteredLabel: String = "Усвоено",
    val needsReviewLabel: String = "Повторить",
    val studyUnlearnedBtn: String = "Повторить неусвоенные",
    val classicCardsTitle: String = "Карточки без блоков",
    val classicCardsSubtitle: String = "Все подряд, расписание Anki не меняется",
    val showTutorTitle: String = "Показывать «Репетитор» на главной",
    val showTutorSubtitle: String = "Карточка ИИ-репетитора",
    val appearanceTitle: String = "Оформление",
    val appearanceSubtitle: String = "Цвет и фон",
    val amoledTitle: String = "Чёрный фон AMOLED",
    val amoledSubtitle: String = "Полностью чёрный фон приложения",
    val previewAddTerm: String = "Добавить термин в модуль",
    val study: StudyStrings = RuStudyStrings,
    val extraPromptLabel: String = "Дополнение к промпту (необязательно)",
    val extraPromptHint: String = "Например: отвечай кратко и приводи примеры.",
    val aiNewService: String = "Новый сервис",
    val aiProvider: String = "Провайдер",
    val aiCustomProvider: String = "Свой",
    val aiApiType: String = "Тип API",
    val serverAddress: String = "Свой адрес сервера",
    val serverAddressHint: String = "Необязательно. Адрес вместе с версией API.",
    val serverInsecure: String = "Без шифрования: ключ и переписку можно перехватить в сети.",
    val serverKeyNotice: String = "Ключ этого профиля будет отправляться на этот адрес.",
    val serverReset: String = "Сброс",
    val importIntoExisting: String = "Импортировать в существующий модуль",
    val importIntoTitle: String = "Импортировать в…",
    val importSearch: String = "Поиск модулей",
    val importNoModules: String = "Модули не найдены",
    val importCards: String = "Карточек",
    val importAction: String = "Импортировать",
    val importAdded: String = "Добавлено",
    val importDuplicates: String = "Пропущено повторов",
    val importPhotos: String = "Добавлено фото к имеющимся",
    val unansweredLabel: String = "Без ответа",
    val allTermsTab: String = "Все",
    val originalOrder: String = "Оригинал",
    val byStatusOrder: String = "По статусу",
    val aiProfilesTitle: String = "Профили ИИ",
    val addProfileBtn: String = "Добавить профиль",
    val editProfileTitle: String = "Редактировать профиль",
    val newProfileTitle: String = "Новый профиль ИИ",
    val profileNameLabel: String = "Название профиля",
    val providerLabel: String = "Провайдер ИИ",
    val apiKeyLabel: String = "API-ключ",
    val modelIdLabel: String = "Модель",
    val fetchModelsBtn: String = "Загрузить модели",
    val createModuleTitle: String = "Новый учебный модуль",
    val generateWithAi: String = "Сгенерировать с ИИ",
    val photoScannerSubtitle: String = "Сфотографируйте страницу учебника или конспект",
    val importFromTextHint: String = "JSON или CSV / Текст с разделителями",
    val exportModuleBtn: String = "Экспортировать",
    val termsInModule: String = "Термины",
    val greatJob: String = "Отличная работа!",
    val restartBtn: String = "Пройти заново",
    val reviewCardsWord: String = "Карточек",
    val reviewModulesWord: String = "Модулей",
    val reviewStartAll: String = "Повторить сейчас",
    val reviewEmptyTitle: String = "Всё повторено",
    val reviewEmptySubtitle: String = "Карточек, срок повторения которых наступил, нет.",
    val reviewNextDue: String = "Ближайшее повторение через",
    val reviewSessionTitle: String = "Повторение",
    val reviewHowEasy: String = "Как легко вы вспомнили?",
    val gradeAgainLabel: String = "Снова",
    val gradeHardLabel: String = "Трудно",
    val gradeGoodLabel: String = "Хорошо",
    val gradeEasyLabel: String = "Легко",
    val categoryNewLabel: String = "Новые",
    val categoryLearningLabel: String = "Изучаются",
    val categoryDueLabel: String = "К повторению",
    val categoryWaitingLabel: String = "Ждут срока",
    val reviewModuleBtn: String = "Повторить по расписанию",
    val reviewModuleHint: String = "Пришёл срок — карточки, которые пора повторить",
    val practiceUnlearnedBtn: String = "Учить неусвоенные",
    val practiceUnlearnedHint: String = "Все ещё не закреплённые карточки — в любое время, вне расписания"
)

val LocalStrings = androidx.compose.runtime.staticCompositionLocalOf { StringResources() }
