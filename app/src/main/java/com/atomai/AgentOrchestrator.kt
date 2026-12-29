package com.atomai

import java.util.Locale

/**
 * Shared task router for every conversation surface (regular chat and Atom Code).
 *
 * This is a planning layer, not an execution engine: it describes the work route and
 * constrains the model to tools that are actually connected in the current runtime.
 */
enum class AgentDomain(val title: String, val workflow: String) {
    GENERAL(
        "Общая задача",
        "Уточнить цель при необходимости, дать решение и проверить фактические ограничения."
    ),
    ANDROID(
        "Android и приложения",
        "Проверить структуру Android-проекта, зависимости, ресурсы, манифест и сборочную конфигурацию."
    ),
    SOFTWARE(
        "Разработка ПО",
        "Изучить затронутые файлы, спланировать минимальные изменения, проверить совместимость и тесты."
    ),
    CRMP(
        "CRMP / SA-MP / open.mp",
        "Проверить версию клиента и сервера, Pawn API, includes, плагины, БД и ограничения совместимости."
    ),
    GAME(
        "Разработка игр",
        "Определить движок и платформы, разделить игровой код, ресурсы, сетевую часть и сборку."
    ),
    THREE_D(
        "3D и процедурная графика",
        "Определить формат сцены и целевую платформу; выбрать геометрию, материалы, рендеринг и доступный локальный или встроенный инструмент экспорта."
    ),
    WORLD_ASSETS(
        "Карты и игровые ресурсы",
        "Сначала определить формат, версию и происхождение ресурсов; затем выбрать совместимый импортёр, редактор и упаковщик."
    ),
    SERVER(
        "Серверная инфраструктура",
        "Спроектировать сервер, API, базу данных, конфигурацию, безопасность, развёртывание и мониторинг."
    ),
    LAUNCHER(
        "Лаунчер и клиент",
        "Определить платформу, жизненный цикл установки, загрузку обновлений, проверку целостности и подпись."
    ),
    BUILD(
        "Сборка и компиляция",
        "Проверить toolchain, версии SDK и зависимости; запускать сборку только в доступной изолированной среде."
    ),
    TESTING(
        "Тестирование и диагностика",
        "Сформировать воспроизводимые проверки, изучить логи и отделить подтверждённые ошибки от предположений."
    ),
    SECURITY(
        "Безопасность",
        "Проверить границы доверия, секреты, разрешения, сетевые поверхности и безопасную обработку файлов."
    )
}

data class AgentTaskPlan(
    val primaryDomain: AgentDomain,
    val domains: List<AgentDomain>,
    val projectId: String?,
    val skillSearchQuery: String,
    val systemInstructions: String
)

object SimpleChatIntentPolicy {
    private val standalonePhrases = setOf(
        "привет", "здравствуй", "здравствуйте", "доброе утро", "добрый день",
        "добрый вечер", "хай", "hello", "hi", "hey", "good morning",
        "good afternoon", "good evening", "спасибо", "благодарю", "thanks",
        "thank you", "пока", "до свидания", "до встречи", "bye", "goodbye",
        "ок", "окей", "понятно", "ясно", "ладно", "хорошо", "да", "нет",
        "угу", "ага", "как дела", "что нового", "ты здесь", "ты тут"
    )

    /** Keep standalone social turns out of the project/skills/tool pipeline. */
    fun isSimpleChat(message: String, hasProject: Boolean, hasAttachments: Boolean): Boolean {
        if (hasProject || hasAttachments) return false
        val normalized = message.lowercase(Locale.ROOT)
            .replace(Regex("[\\p{Punct}\\s]+"), " ")
            .trim()
        return normalized in standalonePhrases
    }
}

object AgentOrchestrator {
    private val routes = listOf(
        AgentDomain.CRMP to listOf("crmp", "крмп", "criminal russia", "sa-mp", "samp", "pawn", ".pwn", ".inc", "open.mp", "openmp", "gamemode", "filterscript"),
        AgentDomain.THREE_D to listOf("3d", "cad", "three.js", "threejs", "моделирован", "меш", "mesh", "glb", "gltf", "obj", "stl", "step", "текстур", "шейдер", "shader", "геометр", "blender", "процедурн", "сцена 3d"),
        AgentDomain.WORLD_ASSETS to listOf("карта", "map editor", "интерьер", "объект", "модель", "текстур", "скин", "кэш", "кеш", "asset", "collision", "коллизи"),
        AgentDomain.LAUNCHER to listOf("лаунчер", "launcher", "клиент", "обновлени", "установщик"),
        AgentDomain.ANDROID to listOf("android", "андроид", "jetpack compose", "kotlin", "manifest", "gradle android"),
        AgentDomain.SERVER to listOf("сервер", "server", "backend", "база данных", "mysql", "postgres", "api", "linux", "деплой", "deploy"),
        AgentDomain.GAME to listOf("игр", "unity", "unreal", "godot", "game", "игров", "multiplayer", "мультиплеер", "движок"),
        AgentDomain.BUILD to listOf("собер", "компил", "build", "compile", "gradle", "apk", "aab", "release"),
        AgentDomain.TESTING to listOf("тест", "провер", "ошибк", "debug", "отлад", "диагност"),
        AgentDomain.SECURITY to listOf("безопас", "уязвим", "шифр", "авторизац", "секрет", "token", "permission"),
        AgentDomain.SOFTWARE to listOf("код", "программ", "рефактор", "функци", "class", "python", "java", "c++", "c#", "javascript", "typescript")
    )

