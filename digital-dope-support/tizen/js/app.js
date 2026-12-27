/* Bediening en schermen voor de Tizen-tv-app. */
(function () {
    "use strict";

    var core = window.DdaTvCore;
    var api = window.DdaTvApi;

    var el = {};
    var state = {
        view: "loading",
        tickets: [],
        ticket: null,
        messages: [],
        profile: {},
        supportOnline: false,
        lastTicketsHtml: "",
        lastMessagesHtml: "",
        loggingIn: false,
        creating: false,
        sending: false,
        loadingTickets: false,
        loadingMessages: false,
        listTimer: null,
        chatTimer: null,
        chatRefreshTimer: null,
        heartbeatTimer: null,
        toastTimer: null,
        modalAction: null,
        modalReturnFocus: null
    };

    function $(id) { return document.getElementById(id); }

    function bind() {
        el.loadingView = $("loading-view");
        el.loginView = $("login-view");
        el.listView = $("list-view");
        el.chatView = $("chat-view");
        el.loginForm = $("login-form");
        el.email = $("email");
        el.password = $("password");
        el.loginBtn = $("login-btn");
        el.loginError = $("login-error");
        el.who = $("who");
        el.supportDot = $("support-dot");
        el.supportText = $("support-text");
        el.logoutBtn = $("logout-btn");
        el.newChatBtn = $("new-chat-btn");
        el.listError = $("list-error");
        el.ticketList = $("ticket-list");
        el.listEmpty = $("list-empty");
        el.chatBack = $("chat-back");
        el.chatTitle = $("chat-title");
        el.chatStatus = $("chat-status");
        el.chatClose = $("chat-close");
        el.chatDelete = $("chat-delete");
        el.messages = $("messages");
        el.chatError = $("chat-error");
        el.messageForm = $("message-form");
        el.messageInput = $("message-input");
        el.sendBtn = $("send-btn");
        el.modal = $("modal");
        el.modalTitle = $("modal-title");
        el.modalText = $("modal-text");
        el.modalOk = $("modal-ok");
        el.modalCancel = $("modal-cancel");
        el.toast = $("toast");

        el.loginForm.addEventListener("submit", doLogin);
        el.messageForm.addEventListener("submit", function (event) {
            event.preventDefault();
            sendMessage();
        });
        el.logoutBtn.addEventListener("click", confirmLogout);
        el.newChatBtn.addEventListener("click", newChat);
        el.chatBack.addEventListener("click", backToList);
        el.chatClose.addEventListener("click", confirmClose);
        el.chatDelete.addEventListener("click", confirmDelete);
        el.modalOk.addEventListener("click", runModalAction);
        el.modalCancel.addEventListener("click", closeModal);
        el.ticketList.addEventListener("click", function (event) {
            var target = event.target;
            while (target && target !== el.ticketList && !target.getAttribute("data-ticket")) target = target.parentNode;
            if (target && target !== el.ticketList) openTicket(target.getAttribute("data-ticket"));
        });

        document.addEventListener("keydown", onKeyDown);
        document.addEventListener("visibilitychange", onVisibility);
    }

    function registerTvKeys() {
        if (!window.tizen || !window.tizen.tvinputdevice) return;
        ["Back", "MediaPlayPause", "MediaPlay", "MediaPause"].forEach(function (key) {
            try { window.tizen.tvinputdevice.registerKey(key); } catch (error) { /* niet elke tv ondersteunt elke toets */ }
        });
    }

    function init() {
        bind();
        registerTvKeys();
        api.restore().then(function (session) {
            if (session) return enterApp();
            showLogin();
        }).catch(function () {
            showLogin();
        });
    }

    function showView(name) {
        state.view = name;
        ["loading", "login", "list", "chat"].forEach(function (view) {
            var node = $(view + "-view");
            if (node) node.classList.toggle("hidden", view !== name);
        });
    }

    function focusFirst() {
        if (state.view === "login") {
            el.email.focus();
        } else if (state.view === "chat") {
            el.chatBack.focus();
        } else if (state.view === "list") {
            var first = el.ticketList.querySelector(".ticket");
            (first || el.newChatBtn).focus();
        }
    }

    function showLogin(message) {
        stopTimers();
        state.ticket = null;
        state.messages = [];
        state.tickets = [];
        state.lastTicketsHtml = "";
        state.lastMessagesHtml = "";
        showView("login");
        el.loginError.textContent = message || "";
        el.loginBtn.disabled = false;
        el.loginBtn.textContent = "Inloggen";
        el.password.value = "";
        setTimeout(focusFirst, 60);
    }

    async function doLogin(event) {
        if (event) event.preventDefault();
        if (state.loggingIn) return;
        var email = el.email.value.trim();
        var password = el.password.value;
        if (!email || !password) {
            el.loginError.textContent = "Vul je e-mailadres en wachtwoord in.";
            return;
        }
        state.loggingIn = true;
        el.loginBtn.disabled = true;
        el.loginBtn.textContent = "Inloggen…";
        el.loginError.textContent = "";
        try {
            await api.signIn(email, password);
            await enterApp();
        } catch (error) {
            el.loginError.textContent = error && error.message ? error.message : "Inloggen is niet gelukt.";
        } finally {
            state.loggingIn = false;
            el.loginBtn.disabled = false;
            el.loginBtn.textContent = "Inloggen";
        }
    }

    async function enterApp() {
        var session = api.session();
        if (!session) {
            showLogin();
            return;
        }
        try {
            if (await api.isSupportAccount()) {
                api.signOut();
                showLogin("Dit is een medewerkersaccount. Gebruik DDA SUPPORT op Android.");
                return;
            }
        } catch (error) {
            /* Als de controle mislukt, blijft de klantapp bruikbaar. */
        }
        try {
            state.profile = await api.ownProfile();
        } catch (error) {
            state.profile = {};
        }
        var name = state.profile.firstName ? state.profile.firstName + " · " : "";
        el.who.textContent = name + (session.email || "");
        showView("list");
        await loadTickets();
        if (!api.session()) return;
        await loadSupport();
        if (!api.session()) return;
        startListPolling();
        startHeartbeat();
        focusFirst();
    }

    function stopTimers() {
        [state.listTimer, state.chatTimer, state.chatRefreshTimer, state.heartbeatTimer].forEach(function (timer) {
            if (timer) clearInterval(timer);
        });
        state.listTimer = null;
        state.chatTimer = null;
        state.chatRefreshTimer = null;
        state.heartbeatTimer = null;
    }

    function startListPolling() {
        if (state.listTimer) clearInterval(state.listTimer);
        state.listTimer = setInterval(function () {
            if (document.hidden || state.view !== "list") return;
            loadTickets();
            loadSupport();
        }, 10000);
    }

    function startChatPolling() {
        if (state.chatTimer) clearInterval(state.chatTimer);
        if (state.chatRefreshTimer) clearInterval(state.chatRefreshTimer);
        state.chatTimer = setInterval(function () {
            if (document.hidden || state.view !== "chat") return;
            loadMessages(false);
        }, 3000);
        state.chatRefreshTimer = setInterval(function () {
            if (document.hidden || state.view !== "chat") return;
            refreshTicketsInChat();
        }, 8000);
    }

    function startHeartbeat() {
        if (state.heartbeatTimer) clearInterval(state.heartbeatTimer);
        sendHeartbeat();
        state.heartbeatTimer = setInterval(function () {
            if (!document.hidden) sendHeartbeat();
        }, 60000);
    }

    function sendHeartbeat() {
        api.heartbeat().catch(function () { /* aanwezigheid is niet kritisch */ });
    }

    function onVisibility() {
        if (document.hidden) return;
        if (state.view === "list") {
            loadTickets();
            loadSupport();
        } else if (state.view === "chat") {
            loadMessages(false);
            refreshTicketsInChat();
        }
    }

    function handleError(error) {
        var message = error && error.message ? error.message : "";
        if (message.indexOf("Sessie verlopen") >= 0 || message.indexOf("Niet ingelogd") >= 0) {
            api.signOut();
            showLogin(message);
            return true;
        }
        return false;
    }

    async function loadTickets() {
        if (state.loadingTickets) return;
        state.loadingTickets = true;
        try {
            state.tickets = await api.listTickets();
            renderTickets();
            if (state.view === "list") el.listError.textContent = "";
        } catch (error) {
            if (!handleError(error) && state.view === "list") {
                el.listError.textContent = "Gesprekken laden mislukt. Controleer je verbinding.";
            }
        } finally {
            state.loadingTickets = false;
        }
    }

    function ticketHtml(ticket) {
        var preview = ticket.lastMessage || (ticket.status === "closed" ? "Gesprek gesloten" : "Nog geen berichten");
        return '<button type="button" class="ticket" data-ticket="' + core.escapeHtml(ticket.id) + '">' +
            '<div class="row"><span class="title">' + core.escapeHtml(ticket.title || "Support-gesprek") + '</span>' +
            '<span class="status-badge ' + core.statusClass(ticket.status) + '">' + core.escapeHtml(core.statusLabel(ticket.status)) + '</span></div>' +
            '<div class="preview">' + core.escapeHtml(preview) + '</div>' +
            '<div class="time">' + core.escapeHtml(core.formatTime(ticket.updatedAt)) + '</div>' +
            '</button>';
    }

    function openTicketId() {
        var open = state.tickets.filter(function (ticket) { return ticket.status !== "closed"; });
        return open.length ? open[0].id : null;
    }

    function renderTickets() {
        var html = state.tickets.map(ticketHtml).join("");
        if (html !== state.lastTicketsHtml) {
            var active = document.activeElement;
            var activeId = active && active.getAttribute ? active.getAttribute("data-ticket") : null;
            el.ticketList.innerHTML = html;
            state.lastTicketsHtml = html;
            if (activeId) {
                var again = el.ticketList.querySelector('[data-ticket="' + activeId + '"]');
                if (again) again.focus();
            }
        }
        el.listEmpty.classList.toggle("hidden", state.tickets.length !== 0);
        var open = openTicketId();
        el.newChatBtn.textContent = state.creating ? "Bezig…" : (open ? "Ga naar gesprek" : "Nieuw gesprek");
    }

    async function loadSupport() {
        try {
            state.supportOnline = await api.supportOnline();
            el.supportDot.classList.toggle("online", state.supportOnline);
            el.supportText.textContent = state.supportOnline ? "Support is online" : "Support is nu offline";
        } catch (error) {
            if (handleError(error)) return;
            el.supportDot.classList.remove("online");
            el.supportText.textContent = "Support-status onbekend";
        }
    }

    async function newChat() {
        if (state.creating) return;
        var open = openTicketId();
        if (open) {
            openTicket(open);
            return;
        }
        state.creating = true;
        el.newChatBtn.disabled = true;
        el.newChatBtn.textContent = "Bezig…";
        el.listError.textContent = "";
        try {
            var user = await api.ownUser();
            var ticketId = await api.createTicket(user.shareCode);
            await loadTickets();
            openTicket(ticketId);
        } catch (error) {
            if (!handleError(error)) el.listError.textContent = "Nieuw gesprek starten mislukt. Probeer opnieuw.";
        } finally {
            state.creating = false;
            el.newChatBtn.disabled = false;
            renderTickets();
        }
    }

    function openTicket(ticketId) {
        var ticket = state.tickets.filter(function (item) { return item.id === ticketId; })[0];
        if (!ticket) return;
        state.ticket = ticket;
        state.messages = [];
        state.lastMessagesHtml = "";
        el.messages.innerHTML = '<div class="empty-chat">Bezig met laden…</div>';
        el.chatError.textContent = "";
        el.messageInput.value = "";
        renderChatHeader();
        showView("chat");
        startChatPolling();
        loadMessages(true);
        setTimeout(function () { el.chatBack.focus(); }, 40);
    }

    function renderChatHeader() {
        var ticket = state.ticket;
        if (!ticket) return;
        el.chatTitle.textContent = ticket.title || "Gesprek met support";
        el.chatStatus.textContent = core.statusLabel(ticket.status);
        el.chatStatus.className = "status-badge " + core.statusClass(ticket.status);
        el.chatClose.classList.toggle("hidden", ticket.status === "closed");
        var closed = ticket.status === "closed";
        el.messageInput.disabled = closed;
        el.sendBtn.disabled = closed;
        el.messageInput.placeholder = closed ? "Dit gesprek is gesloten" : "Typ een bericht…";
    }

    async function refreshTicketsInChat() {
        if (state.loadingTickets) return;
        state.loadingTickets = true;
        try {
            state.tickets = await api.listTickets();
            var ticket = state.tickets.filter(function (item) { return state.ticket && item.id === state.ticket.id; })[0];
            if (!ticket) {
                state.ticket = null;
                state.loadingTickets = false;
                backToList();
                toast("Dit gesprek is verwijderd.");
                return;
            }
            state.ticket = ticket;
            renderChatHeader();
        } catch (error) {
            handleError(error);
        } finally {
            state.loadingTickets = false;
        }
    }

    async function loadMessages(forceScroll) {
        var ticket = state.ticket;
        if (!ticket || state.loadingMessages) return;
        state.loadingMessages = true;
        var stick = forceScroll || core.shouldStickToBottom(
            el.messages.scrollTop, el.messages.scrollHeight, el.messages.clientHeight
        );
        try {
            var list = await api.listMessages(ticket.id);
            if (!state.ticket || state.ticket.id !== ticket.id) return;
            state.messages = list;
            renderMessages(stick);
            el.chatError.textContent = "";
        } catch (error) {
            if (!handleError(error)) el.chatError.textContent = "Berichten laden mislukt. Probeer opnieuw.";
        } finally {
            state.loadingMessages = false;
        }
    }

    function safeLink(link) {
        return /^https?:\/\//i.test(String(link || "")) ? String(link) : "";
    }

    function messageHtml(message) {
        var own = !message.fromSupport;
        var meta = '<div class="meta"><span>' + (own ? "Jij" : "Support") + '</span>' +
            '<span>' + core.escapeHtml(core.formatTime(message.createdAt)) + '</span></div>';
        var body;
        if (message.kind === "FILE") {
            body = '<div>Bestand: ' + core.escapeHtml(message.fileName || "bestand") + '</div>';
            var link = safeLink(message.fileLink);
            if (link) body += '<div><a class="file-link" href="' + core.escapeHtml(link) + '" target="_blank" rel="noopener">Openen in browser</a></div>';
        } else {
            body = core.escapeHtml(message.text || "");
        }
        return '<div class="message ' + (own ? "own" : "support") + '">' + meta + body + '</div>';
    }

    function renderMessages(stick) {
        var html = state.messages.length
            ? state.messages.map(messageHtml).join("")
            : '<div class="empty-chat">Stuur een bericht om het gesprek te starten.<br>Support antwoordt zodra iemand online is.</div>';
        if (html !== state.lastMessagesHtml) {
            el.messages.innerHTML = html;
            state.lastMessagesHtml = html;
        }
        if (stick) el.messages.scrollTop = el.messages.scrollHeight;
    }

    async function sendMessage() {
        if (!state.ticket || state.sending || state.ticket.status === "closed") return;
        var text = el.messageInput.value.trim();
        if (!text) return;
        state.sending = true;
        el.sendBtn.disabled = true;
        el.sendBtn.textContent = "Versturen…";
        el.chatError.textContent = "";
        try {
            await api.sendText(state.ticket.id, text);
            el.messageInput.value = "";
            await loadMessages(true);
        } catch (error) {
            if (!handleError(error)) el.chatError.textContent = "Bericht versturen mislukt. Probeer opnieuw.";
        } finally {
            state.sending = false;
            if (state.view === "chat") {
                el.sendBtn.disabled = state.ticket && state.ticket.status === "closed";
                el.sendBtn.textContent = "Versturen";
                el.messageInput.focus();
            }
        }
    }

    function confirmClose() {
        if (!state.ticket || state.ticket.status === "closed") return;
        var ticketId = state.ticket.id;
        openModal("Gesprek sluiten?", "Je kunt later een nieuw gesprek starten. De berichten blijven bewaard.", "Sluiten", async function () {
            try {
                await api.setStatus(ticketId, "closed");
                toast("Gesprek gesloten.");
                await loadTickets();
                backToList();
            } catch (error) {
                if (!handleError(error)) toast("Gesprek sluiten mislukt.");
            }
        }, false);
    }

    function confirmDelete() {
        if (!state.ticket) return;
        var ticketId = state.ticket.id;
        openModal("Gesprek verwijderen?", "Het gesprek en alle berichten verdwijnen voor jou én voor support. Dit kan niet ongedaan worden.", "Verwijderen", async function () {
            try {
                await api.deleteTicket(ticketId);
                toast("Gesprek verwijderd.");
                await loadTickets();
                backToList();
            } catch (error) {
                if (!handleError(error)) toast("Gesprek verwijderen mislukt.");
            }
        }, true);
    }

    function confirmLogout() {
        openModal("Uitloggen?", "Je wordt uitgelogd op deze tv.", "Uitloggen", function () {
            openModal("Nog één keer bevestigen: uitloggen?", "Je wordt uitgelogd op deze tv.", "Uitloggen", function () {
                api.signOut();
                showLogin();
                toast("Je bent uitgelogd.");
            }, false);
        }, false);
    }

    function backToList() {
        if (state.chatTimer) clearInterval(state.chatTimer);
        if (state.chatRefreshTimer) clearInterval(state.chatRefreshTimer);
        state.chatTimer = null;
        state.chatRefreshTimer = null;
        state.ticket = null;
        state.messages = [];
        state.lastMessagesHtml = "";
        showView("list");
        startListPolling();
        loadTickets().then(function () {
            if (state.view === "list") focusFirst();
        });
    }

    function openModal(title, text, okLabel, action, danger) {
        state.modalAction = action;
        state.modalReturnFocus = document.activeElement;
        el.modalTitle.textContent = title;
        el.modalText.textContent = text;
        el.modalOk.textContent = okLabel;
        el.modalOk.className = danger ? "danger" : "";
        el.modal.classList.remove("hidden");
        setTimeout(function () { el.modalCancel.focus(); }, 40);
    }

    function closeModal() {
        el.modal.classList.add("hidden");
        state.modalAction = null;
        var previous = state.modalReturnFocus;
        state.modalReturnFocus = null;
        if (previous && previous.focus) previous.focus();
    }

    function runModalAction() {
        var action = state.modalAction;
        closeModal();
        if (!action) return;
        Promise.resolve().then(action).catch(function (error) {
            if (!handleError(error)) toast("Actie mislukt. Probeer opnieuw.");
        });
    }

    function toast(message) {
        el.toast.textContent = message;
        el.toast.classList.add("show");
        if (state.toastTimer) clearTimeout(state.toastTimer);
        state.toastTimer = setTimeout(function () {
            el.toast.classList.remove("show");
        }, 3200);
    }

    function exitApp() {
        try {
            if (window.tizen && window.tizen.application) {
                window.tizen.application.getCurrentApplication().exit();
                return;
            }
        } catch (error) { /* val terug op de browser */ }
        if (window.history.length > 1) window.history.back();
        else toast("Sluit de app met de terugknop van je tv.");
    }

    function handleBack() {
        if (!el.modal.classList.contains("hidden")) {
            closeModal();
            return;
        }
        if (state.view === "chat") {
            backToList();
            return;
        }
        if (state.view === "list") {
            openModal("App sluiten?", "Wil je ASK HELP DDA TV sluiten?", "Sluiten", exitApp, false);
            return;
        }
        if (state.view === "login") exitApp();
    }

    function isTextInput(node) {
        return node && (node.tagName === "INPUT" || node.tagName === "TEXTAREA");
    }

    function focusableNodes() {
        var scope = el.modal.classList.contains("hidden") ? document : el.modal;
        var nodes = scope.querySelectorAll('button, input, a[href], [tabindex]:not([tabindex="-1"])');
        return Array.prototype.slice.call(nodes).filter(function (node) {
            if (node.disabled) return false;
            if (node.closest && node.closest(".hidden")) return false;
            var rect = node.getBoundingClientRect();
            return rect.width > 0 && rect.height > 0;
        });
    }

    function moveFocus(key) {
        var nodes = focusableNodes();
        if (!nodes.length) return;
        var current = document.activeElement;
        if (!current || nodes.indexOf(current) < 0) {
            nodes[0].focus();
            return;
        }
        var dx = key === 39 ? 1 : key === 37 ? -1 : 0;
        var dy = key === 40 ? 1 : key === 38 ? -1 : 0;
        var base = current.getBoundingClientRect();
        var cx = base.left + base.width / 2;
        var cy = base.top + base.height / 2;
        var best = null;
        var bestScore = Infinity;
        nodes.forEach(function (node) {
            if (node === current) return;
            var rect = node.getBoundingClientRect();
            var nx = rect.left + rect.width / 2;
            var ny = rect.top + rect.height / 2;
            var ddx = nx - cx;
            var ddy = ny - cy;
            if (dx === 1 && ddx < 12) return;
            if (dx === -1 && ddx > -12) return;
            if (dy === 1 && ddy < 12) return;
            if (dy === -1 && ddy > -12) return;
            var primary = dx ? Math.abs(ddx) : Math.abs(ddy);
            var secondary = dx ? Math.abs(ddy) : Math.abs(ddx);
            var score = primary + secondary * 2.5;
            if (score < bestScore) {
                bestScore = score;
                best = node;
            }
        });
        if (best) best.focus();
    }

    function onKeyDown(event) {
        var key = event.keyCode || 0;
        if (key === 10009 || key === 27) {
            event.preventDefault();
            handleBack();
            return;
        }
        if (!el.modal.classList.contains("hidden")) {
            if (key === 9) {
                event.preventDefault();
                var nodes = focusableNodes();
                var index = nodes.indexOf(document.activeElement);
                if (nodes.length) nodes[(index + (event.shiftKey ? nodes.length - 1 : 1)) % nodes.length].focus();
                return;
            }
            if (key >= 37 && key <= 40) {
                event.preventDefault();
                moveFocus(key);
            }
            return;
        }
        if (key >= 37 && key <= 40) {
            if (isTextInput(document.activeElement) && (key === 37 || key === 39)) return;
            event.preventDefault();
            moveFocus(key);
            return;
        }
        if (key === 13 && document.activeElement === el.messageInput) {
            event.preventDefault();
            sendMessage();
        }
    }

    init();
})();
