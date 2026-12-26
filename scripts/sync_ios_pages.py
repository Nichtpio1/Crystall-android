"""Copies the pages that Crystall for iPhone and iPad and Crystall for Android share, and changes what differs here.

    python scripts/sync_ios_pages.py <folder of crystall-ios>

Every change below must still find its place in the page, so a page that changed a lot over there is noticed."""
import json, re, sys
from pathlib import Path

ios = Path(sys.argv[1]) / "Natives" / "resources"
out = Path(__file__).resolve().parent.parent / "app_pojavlauncher/src/main/assets/crystall"
out.mkdir(parents=True, exist_ok=True)

for name in ["browse.html", "browse.js", "events.css", "events.js", "focusring.js", "report.js", "wallpaper.html", "worldview.html", "worldview.js",
             "worldview-worker.js"] + [p.name for p in ios.glob("event-*.png")]:
    # Checkouts on Windows may differ in line ends only: that is no change
    plain = lambda file: file.read_bytes().replace(b"\r\n", b"\n") if file.exists() else None
    if name.endswith(".png"):
        (out / name).write_bytes((ios / name).read_bytes())
    elif plain(ios / name) != plain(out / name):
        (out / name).write_bytes(plain(ios / name))


def change(text, *pairs):
    for old, new in pairs:
        if old not in text:
            sys.exit("Not found any more: " + old[:90])
        text = text.replace(old, new)
    return text


# Over there these pages are files, here they come from an address of their own, so "self" is what they may load
page = (out / "browse.html").read_text(encoding="utf-8")
(out / "browse.html").write_text(change(page, ("style-src 'unsafe-inline'; img-src https: data:", "style-src 'self' 'unsafe-inline'; img-src 'self' https: data:")),
                                 encoding="utf-8", newline="\n")


def between(text, start, end, new):
    a = text.index(start)
    return text[:a] + new + text[text.index(end, a):]


home = (ios / "home.html").read_text(encoding="utf-8")

# Android runs Java at full speed: which Java, instead of JIT
home = between(home, '<div class="stat">\n      <span class="sl"><svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linejoin="round"><path d="M9 1.5',
               '<button class="stat" data-action="installMod">',
               '''<button class="stat" data-action="java">
      <span class="sl"><svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linejoin="round" stroke-linecap="round"><path d="M2.500 6h9v4.500a3 3 0 0 1-3 3h-3a3 3 0 0 1-3-3z"/><path d="M11.500 7h1a1.800 1.800 0 0 1 0 3.600h-1M5.500 1.500v2M8.500 1.500v2"/></svg>Java</span>
      <span class="sv"><span class="dot ok" id="sJitDot"></span><span id="sJit">–</span></span><span class="ss" id="sJitSub">&nbsp;</span>
    </button>
    ''')
home = change(home,
              ('text("sJit", data.jit ? t("jitOn") : t("jitOff"));', 'text("sJit", (data.java && data.java.name) || t("auto"));'),
              ('text("sJitSub", data.jit ? t("jitOnSub") : t("jitLater"));', 'text("sJitSub", (data.java && data.java.sub) || t("jitOnSub"));'),
              ('$("sJitDot").className = "dot" + (data.jit ? " ok" : "");', ''),
              ('/iPhone/.test(navigator.userAgent) ? "iPhone" : "iPad"', '/^de/.test(navigator.language) ? "Gerät" : "device"'),
              ('href="https://github.com/Nichtpio1/crystall-ios"', 'href="https://github.com/Nichtpio1/Crystall-android"'),
              # Only what this version can do
              ('<section>\n    <div class="head"><h2 data-t="devices">', '<section id="devSec" hidden>\n    <div class="head"><h2 data-t="devices">'),
              ('if (data.counts) $("vVersions")', '''var can = data.can || [];
    Array.prototype.forEach.call(document.querySelectorAll('.devs .sc, .sc[data-action="benchmark"]'), function (b) { b.hidden = can.indexOf(b.getAttribute("data-action")) < 0; });
    $("devSec").hidden = !document.querySelector(".devs .sc:not([hidden])");
    if (data.counts) $("vVersions")'''),
              ('data-action="screenshots" data-t="seeAll"', 'data-action="screenshots" data-t="seeAll"'))
home = home.replace("</style>\n</head>", "  .sc[hidden] { display: none !important; }\n</style>\n</head>", 1)

