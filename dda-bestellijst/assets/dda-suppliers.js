(function () {
    'use strict';
    const root = document.getElementById('dda-suppliers');
    if (!root) return;
    const list = root.querySelector('.dda-supplier-rows');
    const status = root.querySelector('.dda-supplier-status');
    let rows = JSON.parse(root.querySelector('.dda-supplier-data').textContent);
    let editing = false;
    let busy = false;

    const style = document.createElement('style');
    style.textContent = [
        '#dda-suppliers{font-size:13px}',
        '#dda-suppliers [hidden]{display:none!important}',
        '.dda-supplier-row{display:flex;flex-wrap:wrap;align-items:center;gap:8px 12px;border:1px solid #e2e4e7;border-radius:10px;padding:8px 12px;margin-bottom:6px;background:#fff;box-shadow:0 1px 2px rgba(0,0,0,.04);transition:box-shadow .15s,border-color .15s}',
        '.dda-supplier-row:hover{border-color:#c3c4c7;box-shadow:0 2px 6px rgba(0,0,0,.06)}',
        '.dda-supplier-row strong{overflow-wrap:anywhere;font-size:13px;color:#1d2327;font-weight:600;flex:1 1 auto;min-width:0}',
        '.dda-supplier-actions{display:flex;flex-wrap:wrap;align-items:center;gap:4px;flex:0 0 auto}',
        '.dda-supplier-actions a,.dda-supplier-actions button{min-height:28px;min-width:28px;display:inline-flex;align-items:center;justify-content:center;gap:4px;padding:3px 9px;font-size:11px;font-weight:600;border-radius:6px;border:1px solid #dcdcde;background:#f6f7f7;color:#1d2327;text-decoration:none;transition:background .15s,color .15s,border-color .15s}',
        '.dda-supplier-actions a:hover,.dda-supplier-actions button:hover{background:#2271b1;color:#fff;border-color:#2271b1}',
        '.dda-supplier-actions .is-copy{background:#eef3fb;color:#2271b1;border-color:#c3d4f0}',
        '.dda-supplier-actions .is-copy:hover{background:#2271b1;color:#fff}',
        '.dda-supplier-actions button:disabled{opacity:.4;cursor:not-allowed}',
        '#dda-suppliers .button{min-height:28px}',
        '#dda-suppliers label{display:grid;gap:2px;color:#1d2327;font-size:11px;font-weight:500}',
        '#dda-suppliers .edit-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:8px;width:100%}',
        '#dda-suppliers input{min-height:30px;min-width:0;width:100%;box-sizing:border-box;font-size:12px;border-radius:6px;border:1px solid #c3c4c7;padding:4px 8px}',
        '#dda-suppliers input[type=checkbox]{width:16px;min-height:16px}',
        '#dda-suppliers :focus-visible{outline:2px solid #2271b1;outline-offset:2px}',
        '.dda-supplier-status{color:#1d2327;font-size:11px;margin-top:4px;min-height:14px}',
        '.dda-supplier-status.is-error{color:#b32d2e}',
        '.dda-supplier-empty{color:#646970;font-size:12px;padding:8px 0;margin:0}',
    ].join('');
    document.head.appendChild(style);

    function message(text, error = false) {
        status.textContent = text;
        status.classList.toggle('is-error', error);
    }
    function legacyCopy(text) {
        const area = document.createElement('textarea');
        area.value = text;
        area.setAttribute('readonly', '');
        area.style.position = 'fixed';
        area.style.top = '-1000px';
        area.style.opacity = '0';
        document.body.appendChild(area);
        area.select();
        let copied = false;
        try { copied = document.execCommand('copy'); } catch (error) { copied = false; }
        area.remove();
        return copied;
    }
    async function request(values) {
        const body = new FormData();
        body.set('action', 'dda_suppliers');
        body.set('nonce', root.dataset.nonce);
        Object.entries(values).forEach(([key, value]) => body.set(key, value));
        const response = await fetch(ajaxurl, {method: 'POST', body, credentials: 'same-origin', cache: 'no-store'});
        const result = await response.json();
        if (!result.success) throw new Error(result.data?.message || 'Actie mislukt. Probeer opnieuw.');
        return result.data;
    }
    function button(label, action, container, cls = '') {
        const element = document.createElement('button');
        element.type = 'button';
        element.className = 'button' + (cls ? ' ' + cls : '');
        element.textContent = label;
        element.dataset.action = action;
        container.appendChild(element);
        return element;
    }
    function field(container, name, labelText, value, type = 'text', placeholder = '') {
        const label = document.createElement('label');
        const span = document.createElement('span');
        span.textContent = labelText;
        label.appendChild(span);
        const input = document.createElement('input');
        input.name = name;
        input.type = type;
        input.value = value || '';
        input.placeholder = placeholder;
        input.autocomplete = type === 'password' ? 'new-password' : 'off';
        if (name === 'name') input.required = true;
        label.appendChild(input);
        container.appendChild(label);
    }
    function render(values = rows) {
        list.replaceChildren();
        values.forEach(row => {
            const element = document.createElement('div');
            element.className = 'dda-supplier-row';
            element.dataset.id = row.id;
            if (editing) {
                const grid = document.createElement('div');
                grid.className = 'edit-grid';
                field(grid, 'name', 'Naam', row.name);
                field(grid, 'site', 'Website', row.site, 'url', 'https://');
                field(grid, 'login', 'Inlogpagina', row.login, 'url', 'https://');
                field(grid, 'user', 'Gebruiker', row.user, 'password', row.has_user ? 'Opgeslagen' : 'Invullen');
                field(grid, 'password', 'Wachtwoord', row.password, 'password', row.has_password ? 'Opgeslagen' : 'Invullen');
                element.appendChild(grid);
                const clearLabel = document.createElement('label');
                const clear = document.createElement('input');
                clear.type = 'checkbox';
                clear.name = 'clear_credentials';
                clear.checked = Boolean(row.clear_credentials);
                clearLabel.append(clear, 'Inloggegevens verwijderen');
                element.appendChild(clearLabel);
                button('Verwijderen', 'remove', element);
            } else {
                const name = document.createElement('strong');
                name.textContent = row.name || 'Groothandel';
                element.appendChild(name);
                const actions = document.createElement('div');
                actions.className = 'dda-supplier-actions';
                [['site', 'Website'], ['login', 'Inloggen']].forEach(([key, text]) => {
                    if (!/^https?:\/\//i.test(row[key])) return;
                    const link = document.createElement('a');
                    link.className = 'button';
                    link.textContent = text;
                    link.href = row[key];
                    link.target = '_blank';
                    link.rel = 'noopener noreferrer';
                    actions.appendChild(link);
                });
                const user = button('User', 'copy-user', actions, 'is-copy');
                user.disabled = !row.has_user;
                user.setAttribute('aria-label', 'Gebruikersnaam kopiëren voor ' + row.name);
                const password = button('WW', 'copy-password', actions, 'is-copy');
                password.disabled = !row.has_password;
                password.setAttribute('aria-label', 'Wachtwoord kopiëren voor ' + row.name);
                element.appendChild(actions);
            }
            list.appendChild(element);
        });
        if (!values.length) {
            const empty = document.createElement('p');
            empty.className = 'dda-supplier-empty';
            empty.textContent = 'Nog geen groothandels. Kies + Groothandel.';
            list.appendChild(empty);
        }
        root.querySelector('[data-action=edit]').hidden = editing || !values.length;
        root.querySelector('[data-action=save]').hidden = !editing;
        root.querySelector('[data-action=cancel]').hidden = !editing;
    }
    function draft() {
        return Array.from(list.querySelectorAll('.dda-supplier-row')).map(element => {
            const row = {...rows.find(row => row.id === element.dataset.id), id: element.dataset.id};
            element.querySelectorAll('input').forEach(input => row[input.name] = input.type === 'checkbox' ? input.checked : input.value);
            return row;
        });
    }
    function lock(value) {
        busy = value;
        root.setAttribute('aria-busy', String(value));
        root.querySelectorAll('button,input').forEach(element => {
            if (value) {
                element.dataset.wasDisabled = String(element.disabled);
                element.disabled = true;
            } else {
                element.disabled = element.dataset.wasDisabled === 'true';
            }
        });
    }
    root.addEventListener('click', async event => {
        const target = event.target.closest('button[data-action]');
        if (!target || busy) return;
        const action = target.dataset.action;
        message('');
        if (action === 'edit') {
            editing = true;
            render();
            list.querySelector('input')?.focus();
        } else if (action === 'add') {
            const values = editing ? draft() : rows.slice();
            values.push({id: 'new-' + crypto.randomUUID(), name: '', site: '', login: ''});
            editing = true;
            render(values);
            list.lastElementChild.querySelector('input').focus();
        } else if (action === 'cancel') {
            editing = false;
            render();
            message('Wijzigingen geannuleerd.');
            root.querySelector('[data-action=edit]:not([hidden]),[data-action=add]').focus();
        } else if (action === 'remove') {
            target.closest('.dda-supplier-row').remove();
            message('Kies Opslaan om de verwijdering te bewaren, of Annuleren om terug te gaan.');
            root.querySelector('[data-action=save]').focus();
        } else if (action === 'save') {
            const invalid = Array.from(list.querySelectorAll('input')).find(input => !input.checkValidity());
            if (invalid) { invalid.reportValidity(); return; }
            const values = draft();
            lock(true);
            message('Groothandels opslaan...');
            try {
                const data = await request({operation: 'save', revision: root.dataset.revision, rows: JSON.stringify(values)});
                rows = data.rows;
                root.dataset.revision = data.revision;
                editing = false;
                lock(false);
                render();
                message('Groothandels opgeslagen.');
                root.querySelector('[data-action=edit]:not([hidden]),[data-action=add]').focus();
            } catch (error) {
                lock(false);
                message(error.message, true);
            }
        } else if (action.startsWith('copy-')) {
            const id = target.closest('.dda-supplier-row').dataset.id;
            const field = action === 'copy-user' ? 'user' : 'password';
            lock(true);
            message('Kopiëren...');
            try {
                const data = await request({operation: 'copy', id, field});
                let copied = false;
                if (navigator.clipboard && navigator.clipboard.writeText) {
                    try { await navigator.clipboard.writeText(data.value); copied = true; }
                    catch (error) { copied = false; }
                }
                if (!copied) copied = legacyCopy(data.value);
                if (!copied) throw new Error('clipboard');
                message(field === 'user' ? 'Gebruikersnaam gekopieerd.' : 'Wachtwoord gekopieerd.');
            } catch (error) {
                message('Kopiëren mislukt. Controleer de klembordtoestemming en probeer opnieuw.', true);
            } finally {
                lock(false);
                target.focus();
            }
        }
    });
    window.addEventListener('beforeunload', event => {
        if (editing) { event.preventDefault(); event.returnValue = ''; }
    });
    render();
})();
