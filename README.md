# VECTOR

A client-side Minecraft roleplay assistant.

## Current target

- Minecraft: 1.20.4
- Fabric Loader: 0.15.x
- Java: 17

## Current prototype

- Registers a configurable Push-to-Talk key (default: V).
- Displays a HUD recording indicator while the key is held.
- Does not capture microphone audio yet.

## Build

Install JDK 17 and Gradle, then run:

```bash
gradle build
```

The mod JAR will be generated in `build/libs/`.

## Planned architecture

- Local speech-to-text (Vosk) so raw microphone audio stays on the client.
- LLM provider layer (Groq primary, Gemini fallback).
- Validated command intents before any Minecraft action.
- Separate inventory, RP binder, and faction modules.

Never commit API keys or other secrets. Keep local credentials outside the repository.
