/* Firebase REST-client voor de Tizen-app. Geen SDK: werkt op de browser van een tv uit 2020. */
(function (root) {
    "use strict";

    var core = root.DdaTvCore;
    var API_KEY = "AIzaSyDSe-PreSqtTQnTPjF2Hna1jSXyHW65BVI";
    var PROJECT = "digital-dope-advisors-support";
    var AUTH_BASE = "https://identitytoolkit.googleapis.com/v1/accounts:";
    var TOKEN_URL = "https://securetoken.googleapis.com/v1/token?key=" + API_KEY;
    var FS_BASE = "https://firestore.googleapis.com/v1/projects/" + PROJECT + "/databases/(default)/documents";
    var STORAGE_KEY = "dda.tv.session";
    var session = null;

    function saveSession() {
        try {
            if (session) localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
            else localStorage.removeItem(STORAGE_KEY);
        } catch (e) { /* opslag kan uitstaan; dan geldt de sessie alleen voor deze keer */ }
    }

    function loadSession() {
        try {
            var raw = localStorage.getItem(STORAGE_KEY);
            return raw ? JSON.parse(raw) : null;
        } catch (e) {
            return null;
        }
    }

    function normalizeAuth(data) {
        return {
            idToken: data.idToken || data.id_token,
            refreshToken: data.refreshToken || data.refresh_token,
            localId: data.localId || data.user_id,
            email: data.email || "",
            expiresAt: Date.now() + (Number(data.expiresIn || data.expires_in || 3600) * 1000)
        };
    }

    function httpError(res, body) {
        var message = "Verzoek mislukt.";
        var code = "";
        if (body && body.error) {
            message = body.error.message || message;
            code = body.error.status || "";
        }
        var error = new Error(message);
        error.status = res.status;
        error.code = code;
        return error;
    }

    function authError(body) {
        var code = body && body.error && body.error.message ? body.error.message : "";
        var error = new Error(core.authMessage(code));
        error.code = code;
        return error;
    }

    async function signIn(email, password) {
        var res;
        try {
            res = await fetch(AUTH_BASE + "signInWithPassword?key=" + API_KEY, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ email: email, password: password, returnSecureToken: true })
            });
        } catch (e) {
            throw new Error("Geen verbinding. Controleer het internet van je tv.");
        }
        var data = await res.json();
        if (!res.ok) throw authError(data);
        session = normalizeAuth(data);
        saveSession();
        return session;
    }

    function signOut() {
        session = null;
        saveSession();
    }

    async function refresh() {
        if (!session || !session.refreshToken) throw new Error("Sessie verlopen. Log opnieuw in.");
        var body = "grant_type=refresh_token&refresh_token=" + encodeURIComponent(session.refreshToken);
        var res;
        try {
            res = await fetch(TOKEN_URL, {
                method: "POST",
                headers: { "Content-Type": "application/x-www-form-urlencoded" },
                body: body
            });
        } catch (e) {
            throw new Error("Geen verbinding. Controleer het internet van je tv.");
        }
        var data = await res.json();
        if (!res.ok) {
            signOut();
            throw new Error("Sessie verlopen. Log opnieuw in.");
        }
        session = normalizeAuth(data);
        saveSession();
        return session.idToken;
    }

    async function token(force) {
        if (!session) throw new Error("Niet ingelogd.");
        if (!force && session.expiresAt - Date.now() > 60000) return session.idToken;
        return refresh();
    }

    async function restore() {
        session = loadSession();
        if (!session) return null;
        try {
            await token(false);
            return session;
        } catch (e) {
            session = null;
            saveSession();
            return null;
        }
    }

    async function fsFetch(path, options, retried) {
        var idToken = await token(false);
        var opts = options || {};
        opts.headers = Object.assign({}, opts.headers || {}, {
            "Authorization": "Bearer " + idToken,
            "Content-Type": "application/json"
        });
        var res;
        try {
            res = await fetch(FS_BASE + path, opts);
        } catch (e) {
            throw new Error("Geen verbinding met de server. Controleer het internet van je tv.");
        }
        if (res.status === 401 && !retried) {
            await token(true);
            return fsFetch(path, options, true);
        }
        if (!res.ok) {
            var body = null;
            try { body = await res.json(); } catch (e) { /* leeg antwoord */ }
            throw httpError(res, body);
        }
        if (res.status === 204) return null;
        return res.json();
    }

    function docName(path) {
        return "projects/" + PROJECT + "/databases/(default)/documents/" + path;
    }

    async function getDoc(collection, id) {
        try {
            return await fsFetch("/" + collection + "/" + id);
        } catch (e) {
            if (e.status === 404) return null;
            throw e;
        }
    }

    async function runQuery(query) {
        return fsFetch(":runQuery", { method: "POST", body: JSON.stringify({ structuredQuery: query }) });
    }

    async function commit(writes) {
        return fsFetch(":commit", { method: "POST", body: JSON.stringify({ writes: writes }) });
    }

    function queryDocs(result) {
        return (result || []).filter(function (entry) { return entry && entry.document; })
            .map(function (entry) { return entry.document; });
    }

    async function listTickets() {
        var result = await runQuery({
            from: [{ collectionId: "tickets" }],
            where: {
                fieldFilter: {
                    field: { fieldPath: "customerUid" },
                    op: "EQUAL",
                    value: { stringValue: session.localId }
                }
            }
        });
        return core.sortTickets(queryDocs(result).map(core.docToObject));
    }

    async function listMessages(ticketId) {
        var all = [];
        var pageToken = null;
        for (var page = 0; page < 10; page++) {
            var path = "/tickets/" + encodeURIComponent(ticketId) + "/messages?pageSize=300&orderBy=createdAt";
            if (pageToken) path += "&pageToken=" + encodeURIComponent(pageToken);
            var result = await fsFetch(path);
            all = all.concat((result.documents || []).map(core.docToObject));
            pageToken = result.nextPageToken || null;
            if (!pageToken) break;
        }
        all.sort(function (a, b) { return (a.createdAt || 0) - (b.createdAt || 0); });
        return all;
    }

    async function ownUser() {
        var doc = await getDoc("users", session.localId);
        return doc ? core.docToObject(doc) : {};
    }

    async function ownProfile() {
        var doc = await getDoc("profiles", session.localId);
        return doc ? core.docToObject(doc) : {};
    }

    async function isSupportAccount() {
        var doc = await getDoc("presence", session.localId);
        return Boolean(doc && doc.fields && doc.fields.support && doc.fields.support.booleanValue === true);
    }

    async function createTicket(shareCode) {
        var id = core.newDocId();
        var fields = {
            customerUid: { stringValue: session.localId },
            customerEmail: { stringValue: session.email || "" },
            title: { stringValue: "Support-gesprek" },
            status: { stringValue: "open" }
        };
        fields.customerShareCode = shareCode ? { stringValue: shareCode } : { nullValue: null };
        await commit([{
            update: { name: docName("tickets/" + id), fields: fields },
            updateTransforms: [
                { fieldPath: "createdAt", setToServerValue: "REQUEST_TIME" },
                { fieldPath: "updatedAt", setToServerValue: "REQUEST_TIME" }
            ]
        }]);
        return id;
    }

    async function sendText(ticketId, text) {
        var messageId = core.newDocId();
        var messageRef = docName("tickets/" + ticketId + "/messages/" + messageId);
        var ticketRef = docName("tickets/" + ticketId);
        await commit([
            {
                update: {
                    name: messageRef,
                    fields: {
                        senderUid: { stringValue: session.localId },
                        fromSupport: { booleanValue: false },
                        kind: { stringValue: "TEXT" },
                        text: { stringValue: text }
                    }
                },
                updateTransforms: [{ fieldPath: "createdAt", setToServerValue: "REQUEST_TIME" }]
            },
            {
                update: {
                    name: ticketRef,
                    fields: {
                        status: { stringValue: "waiting_support" },
                        lastMessage: { stringValue: core.preview(text) }
                    }
                },
                updateMask: { fieldPaths: ["status", "lastMessage"] },
                updateTransforms: [{ fieldPath: "updatedAt", setToServerValue: "REQUEST_TIME" }]
            }
        ]);
    }

    async function setStatus(ticketId, status) {
        await commit([{
            update: {
                name: docName("tickets/" + ticketId),
                fields: { status: { stringValue: status } }
            },
            updateMask: { fieldPaths: ["status"] },
            updateTransforms: [{ fieldPath: "updatedAt", setToServerValue: "REQUEST_TIME" }]
        }]);
    }

    async function deleteTicket(ticketId) {
        var names = [];
        var pageToken = null;
        for (var page = 0; page < 10; page++) {
            var path = "/tickets/" + encodeURIComponent(ticketId) + "/messages?pageSize=300";
            if (pageToken) path += "&pageToken=" + encodeURIComponent(pageToken);
            var result = await fsFetch(path);
            names = names.concat((result.documents || []).map(function (doc) { return doc.name; }));
            pageToken = result.nextPageToken || null;
            if (!pageToken) break;
        }
        for (var i = 0; i < names.length; i += 400) {
            await commit(names.slice(i, i + 400).map(function (name) { return { delete: name }; }));
        }
        await commit([{ delete: docName("tickets/" + ticketId) }]);
    }

    async function supportOnline() {
        var result = await runQuery({
            from: [{ collectionId: "presence" }],
            where: {
                fieldFilter: {
                    field: { fieldPath: "support" },
                    op: "EQUAL",
                    value: { booleanValue: true }
                }
            }
        });
        var seen = queryDocs(result).map(function (doc) {
            var plain = core.docToObject(doc);
            return plain.lastSeen;
        });
        return core.isSupportOnline(seen, Date.now());
    }

    async function heartbeat() {
        var ref = docName("presence/" + session.localId);
        var existing = await getDoc("presence", session.localId);
        var write;
        if (existing) {
            write = {
                update: { name: ref, fields: {} },
                updateMask: { fieldPaths: ["lastSeen"] },
                updateTransforms: [{ fieldPath: "lastSeen", setToServerValue: "REQUEST_TIME" }]
            };
        } else {
            write = {
                update: { name: ref, fields: {} },
                updateTransforms: [{ fieldPath: "lastSeen", setToServerValue: "REQUEST_TIME" }]
            };
        }
        await commit([write]);
    }

    root.DdaTvApi = {
        signIn: signIn,
        signOut: signOut,
        restore: restore,
        listTickets: listTickets,
        listMessages: listMessages,
        ownUser: ownUser,
        ownProfile: ownProfile,
        isSupportAccount: isSupportAccount,
        createTicket: createTicket,
        sendText: sendText,
        setStatus: setStatus,
        deleteTicket: deleteTicket,
        supportOnline: supportOnline,
        heartbeat: heartbeat,
        session: function () { return session; }
    };
})(window);
