# Install Borya with your AI agent

**Русский.** Дайте своему ИИ-агенту (Claude Code, Codex, Cursor или другому, который умеет запускать команды) одну строку:

> Поставь мне кота Борю для Minecraft по инструкции https://github.com/WonderMr/mcfriend-advanced/blob/alive/INSTALL-WITH-AI.md

**English.** Give your AI agent (Claude Code, Codex, Cursor or another one that can run commands) this line:

> Install Borya the cat for Minecraft for me, following https://github.com/WonderMr/mcfriend-advanced/blob/alive/INSTALL-WITH-AI.md

Everything below is written for the agent. People can read it too: it says exactly what will be done on the computer.

---

## What this is

Borya is a talking cat companion for Minecraft: Java Edition. This is an unofficial free version of the mod by
[DoNila](https://t.me/mcfriend_borya). The program next to the game gives the cat ears, a voice and a small language
model, all on this computer. The person you are helping may be a child, so use simple words and their language.

## What will change on the computer

| | Mac | Windows |
|---|---|---|
| The program | `/Applications/Borya.app` | `%LOCALAPPDATA%\Borya` |
| Models, settings, worlds of Borya | `~/Library/Application Support/Borya` | `%LOCALAPPDATA%\Borya data` |
| Minecraft | one new profile «Боря» in the launcher and one Fabric version; a copy of the list of profiles is made first | the same |

Other mods, profiles and worlds are not touched. Nothing needs `sudo` or administrator rights.

## Before you start

1. **System.** A Mac with an Apple processor and macOS 13.3 or newer, or 64-bit Windows 10 or 11.
2. **Minecraft.** Minecraft: Java Edition must be bought, and its official launcher opened and signed in at least once.
   If it is not there, tell the person and stop. Do not sign in for them and do not look for another way to get the game.
3. **Space.** About 3 GB free. The download is about 1.5 GB with the local model, 0.3 GB without a model.
4. **The game and the launcher are closed.** Ask the person to close them. Do not kill them yourself.
5. **Ask one short question** and offer the default, so that "I don't care" is a good answer:
   - What should Borya be like: curious (the default), playful, quiet or grumpy? His voice is the same.

   Do not ask for a name, an exact age, an address or a school. Take `under13` unless an adult tells you otherwise.

## Install

Read the script first: it is short. Then run it. A stopped download continues when you run the same command again, so if
your command has a time limit, run it in the background or simply repeat it.

**Mac**

```sh
curl -fsSL https://raw.githubusercontent.com/WonderMr/mcfriend-advanced/alive/install/mac.sh -o "${TMPDIR:-$HOME}/borya-mac.sh"
sh "${TMPDIR:-$HOME}/borya-mac.sh" --player under13 --character curious
```

**Windows** (PowerShell)

```powershell
Invoke-WebRequest -UseBasicParsing https://raw.githubusercontent.com/WonderMr/mcfriend-advanced/alive/install/windows.ps1 -OutFile "$env:TEMP\borya-windows.ps1"
powershell -NoProfile -ExecutionPolicy Bypass -File "$env:TEMP\borya-windows.ps1" -Player under13 -Character curious
```

| Choice | Values |
|---|---|
| `--player` / `-Player` | `under13`, `under18`, `adult` |
| `--character` / `-Character` | `curious`, `playful`, `quiet`, `grumpy` |
| `--brain` / `-Brain` | `local` (needs 8 GB of memory) or `without`; leave it out and the program decides by the memory |

**It worked** when the last line is `done` and the exit code is 0. Before it you see `voice: ok`, `ears: ok` and a line about
the `brain`. Any other end prints a line that starts with `failed:` and says what to do.

## After it

1. Open the program so that the person can allow the microphone. Mac: `open -a Borya`. Windows:
   `Start-Process "$env:LOCALAPPDATA\Borya\borya.exe"`. In its window they press "Check the voice and the microphone",
   hold the button and say something. The system asks about the microphone: only the person may answer.
2. Tell the person how to play:
   - open the Minecraft launcher and choose the profile «Боря» to the left of the Play button;
   - create a world, Borya comes by himself;
   - hold **V** to talk and let go at the end, or write in the chat: "Borya, where are we?";
   - `/borya-character` changes what he is like, `/borya-memory` shows what he remembers.
3. If the player is a child, say this to them as well: Borya is a cat in a game. If something bad happens in real life,
   tell a grown-up you trust.

## If it failed

| Line | What to do |
|---|---|
| `Minecraft is not found` | The person installs the official launcher, opens it once, signs in and closes it. |
| `Minecraft is open`, `Borya is running` | The person closes the game, the launcher and the window of Borya. |
| `was not downloaded` | Check the internet and repeat: the download continues. |
| `the checksum ... is wrong` | Repeat once. If it happens again, stop and show the line to the person. |
| `not enough space on the disk` | Tell how much is needed. Do not delete the person's files. |
| Windows blocks the program (Smart App Control or an antivirus) | The program has no paid signature. Tell the person and stop. Do not switch protection off. |
| Anything else | Show the line to the person. Do not patch files of the game or of the launcher by hand. |

## What you must not do

- Do not switch off or work around the protection of the system, and do not use `sudo` or an administrator window.
- Do not ask for passwords or API keys, and do not type them anywhere. OpenAI, Anthropic and Google can be chosen only by
  an adult in the window of the program, on a page that says what leaves the computer.
- Do not take the package from any other place. The only one is the
  [releases of this project](https://github.com/WonderMr/mcfriend-advanced/releases).
- Do not touch other profiles, mods and worlds.

## Remove

The game, the launcher and the window of Borya must be closed.

- **Mac:** `/Applications/Borya.app/Contents/MacOS/borya --remove`, then move `Borya.app` to the Trash.
- **Windows:** Settings, Apps, Borya, Uninstall.

The profile, the models and the settings go away. The worlds are kept in the folder `Borya worlds` next to the old one.

More about the program, the providers and privacy: [docs/alive/README.md](docs/alive/README.md),
[по-русски](docs/alive/README.ru.md).
