# SINGULARITY visual design system

## Brand premise

SINGULARITY is a personal intelligence system built around the image of a black hole: a calm, powerful center surrounded by motion, light, and depth. The interface should feel cinematic and precise, not like a generic chatbot skin.

## Art direction

- **Primary canvas:** event-horizon black `#050608`.
- **Elevated surfaces:** deep graphite `#0D1014` and `#14171B`.
- **Accent:** restrained stellar gold `#E4B86F`.
- **Text:** warm cosmic white `#F3E8D6`, with muted stone for secondary information.
- **Surface language:** translucent graphite panels, thin low-contrast borders, restrained highlights, layered shadows, generous negative space.
- **Geometry:** soft but deliberate radii; 15 dp controls, 20 dp cards, 26 dp primary panels.
- **Typography:** restrained editorial hierarchy. Use tracking for small uppercase system labels; keep body copy highly readable.

Avoid default purple/blue AI gradients, bright accent overload, excessive pills, thick borders, and decorative animation without purpose.

## Signature entrance

On app launch, show a full-screen black-hole sequence for approximately 2.6 seconds:

1. Near-black space and a sparse field of stars appear immediately.
2. A warm accretion disk rotates around a sharply defined dark event horizon.
3. A subtle gravitational glow breathes behind the disk.
4. The SINGULARITY wordmark and event-horizon descriptor are revealed beneath it.
5. The intro fades into the application. A tap can skip the remaining sequence.

The animation is procedural Compose Canvas artwork, not a downloaded video. Keep the rendering lightweight, avoid expensive blur layers, and use short, interruptible motion. The home/chat assistant mark reuses the same black-hole visual language.

## Motion rules

- Use motion to communicate state, hierarchy, and transitions—not as decoration on every element.
- The launch sequence is cinematic and intentionally longer than ordinary UI motion.
- Ordinary interactions should generally settle within 150–250 ms, with a faster exit than entrance.
- Prefer eased, interruptible transitions over abrupt scale-from-zero effects.
- Respect system animation settings and provide a reduced-motion path before release.
- Keep the black-hole idle motion slow; increase rotation only while the assistant is actively generating.

## Mobile layout

- Design for a narrow Android viewport first.
- Keep the primary action reachable with one hand.
- Avoid horizontal overflow and dense multi-column layouts.
- Let project/code surfaces use deliberate navigation layers rather than squeezing desktop IDE chrome onto a phone.
- Preserve contrast and touch targets through transparent surfaces.

## Current implementation scope

Implemented in this branch:
- SINGULARITY black/gold design tokens, rounded glass surfaces, and updated shared page headers.
- Dark event-horizon theme as the first-launch default, while retaining the existing light theme option.
- Procedural animated black-hole launch sequence, approximately 2.6 seconds, tap-to-skip, then a short fade.
- Shared black-hole visual for the home dashboard, empty chat state, assistant avatar, and first-run initialization.
- New home dashboard with direct entry points to Assistant, Code, Projects, and History.
- Updated visual treatment for project cards, project workspaces, chat history, file library, settings, model management, and skill catalog.
- SINGULARITY-branded model identities and in-app copy, without exposing provider/model names in the primary navigation.
- Replaced the previous purple/cyan launcher artwork with a black-and-gold event-horizon icon.
- Added the animated event-horizon mark to the navigation drawer and aligned the model catalog with the SINGULARITY product identity.

Still required for the complete redesign:
- A deeper bespoke Code workspace layout with mobile file navigation, diff review, terminal/runner state, and agent activity.
- A consistent component library for icon buttons, status chips, dialogs, navigation, and rich empty/loading/error states.
- Accessibility/reduced-motion verification and device-level visual tuning on Android.
- Final wordmark/logo asset and optional shader/3D treatment if device performance allows.

The existing app functionality must remain intact while each screen is migrated. Do not claim the full redesign is complete until all primary screens have been migrated and verified on a real device.
