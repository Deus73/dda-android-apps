/* Pure helpers voor de Tizen-app. Geen DOM, zodat ze ook in Node te testen zijn. */
(function (root, factory) {
    var api = factory();
    if (typeof module === "object" && module.exports) module.exports = api;
    if (root) root.DdaTvCore = api;
})(typeof self !== "undefined" ? self : this, function () {
    "use strict";

    var STATUS = {
        open: "Open",
        waiting_support: "Wacht op support",
        waiting_customer: "Wacht op jouw antwoord",
        closed: "Gesloten"
    };

    function statusLabel(key) {
        return STATUS[key] || STATUS.open;
    }

    function statusClass(key) {
        return "status-" + (STATUS[key] ? key : "open");
    }

    function escapeHtml(value) {
        return String(value == null ? "" : value).replace(/[&<>"']/g, function (c) {
            return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
        });
    }

    function pad(n) {
        return n < 10 ? "0" + n : String(n);
    }

    function isSameDay(a, b) {
        return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
    }

    function formatTime(ms, nowMs) {
        if (!ms) return "";
        var d = new Date(ms);
        if (isNaN(d.getTime())) return "";
        var now = new Date(nowMs || Date.now());
        var time = pad(d.getHours()) + ":" + pad(d.getMinutes());
        if (isSameDay(d, now)) return time;
        return pad(d.getDate()) + "-" + pad(d.getMonth() + 1) + " " + time;
    }

    function formatDate(ms) {
        if (!ms) return "";
        var d = new Date(ms);
        if (isNaN(d.getTime())) return "";
        return pad(d.getDate()) + "-" + pad(d.getMonth() + 1) + "-" + d.getFullYear();
    }

    function fsValue(value) {
        if (!value || typeof value !== "object") return null;
        if ("nullValue" in value) return null;
        if ("stringValue" in value) return value.stringValue;
        if ("booleanValue" in value) return Boolean(value.booleanValue);
        if ("integerValue" in value) return Number(value.integerValue);
        if ("doubleValue" in value) return Number(value.doubleValue);
        if ("timestampValue" in value) return Date.parse(value.timestampValue);
        if ("referenceValue" in value) return value.referenceValue;
        if ("mapValue" in value) return docToObject(value.mapValue);
        if ("arrayValue" in value) {
            return (value.arrayValue.values || []).map(fsValue);
        }
        return null;
    }

    function docToObject(doc) {
        var fields = (doc && doc.fields) || {};
        var out = {};
        Object.keys(fields).forEach(function (key) {
            out[key] = fsValue(fields[key]);
        });
        if (doc && doc.name) out.id = String(doc.name).split("/").pop();
        return out;
    }

    function newDocId() {
        var chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
        var out = "";
        var cryptoObj = typeof crypto !== "undefined" ? crypto : null;
        if (cryptoObj && cryptoObj.getRandomValues) {
            var bytes = new Uint8Array(20);
            cryptoObj.getRandomValues(bytes);
            for (var i = 0; i < bytes.length; i++) out += chars[bytes[i] % chars.length];
            return out;
        }
        for (var j = 0; j < 20; j++) out += chars[Math.floor(Math.random() * chars.length)];
        return out;
    }

    function preview(text) {
        return String(text == null ? "" : text).trim().slice(0, 120);
    }

    function isSupportOnline(timestamps, nowMs) {
        var now = nowMs || Date.now();
        var windowMs = 3 * 60 * 1000;
        var tolerance = 60 * 1000;
        for (var i = 0; i < timestamps.length; i++) {
            var value = timestamps[i];
            if (value != null && now - value >= -tolerance && now - value <= windowMs) return true;
        }
        return false;
    }

    function authMessage(code) {
        var key = String(code || "").toUpperCase();
        if (key.indexOf("EMAIL_NOT_FOUND") >= 0 || key.indexOf("INVALID_PASSWORD") >= 0 ||
            key.indexOf("INVALID_LOGIN_CREDENTIALS") >= 0 || key.indexOf("INVALID_EMAIL") >= 0) {
            return "E-mailadres of wachtwoord klopt niet.";
        }
        if (key.indexOf("TOO_MANY_ATTEMPTS") >= 0) return "Te veel inlogpogingen. Probeer het later opnieuw.";
        if (key.indexOf("USER_DISABLED") >= 0) return "Dit account is uitgeschakeld.";
        if (key.indexOf("NETWORK") >= 0) return "Geen verbinding. Controleer het internet van je tv.";
        return "Inloggen is niet gelukt. Controleer je gegevens en probeer opnieuw.";
    }

    function shouldStickToBottom(scrollTop, scrollHeight, clientHeight) {
        return scrollHeight - (scrollTop + clientHeight) < 100;
    }

    function sortTickets(tickets) {
        return tickets.slice().sort(function (a, b) {
            return (b.updatedAt || 0) - (a.updatedAt || 0);
        });
    }

    return {
        STATUS: STATUS,
        statusLabel: statusLabel,
        statusClass: statusClass,
        escapeHtml: escapeHtml,
        formatTime: formatTime,
        formatDate: formatDate,
        fsValue: fsValue,
        docToObject: docToObject,
        newDocId: newDocId,
        preview: preview,
        isSupportOnline: isSupportOnline,
        authMessage: authMessage,
        shouldStickToBottom: shouldStickToBottom,
        sortTickets: sortTickets
    };
});
