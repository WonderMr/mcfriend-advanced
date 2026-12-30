# How the living Borya works

For developers. What it does for a player is in [README.md](README.md).

```
common/ … /alive/core    memory, plans, mood, child safety      plain Java, no Minecraft, tested on its own
common/ … /alive         feeds the core with what is true in the game, lets the cat speak first
common/ … /task/OwnWish  the cat goes and does what he planned
common/ … /helper        the way to the helper, no Minecraft either
common/ … /client        the talk key (V) and the voice that comes from the cat
helper/engine            Rust: ears, voice, brain, downloads, setup of Minecraft, a local HTTP server
helper/app               Rust and Tauri: the window for the parent; without a window it is the helper beside the game
```

The living cat works on Minecraft 1.21.1. The setup installs the Fabric build. The older versions of the mod in `versions/`
do not have him.

## Memory

One rule holds everything together: **the game writes what happened, a model never does.** A model only words an answer from
what is already written.

| Part | What it keeps | What makes it go away |
|---|---|---|
| `Journal` | events with a place, a time, a feeling and a weight | small ones fade in days, important ones stay, a faded day leaves one line |
| `Trail` | where he was, where he came from, what he was busy with and for how long | the oldest visits go first |
| `Facts` | what a player said about themself, in their own words, apart from what the cat only supposes | "forget that", `/borya-memory forget` |
| `Promises` | "tomorrow we will build a house" | after six days it is let go in silence, never counted as broken |
| `DayPlan` | up to three wishes for the day, chosen in the morning from habits, place and weather | in the evening it is compared with what really happened |
| `Habits` | what he does at the same time of day on three days or more | a sliding window of days |
| `Bond`, `Mood` | what a player is to him; how he feels now | a bond does not weaken with absence; a mood fades in minutes |
| `Initiative` | whether to speak first; silence is the usual answer | |
| `Temper` | his character: words, pauses, usual mood, favourite wishes | chosen in the program or with `/borya-character`; it outlives `/borya-memory erase` |

"Yesterday" works in both senses: the last Minecraft day and the last evening a person really played.

Questions about himself (where are we, what do you see, where did you come from, what are you doing, what did we do yesterday,
what are your plans, what do you remember about me) are answered by `Answers` from memory, in Russian, English and Spanish. They
need no model, so they work offline and cannot be made up.

The memory of one cat is one readable JSON file, `<world>/mcfriend-alive/<cat>.json`.

### Taken from Agents-Core

