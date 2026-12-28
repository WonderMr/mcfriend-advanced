// A small black cat, drawn here from a grid: K fur, E eye, P pupil, N nose, L eyelid row, M mouth.
const GRID = [
  "................",
  "..KK......KK....",
  "..KKK....KKK....",
  "..KIKK..KKIK....",
  "..KKKKKKKKKK....",
  ".KKKKKKKKKKKK...",
  ".KKKKKKKKKKKK...",
  ".KEPEKKKKEPEK...",
  ".KEPEKKKKEPEK...",
  ".KKKKKNNKKKKK...",
  "WKKKKKKKKKKKKW..",
  ".KKKKKKKKKKKK...",
  "..KKKKKKKKKK....",
  "...KKKKKKKK.....",
  "................",
  "................",
];
const COLORS = { K: "#0f1118", I: "#5b4650", E: "#f2c230", P: "#0f1118", N: "#c9808a", W: "#6b7186" };

export function draw(svg) {
  const cell = (x, y, color, name) => {
    const rect = document.createElementNS("http://www.w3.org/2000/svg", "rect");
    for (const [key, value] of Object.entries({ x: x + 1, y, width: 1.02, height: 1.02, fill: color })) rect.setAttribute(key, value);
    if (name) rect.setAttribute("class", name);
    svg.append(rect);
  };
  GRID.forEach((row, y) => [...row].forEach((sign, x) => {
    if (sign !== ".") cell(x, y, COLORS[sign], y < 4 ? "ear" : "");
  }));
  for (const x of [2, 3, 4, 9, 10, 11]) for (const y of [7, 8]) cell(x, y, "#23262f", "lid");
  for (const x of [6, 7]) cell(x, 11, "#c9808a", "mouth");
}
