import { draw } from "./cat.js";
import { code, languages, speakIn, t } from "./words.js";

const { invoke } = window.__TAURI__.core;
const { listen } = window.__TAURI__.event;
const page = document.getElementById("page");
const cat = document.getElementById("cat");
const line = document.getElementById("line");

const CLOUDS = ["openai", "anthropic", "google"];
const CHARACTERS = ["curious", "playful", "quiet", "grumpy"];
let pc;       // what the program found on this computer
let chosen;   // the settings that are being chosen
let character; // the character that is being chosen

/** Text goes in only as text: nothing from outside can become a part of the page. */
function h(tag, props = {}, ...inside) {
  const made = document.createElement(tag);
  for (const [key, value] of Object.entries(props)) {
    if (key.startsWith("on")) made.addEventListener(key.slice(2), value);
    else if (key === "class") made.className = value;
    else if (typeof value === "boolean") made[key] = value;
    else if (value != null) made.setAttribute(key, value);
  }
  made.append(...inside.flat().filter(part => part != null && part !== false));
  return made;
}
const button = (text, act, main) => h("button", { class: main ? "do main" : "do", type: "button", onclick: act }, text);
const size = bytes => bytes >= 1e9 ? `${(bytes / 1e9).toLocaleString(code, { maximumFractionDigits: 1 })} ${t("gb")}` : `${Math.ceil(bytes / 1e6)} ${t("mb")}`;

function show(step, says, ...inside) {
  page.replaceChildren(...inside.flat().filter(Boolean));
  page.scrollTop = 0;
  line.textContent = says ? t(says) : "";
  document.getElementById("path").replaceChildren(...t("steps").map((name, i) =>
    h("li", { class: i === step ? "now" : i < step ? "past" : "", "aria-current": i === step ? "step" : null }, name)));
  page.focus();
}
const buttons = (...all) => h("div", { class: "buttons" }, all);

const tongues = () => h("p", { class: "tongues" }, Object.entries(languages).map(([id, name]) =>
  h("button", { class: "link", type: "button", lang: id, "aria-current": id === code ? "true" : null, onclick: () => speakIn(id) }, name)));

function hello() {
  show(-1, "hello_line", tongues(),
    h("h1", {}, t("hello")), h("p", {}, t("hello_what")), h("p", {}, t("hello_how")), h("p", { class: "soft" }, t("hello_need")),
    pc.must_move && h("div", { class: "box bad" }, h("p", {}, t("move"))),
    buttons(pc.must_move ? button(t("quit"), () => invoke("leave"), true) : button(t("start"), who, true)));
}

/** One of several cards. `cards` are {id, title, why, size, tag, off}. */
function choices(name, cards, current, choose) {
  return h("div", { class: "choices", role: "radiogroup" }, cards.map(card => h("label", { class: "choice" },
    h("input", { type: "radio", name, value: card.id, checked: card.id === current, disabled: !!card.off, onchange: () => choose(card.id) }),
    h("span", {}, h("b", {}, card.title), card.tag && h("span", { class: "tag" }, t("advised"))),
    h("span", { class: "size" }, card.size || ""),
    (card.off || card.why) && h("span", { class: "why" }, card.off || card.why))));
}

function who() {
  const cards = ["under13", "under18", "adult"].map(id => ({ id, title: t(id) }));
  show(0, null, h("h1", {}, t("who")), h("p", {}, t("who_why")),
    choices("player", cards, chosen.player, id => { chosen.player = id; }),
    buttons(button(t("back"), pc.installed ? play : hello), button(t("next"), nature, true)));
}

const natures = () => choices("character", CHARACTERS.map(id => ({ id, title: t(id), why: t(`${id}_why`) })), character, id => { character = id; });

function nature() {
  show(0, null, h("h1", {}, t("character")), h("p", {}, t("character_why")), natures(),
    buttons(button(t("back"), who), button(t("next"), brain, true)));
}

/** The same choice later, when everything is already set up. */
function newNature() {
  character = pc.character;
  const wrong = h("p", { class: "bad", role: "alert" });
  const save = button(t("save"), async () => {
    try { await invoke("set_character", { id: character }); } catch (why) { wrong.textContent = String(why); return; }
    pc.character = character;
    play();
  }, true);
  show(5, null, h("h1", {}, t("character")), h("p", {}, t("character_why")), natures(), h("p", { class: "soft" }, t("character_when")), wrong,
    buttons(button(t("back"), play), save));
}

