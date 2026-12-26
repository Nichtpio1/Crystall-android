// The frame around Crystall's pages: the bar, the questions and lists that pop up, the progress of downloads, and the way
// from the pages to the app (CrystallNative, see CrystallBridge.java) and back.
(function () {
  "use strict";
  var TEXT = {
    en: { report: "Report", crashGame: "Minecraft closed by itself", crashApp: "Crystall closed by itself", crashText: "Would you like to report it? You can look at the log before it is sent. It helps to fix it.",
      home: "Home", mods: "Mods", profiles: "Profiles", settings: "Settings", cancel: "Cancel", ok: "OK", close: "Close", accounts: "Accounts",
      bench: "Benchmark", benchNote: "Flies through a world of its own and measures how fast your settings and shader packs are. Afterwards your settings are back, or you take the ones you like best.", benchSettings: "Settings to try", benchPacks: "Shader packs", benchPlain: "{n} chunks, no clouds or shadows", benchFancy: "{n} chunks, everything on", benchLength: "How long each one is measured", benchShort: "Short", benchNormal: "Normal", benchLong: "Long", benchStart: "Start", benchTakes: "Takes about {n} minutes once the game is open. Your own settings are always measured first.", benchLast: "Last result, {d}", benchFps: "{a} / {b} FPS", benchFpsNote: "FPS on average, and in the slowest moments.", benchHot: "The device got hot, which makes it slower. Let it cool down for a fair comparison.", benchClosed: "Game closed here", benchPrepare: "Preparing the world",
      pc: "My PC", pcNote: "See worlds, screenshots and mods in Crystall for Windows or Mac and copy them. Both have to be in the same Wi-Fi, and Crystall has to be open here.", pcOn: "Let my PC find this device", pcDay: "Pairings end after a day", pcAt: "Not found? Type this in on the PC", pcSeen: "Last here: {d}", pcGone: "Remove", pcBlock: "Block", pcFree: "Unblock", pcBlocked: "Blocked", pcAsk: "What should happen with “{n}”?", pcNone: "No PC is paired yet. Choose this device on the PC and type its six digits here.", pcGet: "Get Crystall for Windows",
      addAccount: "Sign in with Microsoft", accountNote: "Crystall needs a Minecraft: Java Edition account that you own.", remove: "Remove", removeAccount: "Remove {n} from Crystall?",
      microsoft: "Microsoft account", demo: "Demo account", expired: "Sign in again", background: "Background", bgPick: "Photo, GIF or video…", bgNone: "Default", aurora: "Aurora", nebula: "Nebula", silk: "Silk",
      overworld: "Overworld", winter: "Winter night", shots: "Screenshots", share: "Share", del: "Delete", delShot: "Delete this screenshot?", updateNone: "Crystall is up to date.", updateNew: "Crystall {v} is out",
      updateGet: "Update now", updateLater: "Later", updateReady: "It is loaded already. Crystall closes for the installation; open it again afterwards.", updateFail: "Could not look for updates. Is the device online?", choose: "Change profile", wait: "Something is still being downloaded or installed.",
      bestTitle: "Best settings", bestUse: "Use these", bestText: "Crystall sets these for this device:\n\nResolution: {r} %\nMemory for Minecraft: {m} MB\nRender distance in “{p}”: {d} chunks\n\nYou can change all of it again later.",
      bestDone: "Settings changed", working: "Working…" },
    de: { report: "Melden", crashGame: "Minecraft hat sich von selbst geschlossen", crashApp: "Crystall hat sich von selbst geschlossen", crashText: "Möchtest du es melden? Du kannst das Log ansehen, bevor es gesendet wird. Es hilft, den Fehler zu beheben.",
      home: "Start", mods: "Mods", profiles: "Profile", settings: "Einstellungen", cancel: "Abbrechen", ok: "OK", close: "Schließen", accounts: "Konten",
      bench: "Benchmark", benchNote: "Fliegt durch eine eigene Welt und misst, wie schnell deine Einstellungen und Shader sind. Danach sind deine Einstellungen zurück, oder du nimmst die, die dir am besten gefallen.", benchSettings: "Einstellungen", benchPacks: "Shader", benchPlain: "{n} Chunks, ohne Wolken und Schatten", benchFancy: "{n} Chunks, alles an", benchLength: "So lange wird jeweils gemessen", benchShort: "Kurz", benchNormal: "Normal", benchLong: "Lang", benchStart: "Starten", benchTakes: "Dauert etwa {n} Minuten, sobald das Spiel offen ist. Deine eigenen Einstellungen werden immer zuerst gemessen.", benchLast: "Letztes Ergebnis, {d}", benchFps: "{a} / {b} FPS", benchFpsNote: "FPS im Durchschnitt und in den langsamsten Momenten.", benchHot: "Das Gerät wurde heiß und dadurch langsamer. Lass es für einen fairen Vergleich abkühlen.", benchClosed: "Hier ging das Spiel zu", benchPrepare: "Die Welt wird vorbereitet",
      pc: "Mein PC", pcNote: "Welten, Screenshots und Mods in Crystall für Windows oder Mac ansehen und kopieren. Beide müssen im selben WLAN sein, und Crystall muss hier offen sein.", pcOn: "Mein PC darf dieses Gerät finden", pcDay: "Kopplungen enden nach einem Tag", pcAt: "Nicht gefunden? Tippe das am PC ein", pcSeen: "Zuletzt hier: {d}", pcGone: "Entfernen", pcBlock: "Blockieren", pcFree: "Freigeben", pcBlocked: "Blockiert", pcAsk: "Was soll mit „{n}“ passieren?", pcNone: "Noch kein PC gekoppelt. Wähle dieses Gerät am PC aus und tippe seine sechs Ziffern hier ein.", pcGet: "Crystall für Windows holen",
      addAccount: "Mit Microsoft anmelden", accountNote: "Crystall braucht ein Konto, dem Minecraft: Java Edition gehört.", remove: "Entfernen", removeAccount: "{n} aus Crystall entfernen?",
      microsoft: "Microsoft-Konto", demo: "Demo-Konto", expired: "Neu anmelden", background: "Hintergrund", bgPick: "Foto, GIF oder Video…", bgNone: "Standard", aurora: "Polarlicht", nebula: "Nebel", silk: "Seide",
      overworld: "Oberwelt", winter: "Winternacht", shots: "Screenshots", share: "Teilen", del: "Löschen", delShot: "Diesen Screenshot löschen?", updateNone: "Crystall ist aktuell.", updateNew: "Crystall {v} ist da",
      updateGet: "Jetzt aktualisieren", updateLater: "Später", updateReady: "Es ist schon geladen. Crystall schließt sich für die Installation, öffne es danach wieder.", updateFail: "Konnte nicht nach Updates suchen. Ist das Gerät online?", choose: "Profil wechseln", wait: "Es wird noch etwas heruntergeladen oder installiert.",
      bestTitle: "Beste Einstellungen", bestUse: "Übernehmen", bestText: "Das stellt Crystall für dieses Gerät ein:\n\nAuflösung: {r} %\nSpeicher für Minecraft: {m} MB\nSichtweite in „{p}“: {d} Chunks\n\nDu kannst alles später wieder ändern.",
      bestDone: "Einstellungen geändert", working: "Moment…" }
  };
  var ICONS = {
    home: '<path d="M4 12 13 4.500 22 12"/><path d="M6.500 10.500V21h13V10.500"/><path d="M11 21v-5.500h4V21"/>',
    mods: '<path d="M13 3 22 8v10l-9 5-9-5V8z"/><path d="M4 8l9 5 9-5M13 13v10"/>',
    profiles: '<rect x="4" y="4" width="8" height="8" rx="2"/><rect x="14.500" y="4" width="8" height="8" rx="2"/><rect x="4" y="14.500" width="8" height="8" rx="2"/><rect x="14.500" y="14.500" width="8" height="8" rx="2"/>',
    settings: '<circle cx="13" cy="13" r="3.200"/><path d="M13 3v2.500M13 20.500V23M3 13h2.500M20.500 13H23M5.900 5.900l1.800 1.800M18.300 18.300l1.800 1.800M5.900 20.100l1.800-1.800M18.300 7.700l1.800-1.800"/>'
  };
  var PAGES = { home: "home.html", mods: "browse.html", profiles: "profiles.html", settings: "settings.html" };
  var CHEVRON = '<svg class="chev" viewBox="0 0 8 13"><path d="M1.5 1.5 6.5 6.5 1.5 11.500" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>';
  var $ = function (id) { return document.getElementById(id); };
  var frames = {}, current = "", waiting = {}, lastId = 0, home = null, shut = null, toastTimer = 0;

  var Host = window.CrystallHost = { lang: /^de/i.test(navigator.language) ? "de" : "en" };
  function t(key, map) {
    var s = (TEXT[Host.lang] || TEXT.en)[key] || TEXT.en[key] || key;
    return s.replace(/\{(\w)\}/g, function (all, k) { return map && map[k] != null ? map[k] : all; });
  }
  function el(tag, cls, text) {
    var e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  }

  // ---------------- to the app and back ----------------
  function native(action, more) {
    var message = {}, id = ++lastId;
    for (var k in more || {}) message[k] = more[k];
    message.action = action;
    return new Promise(function (ok, no) {
      waiting[id] = [ok, no];
      window.CrystallNative.post(id, JSON.stringify(message));
    });
  }
  Host.native = native;
  Host.reply = function (id, good, value) {
    var who = waiting[id];
    delete waiting[id];
    if (who) who[good ? 0 : 1](good ? value : new Error(value));
  };
  // Something changed in the app (a profile, an account, a finished download)
  var again = 0;
  Host.refresh = function () {
    clearTimeout(again);
    again = setTimeout(function () {
      native("home").then(function (data) {
        home = data;
        var relang = Host.lang !== data.lang;
        Host.lang = data.lang;
        if (relang) buildNav();
        behind(data.background, data.scene);
        inPage("home", function (w) { if (w.Crystall) w.Crystall.update(data); });
        inPage("mods", function (w) { look(w, data); if (w.CrystallBrowse && w.CrystallBrowse.refresh) w.CrystallBrowse.refresh(); });
        ["profiles", "settings"].forEach(function (p) { inPage(p, function (w) { look(w, data); if (w.refresh) w.refresh(); }); });
      });
    }, 40);
  };
  function inPage(name, work) {
    var f = frames[name];
    if (f && f.ready) try { work(f.contentWindow); } catch (e) { console.error(e); }
  }
  // Pages other than Home: the look of the event, and see-through over a background
  function look(w, data) {
    var list = w.document.documentElement.classList;
    list.toggle("seethrough", !!data.background);
    Array.prototype.slice.call(list).forEach(function (c) { if (/^ev(-|$)/.test(c)) list.remove(c); });
    if (data.event) list.add("ev", "ev-" + data.event);
  }

  // ---------------- what the pages ask for ----------------
  var here = {
    ready: function () { Host.refresh(); },
    profiles: function () { go("profiles"); },
    newProfile: function () { go("profiles"); inPage2("profiles", function (w) { w.create(); }); },
    settings: function () { go("settings"); },
    java: function () { go("settings"); inPage2("settings", function (w) { w.show("java"); }); },
    installMod: function () { go("mods"); },
    installFabric: function () { go("profiles"); inPage2("profiles", function (w) { w.create("fabric"); }); },
    photo: function (m, from) {
      return native("photo", { data: m.data }).then(function (ok) { from.worldview.saved(!!ok); }, function () { from.worldview.saved(false); });
    },
    switchProfile: chooseProfile,
    selectProfile: function (m) { return native("selectProfile", { key: m.key }).then(Host.refresh); },
    account: accounts,
    background: backgrounds,
    bestSettings: best,
    checkUpdate: update,
    screenshots: function () { shots(); },
    screenshot: function (m) { shot(m.key || m.name); },
    worldViewer: function () { over("worldview.html"); },
    pc: function () { pc(); },
    benchmark: function () { benchmark(); },
    close: function () { closeOver(); }
  };
  Host.send = function (message, from) {
    var f = here[message.action];
    if (f) return Promise.resolve(f(message, from));
    return native(message.action, message);
  };
  Host.go = go;
  // A page may still be loading when it is needed
  function inPage2(name, work) {
    var tries = 0;
    (function look() {
      var f = frames[name];
      if (f && f.ready) return inPage(name, work);
      if (tries++ < 100) setTimeout(look, 50);
    })();
  }

  // ---------------- pages ----------------
  function buildNav() {
    var nav = $("nav");
    nav.textContent = "";
    Object.keys(PAGES).forEach(function (name) {
      var b = el("button", name === current ? "on" : "");
      b.innerHTML = '<svg viewBox="0 0 26 26" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">' + ICONS[name] + "</svg>";
      b.appendChild(el("span", "", t(name)));
      b.onclick = function () { go(name); };
      b.setAttribute("aria-current", name === current ? "page" : "false");
      nav.appendChild(b);
    });
  }
  function go(name) {
    if (!frames[name]) {
      var f = frames[name] = el("iframe");
      f.title = t(name);
      f.addEventListener("load", function () {
        f.ready = true;
        if (home) inPage(name, function (w) { if (name === "home") w.Crystall.update(home); else look(w, home); });
      });
      f.src = PAGES[name];
      $("pages").appendChild(f);
    }
    current = name;
    for (var n in frames) frames[n].classList.toggle("on", n === name);
    buildNav();
  }
  function over(url) {
    var f = el("iframe");
    f.src = url;
    $("over").textContent = "";
    $("over").appendChild(f);
    $("over").hidden = false;
    native("fullscreen", { on: true });
  }
  function closeOver() {
    $("over").textContent = "";
    $("over").hidden = true;
    native("fullscreen", { on: false });
  }
  // The back button of the phone; false lets the app go to the background
  Host.back = function () {
    if (!$("shade").hidden) { shut(); return true; }
    if (!$("over").hidden) { closeOver(); return true; }
    var gone = false;
    inPage(current, function (w) {
      if (current === "mods") gone = modsBack(w);
      else if (w.back) gone = w.back();
    });
    if (gone) return true;
    if (current !== "home") { go("home"); return true; }
    return false;
  };
  function modsBack(w) {
    var open = ["lightbox", "sheet", "detail"].some(function (id) { var e = w.document.getElementById(id); return e && !e.hidden; });
    if (open && w.CrystallBrowse) w.CrystallBrowse.pad("b");
    return !!open;
  }

  // ---------------- background ----------------
  var shown = "";
  function behind(bg, scene) {
    var key = bg ? bg.kind + "|" + bg.url : "";
    document.documentElement.classList.toggle("seethrough", !!bg);
    if (key === shown) return;
    shown = key;
    var box = $("behind"), e;
    box.textContent = "";
    if (!bg) return;
    if (bg.kind === "live") { e = el("iframe"); e.src = "wallpaper.html?w=" + encodeURIComponent(bg.url); e.tabIndex = -1; }
    else if (bg.kind === "video") { e = el("video"); e.muted = e.loop = e.autoplay = e.playsInline = true; e.src = bg.url; }
    else { e = el("img"); e.alt = ""; e.src = bg.url; }
    box.appendChild(e);
  }
  // The app says when it goes to the background, so nothing keeps drawing there
  Host.active = function (on) {
    var e = $("behind").firstChild;
    if (!e) return;
    if (e.play) { if (on) e.play(); else e.pause(); }
    else if (e.contentWindow && e.contentWindow.wallpaper) e.contentWindow.wallpaper[on ? "resume" : "pause"]();
  };

  // ---------------- sheets ----------------
  function sheet(title, build) {
    return new Promise(function (done) {
      var box = $("sheet");
      box.textContent = "";
      box.setAttribute("aria-label", title);
      box.appendChild(el("h3", "", title));
      shut = function (value) { $("shade").hidden = true; box.textContent = ""; done(value); };
      build(box, shut);
      $("shade").hidden = false;
      box.scrollTop = 0;
    });
  }
  function buttons(box, list) {
    var row = el("div", "btns");
    list.forEach(function (b) { var e = el("button", "btn " + (b[2] || ""), b[0]); e.onclick = b[1]; row.appendChild(e); });
    box.appendChild(row);
  }
  // Asks a question; answers true or false
  Host.ask = function (o) {
    return sheet(o.title, function (box, done) {
      if (o.text) box.appendChild(el("p", "long", o.text));
      var list = [[o.no || (o.yes ? t("cancel") : t("ok")), function () { done(false); }]];
      if (o.yes) list.push([o.yes, function () { done(true); }, o.red ? "red" : "main"]);
      buttons(box, list);
    }).then(Boolean);
  };
  // One of a list: [{id, name, sub, icon, on}]; answers the id or undefined
  Host.pick = function (title, items, note) {
    return sheet(title, function (box, done) {
      if (note) box.appendChild(el("p", "", note));
      var card = el("div", "card");
      items.forEach(function (i) {
        var b = el("button", "row"), text = el("span", "t");
        if (i.icon) { var img = el("img", "pix"); img.src = i.icon; img.alt = ""; b.appendChild(img); }
        text.appendChild(el("b", "", i.name));
        if (i.sub) text.appendChild(el("small", "", i.sub));
        b.appendChild(text);
        if (i.on) b.appendChild(el("span", "v", "✓"));
        b.onclick = function () { done(i.id); };
        card.appendChild(b);
      });
      box.appendChild(card);
    });
  };
  Host.toast = function (text) {
    $("toast").textContent = text;
    $("toast").hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { $("toast").hidden = true; }, 3200);
  };
  $("shade").addEventListener("click", function (e) { if (e.target === this) shut(); });

  function chooseProfile() {
    if (!home) return;
    return Host.pick(t("choose"), home.profiles.map(function (p) { return { id: p.key, name: p.name, sub: p.version, icon: p.icon || "icon/grass", on: p.selected }; }))
      .then(function (key) { if (key) return native("selectProfile", { key: key }).then(Host.refresh); });
  }
  function accounts() {
    return native("accounts").then(function (list) {
      return sheet(t("accounts"), function (box, done) {
        var card = el("div", "card");
        list.forEach(function (a) {
          var row = el("div", "row"), pick = el("button", "t"), img = el("img", "pix"), x = el("button", "v", t("remove"));
          img.src = "face?u=" + encodeURIComponent(a.id); img.alt = "";
          img.onerror = function () { img.onerror = null; img.src = "icon/grass"; };
          pick.appendChild(el("b", "", a.name + (a.on ? "  ✓" : "")));
          pick.appendChild(el("small", "", t(a.kind)));
          pick.onclick = function () { done(); native("selectAccount", { id: a.id }).then(Host.refresh); };
          x.onclick = function () {
            Host.ask({ title: t("removeAccount", { n: a.name }), yes: t("remove"), red: true }).then(function (yes) {
              return yes && native("removeAccount", { id: a.id });
            }).then(function () { Host.refresh(); accounts(); });
          };
          row.appendChild(img); row.appendChild(pick); row.appendChild(x);
          card.appendChild(row);
        });
        if (list.length) box.appendChild(card);
        else box.appendChild(el("p", "", t("accountNote")));
        buttons(box, [[t("close"), function () { done(); }], [t("addAccount"), function () { done(); native("signIn"); }, "main"]]);
      });
    });
  }
  // Crystall for Windows and Mac: whether it may find this device, and who is paired
  function pc() {
    return native("pcLink").then(function (now) {
      return sheet(t("pc"), function (box, done) {
        box.appendChild(el("p", "", t("pcNote")));
        var card = el("div", "card");
        function toggle(name, on, change) {
          var row = el("label", "row"), text = el("span", "t"), i = el("input", "switch");
          text.appendChild(el("b", "", name));
          i.type = "checkbox"; i.checked = on; i.onchange = function () { change(i.checked); };
          row.appendChild(text); row.appendChild(i); card.appendChild(row);
        }
        toggle(t("pcOn"), now.on, function (on) { native("pcOn", { on: on }).then(function () { done(); pc(); }); });
        if (now.on && now.address) {
          var at = el("div", "row"), text = el("span", "t");
          text.appendChild(el("b", "", now.address)); text.appendChild(el("small", "", t("pcAt")));
          at.appendChild(text); card.appendChild(at);
        }
        if (now.pcs.length) toggle(t("pcDay"), now.day, function (on) { native("pcDay", { on: on }); });
        box.appendChild(card);
        if (now.pcs.length) {
          var all = el("div", "card");
          now.pcs.forEach(function (p) {
            var b = el("button", "row"), text = el("span", "t");
            text.appendChild(el("b", "", p.name));
            text.appendChild(el("small", "", p.blocked ? t("pcBlocked") : t("pcSeen", { d: new Date(p.seen * 1000).toLocaleString(Host.lang, { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" }) })));
            b.appendChild(text);
            b.onclick = function () {
              done();
              Host.pick(t("pcAsk", { n: p.name }), p.blocked ? [{ id: "free", name: t("pcFree") }] : [{ id: "gone", name: t("pcGone") }, { id: "block", name: t("pcBlock") }]).then(function (what) {
                return what && native("pcChange", { id: p.id, block: what === "block" });
              }).then(pc);
            };
            all.appendChild(b);
          });
          box.appendChild(all);
        } else if (now.on) box.appendChild(el("p", "", t("pcNone")));
        buttons(box, [[t("close"), function () { done(); }], [t("pcGet"), function () { done(); native("openURL", { url: "https://nichtpio1.github.io/crystall-ios/" }); }, now.pcs.length ? "" : "main"]]);
      });
    });
  }
  function benchmark() {
    return native("benchState").then(function (s) {
      return sheet(t("bench"), function (box, done) {
        var length = 1, chosen = {}, packs = 0, note = el("p", "", "");
        function takes() {
          var n = 1 + Object.keys(chosen).filter(function (id) { return chosen[id]; }).length;
          note.textContent = t("benchTakes", { n: Math.ceil((70 + n * ([12, 20, 40][length] + 12)) / 60) });
        }
        function part(title) { var card = el("div", "card"); box.appendChild(el("h4", "", title)); box.appendChild(card); return card; }
        function tick(card, one, sub, on, pack) {
          var row = el("label", "row"), text = el("span", "t"), i = el("input", "switch");
          text.appendChild(el("b", "", one.name));
          if (sub) text.appendChild(el("small", "", sub));
          i.type = "checkbox"; i.checked = on; chosen[one.id] = on; if (pack && on) packs++;
          i.onchange = function () {
            if (pack && i.checked && packs >= 8) { i.checked = false; return; }
            if (pack) packs += i.checked ? 1 : -1;
            chosen[one.id] = i.checked; takes();
          };
          row.appendChild(text); row.appendChild(i); card.appendChild(row);
        }
        box.appendChild(el("p", "", t("benchNote")));
        var r = s.report, hot = false;
        if (r && (r.results.length || r.running)) {
          var last = part(t("benchLast", { d: new Date(r.date).toLocaleString(Host.lang, { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" }) }));
          r.results.forEach(function (one) {
            var row = el("div", "row"), text = el("span", "t"), v = el("b", "", t("benchFps", { a: Math.round(one.fps), b: Math.round(one.low) }));
            v.style.color = one.fps >= 50 ? "#30a46c" : one.fps >= 30 ? "#d9822b" : "#e5484d";
            text.appendChild(el("b", "", one.name + (r.taken === one.id ? "  ✓" : "")));
            hot = hot || one.heat >= 2;
            row.appendChild(text); row.appendChild(v); last.appendChild(row);
          });
          if (r.running) {
            var row = el("div", "row"), text = el("span", "t"), known = s.settings.concat(s.packs).filter(function (one) { return one.id === r.running; })[0];
            text.appendChild(el("b", "", known ? known.name : r.running === "prepare" ? t("benchPrepare") : r.running.replace(/^pack:/, "")));
            text.appendChild(el("small", "", t("benchClosed")));
            row.appendChild(text); last.appendChild(row);
          }
          box.appendChild(el("p", "", t("benchFpsNote") + (hot ? " " + t("benchHot") : "")));
        }
        if (s.problem) {
          box.appendChild(el("p", "", s.problem));
          return buttons(box, [[t("close"), function () { done(); }]]);
        }
        var card = part(t("benchSettings"));
        s.settings.forEach(function (one) { tick(card, one, t(one.fancy ? "benchFancy" : "benchPlain", { n: one.view }), true); });
        if (s.packs.length) {
          var shaders = part(t("benchPacks"));
          s.packs.forEach(function (one, i) { tick(shaders, one, "", i < 4, true); });
        } else box.appendChild(el("p", "", s.packProblem));
        box.appendChild(el("h4", "", t("benchLength")));
        var row = el("div", "btns"), all = [];
        ["benchShort", "benchNormal", "benchLong"].forEach(function (key, i) {
          var b = el("button", "btn" + (i === length ? " main" : ""), t(key));
          b.onclick = function () { length = i; all.forEach(function (one, n) { one.className = "btn" + (n === i ? " main" : ""); }); takes(); };
          all.push(b); row.appendChild(b);
        });
        box.appendChild(row);
        takes(); box.appendChild(note);
        buttons(box, [[t("close"), function () { done(); }], [t("benchStart"), function () {
          done();
          native("benchStart", { length: length, tests: Object.keys(chosen).filter(function (id) { return chosen[id]; }) });
        }, "main"]]);
      });
    });
  }
  function backgrounds() {
    return sheet(t("background"), function (box, done) {
      var walls = el("div", "walls"), now = home && home.background;
      function add(id, name, view) {
        var b = el("button", (now ? now.kind === "live" && now.url === id : !id) ? "on" : "");
        b.appendChild(view);
        b.appendChild(document.createTextNode(name));
        b.onclick = function () { done(); native("background", id ? { kind: "live", url: id } : {}).then(Host.refresh); };
        walls.appendChild(b);
      }
      add("", t("bgNone"), el("span"));
      ["aurora", "nebula", "silk", "overworld", "winter"].forEach(function (id) {
        var f = el("iframe");
        f.tabIndex = -1; f.src = "wallpaper.html?icon=1&w=" + id;
        add(id, t(id), f);
      });
      box.appendChild(walls);
      buttons(box, [[t("close"), function () { done(); }], [t("bgPick"), function () { done(); native("pickBackground"); }, "main"]]);
    });
  }
  function best() {
    return native("best").then(function (b) {
      return Host.ask({ title: t("bestTitle"), text: t("bestText", { r: b.resolution, m: b.memory, p: b.profile, d: b.distance }), yes: t("bestUse") });
    }).then(function (yes) {
      if (yes) return native("best", { apply: true }).then(function () { Host.toast(t("bestDone")); Host.refresh(); });
    });
  }
  function getUpdate() {
    return native("getUpdate").then(function (url) { if (url) native("openURL", { url: url }); }, function (e) { Host.toast(String(e && e.message || e)); });
  }
  // The game or Crystall ended by itself, or a message about it said "Report": the form is part of Home (report.js)
  var asking = false;
  Host.crashed = function () {
    if (asking && !$("shade").hidden) return Promise.resolve();
    return native("crashed").then(function (c) {
      if (!c || asking && !$("shade").hidden) return;
      asking = true;
      return (c.ask ? Host.ask({ title: t(c.kind === "app" ? "crashApp" : "crashGame"), text: t("crashText"), yes: t("report"), no: t("updateLater") }) : Promise.resolve(true)).then(function (yes) {
        asking = false;
        native("crashAnswered");
        if (yes) return native("reportInfo", { kind: c.kind }).then(function (info) { go("home"); withHome(function (w) { w.Crystall.report(info); }); });
      });
    });
  };
  function withHome(work) {
    if (home && frames.home && frames.home.ready) inPage("home", work);
    else setTimeout(function () { withHome(work); }, 200);
  }
  // Crystall found a newer version by itself
  Host.updateOut = function (u) {
    if (!$("shade").hidden || !$("over").hidden) return;
    Host.ask({ title: t("updateNew", { v: u.version }), text: [u.ready ? t("updateReady") : "", u.notes].filter(Boolean).join("\n\n"), yes: t("updateGet"), no: t("updateLater") }).then(function (yes) { if (yes) getUpdate(); });
  };
  function update() {
    return native("checkUpdate").then(function (u) {
      if (!u.newer) return Host.toast(t("updateNone"));
      return Host.ask({ title: t("updateNew", { v: u.version }), text: u.notes, yes: t("updateGet"), no: t("updateLater") }).then(function (yes) { if (yes) getUpdate(); });
    }, function () { Host.toast(t("updateFail")); });
  }
  function shots() {
    return native("screenshots").then(function (list) {
      return sheet(t("shots"), function (box, done) {
        var grid = el("div", "shots");
        list.forEach(function (name) {
          var b = el("button"), img = el("img");
          img.loading = "lazy"; img.alt = name; img.src = "thumb?name=" + encodeURIComponent(name);
          b.appendChild(img);
          b.onclick = function () { done(); shot(name); };
          grid.appendChild(b);
        });
        box.appendChild(grid);
        buttons(box, [[t("close"), function () { done(); }]]);
      });
    });
  }
  function shot(name) {
    return sheet(t("shots"), function (box, done) {
      var img = el("img");
      img.style.cssText = "width:100%;border-radius:12px;display:block";
      img.src = "shot?name=" + encodeURIComponent(name); img.alt = name;
      box.appendChild(img);
      buttons(box, [[t("close"), function () { done(); }], [t("del"), function () {
        Host.ask({ title: t("delShot"), text: name, yes: t("del"), red: true }).then(function (yes) { if (yes) native("deleteShot", { name: name }).then(Host.refresh); });
      }, "red"], [t("share"), function () { native("shareShot", { name: name }); }, "main"]]);
    });
  }

  // ---------------- downloads and installations ----------------
  Host.busy = function () { Host.toast(t("wait")); };
  Host.progress = function (job, received, expected) { inPage("mods", function (w) { w.CrystallBrowse.progress(job, received, expected); }); };
  Host.tasks = function (list) {
    var box = $("task");
    box.hidden = !list.length;
    if (!list.length) return;
    box.firstChild.textContent = list[0].text || t("working");
    box.lastChild.style.setProperty("--at", Math.max(0, Math.min(100, list[0].at)) + "%");
  };

  go(/^#(\w+)/.test(location.hash) && PAGES[location.hash.slice(1)] ? location.hash.slice(1) : "home");
  Host.refresh();
  Host.crashed();
})();
