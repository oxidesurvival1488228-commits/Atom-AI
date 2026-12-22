# Atom AI — Design System Direction

## Product mode
**Operate** — Atom is a working environment for chat, local model management, projects and code. Clarity, scanability, predictable controls and performance take priority over decorative effects.

## Art direction
A warm editorial workspace: paper-like light surfaces, ink-dark text, restrained terracotta action color, stone secondary tones, crisp typography and deliberate negative space. Avoid generic neon AI gradients, excessive cards, ornamental labels and constant motion.

## Skill principles applied

- **Emil Kowalski — animation craft:** animate only when motion communicates feedback, spatial continuity or state. Use short transitions for frequent controls; reserve longer movement for drawers and onboarding. Prefer opacity/translation and interruption-safe state transitions. Do not animate routine actions for decoration.
- **Impeccable — product UI craft:** preserve product truth and native Android affordances; establish hierarchy before styling; make onboarding, empty, loading, error and success states explicit; check accessibility, text scaling, touch targets and narrow screens.
- **Taste Skill — anti-generic direction:** one dominant idea per screen, strong type hierarchy, meaningful whitespace, real labels and functional previews. Avoid badge/card repetition and invented claims.
- **Liquid Glass JS — material reference:** borrow translucency, layered depth, restrained edge highlights and background-aware surfaces. The source is a WebGL web library, not an Android dependency; implement only native equivalents in Compose.
- **Liquid Logo — identity reference:** treat the Atom mark as a recognizable shape with restrained morphing/highlight motion; do not add a logo animation until the mark asset and its states are defined.
- **Shadergradient — lighting reference:** use slow, low-contrast ambient color fields only where they do not compete with content. Translate shader ideas to native Canvas/RuntimeShader only if device performance and Android API support justify it.
- **React Three Fiber — spatial reference:** use 3D only for a genuinely spatial feature or hero identity moment. It is a React renderer for Three.js and is not directly embeddable in a Jetpack Compose screen; native 3D would require a separate Android rendering path.

## Android implementation boundary
The app is Jetpack Compose. React, WebGL and React Three Fiber packages are not installed as Compose UI dependencies. Do not add a WebView solely to imitate these libraries. Prefer Compose Material 3, Canvas, graphicsLayer, Brush, native animation APIs and Android-supported rendering. Any shader/3D addition must be justified against battery, memory, thermals and low-end device performance.

## Motion tokens
- Fast feedback: 140 ms.
- Standard state transition: 220 ms.
- Drawer/spatial transition: 320 ms.
- Ease-out: cubic-bezier(0.23, 1, 0.32, 1).
- Ease-in-out: cubic-bezier(0.77, 0, 0.175, 1).

These are starting tokens, not permission to animate every control. Reduced-motion settings and accessibility behavior must be honored in screen-level implementations.

## Acceptance checklist
- Primary action is obvious without relying on color alone.
- Each screen has one clear hierarchy and a useful first viewport.
- Loading, empty, error and success states are distinguishable.
- Touch targets and contrast meet Android accessibility expectations.
- Content remains legible with larger system font sizes.
- Motion has a named purpose and does not delay frequent actions.
- Visual effects never obscure text or reduce scrolling/typing performance.
- Verify on a narrow phone and a larger device before calling the redesign complete.