function brain() {
  const names = { "gemma-4-e2b": "gemma", "qwen3.5-2b": "qwen" };
  const local = pc.models.map(model => ({
    id: `local:${model.name}`, title: t(names[model.name]), why: t(`${names[model.name]}_why`), size: size(model.bytes),
    tag: model.name === pc.advised, off: model.fits ? null : t("too_small"),
  }));
  const cloud = CLOUDS.map(id => ({ id, title: t(id), why: t(`${id}_why`), off: id === "google" && chosen.player !== "adult" ? t("google_no") : null }));
  const cards = [...local, { id: "without", title: t("without"), why: t("without_why"), tag: !pc.advised }];
  const now = () => chosen.provider === "local" ? `local:${chosen.local_model}` : chosen.provider;
  if (![...cards, ...cloud].some(card => card.id === now() && !card.off)) {
    Object.assign(chosen, pc.advised ? { provider: "local", local_model: pc.advised } : { provider: "without" });
  }
  const choose = id => {
    const [provider, model] = id.split(":");
    chosen.provider = provider;
    if (model) chosen.local_model = model;
  };
  show(1, null, h("h1", {}, t("brain")), h("p", {}, t("brain_why")), choices("brain", cards, now(), choose),
    h("details", { open: CLOUDS.includes(chosen.provider) }, h("summary", {}, t("cloud")), choices("brain", cloud, now(), choose)),
    buttons(button(t("back"), nature), button(t("next"), () => CLOUDS.includes(chosen.provider) ? parent() : ready(), true)));
}

async function parent() {
  const provider = chosen.provider;
  const there = await invoke("has_key", { provider }).catch(() => false);
  const zeroNeeded = provider === "openai" && chosen.player === "under13";
  // What was agreed for one provider and one age says nothing about another.
  const asBefore = provider === pc.settings.provider && chosen.player === pc.settings.player;
  const agree = h("input", { type: "checkbox", checked: asBefore && !!pc.settings.parent_agreed });
  const zero = h("input", { type: "checkbox", checked: asBefore && !!pc.settings.zero_retention });
  const key = h("input", { type: "password", id: "key", autocomplete: "off", spellcheck: "false" });
  const wrong = h("p", { class: "bad", role: "alert" });
  const go = button(t("next"), async () => {
    chosen.parent_agreed = agree.checked;
    chosen.zero_retention = zero.checked;
    if (key.value.trim()) {
      try { await invoke("save_key", { provider, key: key.value }); } catch { wrong.textContent = t("key_bad"); return; }
      key.value = "";
    }
    ready();
  }, true);
  const update = () => { go.disabled = !agree.checked || zeroNeeded && !zero.checked || !there && !key.value.trim(); };
  [agree, zero].forEach(box => box.addEventListener("change", update));
  key.addEventListener("input", update);
  show(1, null, h("h1", {}, t("parent")),
    h("div", { class: "box" }, h("h2", {}, t("goes_out")), h("ul", {}, h("li", {}, t("goes_text")), h("li", {}, t("goes_memory")), h("li", {}, h("b", {}, t("goes_not")))),
      h("p", {}, t(`keeps_${provider}`))),
    h("label", { class: "agree" }, agree, h("span", {}, t("agree"))),
    zeroNeeded && h("label", { class: "agree" }, zero, h("span", {}, t("zero"))),
    h("h2", {}, h("label", { for: "key" }, `${t("key")}, ${t(provider)}`)), key,
    h("p", { class: "soft" }, there ? t("key_there") : t("key_why")), wrong,
    buttons(button(t("back"), brain), go));
  update();
}

async function ready() {
  pc = await invoke("look");
  const { refusal, size: need } = await invoke("check", { settings: chosen });
  if (refusal) return parent();
  const room = pc.free == null || pc.free >= need.disk;
  const launcher = pc.launcher === "found";
  const can = room && launcher;
  show(2, can ? "ready_line" : null, h("h1", {}, t(can ? "ready" : "not_ready")),
    h("div", { class: "box" },
      h("p", {}, h("b", {}, `${t("r_download")}: `), need.download ? size(need.download) : t("r_nothing")),
      pc.free != null && h("p", { class: room ? "" : "bad" }, `${t("r_free")}: ${size(pc.free)}, ${t("r_need")}: ${size(need.disk)}. `, !room && t("no_space")),
      h("p", { class: launcher ? "" : "bad" }, t(launcher ? "launcher_yes" : "launcher_no")),
      launcher && h("p", {}, t("close_game"))),
    h("p", { class: "soft" }, t("rules"), " ", h("button", { class: "link", type: "button", onclick: licenses }, t("licenses"))),
    buttons(button(t("back"), brain), can ? button(t("install"), work, true) : button(t("again"), ready, true)));
}

