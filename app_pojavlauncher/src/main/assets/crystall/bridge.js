// The shared pages talk to the app the way they do on iPhone and iPad; here the message goes to the frame around them (host.js).
(function () {
  "use strict";
  if (window.webkit && window.webkit.messageHandlers) return;
  window.webkit = { messageHandlers: { crystall: { postMessage: function (message) {
    var host = window.top.CrystallHost;
    return host ? host.send(message, window) : Promise.reject(new Error("Crystall is not ready"));
  } } } };
  // What pages made for Android use
  window.app = function (action, more) {
    var message = { action: action };
    for (var key in more || {}) message[key] = more[key];
    return window.webkit.messageHandlers.crystall.postMessage(message);
  };
  window.say = function (texts) {
    var host = window.top.CrystallHost, lang = host ? host.lang : (navigator.language || "en").slice(0, 2);
    return texts[lang] || texts.en;
  };
})();
