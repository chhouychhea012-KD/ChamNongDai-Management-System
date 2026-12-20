(function () {
  'use strict';
  var form = document.querySelector('[data-give-form]');
  if (form) {
    var sent = false;
    form.addEventListener('submit', function (event) {
      if (sent) { event.preventDefault(); return; }
      if (!form.checkValidity()) { return; }
      sent = true;
      var button = form.querySelector('button[type="submit"]');
      if (button) { button.disabled = true; if (form.dataset.sending) { button.textContent = form.dataset.sending; } }
    });
    var currency = form.querySelector('select[name="currency"]');
    var amount = form.querySelector('input[name="amount"]');
    if (currency && amount) {
      var adjust = function () { amount.inputMode = currency.value === 'KHR' ? 'numeric' : 'decimal'; };
      currency.addEventListener('change', adjust); adjust();
    }
  }
  document.querySelectorAll('[data-copy]').forEach(function (button) {
    button.addEventListener('click', function () {
      var text = button.dataset.copy; var label = button.textContent;
      var done = function () { button.textContent = button.dataset.copied || label; setTimeout(function () { button.textContent = label; }, 2000); };
      if (navigator.clipboard && navigator.clipboard.writeText) { navigator.clipboard.writeText(text).then(done); return; }
      var field = document.querySelector('[data-select]');
      if (field) { field.select(); try { document.execCommand('copy'); done(); } catch (error) { /* manual copy */ } }
    });
  });
  document.querySelectorAll('[data-share]').forEach(function (button) {
    if (!navigator.share) { return; }
    button.hidden = false;
    button.addEventListener('click', function () {
      navigator.share({ title: button.dataset.title || document.title, url: button.dataset.share }).catch(function () { /* cancelled */ });
    });
  });
  document.querySelectorAll('[data-per-select]').forEach(function (select) {
    select.addEventListener('change', function () {
      var sheet = document.querySelector('.qr-sheet');
      if (sheet) sheet.setAttribute('data-per', select.value);
    });
  });
  document.querySelectorAll('[data-print]').forEach(function (button) {
    button.addEventListener('click', function () { window.print(); });
  });
  document.querySelectorAll('[data-select]').forEach(function (field) {
    field.addEventListener('focus', function () { field.select(); });
  });
})();
