# MutesMod

A Forge 1.8.9 client mod that lets you talk instead of type. Hold a key, speak, and your words are put in chat.

Speech is transcribed by [whisper.cpp](https://github.com/ggml-org/whisper.cpp) running on your own PC, so your voice doesn't go to an online service.

## Setup

You need three things: the mod, the Whisper server, and a speech model.

### 1. The mod

Download `MutesMod-1.0.0.jar` from [Releases](../../releases/latest) and put it in `.minecraft\mods`. It needs Minecraft 1.8.9 with Forge.

### 2. The Whisper server

Download one of these from the [whisper.cpp b5907 release](https://github.com/ggml-org/whisper.cpp/releases/tag/b5907) and unzip it:

| Your PC | File |
|---|---|
| NVIDIA graphics card | `whisper-bin-win-cuda-12.4.0-x64.zip` |
| Anything else | `whisper-bin-x64.zip` (runs on the processor, so it is slower) |

Newer builds are on the [releases page](https://github.com/ggml-org/whisper.cpp/releases). The Windows files are attached to the releases named `b` and a number.

<details>
<summary>AMD or Intel graphics card: build it with Vulkan</summary>

There is no ready-made Windows download for this. You need Git, CMake, the Visual Studio C++ build tools and the [Vulkan SDK](https://vulkan.lunarg.com/).

```powershell
git clone https://github.com/ggml-org/whisper.cpp
cd whisper.cpp
cmake -B build -DGGML_VULKAN=1
cmake --build build -j --config Release
```

The server ends up in `build\bin\Release\whisper-server.exe`.
</details>

### 3. The speech model

Models are free to download from [ggerganov/whisper.cpp on Hugging Face](https://huggingface.co/ggerganov/whisper.cpp/tree/main). Pick one:

| Model | Size | Good for |
|---|---|---|
| [ggml-large-v3-turbo.bin](https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-large-v3-turbo.bin) | 1.6 GB | Best accuracy of these three. The mod was developed with this one. |
| [ggml-large-v3-turbo-q5_0.bin](https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-large-v3-turbo-q5_0.bin) | 574 MB | The same model, compressed to use less memory |
| [ggml-base.en.bin](https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.en.bin) | 148 MB | PCs without a fast graphics card. English only, less accurate. |

### 4. Start it

Put the model in the same folder as `whisper-server.exe`, open PowerShell there and run:

```powershell
.\whisper-server.exe -m ggml-large-v3-turbo.bin --port 8080
```

Keep that window open while you play. In Minecraft, join a world and type `/mutesmod`. The top corner should say "Server connected". Pick your microphone and try **Test mic**.

### Start the server with the game (optional, Windows)

Run the game once, close it, then put the full paths in `.minecraft\config\mutesmod.json`. Use `/` in the paths:

```json
"whisperExe": "C:/whisper/whisper-server.exe",
"whisperModel": "C:/whisper/ggml-large-v3-turbo.bin"
```

The server now starts with Minecraft and closes when the game closes or crashes. If one is already running, it is left alone. Its output is in `.minecraft\logs\whisper-server.log`.

## Using it

Hold **V**, talk, and let go. The dot above the hotbar turns red once the microphone is recording.

| Setting | What it does |
|---|---|
| Microphone | Any connected microphone, or the system default |
| Talk key | Any key or side mouse button |
| Key mode | Hold to talk, or press once to start and again to stop |
| When done | **Edit first** opens chat with the text filled in, **Send right away** sends it |
| Chat prefix | Added to the start of every message, such as `/pc` |
| Language | The language you speak, or detect automatically |
| Vocabulary | Names and words Whisper should spell correctly |
| Whisper server | Address of the server, `http://127.0.0.1:8080` by default |

- Messages longer than 100 characters, the 1.8.9 limit, are split between words.
- A `/` at the start of what you say is removed, so speech can't run commands.
- Recordings stop by themselves after 60 seconds.

## Building

Use a Java 8 JDK. ForgeGradle 2.1 doesn't run on newer versions.

```powershell
.\gradlew.bat build
```

The jar is written to `build\libs`.
