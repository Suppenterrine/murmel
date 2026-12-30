// Setzt die Store-Bilder zusammen: node android/store/bilder.mjs <Ordner mit Rohbildern>
// Die Rohbilder macht StoreScreens.kt auf dem Handy (siehe PLAY-STORE.md).
import { chromium } from "@playwright/test";
import { existsSync } from "node:fs";
import { fileURLToPath, pathToFileURL } from "node:url";
import { resolve } from "node:path";

const raw = process.argv[2];
const here = fileURLToPath(new URL(".", import.meta.url));

const SCREENS = [
  ["chat", "Sprich. Murmel schreibt mit."],
  ["start", "Bleibt auf deinem Handy"],
  ["modelle", "Vier Modelle, du hast die Wahl"],
  ["farben", "Hell, dunkel und fünf Farben", true],
];
const DEVICES = [
  // Zuletzt: Höhe der Statusleiste in Prozent der Bildbreite, sie wird abgeschnitten.
  ["phone", 1080, 1920, "hoch", "phone", 8.9],
  ["tablet7", 1080, 1920, "hoch", "tablet", 6],
  ["tablet10", 1920, 1080, "quer", "tablet", 2.6],
];

// Edge ist auf jedem Windows da, Playwrights eigener Browser nicht.
const browser = await chromium.launch({ channel: "msedge" });
const page = await browser.newPage();

async function shoot(name, width, height, values) {
  await page.setViewportSize({ width, height });
  const url = pathToFileURL(resolve(here, "bilder.html"));
  url.search = new URLSearchParams(values);
  await page.goto(url.href);
  await page.evaluate(() => document.fonts.ready);
  await page.screenshot({ path: resolve(here, "bilder", `${name}.png`) });
  console.log(name);
}

await shoot("symbol-512", 512, 512, { art: "symbol" });
await shoot("grafik-1024x500", 1024, 500, {
  art: "grafik",
  titel: "Murmel",
  text: "Sprechen statt tippen",
});
for (const [device, width, height, art, geraet, oben] of raw ? DEVICES : []) {
  for (const [i, [screen, titel, hell]] of SCREENS.entries()) {
    const file = resolve(raw, `${device}-${screen}.png`);
    if (!existsSync(file)) throw new Error(`Rohbild fehlt: ${file}`);
    await shoot(`${device}-${i + 1}-${screen}`, width, height, {
      art,
      titel: device === "phone" ? titel : titel.replace("Handy", "Gerät"),
      bild: pathToFileURL(file).href,
      geraet,
      oben,
      ...(hell && { hell }),
    });
  }
}
await browser.close();
