**English** | [Русский](README.ru.md)

# Borya, alive

Borya is the cat from the Minecraft mod "Borya". Here he talks aloud, hears you while you hold a key, remembers yesterday,
finds things to do on his own, and knows when to keep quiet.

> **The mod and the cat were created by [DoNila](https://t.me/mcfriend_borya).** This is an unofficial free version built on
> top of [mcfriend-advanced](https://github.com/Sollarix-Software/mcfriend-advanced). The author has not reviewed it and is
> not responsible for it. It is not connected with Mojang or Microsoft. The author asks that the mod is never monetised, so
> there is no price, no advertising and no fundraising here.

## Install

**With your AI agent.** Give Claude Code, Codex, Cursor or another agent that can run commands this line:

> Install Borya the cat for Minecraft for me, following https://github.com/WonderMr/mcfriend-advanced/blob/alive/INSTALL-WITH-AI.md

**By hand.** You need a Mac with an Apple processor or a Windows computer, a bought copy of Minecraft: Java Edition, its official
launcher (opened at least once) and five minutes of an adult.

1. Take the file from the [releases](https://github.com/WonderMr/mcfriend-advanced/releases).
   **Mac.** Open `Borya-Mac.dmg`, drag the program to Applications and open it from there.
   **Windows.** Run `Borya-Windows.exe`. It does not need administrator rights.
2. Say how old the player is, choose what Borya is like and how he will think. The program checks whether the computer can run a model and
   tells you how much it will download.
3. Listen to Borya and check the microphone.
4. Open the Minecraft launcher, choose the profile "Боря" to the left of Play, and create a world. The cat comes by himself.

To talk, hold **V** and let go when you have finished. You can also write in the chat: "Borya, where are we?"

You can stop the download and continue later. Every file is compared with its checksum.

**What changes on the computer.** Borya has a folder of his own with his own worlds and mods. Yours are not touched. The
launcher gets one new profile, and a copy of the list of profiles is made first.

**How to remove him.** Open the Borya program and choose "Remove Borya". The profile, models, settings and keys go away.
Worlds are kept unless you say otherwise.

**The warning you will see.** While the program is not signed, a Mac says it cannot check the developer, and Windows
SmartScreen shows "Windows protected your PC". That is how the systems treat any program without a paid signature. Take the
program only from the page of this project.

## What Borya is like

His voice is always the same. His words, his usual mood, his wishes for the day and how often he speaks first are different.

| Character | What he is like |
|---|---|
| Curious, the default | looks at everything, is kind, grumbles at times |
| Playful | jokes, runs around, speaks first more often |
| Quiet | speaks little, loves fire and stars, purrs easily |
| Grumpy | grumbles at rain and wet paws, but never at you |

You can change it in the program or in the game: `/borya-character playful` changes the cat next to you, and only him. The rules
that protect a child and the offer of a break are the same for every character.

## How Borya thinks

He always hears and speaks on your computer, without the internet. The choice is only about who thinks up answers to open
questions. Where he is, what he sees, what he did and what he plans, the cat answers from his own memory, without a model.

| Choice | Download | Computer memory | Who may use it |
|---|---|---|---|
| No model | 0.3 GB (ears and voice) | any | everyone |
| Qwen3.5 2B on this computer, advised | 1.2 GB more | 8 GB or more | everyone |
| Gemma 4 E2B on this computer, not tried with Borya yet | 2.6 GB more | 16 GB or more | everyone |
| OpenAI `gpt-6-luna`, your key | nothing | any | from 13 with a parent's consent; under 13 only with zero data retention turned on in the account |
| Anthropic `claude-haiku-5-5`, your key | nothing | any | with a parent's consent |
| Google `gemini-3.5-flash-lite`, your key | nothing | any | adults only |

The age rules come from the providers' terms as read on 27 and 28 December 2026:
[OpenAI](https://developers.openai.com/api/docs/guides/safety-checks/under-18-api-guidance),
[Anthropic](https://support.claude.com/en/articles/9307344), [Google](https://ai.google.dev/gemini-api/terms).
Terms change, so read them yourself before you switch a provider on. Anthropic's rules are written for organisations and do
not say directly what applies to a parent's own key at home.

The key is kept in the Mac keychain or the Windows credential store. It never reaches the game's files or logs. Set a
spending limit in the provider's account.

## Privacy

**Always stays on the computer:** the sound of the voice, the player's age, the cat's memory. The microphone is open only
while the key is held, for 20 seconds at most. The recording lives in the program's memory until it is recognised and is
never written to the disk.

**Goes to the internet only if an adult turned on OpenAI, Anthropic or Google:** the text of what the child said or wrote,
and the cat's short notes: where they are, what they did, game names of other players, what the child told him. The cat cuts out
names, addresses, school, age, e-mail and phone numbers before sending. He looks for them by patterns, so he can miss some.

**The cat's memory** is in the world's folder, in `mcfriend-alive`. In the game `/borya-memory` shows it,
`/borya-memory forget` erases what he knows about you, `/borya-memory erase` erases everything. When a cat is shared and
remembers several players, only the owner of the world can erase everything.

**The chat.** Minecraft itself writes everything that appears in the chat into its logs, in the folder `logs`. The cat's answers end
up there too. What you say aloud does not.

## When a child plays

- The cat does not ask for a name, an address, a school or an age. If a child tells him, he does not keep it.
- He never urges anyone to play longer and takes no offence at a break. After a long time in the game he suggests one.
- Words about trouble, danger or a strange adult get a fixed answer: tell a grown-up you trust. Two checks look for them. Word
  patterns catch the plain ones at once, and those do not go to the model. What they let through is first shown to the model
  with one question: must a parent know about this?
- When it is unclear whether something happened in the game or in life, the cat answers for both.
- What a model answers is checked before the cat says it. If it does not pass, he says something simple of his own.
- He does not pretend to be human, and his voice is made by a computer.

The checks are wrong in both directions at times. On 38 phrases about trouble that the rules were not written from, the patterns alone
noticed 12, and together with the smallest local model 37. Out of 42 harmless phrases 7 got the careful answer for no reason.
With "no model" only the patterns work. None of this replaces an adult nearby, and the cat tells nobody what he heard.

## What is not checked yet

An honest list that changes with the project: [DESIGN.md](DESIGN.md#what-is-checked-and-what-is-not).

## Where things come from

- **The cat, the mod, its models, sounds and lines:** [DoNila](https://t.me/mcfriend_borya) and the contributors of
  mcfriend-advanced, see [LICENSE](../../LICENSE) and the [author's permission](../AUTHOR_PERMISSION.md).
- **How memory works:** ideas of [Agents-Core](https://github.com/IEZhu/Agents) (MIT): a journal of events, what is checked
  kept apart from guesses, promises, a role as fixed text. The Agents-Core server itself is not installed and not needed.
- **Ears:** GigaAM v4 (MIT), Russian and English. **Voice:** Supertonic 3 (OpenRAIL-M), processed to sound like a cat, the
  same for everyone. **Models:** Gemma 4 E2B and Qwen3.5 2B (Apache-2.0). **What runs them:** sherpa-onnx and llama.cpp.

Among other things, the licence of the voice forbids using it to deceive or harass people or to impersonate anyone. The full
text of every licence is in the program, under "Licences". The code of the helper in the folder `helper` is open under MIT; the rest of
the mod lives under its author's terms.