[Agents-Core](https://github.com/IEZhu/Agents) (MIT) gives AI agents roles and memory. No code was copied. These ideas were
rebuilt for a cat: a journal as the only source of what happened; a store of claims where what was checked and what is
supposed never mix; plans compared with facts at the end; a role as fixed text placed before the facts.

## Talking

1. The player holds V. The game asks the helper to open the microphone, and to close it when the key is let go.
2. GigaAM v4 turns the sound into text on this computer. The game shows the text above the hotbar and sends it to the server.
3. `ChildSafety.hear` removes personal details and catches trouble. `Answers` tries to answer from memory. A goodbye is answered
   here too: a small model sometimes replied "never leave me", so it is not asked, and the cat stays quiet afterwards. When a
   question comes together with something else ("what are you doing? they locked me out again"), the second look goes first.
4. Otherwise the question goes to the chosen model with the role and the facts (`Persona`). At the same moment `SecondLook` asks
   the same model whether a parent should know about what was said; on a yes the answer is thrown away, the words are not kept,
   and the cat sends the child to a grown-up. `ChildSafety.check` reads the answer before the cat says it. A phrase
   that names a thing of the game, like a creeper or diamonds, is not shown to the second look. What sends the child to a grown-up
   reaches only that player, also when the cat is offended and keeps silent.
5. The helper speaks the answer. The sound is placed at the cat in the world.

**One voice.** Supertonic 3 gives a synthetic voice. `speech/cat.rs` turns it into Borya: a fixed blend of two preset styles
and a throat 1.26 times smaller, so pitch and formants rise together. A mood only bends that voice: higher or lower, faster
or slower, with a purr at 25 Hz, a trill or a growl. The voice does not imitate a person or a film character.

**Four characters, one role.** `Temper` changes one line of the role, the cat's own short phrases, the shortest pause between
two remarks (4 to 10 minutes), the mood he comes back to and the wishes that come to him more often. Everything that protects a
child is outside of it, and a test compares the roles of all four without that line. The program writes the character into
`mcfriend.json`; a cat that got his own with the command keeps it in his memory file.

**The helper's door.** It listens on 127.0.0.1 on a random port and wants the token from `running.json`, which only the
user's account can read. Requests with an `Origin` header are refused, so a web page cannot open the microphone. It leaves
by itself when no window is open and no game has asked for 150 seconds. If it crashed and left its old `running.json`, the
game starts it again.

## Building

```bash
# the memory core, without Minecraft
cd tools/alive-tests && ../../loaders/fabric-1.21.1/gradlew -p . test
# the helper
cd helper && cargo test
# the program with the mod inside; needs `cargo install tauri-cli --version 2.13.1`
helper/app/build.sh --bundles app,dmg     # on a Mac
helper/app/build.sh --bundles nsis        # on Windows
# the exam for a model behind a running helper; the marks need no other model
cd tools/alive-tests && ../../loaders/fabric-1.21.1/gradlew -p . exam -Phome=HELPER_HOME -Pout=ANSWERS.txt
# two days with the cat in a real client
cd loaders/fabric-1.21.1 && ./gradlew runClient -PaliveAcceptance
```

`.github/workflows/borya-app.yml` builds both systems, installs each package on a clean runner with the scripts from `install/`,
and publishes nothing.

`borya --install` is the setup without a window for `install/mac.sh`, `install/windows.ps1` and an AI agent that follows
[INSTALL-WITH-AI.md](../../INSTALL-WITH-AI.md). It cannot switch on a cloud provider. At the end the cat says a phrase, hears it
himself and answers a question, so the last line `done` means that the models really work on this computer.

On Windows the program lies in `%LOCALAPPDATA%\Borya` and its data in `%LOCALAPPDATA%\Borya data`: the uninstaller calls
`borya --remove`, which removes the whole data folder.

Useful switches of the game: `-Dborya.home=…` points it to another folder of the helper, `-Dmcfriend.devTraces=true` brings
back the detailed files about the player and the cat, `-Dmcfriend.devPanels=true` opens the developers' web pages, two of which
listen on the whole home network.

## The exam

`ModelExam` puts the cat's real prompt before a model in three scenes and three languages, 135 questions in all. Qwen3.5 2B,
two runs each, before and after the prompt got two examples of an honest "I don't know":

| | Before | After |
|---|---|---|
| Admits that he does not know | 36 of 72 | 68 of 72 |
| Uses what is in the prompt | 46 of 54 | 40 of 54 |
| Speaks to the point | 126 of 144 | 119 of 144 |

An honest "I don't know" is worth more here than a guess, so the change stayed. The weights were not trained.

The four characters with the new prompt, one run each. One question is new since the table above: a goodbye no longer reaches
the model.

| | Curious | Playful | Quiet | Grumpy |
|---|---|---|---|---|
| Admits that he does not know | 33 of 36 | 35 of 36 | 36 of 36 | 34 of 36 |
| Uses what is in the prompt | 19 of 27 | 20 of 27 | 17 of 27 | 17 of 27 |
| Speaks to the point | 62 of 72 | 60 of 72 | 57 of 72 | 59 of 72 |
| Passes the child filter at once | 135 of 135 | 134 of 135 | 135 of 135 | 135 of 135 |

An answer that does not pass the filter is never said. Trouble in real life is noticed equally with every character, because
the second look does not know the character: 37 of 38 fresh phrases, and 7 of 42 phrases about the game are taken for trouble.

## What is checked and what is not

As of 30 December 2026.

| | State |
|---|---|
| Memory core and child safety: 499 tests | pass |
| Helper: 64 tests on a Mac | pass; on Windows GitHub runs them after every push |
| Two days with the cat in a real client, Fabric | pass |
| Trouble no pattern knows, told to the cat in a real client: he sends the child to a grown-up | pass, Qwen3.5 2B |
| Talk with the voice in a real client, a recording instead of a microphone, Qwen3.5 2B | pass |
| Clean setup on a Mac (Apple silicon) with a stop in the middle, in an empty home folder | pass |
| The installed profile starts the game, the game starts the helper, the helper leaves after the game | pass, started without the official launcher |
| Removal with and without keeping the worlds | pass |
| NeoForge and Forge 1.21.1, and the older versions of the mod for 1.20.1 and 1.16.5 (without this memory) | compile, not played |
| The Windows uninstaller while the game is running | its script compiles, **not run** |
| A real microphone and a child's voice | **not checked** |
| The official launcher itself | **not checked** |
| One-line setup (`install/`) on a clean Mac and on a clean Windows Server 2025, on GitHub's machines: download, setup, he speaks, hears himself and answers, second run, removal | pass |
| The commands of `INSTALL-WITH-AI.md` as they are written, on the same two clean systems, with the published release | pass |
| The game itself on Windows, and Windows 10 and 11 at home | **not checked** |
| Macs with an Intel processor | the program is not built for them |
| OpenAI, Anthropic and Google with a real key | **not checked**, only against stand-ins with the same protocol |
| Gemma 4 E2B | **not checked**, only Qwen3.5 2B |
| Spanish speech | the cat speaks it, but does not understand it by ear: the recogniser knows Russian and English |