LINES = {
    "en": (["The Auto renderer uses MobileGlues, which fits nearly every phone. If a mod or an old version looks wrong, try another one in the profile.",
            "If the game closes by itself while loading, give it a little less memory in the settings. Android stops apps that use too much.",
            "A render distance of 6 to 8 chunks keeps the game smooth on most phones.",
            "Something crashes or freezes? “Report” sends it to us with the log. When a version runs well, tell others there too.",
            "“Mods & more” finds mods, shaders, resource packs and worlds on Modrinth and CurseForge and installs what they need with them.",
            "A Bluetooth or USB mouse, keyboard or game controller works in the game.",
            "Each profile can have its own game folder, so mods for different versions don't get mixed up.",
            "In “Touch controls” you can move, resize and add your own touch buttons.",
            "Lower the resolution in the settings if the game stutters or the phone gets hot."],
           [["Crystall for Android", "Home, the mod browser, profiles, the World Viewer and the looks for the events come from Crystall for iPhone and iPad. This is a first beta: tell us on Discord what breaks.", "beta"],
            ["No JIT, no re-signing", "Android lets Java run at full speed by itself. Install Crystall once and play."],
            ["World Viewer", "Fly through your own worlds in 3D without starting Minecraft, from every version, Classic to the newest: X-ray for ores, slice the world open, full bright, photos. You find it under Shortcuts.", "beta"],
            ["A look for every event", "Snow at Christmas, fireworks at New Year, hearts on Valentine's Day, a haunted house at Halloween and more. Off switch: Settings › Crystall › Events."],
            ["Your own background", "Tap the picture button on the banner to put a photo, GIF, video or live wallpaper behind Crystall."]]),
    "de": (["Der automatische Renderer nimmt MobileGlues, das passt zu fast jedem Handy. Sieht eine Mod oder alte Version falsch aus, probier im Profil einen anderen.",
            "Schließt sich das Spiel beim Laden von selbst, gib ihm in den Einstellungen etwas weniger Speicher. Android beendet Apps, die zu viel brauchen.",
            "Mit einer Sichtweite von 6 bis 8 Chunks läuft das Spiel auf den meisten Handys flüssig.",
            "Etwas stürzt ab oder friert ein? „Melden“ schickt es uns mit dem Log. Läuft eine Version gut, sag es dort auch den anderen.",
            "„Mods & mehr“ findet Mods, Shader, Ressourcenpakete und Welten auf Modrinth und CurseForge und installiert gleich mit, was sie brauchen.",
            "Maus, Tastatur und Controller funktionieren im Spiel, über Bluetooth oder USB.",
            "Jedes Profil kann einen eigenen Spielordner haben. So kommen Mods für verschiedene Versionen nicht durcheinander.",
            "In der „Touch-Steuerung“ kannst du Tasten verschieben, vergrößern und eigene hinzufügen.",
            "Ruckelt das Spiel oder wird das Handy heiß, stell in den Einstellungen die Auflösung niedriger."],
           [["Crystall für Android", "Startseite, Mod-Suche, Profile, Welt-Ansicht und die Looks zu den Events kommen von Crystall für iPhone und iPad. Das ist eine erste Beta: Sag uns auf Discord, was kaputtgeht.", "Beta"],
            ["Kein JIT, kein Neu-Signieren", "Android lässt Java von selbst mit voller Geschwindigkeit laufen. Einmal installieren und spielen."],
            ["Welt-Ansicht", "Flieg in 3D durch deine eigenen Welten, ohne Minecraft zu starten, aus jeder Version, Classic bis zur neuesten: Röntgen für Erze, Welt aufschneiden, ganz hell, Fotos. Du findest sie im Schnellzugriff.", "Beta"],
            ["Ein Look für jedes Event", "Schnee zu Weihnachten, Feuerwerk zu Neujahr, Herzen am Valentinstag, ein Spukhaus an Halloween und mehr. Ausschalten: Einstellungen › Crystall › Events."],
            ["Dein eigener Hintergrund", "Tippe auf den Bild-Knopf im Banner, um ein Foto, GIF, Video oder einen Live-Hintergrund hinter Crystall zu legen."]]),
}
at = 0
for lang in ("en", "de"):
    at = home.index("    " + lang + ": {", at)
    tips, news = LINES[lang]
    for key, rows, end in (("tips", tips, "\n      ],"), ("news", news, "\n      ]\n")):
        a = home.index("      " + key + ": [", at)
        b = home.index(end, a) + len(end)
        home = home[:a] + "      " + key + ": [\n" + ",\n".join("        " + json.dumps(r, ensure_ascii=False) for r in rows) + end + home[b:]
(out / "home.html").write_text(home, encoding="utf-8", newline="\n")

for page in out.glob("*.html"):
    text = page.read_text(encoding="utf-8")
    if re.search(r"SideStore|StikDebug|AltStore", text):
        sys.exit(page.name + " still talks about iOS")
print("ok", len(list(out.iterdir())), "files")
