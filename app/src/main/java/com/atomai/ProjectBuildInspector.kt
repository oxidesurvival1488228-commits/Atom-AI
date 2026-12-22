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
        fun matching(predicate: (String) -> Boolean) = normalized.filterIndexed { index, _ -> predicate(lower[index]) }.take(20)
        val profiles = mutableListOf<ProjectBuildProfile>()

        val pawn = matching { it.endsWith(".pwn") || it.endsWith(".pawn") }
        if (pawn.isNotEmpty()) profiles += ProjectBuildProfile(
            "pawn", "Pawn / SA-MP / CRMP", pawn,
            "pawncc <file.pwn> -i<include-dir> -o<output.amx>",
            "Обнаружены Pawn-исходники. Облачный workflow Pawn существует в репозитории Atom-AI, но приложение пока не загружает сюда произвольные проекты и не запускает workflow автоматически."
        )

        val unity = matching { it == "projectsettings/projectversion.txt" }
        if (unity.isNotEmpty()) profiles += ProjectBuildProfile(
            "unity", "Unity project", unity,
            "Unity Editor batch mode build (requires an installed Unity Editor and matching modules)",
            "Для полноценной сборки нужна совместимая версия Unity Editor и установленные платформенные модули; обычного Gradle runner недостаточно."
        )

        val android = matching { it.endsWith("build.gradle") || it.endsWith("build.gradle.kts") || it.endsWith("settings.gradle") || it.endsWith("settings.gradle.kts") }
        if (android.isNotEmpty()) profiles += ProjectBuildProfile(
            "gradle", "Gradle / Android", android,
            "./gradlew assembleDebug", 
            "Команда приведена для ориентира. Gradle build scripts исполняют код и не запускаются без отдельного изолированного build runner."
        )

        val cmake = matching { it.endsWith("cmakelists.txt") }
        if (cmake.isNotEmpty()) profiles += ProjectBuildProfile(
            "cmake", "C / C++ (CMake)", cmake,
            "cmake -S . -B build && cmake --build build",
            "Для сборки требуется подходящий C/C++ toolchain; команды проекта не исполняются при анализе."
        )

        val maven = matching { it.endsWith("pom.xml") }
        if (maven.isNotEmpty()) profiles += ProjectBuildProfile(
            "maven", "Java / Maven", maven,
            "mvn -B package",
            "Maven plugins могут выполнять произвольный код; нужен отдельный изолированный runner."
        )

        val node = matching { it.endsWith("package.json") }
        if (node.isNotEmpty()) profiles += ProjectBuildProfile(
            "node", "Node.js / Web", node,
            "npm ci && npm run build",
            "Скрипты npm не запускаются автоматически; необходим изолированный runner и проверка зависимостей."
        )

        val dotnet = matching { it.endsWith(".sln") || it.endsWith(".csproj") }
        if (dotnet.isNotEmpty()) profiles += ProjectBuildProfile(
            "dotnet", ".NET / C#", dotnet,
            "dotnet build",
            "Для сборки требуется соответствующий .NET SDK; project targets могут выполнять команды."
        )
        return profiles
    }
}