async function licenses() {
  const text = await (await fetch("licenses.txt")).text();
  show(2, null, h("h1", {}, t("licenses")), h("pre", { class: "box", tabindex: "0" }, text), buttons(button(t("back"), ready, true)));
}

async function work() {
  const bar = h("progress", { max: "1", value: "0", "aria-label": t("working") });
  const now = h("p", { "aria-live": "polite" });
  const how = h("p", { class: "soft" });
  const foot = buttons(button(t("stop"), () => invoke("pause")));
  show(3, "working_line", h("h1", {}, t("working")), now, bar, how, h("p", { class: "soft" }, t("can_stop")), foot);
  const quiet = await listen("step", ({ payload: step }) => {
    if (step.at === "download") {
      now.textContent = t(step.name);
      bar.value = step.have / step.all;
      how.textContent = `${size(step.have)} / ${size(step.all)}`;
    } else if (step.at === "unpack") {
      how.textContent = t("unpack");
    } else {
      bar.value = 1;
      how.textContent = "";
      now.textContent = t(step.at === "done" ? "wake" : "to_game");
    }
  });
  try {
    await invoke("set_up", { settings: chosen, character });
    pc = await invoke("look");
    test();
  } catch (why) {
    const stopped = why === "stopped";
    now.textContent = t(stopped ? "stopped" : "failed");
    now.className = stopped ? "" : "bad";
    how.replaceChildren(stopped ? "" : h("details", {}, h("summary", {}, t("details")), h("span", {}, String(why))));
    foot.replaceChildren(button(t("back"), ready), button(t("go_on"), work, true));
  } finally {
    quiet();
  }
}

let playing;
async function speak(text, mood) {
  playing?.pause();
  const sound = await invoke("say", { text, lang: code, mood });
  if (!sound.byteLength) return;
  const address = URL.createObjectURL(new Blob([sound], { type: "audio/wav" }));
  playing = new Audio(address);
  const quiet = () => { cat.classList.remove("talks"); URL.revokeObjectURL(address); };
  playing.addEventListener("play", () => cat.classList.add("talks"));
  playing.addEventListener("pause", quiet);
  await playing.play().catch(quiet);
}

function test() {
  const moods = [["calm", "спокойно"], ["joy", "радость"], ["afraid", "испуг"], ["grumpy", "ворчит"], ["purr", "мурчит"]];
  const heard = h("p", { role: "status" });
  const answer = h("p", { role: "status" });
  const hold = button(t("hold"), () => {});
  hold.classList.add("main");
  let opened;         // the microphone, from the press until the words are there
  let ending = false;
  const begin = event => {
    if (opened || event.type === "keydown" && ![" ", "Enter"].includes(event.key) || event.repeat) return;
    event.preventDefault();
    playing?.pause();
    cat.classList.add("listens");
    hold.textContent = t("listening");
    opened = invoke("hear_start");
    opened.catch(end);
  };
  const end = async () => {
    cat.classList.remove("listens");
    hold.textContent = t("hold");
    if (!opened || ending) return;
    ending = true;
    // The button may be released before the microphone has opened. Then it would stay open for nobody.
    const got = await opened.then(() => invoke("hear_stop")).catch(() => ({ problem: "no_microphone" }));
    opened = undefined;
    ending = false;
    const place = got.problem === "not_allowed" && pc.system === "macos" ? "not_allowed_mac" : got.problem;
    heard.className = got.problem ? "bad" : "good";
    heard.textContent = got.problem ? t(place) : `${t("heard")} ${got.text}`;
  };
  hold.addEventListener("pointerdown", event => { hold.setPointerCapture(event.pointerId); begin(event); });
  ["pointerup", "pointercancel", "keyup", "blur"].forEach(name => hold.addEventListener(name, () => end()));
  hold.addEventListener("keydown", begin);
  const ask = button(t("ask_him"), async () => {
    ask.disabled = true;
    answer.className = "soft";
    answer.textContent = t("thinking");
    try {
      const said = await invoke("try_brain", { system: t("role"), user: t("ask_him") });
      answer.className = "";
      answer.textContent = said;
      speak(said, "спокойно");
    } catch (why) {
      answer.className = "bad";
      answer.textContent = `${t("brain_bad")}: ${why}`;
    }
    ask.disabled = false;
  });
  show(4, "test_line", h("h1", {}, t("test")),
    h("h2", {}, t("test_voice")), h("div", { class: "buttons", style: null }, moods.map(([name, mood]) => button(t(`m_${name}`), () => speak(t(`s_${name}`), mood)))),
    h("h2", {}, t("test_ears")), h("p", { class: "soft" }, t("mic_ask")), h("div", {}, hold), heard,
    pc.settings.provider !== "without" && [h("h2", {}, t("test_brain")), h("div", {}, ask), answer],
    buttons(button(t("to_play"), play, true)));
}