    fun plan(task: String, projectId: String?, projectInstructions: String): AgentTaskPlan {
        val normalized = task.lowercase(Locale.ROOT)
        val matched = routes.filter { (_, terms) -> terms.any { term -> normalized.contains(term) } }
            .map { it.first }
            .distinct()
        val domains = matched.ifEmpty { listOf(AgentDomain.GENERAL) }
        val primary = domains.first()
        val projectState = if (projectId != null) {
            "An active shared project is attached (project id: $projectId). Reuse its existing files, decisions and constraints. Do not create a disconnected duplicate project unless explicitly requested."
        } else {
            "No project workspace is attached to this chat. Do not imply that project files are available; ask for or import the required files when needed."
        }
        val projectBrief = projectInstructions.take(6000).takeIf { it.isNotBlank() }
            ?.let { "\nProject-specific instructions:\n$it" }.orEmpty()
        val routeDetails = domains.joinToString("\n") { "- ${it.title}: ${it.workflow}" }
        val instructions = """
            SHARED AGENT ORCHESTRATION
            This router is shared by the regular chat and Atom Code. Treat both surfaces as one assistant and one workflow; never require the user to move to a separate specialist chat.
            Primary route: ${primary.title}.
            Additional routes:
            $routeDetails
            $projectState
            $projectBrief

            Execution contract:
            - Plan the task as one coordinated workflow and keep relevant decisions, file paths, dependencies and unresolved work consistent.
            - Use only tools and operations that are actually available in this runtime. Skills are reference instructions, not executable tools.
            - Never claim to have read, changed, created, compiled, tested, uploaded or deployed anything unless the corresponding operation actually succeeded.
            - If a required toolchain or format adapter is missing, explain the exact gap and produce the most useful safe intermediate result.
            - For source or asset changes, preserve originals, show a concise change summary/diff and request confirmation before destructive or externally visible actions.
            - Never execute untrusted project scripts or downloaded skill instructions directly. Use an isolated build worker for untrusted builds.
            - For proprietary or version-specific game formats, identify the exact client/version and format before editing; do not assume universal compatibility.
            - Separate code generation, asset production, compilation, signing, runtime testing and publishing into verifiable stages.
        """.trimIndent()

        return AgentTaskPlan(
            primaryDomain = primary,
            domains = domains,
            projectId = projectId,
            skillSearchQuery = buildString {
                append(task)
                append("\nSpecialist route: ")
                append(domains.joinToString(", ") { it.title })
            },
            systemInstructions = instructions
        )
    }
}


/**
 * Build tools are privileged side effects. A model may request them only when
 * the current user message contains a direct build-action command.
 */
object BuildActionIntentPolicy {
    private val buildTargets = listOf(
        "сборк", "компил", "apk", "aab", "gradle", "артефакт", "artifact", "build"
    )
    private val buildVerbs = listOf(
        "собери", "собрать", "соберите", "скомпилируй", "скомпилировать",
        "скомпилируйте", "компилируй", "компилировать", "запусти", "запустить",
        "запустите", "build", "compile", "assemble", "package"
    )
    private val otherActionVerbs = listOf(
        "проверь", "проверьте", "проверить", "скачай", "скачать", "загрузи",
        "загрузить", "получи", "получить", "выгрузи", "check", "download", "get"
    )

    private fun hasDirectCommand(text: String, verbs: List<String>): Boolean {
        val verbPattern = verbs.joinToString("|") { Regex.escape(it) }
        val command = Regex(
            """(?:^|[,;.!?]\s*|\b(?:и|затем|потом|and|then)\s+)(?:(?:пожалуйста|можешь|можете|please|can you|could you)\s+)?(?:$verbPattern)(?=\s|$|[,;.!?])"""
        )
        return command.containsMatchIn(text)
    }

    private fun hasBuildTarget(text: String): Boolean =
        buildTargets.any(text::contains)

    /**
     * A negated command must never grant a privileged build capability.
     * This check runs before positive-command matching so phrases such as
     * "не собирай APK" and "don't build the APK" remain non-action requests.
     */
    private fun hasExplicitBuildNegation(text: String): Boolean {
        val negatedAction = Regex(
            """(?:^|[\s,;.!?])(?:не|don't|dont|do not|never)\s+(?:(?:надо|нужно|стоит|please)\s+){0,2}(?:собер\w*|компил\w*|запуска\w*|запуст\w*|build\w*|compile\w*|assemble\w*|package\w*)"""
        )
        return negatedAction.containsMatchIn(text)
    }

    fun allowsBuildTools(userMessage: String): Boolean {
        val normalized = userMessage.lowercase(Locale.ROOT)
        return !hasExplicitBuildNegation(normalized) &&
            hasDirectCommand(normalized, buildVerbs + otherActionVerbs) &&
            hasBuildTarget(normalized)
    }

    fun allowsBuildDispatch(userMessage: String): Boolean {
        val normalized = userMessage.lowercase(Locale.ROOT)
        return !hasExplicitBuildNegation(normalized) &&
            hasDirectCommand(normalized, buildVerbs) && hasBuildTarget(normalized)
    }
}
