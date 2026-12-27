/*
 * Mobiele Winkel, beheer.
 * Houdt het telefoonvoorbeeld bij met dezelfde waarden als het formulier.
 */
(function () {
	'use strict';

	var phone = document.querySelector('.mw-phone');
	if (!phone) {
		return;
	}

	var strings = window.mwAdmin || {};
	var numberVars = {
		columns: ['--mw-columns', ''],
		gap: ['--mw-gap', 'px'],
		radius: ['--mw-radius', 'px'],
		section_space: ['--mw-section', 'px'],
		font_base: ['--mw-font', 'px'],
		font_heading: ['--mw-heading', 'px'],
		font_price: ['--mw-price', 'px'],
		header_height: ['--mw-header', 'px'],
		logo_size: ['--mw-logo', 'px'],
		button_height: ['--mw-button', 'px'],
		brand_height: ['--mw-brand-height', 'px'],
		brand_gap: ['--mw-brand-gap', 'px'],
		brand_columns: ['--mw-brand-columns', ''],
		category_columns: ['--mw-cat-columns', '']
	};
	var colorVars = {
		color_bg: '--mw-bg',
		color_surface: '--mw-surface',
		color_text: '--mw-text',
		color_muted: '--mw-muted',
		color_border: '--mw-border',
		color_accent: '--mw-accent',
		color_header: '--mw-header-bg',
		color_header_text: '--mw-header-text'
	};

	function setVar(name, value) {
		phone.style.setProperty(name, value);
	}

	function clamp(input) {
		var value = parseInt(input.value, 10);
		if (isNaN(value)) {
			value = parseInt(input.min, 10) || 0;
		}
		var min = parseInt(input.min, 10);
		var max = parseInt(input.max, 10);
		if (!isNaN(min)) {
			value = Math.max(min, value);
		}
		if (!isNaN(max)) {
			value = Math.min(max, value);
		}
		return value;
	}

	function syncNumber(source) {
		var id = source.getAttribute('data-mw-range') || source.getAttribute('data-mw-number');
		if (!id) {
			return;
		}
		var key = id.replace(/^mw-/, '');
		var value = clamp(source);
		document.querySelectorAll('[data-mw-range="' + id + '"], [data-mw-number="' + id + '"]').forEach(function (input) {
			if (input !== source) {
				input.value = value;
			}
		});
		var target = numberVars[key];
		if (target) {
			setVar(target[0], value + target[1]);
		}
	}

	document.querySelectorAll('[data-mw-range], [data-mw-number]').forEach(function (input) {
		input.addEventListener('input', function () {
			syncNumber(input);
		});
		input.addEventListener('change', function () {
			clamp(input);
			syncNumber(input);
		});
	});

	function hexToRgb(hex) {
		var value = (hex || '').replace('#', '');
		if (value.length === 3) {
			value = value[0] + value[0] + value[1] + value[1] + value[2] + value[2];
		}
		if (value.length !== 6) {
			return null;
		}
		return [parseInt(value.slice(0, 2), 16), parseInt(value.slice(2, 4), 16), parseInt(value.slice(4, 6), 16)];
	}

	function luminance(rgb) {
		var channels = rgb.map(function (channel) {
			channel = channel / 255;
			return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
		});
		return 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2];
	}

	function contrast(first, second) {
		var a = hexToRgb(first);
		var b = hexToRgb(second);
		if (!a || !b) {
			return 0;
		}
		var la = luminance(a);
		var lb = luminance(b);
		return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
	}

	function readableOn(background) {
		return contrast('#ffffff', background) >= contrast('#101010', background) ? '#ffffff' : '#101010';
	}

	function updateContrast() {
		var text = document.getElementById('mw-color_text');
		var surface = document.getElementById('mw-color_surface');
		var output = document.getElementById('mw-contrast');
		if (!text || !surface || !output) {
			return;
		}
		var ratio = contrast(text.value, surface.value);
		var formatted = ratio.toFixed(2).replace('.', ',');
		output.classList.toggle('is-low', ratio < 4.5);
		output.firstChild.textContent = 'Contrast tekst op kaarten: ' + formatted + ':1. ';
	}

	document.querySelectorAll('[data-mw-color]').forEach(function (input) {
		input.addEventListener('input', function () {
			var key = input.getAttribute('data-mw-color');
			var target = colorVars[key];
			if (target) {
				setVar(target, input.value);
			}
			var code = input.parentNode.querySelector('code');
			if (code) {
				code.textContent = input.value;
			}
			if (key === 'color_accent') {
				setVar('--mw-accent-text', readableOn(input.value));
			}
			updateContrast();
		});
	});

	function previewNode(name) {
		return phone.querySelector('[data-mw-preview="' + name + '"]');
	}

	function updateText(key, value) {
		var node = previewNode(key);
		if (node) {
			node.textContent = value;
		}
	}

	function updateLogo(value) {
		var node = previewNode('logo');
		if (!node) {
			return;
		}
		if (node.querySelector('img')) {
			return;
		}
		node.textContent = value;
	}

	var textFields = {
		shop_title: updateLogo,
		tagline: function (value) {
			updateText('tagline', value);
		},
		announcement: function (value) {
			updateText('announcement', value);
		},
		hero_title: function (value) {
			updateText('hero_title', value);
		},
		hero_text: function (value) {
			updateText('hero_text', value);
		},
		hero_cta_label: function (value) {
			updateText('hero_cta', value);
		},
		brands_title: function (value) {
			updateText('brands_title', value);
		},
		footer_text: function (value) {
			updateText('footer_text', value);
		}
	};

	Object.keys(textFields).forEach(function (key) {
		var input = document.getElementById('mw-' + key);
		if (!input) {
			return;
		}
		input.addEventListener('input', function () {
			textFields[key](input.value);
		});
	});

	var ratioSelect = document.getElementById('mw-image_ratio');
	if (ratioSelect) {
		ratioSelect.addEventListener('change', function () {
			setVar('--mw-ratio', ratioSelect.value.replace('-', ' / '));
		});
	}

	document.querySelectorAll('[data-mw-toggle]').forEach(function (input) {
		input.addEventListener('change', function () {
			var node = previewNode(input.getAttribute('data-mw-toggle'));
			if (node) {
				node.classList.toggle('is-hidden', !input.checked);
			}
		});
	});

	function brandPreview() {
		var container = phone.querySelector('[data-mw-preview="brand_logos"]');
		var rows = document.querySelectorAll('#mw-brands .mw-brand-row');
		if (!container) {
			return;
		}
		container.textContent = '';
		var count = 0;
		rows.forEach(function (row) {
			if (count >= 8) {
				return;
			}
			var name = row.querySelector('input[type="text"]');
			var thumb = row.querySelector('[data-mw-brand-thumb] img');
			if ((!thumb) && (!name || !name.value.trim())) {
				return;
			}
			var item = document.createElement('span');
			item.className = 'mw-preview-brand';
			if (thumb) {
				var image = document.createElement('img');
				image.src = thumb.src;
				image.alt = '';
				item.appendChild(image);
			} else {
				item.textContent = name.value.trim();
			}
			container.appendChild(item);
			count += 1;
		});
		if (!count) {
			var empty = document.createElement('span');
			empty.className = 'mw-preview-placeholder';
			empty.textContent = "Merkelogo's";
			container.appendChild(empty);
		}
	}

	function updateMediaPreview(key, attachment) {
		var node;
		if (key === 'logo_id') {
			node = previewNode('logo');
			if (node && attachment) {
				node.textContent = '';
				var logo = document.createElement('img');
				logo.src = attachment.sizes && attachment.sizes.medium ? attachment.sizes.medium.url : attachment.url;
				logo.alt = '';
				logo.style.height = 'var(--mw-logo)';
				logo.style.width = 'auto';
				node.appendChild(logo);
			}
		}
		if (key === 'hero_id' || key === 'hero_poster_id') {
			node = phone.querySelector('.mw-preview-hero__media');
			if (node && attachment) {
				node.textContent = '';
				var hero = document.createElement('img');
				hero.src = attachment.sizes && attachment.sizes.medium ? attachment.sizes.medium.url : attachment.url;
				hero.alt = '';
				node.appendChild(hero);
			}
		}
		if (key === 'hero_video_id') {
			node = phone.querySelector('.mw-preview-hero__media');
			if (node && attachment) {
				node.textContent = attachment.filename || 'Video gekozen';
			}
		}
	}

	function clearMediaPreview(key) {
		var node;
		if (key === 'logo_id') {
			node = previewNode('logo');
			if (node) {
				node.textContent = '';
			}
		}
		if (key === 'hero_id' || key === 'hero_poster_id' || key === 'hero_video_id') {
			node = phone.querySelector('.mw-preview-hero__media');
			if (node) {
				node.textContent = 'Hero-media';
			}
		}
	}

	function openLibrary(options, onSelect) {
		if (!window.wp || !window.wp.media) {
			return;
		}
		var frame = window.wp.media({
			title: options.title || 'Media kiezen',
			library: { type: options.type || 'image' },
			multiple: false
		});
		frame.on('select', function () {
			onSelect(frame.state().get('selection').first().toJSON());
		});
		frame.open();
	}

	function initMediaField(field) {
		var input = field.querySelector('[data-mw-media]');
		var thumb = field.querySelector('[data-mw-thumb]');
		var choose = field.querySelector('.mw-media-button');
		var clear = field.querySelector('.mw-media-clear');
		if (!input || !thumb || !choose) {
			return;
		}
		var key = input.getAttribute('data-mw-media');
		var type = field.getAttribute('data-type') || 'image';

		choose.addEventListener('click', function () {
			openLibrary({ type: type, title: type === 'video' ? 'Video kiezen' : 'Afbeelding kiezen' }, function (attachment) {
				input.value = attachment.id;
				thumb.textContent = '';
				if (type === 'image') {
					var image = document.createElement('img');
					image.src = attachment.sizes && attachment.sizes.thumbnail ? attachment.sizes.thumbnail.url : attachment.url;
					image.alt = '';
					thumb.appendChild(image);
				} else {
					var label = document.createElement('span');
					label.className = 'mw-media-empty';
					label.textContent = attachment.filename || 'Video gekozen';
					thumb.appendChild(label);
				}
				if (clear) {
					clear.hidden = false;
				}
				updateMediaPreview(key, attachment);
			});
		});

		if (clear) {
			clear.addEventListener('click', function () {
				input.value = '0';
				thumb.innerHTML = '<span class="mw-media-empty">' + (strings.noImage || 'Geen media gekozen') + '</span>';
				clear.hidden = true;
				clearMediaPreview(key);
			});
		}
	}

	document.querySelectorAll('.mw-media-field').forEach(initMediaField);

	function uniqueIndex() {
		return 'n' + String(Date.now()) + String(Math.floor(Math.random() * 1000));
	}

	var addBrand = document.getElementById('mw-add-brand');
	var brandList = document.getElementById('mw-brands');
	var template = document.getElementById('mw-brand-template');

	if (addBrand && brandList && template) {
		addBrand.addEventListener('click', function () {
			var html = template.innerHTML.replace(/__i__/g, uniqueIndex());
			var wrapper = document.createElement('div');
			wrapper.innerHTML = html.trim();
			var row = wrapper.firstElementChild;
			if (!row) {
				return;
			}
			brandList.appendChild(row);
			initBrandRow(row);
			var name = row.querySelector('input[type="text"]');
			if (name) {
				name.focus();
			}
			brandPreview();
		});
	}

	function initBrandRow(row) {
		var input = row.querySelector('[data-mw-brand-image]');
		var thumb = row.querySelector('[data-mw-brand-thumb]');
		var choose = row.querySelector('.mw-brand-media');
		var remove = row.querySelector('.mw-brand-remove');
		var up = row.querySelector('.mw-brand-up');
		var down = row.querySelector('.mw-brand-down');
		var name = row.querySelector('input[type="text"]');

		function refresh() {
			brandPreview();
		}

		if (choose && input && thumb) {
			choose.addEventListener('click', function () {
				openLibrary({ type: 'image', title: strings.chooseLogo || 'Logo kiezen' }, function (attachment) {
					input.value = attachment.id;
					thumb.textContent = '';
					var image = document.createElement('img');
					image.src = attachment.sizes && attachment.sizes.thumbnail ? attachment.sizes.thumbnail.url : attachment.url;
					image.alt = '';
					thumb.appendChild(image);
					refresh();
				});
			});
		}

		if (remove) {
			remove.addEventListener('click', function () {
				if (window.confirm(strings.confirmRemove || 'Dit merk verwijderen?')) {
					row.remove();
					refresh();
				}
			});
		}

		if (up) {
			up.addEventListener('click', function () {
				var previous = row.previousElementSibling;
				if (previous) {
					brandList.insertBefore(row, previous);
					refresh();
				}
			});
		}

		if (down) {
			down.addEventListener('click', function () {
				var next = row.nextElementSibling;
				if (next) {
					brandList.insertBefore(next, row);
					refresh();
				}
			});
		}

		if (name) {
			name.addEventListener('input', refresh);
		}
	}

	document.querySelectorAll('#mw-brands .mw-brand-row').forEach(initBrandRow);

	var categoryList = document.getElementById('mw-categories');
	if (categoryList) {
		categoryList.addEventListener('click', function (event) {
			var button = event.target.closest('.mw-category-up, .mw-category-down');
			if (!button) {
				return;
			}
			var row = button.closest('.mw-category-row');
			if (!row) {
				return;
			}
			if (button.classList.contains('mw-category-up') && row.previousElementSibling) {
				categoryList.insertBefore(row, row.previousElementSibling);
			}
			if (button.classList.contains('mw-category-down') && row.nextElementSibling) {
				categoryList.insertBefore(row.nextElementSibling, row);
			}
			button.focus();
		});
	}

	updateContrast();
})();
