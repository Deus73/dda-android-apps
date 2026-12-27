/*
 * Mobiele Winkel, voorkant.
 * Zoeken werkt ook zonder dit script via het formulier; dit script voegt
 * live resultaten, statusregels en toetsenbordgedrag toe.
 */
(function () {
	'use strict';

	var settings = window.mwShop;
	var shops = document.querySelectorAll('.mw-shop');

	function textFromHtml(html) {
		var doc = new DOMParser().parseFromString(html || '', 'text/html');
		return (doc.body.textContent || '').trim();
	}

	function resultItem(product) {
		var item = document.createElement('li');
		item.className = 'mw-search__result';

		var link = document.createElement('a');
		link.href = product.permalink || '#';

		var image = product.images && product.images[0] ? (product.images[0].thumbnail || product.images[0].src) : '';
		if (image) {
			var img = document.createElement('img');
			img.src = image;
			img.alt = '';
			img.width = 44;
			img.height = 44;
			img.loading = 'lazy';
			link.appendChild(img);
		}

		var name = document.createElement('span');
		name.className = 'mw-search__result-name';
		name.textContent = product.name || '';

		var price = document.createElement('span');
		price.className = 'mw-search__result-price';
		price.textContent = textFromHtml(product.price_html);

		link.appendChild(name);
		link.appendChild(price);
		item.appendChild(link);
		return item;
	}

	function initShop(shop) {
		var disclosure = shop.querySelector('.mw-disclosure');
		if (!disclosure) {
			return;
		}

		var input = disclosure.querySelector('.mw-search__input');
		var status = disclosure.querySelector('.mw-search__status');
		var results = disclosure.querySelector('.mw-search__results');
		if (!input || !status || !results) {
			return;
		}

		var timer = null;
		var controller = null;
		var requestId = 0;

		disclosure.addEventListener('toggle', function () {
			if (disclosure.open) {
				window.setTimeout(function () {
					if (disclosure.open) {
						input.focus();
					}
				}, 30);
			} else {
				input.value = '';
				status.textContent = '';
				results.textContent = '';
			}
		});

		function closeAndReturnFocus() {
			disclosure.open = false;
			var summary = disclosure.querySelector('summary');
			if (summary) {
				summary.focus();
			}
		}

		disclosure.addEventListener('keydown', function (event) {
			if (event.key === 'Escape') {
				event.preventDefault();
				closeAndReturnFocus();
			}
		});

		function showStatus(text) {
			status.textContent = text;
		}

		function runSearch(query) {
			if (!settings || !settings.storeApi) {
				return;
			}
			if (controller) {
				controller.abort();
			}
			controller = new AbortController();
			var currentRequest = ++requestId;
			showStatus(settings.strings.loading);
			results.textContent = '';
			results.setAttribute('aria-busy', 'true');

			var url = settings.storeApi + '?search=' + encodeURIComponent(query) + '&per_page=6';
			fetch(url, { signal: controller.signal, headers: { Accept: 'application/json' } })
				.then(function (response) {
					if (!response.ok) {
						throw new Error('HTTP ' + response.status);
					}
					return response.json();
				})
				.then(function (products) {
					if (!disclosure.open) {
						return;
					}
					results.textContent = '';
					if (!Array.isArray(products)) {
						throw new Error('Onverwacht antwoord');
					}
					if (!products.length) {
						showStatus(settings.strings.empty);
						return;
					}
					showStatus(products.length === 1 ? settings.strings.one : settings.strings.results.replace('%d', String(products.length)));
					products.forEach(function (product) {
						results.appendChild(resultItem(product));
					});
				})
				.catch(function (error) {
					if (error && error.name === 'AbortError') {
						return;
					}
					if (disclosure.open) {
						showStatus(settings.strings.error);
					}
				})
				.finally(function () {
					if (currentRequest === requestId) {
						results.removeAttribute('aria-busy');
					}
				});
		}

		input.addEventListener('input', function () {
			var query = input.value.trim();
			window.clearTimeout(timer);
			if (query.length < 2) {
				if (controller) {
					controller.abort();
				}
				showStatus('');
				results.textContent = '';
				return;
			}
			timer = window.setTimeout(function () {
				runSearch(query);
			}, 260);
		});
	}

	function initStickyCart(shop) {
		var bar = shop.querySelector('.mw-sticky');
		if (!bar) {
			return;
		}

		function setBarVisible(visible) {
			bar.classList.toggle('is-visible', visible);
			shop.classList.toggle('mw-bar-visible', visible);
		}

		function positionBar() {
			var rect = shop.getBoundingClientRect();
			var width = Math.min(rect.width, document.documentElement.clientWidth);
			bar.style.setProperty('--mw-bar-width', width + 'px');
			bar.style.setProperty('--mw-bar-left', (rect.left + width / 2) + 'px');
		}

		positionBar();
		window.addEventListener('resize', positionBar);
		if ('ResizeObserver' in window) {
			new ResizeObserver(positionBar).observe(shop);
		}

		if (!('IntersectionObserver' in window)) {
			setBarVisible(true);
			return;
		}
		var observer = new IntersectionObserver(function (entries) {
			entries.forEach(function (entry) {
				setBarVisible(entry.isIntersecting);
				if (entry.isIntersecting) {
					positionBar();
				}
			});
		}, { threshold: 0 });
		observer.observe(shop);
	}

	Array.prototype.forEach.call(shops, function (shop) {
		initShop(shop);
		initStickyCart(shop);
	});
})();
