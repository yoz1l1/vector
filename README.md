# VECTOR

Client-side Minecraft roleplay assistant for Fabric.

## Target

- Minecraft 1.20.4
- Fabric Loader 0.15.x
- Java 17

## Current prototype

- Configurable push-to-talk key (default: V; change it in Minecraft Controls).
- Microphone is opened only while the push-to-talk key is held.
- Russian speech recognition runs locally through Vosk. Raw microphone audio is not sent to an API.
- Recognized text is displayed in Minecraft chat.
- HUD shows a recording indicator while the key is held.

## Install and test

1. Install Fabric Loader for Minecraft 1.20.4 and Java 17.
2. Download a Russian Vosk model from https://alphacephei.com/vosk/models (the small Russian model is sufficient for the first test).
3. Extract the model folder to `config/vector/vosk-model-ru`. The folder must contain Vosk model files directly, not another nested model directory.
4. Put the built `vector-0.1.0.jar` into the Minecraft `mods` folder.
5. Launch the game, join a world/server, hold V (or your configured key), speak, then release it. The recognized text appears in chat.

The first recognition may take a moment while the model is loaded. A microphone and OS permission to use it are required.

## Build

Use JDK 17 and Gradle 8.6:

```bash
gradle build
```

The mod JAR is generated in `build/libs/`.

A GitHub Actions build runs on pushes and pull requests. Its build artifact can be downloaded from the Actions run.

## Planned next

- Groq primary / Gemini fallback provider layer (credentials stored locally, never committed).
- Validated command intents before any Minecraft action.
- Separate inventory, RP binder, and faction modules.

Never commit API keys, passwords, or other secrets.
