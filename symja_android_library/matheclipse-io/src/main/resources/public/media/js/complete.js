/*
 * Completion of the names of built-in symbols in the input cells of the notebook.
 *
 * While a name is typed in a cell (two letters or more, outside a string), a list of the built-in
 * names which start with it pops up under the cursor; Ctrl+Space or Ctrl+. opens it for a single
 * letter too. Up and Down choose a name, Return or Tab write it into the cell, Escape or a key
 * which moves the cursor closes the list. A click on a name writes it too. The names come from /ajax/complete/ (AJAXCompleteServlet).
 */
(function() {
	var MIN_PREFIX = 2;
	var DELAY = 120;

	var popup = null;       // the <ul> of the names
	var items = [];         // the names shown
	var selected = 0;
	var target = null;      // the textarea the list belongs to
	var wordStart = 0;      // where the name being typed starts in target.value
	var timer = null;
	var requestCount = 0;

	function isRequest(element) {
		return element && element.tagName == 'TEXTAREA' && element.classList.contains('request')
			&& !element.classList.contains('textsource');
	}

	/** The name which ends at the cursor: {start, prefix}, or null inside a string or a context. */
	function nameAtCursor(textarea) {
		if (textarea.selectionStart != textarea.selectionEnd)
			return null;
		var before = textarea.value.substring(0, textarea.selectionStart);
		var quotes = 0;
		for (var i = 0; i < before.length; i++) {
			if (before.charAt(i) == '\\')
				i++;
			else if (before.charAt(i) == '"')
				quotes++;
		}
		if (quotes % 2 == 1)
			return null;
		var match = /[$A-Za-z][$A-Za-z0-9]*$/.exec(before);
		if (!match)
			return null;
		var start = match.index;
		// a name in a context, Global`x, or a digit right before it is no built-in name
		if (start > 0 && /[`0-9]/.test(before.charAt(start - 1)))
			return null;
		return {start: start, prefix: match[0]};
	}

	/** The page coordinates of the cursor in the textarea, below its line. */
	function cursorPosition(textarea, index) {
		var style = window.getComputedStyle(textarea);
		var mirror = document.createElement('div');
		['fontFamily', 'fontSize', 'fontWeight', 'letterSpacing', 'lineHeight', 'paddingTop',
			'paddingRight', 'paddingBottom', 'paddingLeft', 'borderTopWidth', 'borderLeftWidth',
			'boxSizing', 'tabSize'].forEach(function(property) {
			mirror.style[property] = style[property];
		});
		mirror.style.position = 'absolute';
		mirror.style.visibility = 'hidden';
		mirror.style.whiteSpace = 'pre-wrap';
		mirror.style.wordWrap = 'break-word';
		mirror.style.width = textarea.clientWidth + 'px';
		mirror.textContent = textarea.value.substring(0, index);
		var marker = document.createElement('span');
		marker.textContent = '​';
		mirror.appendChild(marker);
		document.body.appendChild(mirror);
		var left = marker.offsetLeft, top = marker.offsetTop + marker.offsetHeight;
		document.body.removeChild(mirror);
		var box = textarea.getBoundingClientRect();
		return {
			left: box.left + window.pageXOffset + left - textarea.scrollLeft,
			top: box.top + window.pageYOffset + top - textarea.scrollTop
		};
	}

	function close() {
		if (popup) {
			popup.parentNode.removeChild(popup);
			popup = null;
		}
		items = [];
		target = null;
	}

	function select(index) {
		if (!popup || items.length == 0)
			return;
		selected = (index + items.length) % items.length;
		var children = popup.childNodes;
		for (var i = 0; i < children.length; i++)
			children[i].classList.toggle('selected', i == selected);
		children[selected].scrollIntoView({block: 'nearest'});
	}

	/** Write the chosen name over the one being typed, including the rest of it after the cursor. */
	function accept(index) {
		var textarea = target;
		var name = items[index].name;
		// the name being typed must still be the one the list was made for
		var word = nameAtCursor(textarea);
		if (!word || word.start != wordStart) {
			close();
			return;
		}
		var value = textarea.value;
		var end = textarea.selectionStart;
		var rest = /^[$A-Za-z0-9]*/.exec(value.substring(end))[0];
		textarea.value = value.substring(0, wordStart) + name + value.substring(end + rest.length);
		var cursor = wordStart + name.length;
		textarea.setSelectionRange(cursor, cursor);
		close();
		if (typeof refreshInputSize == 'function')
			refreshInputSize($(textarea));
		textarea.focus();
	}

	function show(textarea, start, completions) {
		close();
		if (completions.length == 0)
			return;
		target = textarea;
		wordStart = start;
		items = completions;
		popup = document.createElement('ul');
		popup.className = 'symja-complete';
		completions.forEach(function(completion, index) {
			var li = document.createElement('li');
			var name = document.createElement('span');
			name.className = 'symja-complete-name';
			name.textContent = completion.name;
			li.appendChild(name);
			if (completion.usage) {
				var usage = document.createElement('span');
				usage.className = 'symja-complete-usage';
				// a variable of a usage hint is written $expr$
				usage.textContent = completion.usage.replace(/\$([^$\s]+)\$/g, '$1');
				li.appendChild(usage);
			}
			li.addEventListener('mousedown', function(event) {
				// keep the focus in the cell
				event.preventDefault();
				event.stopPropagation();
				accept(index);
			});
			popup.appendChild(li);
		});
		var position = cursorPosition(textarea, start);
		popup.style.left = position.left + 'px';
		popup.style.top = position.top + 'px';
		document.body.appendChild(popup);
		select(0);
	}

	function lookup(textarea, explicit) {
		var word = nameAtCursor(textarea);
		if (!word || (!explicit && word.prefix.length < MIN_PREFIX)) {
			close();
			return;
		}
		var count = ++requestCount;
		fetch('/ajax/complete/?prefix=' + encodeURIComponent(word.prefix))
			.then(function(response) {
				return response.json();
			})
			.then(function(json) {
				// only the answer to the last question, while the cell still has the focus
				if (count != requestCount || document.activeElement != textarea)
					return;
				var now = nameAtCursor(textarea);
				if (!now || now.prefix != json.prefix)
					return;
				var completions = json.completions;
				if (!explicit && completions.length == 1 && completions[0].name == now.prefix)
					completions = [];
				show(textarea, now.start, completions);
			})
			.catch(function() {
				close();
			});
	}

	document.addEventListener('input', function(event) {
		var textarea = event.target;
		if (!isRequest(textarea))
			return;
		window.clearTimeout(timer);
		timer = window.setTimeout(function() {
			lookup(textarea, false);
		}, DELAY);
	}, true);

	// before the notebook's own keys: Up and Down move between cells and Shift+Return evaluates
	document.addEventListener('keydown', function(event) {
		var textarea = event.target;
		if (!isRequest(textarea))
			return;
		// Ctrl+Space, or Ctrl+. where the system takes Ctrl+Space for switching the keyboard
		if (event.ctrlKey && (event.key == ' ' || event.code == 'Space' || event.key == '.')) {
			event.preventDefault();
			lookup(textarea, true);
			return;
		}
		if (!popup || textarea != target)
			return;
		var handled = true;
		switch (event.key) {
		case 'ArrowLeft':
		case 'ArrowRight':
		case 'Home':
		case 'End':
		case 'PageUp':
		case 'PageDown':
			// the cursor leaves the name: the list no longer belongs to it
			close();
			handled = false;
			break;
		case 'ArrowDown':
			select(selected + 1);
			break;
		case 'ArrowUp':
			select(selected - 1);
			break;
		case 'Enter':
			if (event.shiftKey) {
				close();
				handled = false;
			} else
				accept(selected);
			break;
		case 'Tab':
			accept(selected);
			break;
		case 'Escape':
			close();
			break;
		default:
			handled = false;
		}
		if (handled) {
			event.preventDefault();
			event.stopPropagation();
		}
	}, true);

	document.addEventListener('blur', function(event) {
		if (event.target == target)
			window.setTimeout(close, 0);
	}, true);

	document.addEventListener('mousedown', function(event) {
		if (popup && !popup.contains(event.target))
			close();
	}, true);
})();
