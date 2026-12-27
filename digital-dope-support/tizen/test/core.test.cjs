const test = require("node:test");
const assert = require("node:assert/strict");
const core = require("../js/core.js");

test("statuslabels zijn vanuit de klant geschreven", () => {
  assert.equal(core.statusLabel("open"), "Open");
  assert.equal(core.statusLabel("waiting_support"), "Wacht op support");
  assert.equal(core.statusLabel("waiting_customer"), "Wacht op jouw antwoord");
  assert.equal(core.statusLabel("closed"), "Gesloten");
  assert.equal(core.statusLabel("onbekend"), "Open");
});

test("HTML wordt altijd geescaped", () => {
  assert.equal(core.escapeHtml('<b>"x" & y</b>'), "&lt;b&gt;&quot;x&quot; &amp; y&lt;/b&gt;");
  assert.equal(core.escapeHtml(null), "");
});

test("Firestore-waarden worden naar gewone JS-waarden omgezet", () => {
  assert.equal(core.fsValue({ stringValue: "hoi" }), "hoi");
  assert.equal(core.fsValue({ booleanValue: true }), true);
  assert.equal(core.fsValue({ integerValue: "42" }), 42);
  assert.equal(core.fsValue({ nullValue: null }), null);
  assert.equal(core.fsValue({ timestampValue: "2026-11-12T10:00:00Z" }), Date.parse("2026-11-12T10:00:00Z"));
  assert.deepEqual(core.fsValue({ arrayValue: { values: [{ stringValue: "a" }, { integerValue: "2" }] } }), ["a", 2]);
});

test("documenten krijgen hun id en velden", () => {
  const plain = core.docToObject({
    name: "projects/p/databases/(default)/documents/tickets/abc",
    fields: { title: { stringValue: "Support" }, status: { stringValue: "open" } },
  });
  assert.equal(plain.id, "abc");
  assert.equal(plain.title, "Support");
  assert.equal(plain.status, "open");
});

test("nieuwe document-id's zijn 20 tekens en verschillen", () => {
  const ids = new Set();
  for (let i = 0; i < 100; i++) {
    const id = core.newDocId();
    assert.equal(id.length, 20);
    assert.match(id, /^[A-Za-z0-9]+$/);
    ids.add(id);
  }
  assert.equal(ids.size, 100);
});

test("support is online binnen drie minuten", () => {
  const now = Date.parse("2026-11-12T12:00:00Z");
  assert.equal(core.isSupportOnline([now - 1000], now), true);
  assert.equal(core.isSupportOnline([now - 3 * 60 * 1000], now), true);
  assert.equal(core.isSupportOnline([now - 3 * 60 * 1000 - 1], now), false);
  assert.equal(core.isSupportOnline([null], now), false);
  assert.equal(core.isSupportOnline([], now), false);
});

test("inlogfouten worden begrijpelijk", () => {
  assert.match(core.authMessage("EMAIL_NOT_FOUND"), /E-mailadres of wachtwoord/);
  assert.match(core.authMessage("INVALID_LOGIN_CREDENTIALS"), /E-mailadres of wachtwoord/);
  assert.match(core.authMessage("TOO_MANY_ATTEMPTS_TRY_LATER"), /Te veel inlogpogingen/);
});

test("gesprekken worden op laatste bericht gesorteerd", () => {
  const list = [{ id: "a", updatedAt: 10 }, { id: "b", updatedAt: 30 }, { id: "c", updatedAt: 20 }];
  assert.deepEqual(core.sortTickets(list).map((t) => t.id), ["b", "c", "a"]);
});

test("tijd wordt kort weergegeven en oude dagen krijgen een datum", () => {
  const now = new Date(2026, 10, 12, 15, 0, 0).getTime();
  const same = new Date(2026, 10, 12, 9, 5, 0).getTime();
  assert.equal(core.formatTime(same, now), "09:05");
  const old = new Date(2026, 10, 10, 9, 5, 0).getTime();
  assert.equal(core.formatTime(old, now), "10-11 09:05");
});

test("alleen bijna onderaan wordt automatisch gescrold", () => {
  assert.equal(core.shouldStickToBottom(0, 1000, 600), false);
  assert.equal(core.shouldStickToBottom(390, 1000, 600), true);
  assert.equal(core.shouldStickToBottom(500, 1000, 600), true);
});
