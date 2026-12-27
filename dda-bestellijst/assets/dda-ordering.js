(function () {
	'use strict';
	const root = document.getElementById('dda-ordering-app');
	if (!root) return;
	const state = {
		tab: root.dataset.tab,
		nonce: root.dataset.nonce,
		bonUrl: root.dataset.bon,
		items: [],
		suppliers: [],
		statuses: {},
		products: [],
		search: '',
		supplier: '',
		stock: '',
		page: 1,
		hasMore: true,
		busy: false,
		lowCount: 0,
		threshold: 2
	};
	let searchTimer;
	let saveTimer;

	async function request(values) {
		const body = new FormData();
		body.set('action', 'dda_ordering');
		body.set('nonce', state.nonce);
		Object.entries(values).forEach(([key, value]) => body.set(key, value));
		const response = await fetch(ajaxurl, { method: 'POST', body, credentials: 'same-origin', cache: 'no-store' });
		const result = await response.json();
		if (!result.success) throw new Error(result.data?.message || 'Actie mislukt.');
		return result.data;
	}

	function el(tag, className, text) {
		const node = document.createElement(tag);
		if (className) node.className = className;
		if (text !== undefined) node.textContent = text;
		return node;
	}

	function actionButton(label, className, handler, ariaLabel) {
		const button = el('button', className, label);
		button.type = 'button';
		if (ariaLabel) button.setAttribute('aria-label', ariaLabel);
		if (handler) button.addEventListener('click', handler);
		return button;
	}

	function message(text, error) {
		let bar = root.querySelector('.dda-ordering-status');
		if (!bar) {
			bar = el('p', 'dda-ordering-status');
			bar.setAttribute('role', 'status');
			bar.setAttribute('aria-live', 'polite');
			root.appendChild(bar);
		}
		bar.textContent = text;
		bar.classList.toggle('is-error', Boolean(error));
	}

	function selectElement(options, value, withEmpty, emptyLabel) {
		const element = document.createElement('select');
		if (withEmpty !== false) {
			const empty = el('option', '', emptyLabel || 'Alle');
			empty.value = '';
			element.appendChild(empty);
		}
		Object.entries(options).forEach(([key, text]) => {
			const option = el('option', '', text);
			option.value = key;
			element.appendChild(option);
		});
		element.value = value;
		return element;
	}

	function selectField(options, value, labelText, withEmpty, emptyLabel) {
		const label = el('label', 'dda-field', labelText);
		label.appendChild(selectElement(options, value, withEmpty, emptyLabel));
		return label;
	}

	function supplierMap() {
		return Object.fromEntries(state.suppliers.map(supplier => [supplier.id, supplier.name]));
	}

	function supplierName(id) {
		return supplierMap()[id] || '';
	}

	function groupItems() {
		const groups = [];
		const index = new Map();
		state.items.forEach(item => {
			if (!index.has(item.supplier_id)) {
				const group = { id: item.supplier_id, name: item.supplier, items: [] };
				index.set(item.supplier_id, group);
				groups.push(group);
			}
			index.get(item.supplier_id).items.push(item);
		});
		return groups;
	}

	function totalQuantity(items) {
		return items.reduce((sum, item) => sum + Number(item.quantity || 0), 0);
	}

	function amount(count, singular, plural) {
		return count + ' ' + (Number(count) === 1 ? singular : plural);
	}

	function setItems(items) {
		state.items = items.map(item => Object.assign({}, item, {
			supplier: item.supplier || supplierName(item.supplier_id)
		}));
	}

	function render() {
		root.replaceChildren();
		if (state.tab === 'products') {
			renderFilters();
			renderProductsList();
		} else {
			renderOrder();
		}
	}

	function renderFilters() {
		const form = el('form', 'dda-ordering-filters');
		form.addEventListener('submit', event => event.preventDefault());

		const searchLabel = el('label', 'dda-field', 'Zoeken');
		const search = document.createElement('input');
		search.type = 'search';
		search.placeholder = 'Naam of SKU';
		search.value = state.search;
		search.addEventListener('input', () => {
			state.search = search.value;
			state.page = 1;
			clearTimeout(searchTimer);
			searchTimer = setTimeout(loadProducts, 300);
		});
		searchLabel.appendChild(search);
		form.appendChild(searchLabel);

		const supplierField = selectField(supplierMap(), state.supplier, 'Leverancier', true, 'Alle leveranciers');
		supplierField.querySelector('select').addEventListener('change', event => {
			state.supplier = event.target.value;
			state.page = 1;
			loadProducts();
		});
		form.appendChild(supplierField);

		const stockField = selectField({ low: 'Lage voorraad', out: 'Op 0' }, state.stock, 'Voorraad', true, 'Alle voorraad');
		stockField.querySelector('select').addEventListener('change', event => {
			state.stock = event.target.value;
			state.page = 1;
			loadProducts();
		});
		form.appendChild(stockField);

		const bulk = actionButton(
			'Lage voorraad toevoegen (' + state.lowCount + ')',
			'button dda-bulk',
			addLowStock,
			'Producten op of onder de drempel van ' + state.threshold + ' toevoegen'
		);
		bulk.disabled = state.lowCount === 0;
		form.appendChild(bulk);

		root.appendChild(form);
	}

	function updateBulkButton() {
		const bulk = root.querySelector('.dda-bulk');
		if (!bulk) return;
		bulk.textContent = 'Lage voorraad toevoegen (' + state.lowCount + ')';
		bulk.disabled = state.lowCount === 0;
	}

	function productRow(product) {
		const row = el('div', 'dda-product-row');
		if (product.image) {
			const image = document.createElement('img');
			image.src = product.image;
			image.alt = '';
			image.loading = 'lazy';
			image.className = 'dda-product-image';
			row.appendChild(image);
		}
		const info = el('div', 'dda-product-info');
		info.appendChild(el('span', 'dda-product-name', product.name));
		const meta = el('small', 'dda-product-meta');
		const parts = [];
		if (product.sku) parts.push('SKU ' + product.sku);
		parts.push('' === product.stock ? 'voorraad onbekend' : 'voorraad ' + product.stock);
		const supplier = supplierName(product.supplier_id);
		if (supplier) parts.push(supplier);
		meta.textContent = parts.join(' · ');
		info.appendChild(meta);
		row.appendChild(info);
		const onList = state.items.some(item => item.product_id === product.id);
		const add = actionButton(
			onList ? 'Staat op lijst' : 'Op bestellijst',
			'button',
			() => addToOrder(product),
			(onList ? 'Al op de bestellijst: ' : 'Zet op de bestellijst: ') + product.name
		);
		add.disabled = onList;
		row.appendChild(add);
		return row;
	}

	function renderProductsList() {
		let list = root.querySelector('.dda-product-list');
		if (!list) {
			list = el('div', 'dda-product-list');
			root.appendChild(list);
		}
		list.replaceChildren();
		if (!state.products.length) {
			list.appendChild(el('p', 'dda-empty', 'Geen producten gevonden met deze zoekopdracht of filters.'));
			return;
		}
		state.products.forEach(product => list.appendChild(productRow(product)));
		if (state.hasMore) {
			list.appendChild(actionButton('Meer producten laden', 'button', () => {
				state.page += 1;
				loadProducts(false);
			}));
		}
	}

	async function loadProducts(reset) {
		if (state.busy) return;
		state.busy = true;
		message('Producten laden...');
		try {
			const data = await request({
				operation: 'products',
				search: state.search,
				supplier: state.supplier,
				stock: state.stock,
				page: state.page
			});
			state.products = reset === false ? state.products.concat(data.products) : data.products;
			state.hasMore = data.products.length >= 20;
			renderProductsList();
			message('');
		} catch (error) {
			message(error.message, true);
		} finally {
			state.busy = false;
		}
	}

	function quantityStepper(item) {
		const wrap = el('div', 'dda-stepper');
		const minus = actionButton('−', 'button', null, 'Aantal verlagen voor ' + item.name);
		const plus = actionButton('+', 'button', null, 'Aantal verhogen voor ' + item.name);
		const input = document.createElement('input');
		input.type = 'number';
		input.min = '1';
		input.step = '1';
		input.value = item.quantity;
		input.className = 'dda-qty';
		input.setAttribute('aria-label', 'Aantal voor ' + item.name);
		function set(value) {
			item.quantity = Math.max(1, Math.round(Number(value) || 1));
			input.value = item.quantity;
			minus.disabled = item.quantity <= 1;
			scheduleSave();
		}
		minus.addEventListener('click', () => set(item.quantity - 1));
		plus.addEventListener('click', () => set(item.quantity + 1));
		input.addEventListener('change', () => set(input.value));
		minus.disabled = item.quantity <= 1;
		wrap.append(minus, input, plus);
		return wrap;
	}

	function orderItemRow(item) {
		const row = document.createElement('tr');
		row.dataset.productId = item.product_id;

		const nameCell = document.createElement('td');
		const link = el('a', '', item.name);
		link.href = item.edit || '#';
		nameCell.appendChild(link);
		if (item.sku) nameCell.appendChild(el('small', 'dda-sku', 'SKU ' + item.sku));

		const quantityCell = document.createElement('td');
		quantityCell.appendChild(quantityStepper(item));

		const supplierCell = document.createElement('td');
		const supplierSelect = selectElement(supplierMap(), item.supplier_id, false);
		supplierSelect.setAttribute('aria-label', 'Leverancier voor ' + item.name);
		supplierSelect.addEventListener('change', event => {
			item.supplier_id = event.target.value;
			item.supplier = supplierName(item.supplier_id);
			scheduleSave(true, item.product_id);
		});
		supplierCell.appendChild(supplierSelect);

		const statusCell = document.createElement('td');
		const statusSelect = selectElement(state.statuses, item.status, false);
		statusSelect.setAttribute('aria-label', 'Status voor ' + item.name);
		statusSelect.addEventListener('change', event => {
			item.status = event.target.value;
			item.status_label = state.statuses[item.status];
			refreshToolbar();
			scheduleSave();
		});
		statusCell.appendChild(statusSelect);

		const stockCell = el('td', 'dda-stock', '' === item.stock ? '-' : item.stock);

		const actionCell = document.createElement('td');
		actionCell.appendChild(actionButton('Verwijderen', 'button-link-delete', () => {
			const index = state.items.indexOf(item);
			if (index > -1) state.items.splice(index, 1);
			saveOrder().then(saved => {
				if (!saved) return;
				renderOrder();
				message(item.name + ' van de bestellijst gehaald.');
			});
		}, item.name + ' van de bestellijst halen'));

		row.append(nameCell, quantityCell, supplierCell, statusCell, stockCell, actionCell);
		return row;
	}

	function orderTable() {
		const scroll = el('div', 'dda-table-scroll');
		scroll.setAttribute('role', 'region');
		scroll.setAttribute('aria-label', 'Bestellijst per leverancier');
		scroll.tabIndex = 0;
		const table = el('table', 'widefat striped dda-order-table');
		const head = document.createElement('thead');
		head.innerHTML = '<tr><th scope="col">Product</th><th scope="col">Aantal</th><th scope="col">Leverancier</th><th scope="col">Status</th><th scope="col">Voorraad</th><th scope="col"><span class="screen-reader-text">Acties</span></th></tr>';
		table.appendChild(head);
		groupItems().forEach(group => {
			const body = document.createElement('tbody');
			const headRow = document.createElement('tr');
			headRow.className = 'dda-group-head';
			const cell = document.createElement('th');
			cell.colSpan = 6;
			cell.setAttribute('scope', 'colgroup');
			cell.appendChild(el('span', 'dda-group-name', '' === group.name ? 'Geen leverancier' : group.name));
			cell.appendChild(el('span', 'dda-group-meta', amount(group.items.length, 'regel', 'regels') + ' · ' + amount(totalQuantity(group.items), 'stuk', 'stuks')));
			const actions = el('span', 'dda-group-actions');
			if (group.id) {
				const bon = el('a', 'button-link', 'Bon');
				bon.href = state.bonUrl + '&view=bon&supplier=' + encodeURIComponent(group.id);
				bon.target = '_blank';
				bon.rel = 'noopener';
				bon.setAttribute('aria-label', 'Bestelbon openen voor ' + group.name);
				actions.append(
					bon,
					actionButton('CSV', 'button-link', () => exportOrder(group.id), 'CSV downloaden voor ' + group.name)
				);
			}
			cell.appendChild(actions);
			headRow.appendChild(cell);
			body.appendChild(headRow);
			group.items.forEach(item => body.appendChild(orderItemRow(item)));
			table.appendChild(body);
		});
		scroll.appendChild(table);
		return scroll;
	}

	function orderToolbar() {
		const bar = el('div', 'dda-order-toolbar');
		bar.appendChild(actionButton('Opslaan', 'button button-primary', () => saveOrder(), 'Bestellijst opslaan'));
		bar.appendChild(actionButton('CSV downloaden', 'button', () => exportOrder(''), 'Volledige bestellijst als CSV downloaden'));
		const bon = el('a', 'button', 'Afdrukken');
		bon.href = state.bonUrl + '&view=bon';
		bon.target = '_blank';
		bon.rel = 'noopener';
		bar.appendChild(bon);
		const received = state.items.filter(item => item.status === 'received').length;
		if (received) {
			bar.appendChild(actionButton('Binnen-regels wissen (' + received + ')', 'button', clearReceived, received + ' afgeronde regels van de bestellijst halen'));
		}
		return bar;
	}

	function refreshToolbar() {
		const bar = root.querySelector('.dda-order-toolbar');
		if (!bar) return;
		bar.replaceWith(orderToolbar());
	}

	function renderOrder(focusProductId) {
		root.replaceChildren();
		if (!state.items.length) {
			const empty = el('div', 'dda-empty-state');
			empty.appendChild(el('p', 'dda-empty', 'De bestellijst is leeg.'));
			const link = el('a', 'button', 'Producten zoeken');
			link.href = state.bonUrl + '&tab=products';
			empty.appendChild(link);
			root.appendChild(empty);
			return;
		}
		root.appendChild(orderToolbar());
		root.appendChild(orderTable());
		const groups = groupItems().length;
		root.appendChild(el('p', 'dda-order-totals', amount(state.items.length, 'regel', 'regels') + ' · ' + amount(totalQuantity(state.items), 'stuk', 'stuks') + ' · ' + amount(groups, 'leverancier', 'leveranciers')));
		if (focusProductId) {
			const row = root.querySelector('tr[data-product-id="' + focusProductId + '"]');
			const field = row && row.querySelector('select');
			if (field) field.focus();
		}
	}

	async function addToOrder(product) {
		if (state.items.some(item => item.product_id === product.id)) {
			message('Staat al op de bestellijst.', true);
			return;
		}
		state.items.push({
			product_id: product.id,
			name: product.name,
			sku: product.sku,
			stock: product.stock,
			edit: product.edit,
			supplier_id: product.supplier_id,
			supplier: supplierName(product.supplier_id),
			status: 'open',
			status_label: state.statuses.open,
			quantity: 1
		});
		renderProductsList();
		saveOrder().then(saved => {
			if (saved) message(product.name + ' staat op de bestellijst.');
		});
	}

	function payload() {
		return JSON.stringify(state.items.map(item => ({
			product_id: item.product_id,
			quantity: item.quantity,
			status: item.status,
			supplier_id: item.supplier_id
		})));
	}

	async function saveOrder() {
		message('Opslaan...');
		try {
			await request({ operation: 'save', items: payload() });
			message('Bestellijst opgeslagen.');
			return true;
		} catch (error) {
			message(error.message, true);
			return false;
		}
	}

	function scheduleSave(rerender, focusProductId) {
		clearTimeout(saveTimer);
		saveTimer = setTimeout(() => {
			saveOrder().then(saved => {
				if (saved && rerender) renderOrder(focusProductId);
			});
		}, 500);
	}

	async function addLowStock() {
		if (!state.lowCount) return;
		if (!window.confirm('Nog ' + state.lowCount + ' producten onder de drempel toevoegen met het voorgestelde aantal?')) return;
		message('Toevoegen...');
		try {
			const data = await request({ operation: 'bulk-low' });
			setItems(data.items);
			state.lowCount = data.low_count;
			updateBulkButton();
			renderProductsList();
			message(data.added + (data.added === 1 ? ' product toegevoegd.' : ' producten toegevoegd.'));
			if (data.added) {
				const link = el('a', '', 'Naar de bestellijst');
				link.href = state.bonUrl + '&tab=order';
				root.querySelector('.dda-ordering-status').append(' ', link);
			}
		} catch (error) {
			message(error.message, true);
		}
	}

	async function clearReceived() {
		if (!window.confirm('Alle regels met status Binnen van de bestellijst halen?')) return;
		message('Opruimen...');
		try {
			const data = await request({ operation: 'clear', scope: 'received' });
			setItems(data.items);
			state.lowCount = data.low_count;
			renderOrder();
			message(data.removed + (data.removed === 1 ? ' regel verwijderd.' : ' regels verwijderd.'));
		} catch (error) {
			message(error.message, true);
		}
	}

	async function exportOrder(supplier) {
		message('CSV maken...');
		try {
			const data = await request({ operation: 'export', supplier: supplier || '' });
			const link = document.createElement('a');
			link.href = URL.createObjectURL(new Blob([data.csv], { type: 'text/csv' }));
			link.download = data.filename;
			link.click();
			URL.revokeObjectURL(link.href);
			message('CSV gedownload.');
		} catch (error) {
			message(error.message, true);
		}
	}

	async function refreshOrder() {
		const data = await request({ operation: 'list' });
		setItems(data.items);
		state.suppliers = data.suppliers;
		state.statuses = data.statuses;
		state.lowCount = data.low_count;
		state.threshold = data.threshold;
		render();
	}

	refreshOrder()
		.then(() => {
			if (state.tab === 'products') loadProducts();
		})
		.catch(error => message(error.message, true));
})();