function play() {
  chosen = { ...pc.settings };
  character = pc.character;
  const thinks = pc.settings.provider === "local" ? (pc.settings.local_model.startsWith("gemma") ? "gemma" : "qwen") : pc.settings.provider;
  show(5, "play_line", tongues(), h("h1", {}, t("play")),
    h("ol", {}, h("li", {}, t("play_1")), h("li", {}, t("play_2")), h("li", {}, t("play_3")), h("li", {}, t("play_4a"), " ", h("kbd", {}, "V"), " ", t("play_4b"))),
    h("p", { class: "soft" }, t("memory")),
    h("div", { class: "box" }, h("p", {}, `${t("now_thinks")} `, h("b", {}, t(thinks))),
      h("p", {}, `${t("now_is")} `, h("b", {}, t(pc.character)), ". ", h("button", { class: "link", type: "button", onclick: newNature }, t("change_character"))),
      h("p", {}, h("button", { class: "link", type: "button", onclick: () => gate(who) }, t("change"))),
      h("p", {}, h("button", { class: "link", type: "button", onclick: test }, t("check_again"))),
      h("p", {}, h("button", { class: "link", type: "button", onclick: () => gate(remove) }, t("remove")))),
    buttons(button(t("quit"), () => invoke("leave"), true)));
}

/** Keeps a small child from changing the adult's choice by accident. It is not a lock. */
function gate(then) {
  const [a, b] = [6 + Math.floor(Math.random() * 4), 12 + Math.floor(Math.random() * 7)];
  const field = h("input", { type: "text", inputmode: "numeric", id: "gate", autocomplete: "off" });
  const wrong = h("p", { class: "bad", role: "alert" });
  const go = () => { if (Number(field.value) === a * b) then(); else wrong.textContent = t("gate_bad"); };
  field.addEventListener("keydown", event => { if (event.key === "Enter") go(); });
  show(5, null, h("h1", {}, h("label", { for: "gate" }, `${t("gate")} ${a} × ${b}?`)), field, wrong, buttons(button(t("back"), play), button(t("next"), go, true)));
  field.focus();
}

function remove() {
  const worlds = h("input", { type: "checkbox" });
  const wrong = h("p", { class: "bad", role: "alert" });
  const go = button(t("remove"), async () => {
    go.disabled = true;
    wrong.className = "soft";
    wrong.textContent = t("removing");
    try {
      const { worlds: kept, keys_left: keysLeft } = await invoke("remove", { withWorlds: worlds.checked });
      const mac = pc.system === "macos";
      show(-1, null, h("h1", {}, t("removed")), kept && h("p", {}, t("worlds_kept"), " ", h("b", {}, kept)),
        keysLeft && h("p", {}, t(mac ? "keys_left_mac" : "keys_left")), h("p", {}, t(mac ? "removed_mac" : "removed_win")),
        buttons(mac && button(t("show_it"), () => invoke("show_program")), button(t("quit"), () => invoke("leave"), true)));
    } catch (why) {
      go.disabled = false;
      wrong.className = "bad";
      wrong.replaceChildren(t("remove_bad"), h("details", {}, h("summary", {}, t("details")), h("span", {}, String(why))));
    }
  });
  show(5, "remove_line", h("h1", {}, t("remove_h")), h("p", {}, t("remove_what")), h("p", {}, t("close_game")),
    h("label", { class: "agree" }, worlds, h("span", {}, t("worlds_too"))), wrong, buttons(button(t("back"), play), go));
}

document.documentElement.lang = code;
draw(cat);
cat.setAttribute("aria-label", t("hello"));
document.getElementById("credit").textContent = t("credit");
pc = await invoke("look");
chosen = { ...pc.settings };
character = pc.character;
if (!pc.installed && pc.advised) Object.assign(chosen, { provider: "local", local_model: pc.advised });
if (pc.installed && !pc.must_move) play(); else hello();
