package com.atomai

/** Pure, non-executing detection of common project build systems. */
data class ProjectBuildProfile(
    val type: String,
    val title: String,
    val detectedFiles: List<String>,
    val commandExample: String,
    val note: String
)

object ProjectBuildInspector {
    fun inspect(paths: Collection<String>): List<ProjectBuildProfile> {
        val normalized = paths.map { it.replace('\\', '/').trimStart('.', '/') }
        val lower = normalized.map { it.lowercase() }
        fun matching(predicate: (String) -> Boolean) = normalized.filterIndexed { index, _ -> predicate(lower[index]) }
        val profiles = mutableListOf<ProjectBuildProfile>()

        val pawnSources = matching { it.endsWith(".pwn") || it.endsWith(".pawn") }
        if (pawnSources.isNotEmpty()) {
            val pawnSupport = matching {
                it.endsWith(".inc") || it.endsWith("server.cfg") ||
                    it.endsWith("server.json") || it.contains("plugins/") ||
                    it.startsWith("pawno/") || it.startsWith("scriptfiles/") ||
                    it.startsWith("filterscripts/") || it.startsWith("gamemodes/")
            }
            val sampProject = pawnSources.any {
                it.substringBeforeLast('/', "").equals("gamemodes", ignoreCase = true)
            } || pawnSupport.any { it.substringAfterLast('/').equals("server.cfg", ignoreCase = true) }
            profiles += ProjectBuildProfile(
                if (sampProject) "samp" else "pawn",
                if (sampProject) "SA-MP / CRMP / open.mp server" else "Pawn compiler",
                (pawnSources + pawnSupport).distinct().take(20),
                if (sampProject) "Atom cloud profile: samp (Pawn compile + open.mp Linux server package)"
                else "pawncc <file.pwn> -i<include-dir> -o<output.amx>",
                if (sampProject)
                    "Обнаружен серверный Pawn-проект. Облачная сборка может скомпилировать скрипты и упаковать Linux-сервер open.mp. Это не VPS и не запуск сервера; runtime-проверка не выполняется. Совместимость CRMP зависит от include, плагинов и используемых native-функций."
                else
                    "Обнаружены Pawn-исходники и связанные include/config-файлы. Atom может вернуть .amx и логи через облачный workflow. Это компиляция, не runtime-тест."
            )
        }

        val godot = matching { it == "project.godot" }
        if (godot.isNotEmpty()) profiles += ProjectBuildProfile(
            "godot", "Godot 2D / 3D game",
            godot.take(20),
            "godot --headless --editor --path . --import && godot --headless --path . --export-release \"Linux/X11\" build/game.x86_64",
            "Обнаружен Godot-проект. Atom может создавать и редактировать GDScript, сцены и ресурсы; облачный экспорт Linux/X11 требует настроенного export_presets.cfg. Выбор 2D или 3D определяется структурой сцен и настройками проекта."
        )

        val unity = matching { it == "projectsettings/projectversion.txt" }
        if (unity.isNotEmpty()) profiles += ProjectBuildProfile(
            "unity", "Unity project", unity.take(20),
            "Unity Editor batch mode build (requires an installed Unity Editor and matching modules)",
            "Для полноценной сборки нужна совместимая версия Unity Editor и установленные платформенные модули; обычного Gradle runner недостаточно."
        )

        val android = matching { it.endsWith("build.gradle") || it.endsWith("build.gradle.kts") || it.endsWith("settings.gradle") || it.endsWith("settings.gradle.kts") }
        if (android.isNotEmpty()) profiles += ProjectBuildProfile(
            "gradle", "Gradle / Android", android.take(20),
            "./gradlew assembleDebug", 
            "Команда приведена для ориентира. Gradle build scripts исполняют код и не запускаются без отдельного изолированного build runner."
        )

        val cmake = matching { it.endsWith("cmakelists.txt") }
        if (cmake.isNotEmpty()) profiles += ProjectBuildProfile(
            "cmake", "C / C++ (CMake)", cmake.take(20),
            "cmake -S . -B build && cmake --build build",
            "Для сборки требуется подходящий C/C++ toolchain; команды проекта не исполняются при анализе."
        )

        val maven = matching { it.endsWith("pom.xml") }
        if (maven.isNotEmpty()) profiles += ProjectBuildProfile(
            "maven", "Java / Maven", maven.take(20),
            "mvn -B package",
            "Maven plugins могут выполнять произвольный код; нужен отдельный изолированный runner."
        )

        val node = matching { it.endsWith("package.json") }
        if (node.isNotEmpty()) profiles += ProjectBuildProfile(
            "node", "Node.js / Web", node.take(20),
            "npm ci && npm run build",
            "Скрипты npm не запускаются автоматически; необходим изолированный runner и проверка зависимостей."
        )

        val dotnet = matching { it.endsWith(".sln") || it.endsWith(".csproj") }
        if (dotnet.isNotEmpty()) profiles += ProjectBuildProfile(
            "dotnet", ".NET / C#", dotnet.take(20),
            "dotnet build",
            "Для сборки требуется соответствующий .NET SDK; project targets могут выполнять команды."
        )
        return profiles
    }
}
