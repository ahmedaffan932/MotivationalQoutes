// The button leads to Google Play, with the quote in the install referrer (ShareLinks.kt reads it).
// On Android it first tries the app itself.
(function () {
  var button = document.getElementById('open');
  if (!button) return;
  var app = button.getAttribute('data-app');
  var code = (location.pathname.match(/^\/q\/([0-9a-hjkmnp-tv-z]{8})$/i) || [])[1];
  var channel = new URLSearchParams(location.search).get('c') || '';
  if (!/^[a-z_]{1,24}$/.test(channel)) channel = 'web';
  var referrer = 'utm_source=share&utm_medium=' + channel + '&utm_content=' + (code ? 'q_' + code.toLowerCase() : 'own');
  var store = 'https://play.google.com/store/apps/details?id=' + app + '&referrer=' + encodeURIComponent(referrer);
  button.href = store;
  if (code && /Android/i.test(navigator.userAgent)) {
    button.textContent = 'Open in the app';
    button.href = 'intent://' + location.host + '/q/' + code.toLowerCase() + '?c=' + channel +
      '#Intent;scheme=https;package=' + app + ';S.browser_fallback_url=' + encodeURIComponent(store) + ';end';
  }
})();
