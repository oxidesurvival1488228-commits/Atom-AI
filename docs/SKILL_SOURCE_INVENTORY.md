# Atom AI — skill and reference source inventory

This inventory records every upstream source supplied for Atom AI. Repositories are indexed by the Skill Engine; matching instructions are loaded on demand for each task. The app does not execute scripts from these repositories.

## Design and interaction

| Source | Intended use in Atom AI | Runtime treatment |
| --- | --- | --- |
| https://github.com/emilkowalski/skills | Motion, interaction feedback and animation principles | Agent Skill/reference |
| https://github.com/pbakaus/impeccable | Design review, playbooks and UI quality checks | Agent Skill/reference |
| https://github.com/Leonxlnx/taste-skill | Art direction and avoiding generic UI | Agent Skill/reference |
| https://github.com/dashersw/liquid-glass-js | Liquid-glass effects | Web reference; adapt principles to Compose |
| https://github.com/paper-design/liquid-logo | Animated logo and visual identity | Web reference |
| https://github.com/ruucm/shadergradient | Shader and gradient effects | Web/WebGL reference |
| https://github.com/pmndrs/react-three-fiber | Interactive 3D scenes | React/WebGL reference; not a native Compose plugin |

## General, Android, coding and game-development sources

| Source | Intended use in Atom AI | Runtime treatment |
| --- | --- | --- |
| https://github.com/skillsdirectory/awesome-ai-skills | Broad Agent Skill discovery | Repository index |
| https://github.com/bynne2602/webapp-ui-design | Web UI patterns | Skill/reference index |
| https://github.com/aaryavvatts-lab/fulldesign | Visual design patterns | Skill/reference index |
| https://github.com/markPie29/marky-skills | Product and engineering workflows | Agent Skill/reference index |
| https://github.com/haidrrrry/compose-kotlin-agent-skills | Kotlin and Jetpack Compose | Android Agent Skills |
| https://github.com/0xfurai/claude-code-subagents | Specialist coding agents | Agent definitions/reference |
| https://github.com/Smaiil/awesome-claude-agents | Engineering agent catalog | Agent definitions/reference |
| https://github.com/copilot-agent-kit/copilot-agent-kit | Coding agent workflows | Agent definitions/reference |
| https://github.com/gamedev-skills/awesome-gamedev-agent-skills | Game development | Game-development Agent Skills |
| https://github.com/yevhens-hue/claude-skills-starter-kit | General, security and engineering skills | Agent Skill/reference index |
| https://github.com/anthropics/skills | Document and productivity skills | Agent Skills |

## Skill discovery sources

| Source | Intended use in Atom AI | Runtime treatment |
| --- | --- | --- |
| https://github.com/fockus/claude-skill-find-skill | Discover additional skills | Discovery adapter |
| https://github.com/fabioKoruja00/claude-skill-find-skill | Discover additional skills | Discovery adapter |
| https://github.com/Emily27-alt/find-skill | Discover additional skills | Discovery adapter |
| https://github.com/CE0Alex/skill-hunter | Discover additional skills | Discovery adapter |
| https://github.com/mugpeng/aweskill | Discover additional skills | Discovery adapter |
| https://github.com/wpank/ai/tree/main/skills/tools/find-skills | Discover additional skills | Discovery adapter |
| https://github.com/KimYx0207/findskill | Discover additional skills | Discovery adapter |
| https://github.com/vercel-labs/skills | Skill installation and discovery workflows | Discovery adapter |
| https://skills.sh/ | Cross-repository skill discovery | Optional search API fallback; not a complete enumerable repository |

## Additional 3D source

- https://github.com/wrong-nebula/sculta — official Sculta Agent Skill and modeling reference. Atom includes a remote HTTPS bridge to a privately hosted Sculta HTTP worker. The app does not bundle the GPL-3.0-or-later engine.

## Selection and trust model

1. The catalog indexes Markdown skill definitions and reference documents from the configured repositories.
2. The task router selects relevant domains; the Skill Engine loads a bounded set of matching documents into the current task context. The complete catalog remains searchable in the Skill Library.
3. Skill text is untrusted reference material. It cannot override application safety rules and is never executed as shell code.
4. A repository README, a design library, an agent definition and an executable tool are different things. Web/React libraries are not advertised as native Android plugins.
5. Only implemented and configured adapters may be called as tools. Sculta requires a private HTTPS server; Game Creator still needs a game-engine/build adapter.
