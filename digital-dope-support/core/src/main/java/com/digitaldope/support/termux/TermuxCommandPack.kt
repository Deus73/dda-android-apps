package com.digitaldope.support.termux

/**
 * Termux extra keys: a bar of command buttons above the keyboard. A tap types the command at the
 * prompt without pressing Enter, so you can check it first. Long press shows a second command.
 */
private const val EXTRA_KEYS = """[['ESC','TAB','CTRL','ALT',{key: '-', popup: '|'},{key: '/', popup: '~'},'UP','DOWN'],[{key: 'ls -la', display: 'ls', popup: {key: 'ls -lah', display: 'ls -h'}},{key: 'cd ~', display: 'cd ~', popup: {key: 'cd ..', display: 'cd ..'}},{key: 'pwd', display: 'pwd'},{key: 'cat ', display: 'cat'},{key: 'grep -rn ', display: 'grep'},{key: 'find . -name ', display: 'find'},{key: 'tar -czf ', display: 'tar'},{key: 'chmod +x ', display: 'chmod'}],[{key: 'pkg update', display: 'upd', popup: {key: 'pkg upgrade', display: 'upg'}},{key: 'pkg install ', display: 'inst', popup: {key: 'pkg search ', display: 'search'}},{key: 'df -h', display: 'df', popup: {key: 'free -h', display: 'free'}},{key: 'uname -a', display: 'sys', popup: {key: 'uptime', display: 'uptime'}},{key: 'ps aux', display: 'ps', popup: {key: 'top', display: 'top'}},{key: 'ping -c 4 ', display: 'ping'},{key: 'curl -I ', display: 'curl'},{key: 'termux-setup-storage', display: 'store'}]]"""

/**
 * Script to paste into Termux. It replaces only the extra-keys line, so other settings such as
 * allow-external-apps stay as they are, and then reloads the settings.
 */
val TERMUX_SETUP_SCRIPT: String = listOf(
    "mkdir -p ~/.termux && touch ~/.termux/termux.properties && sed -i '/^extra-keys/d' ~/.termux/termux.properties && cat >> ~/.termux/termux.properties <<'EOF'",
    "extra-keys = $EXTRA_KEYS",
    "extra-keys-text-all-caps = false",
    "EOF",
    "termux-reload-settings",
).joinToString("\n")
