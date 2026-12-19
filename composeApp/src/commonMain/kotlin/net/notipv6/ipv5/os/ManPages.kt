package net.notipv6.ipv5.os

data class ManEntry(
    val name: String,
    val section: String = "1",
    val summary: String,
    val synopsis: List<String>,
    val description: String,
    val options: List<Pair<String, String>> = emptyList(),
    val examples: List<String> = emptyList(),
    val seeAlso: List<String> = emptyList()
)

object ManPages {

    private val aliases: Map<String, String> = mapOf(
        "edit" to "nano",
        "vi" to "vim",
        "pbcopy" to "clip",
        "ifconfig" to "ip",
        "netstat" to "ss",
        "miis" to "mumps"
    )

    private val entries: Map<String, ManEntry> = listOf(
        // === Files & Text ===
        ManEntry(
            name = "ls",
            summary = "list directory contents",
            synopsis = listOf("ls [-a] [-l] [path]"),
            description = "Lists files and directories in the target path (defaults to current working directory). On narrow screens (<48 cols), -l switches to compact permissions + size format.",
            options = listOf(
                "-a" to "Include dotfiles (entries starting with '.').",
                "-l" to "Use long listing format with permissions and byte sizes."
            ),
            examples = listOf("ls -la ~", "ls /proc", "ls -a /var/spool/miis"),
            seeAlso = listOf("tree(1)", "find(1)", "cd(1)")
        ),
        ManEntry(
            name = "cd",
            summary = "change the shell working directory",
            synopsis = listOf("cd [dir]"),
            description = "Changes the current working directory to dir, or to /home when called with no arguments. Supports ~, ., and .. path segments.",
            examples = listOf("cd /etc/ipv5", "cd ~", "cd .."),
            seeAlso = listOf("pwd(1)", "ls(1)")
        ),
        ManEntry(
            name = "pwd",
            summary = "print name of current working directory",
            synopsis = listOf("pwd"),
            description = "Prints the full canonical path of the current working directory in the IPv5 OS virtual filesystem.",
            seeAlso = listOf("cd(1)", "ls(1)")
        ),
        ManEntry(
            name = "cat",
            summary = "concatenate files and print to standard output",
            synopsis = listOf("cat [file...]"),
            description = "Reads one or more files (including dynamic /proc and /dev nodes) and prints their contents. With no file arguments, passes stdin straight through.",
            examples = listOf("cat /proc/coffee", "cat /dev/ipv5", "cat ~/README.txt | clip"),
            seeAlso = listOf("head(1)", "tail(1)", "view(1)")
        ),
        ManEntry(
            name = "touch",
            summary = "create empty files or verify paths",
            synopsis = listOf("touch <file>..."),
            description = "Creates an empty file at each specified path if it does not already exist. Files under /home persist across app restarts.",
            examples = listOf("touch ~/notes.txt"),
            seeAlso = listOf("mkdir(1)", "nano(1)", "vim(1)")
        ),
        ManEntry(
            name = "mkdir",
            summary = "create directories",
            synopsis = listOf("mkdir [-p] <dir>..."),
            description = "Creates one or more directories in the virtual filesystem.",
            options = listOf(
                "-p" to "Create parent directories as needed without error if existing."
            ),
            examples = listOf("mkdir -p ~/projects/miis"),
            seeAlso = listOf("rm(1)", "ls(1)")
        ),
        ManEntry(
            name = "rm",
            summary = "remove files or directories",
            synopsis = listOf("rm [-r] [-f] <path>..."),
            description = "Deletes files or directories. Virtual /proc and /dev nodes cannot be removed, and attempting 'rm -rf /' will be stopped by quantum entanglement.",
            options = listOf(
                "-r, -R" to "Remove directories and their contents recursively.",
                "-f" to "Ignore nonexistent files and suppress error messages."
            ),
            examples = listOf("rm ~/old.txt", "rm -rf ~/tmp"),
            seeAlso = listOf("mv(1)", "cp(1)")
        ),
        ManEntry(
            name = "cp",
            summary = "copy files and directories",
            synopsis = listOf("cp [-r] <src> <dst>"),
            description = "Copies src to dst. Use -r to copy directories recursively.",
            options = listOf(
                "-r, -R" to "Copy directories recursively."
            ),
            examples = listOf("cp ~/hello.m ~/hello_bak.m"),
            seeAlso = listOf("mv(1)", "rm(1)")
        ),
        ManEntry(
            name = "mv",
            summary = "move or rename files and directories",
            synopsis = listOf("mv <src> <dst>"),
            description = "Renames src to dst, or moves it into a different directory.",
            examples = listOf("mv ~/draft.txt ~/final.txt"),
            seeAlso = listOf("cp(1)", "rm(1)")
        ),
        ManEntry(
            name = "chmod",
            summary = "change file mode bits",
            synopsis = listOf("chmod <mode> <path>"),
            description = "Updates the displayed permission string for a VFS node. Supports octal modes like 755 or 644 (and +x).",
            examples = listOf("chmod 755 ~/smoke.sh", "chmod +x ~/hello.m"),
            seeAlso = listOf("ls(1)")
        ),
        ManEntry(
            name = "echo",
            summary = "display a line of text",
            synopsis = listOf("echo [-n] [string...]"),
            description = "Writes its arguments separated by spaces to standard output. Environment variables like \$COLUMNS and \$HOME are expanded outside single quotes.",
            options = listOf(
                "-n" to "Do not output the trailing newline."
            ),
            examples = listOf("echo COLS=\$COLUMNS", "echo hello > ~/hi.txt"),
            seeAlso = listOf("env(1)", "cat(1)")
        ),
        ManEntry(
            name = "head",
            summary = "output the first part of files",
            synopsis = listOf("head [-n N] [-N] [file...]"),
            description = "Prints the first N lines (default 10) of each file or piped stdin.",
            options = listOf(
                "-n N, -N" to "Print the first N lines instead of 10."
            ),
            examples = listOf("cat /etc/ipv5/.errata | head -n 4"),
            seeAlso = listOf("tail(1)", "cat(1)")
        ),
        ManEntry(
            name = "tail",
            summary = "output the last part of files",
            synopsis = listOf("tail [-n N] [-N] [file...]"),
            description = "Prints the last N lines (default 10) of each file or piped stdin.",
            options = listOf(
                "-n N, -N" to "Print the last N lines instead of 10."
            ),
            examples = listOf("dmesg | tail -n 5"),
            seeAlso = listOf("head(1)", "cat(1)")
        ),
        ManEntry(
            name = "wc",
            summary = "print line, word, and byte counts",
            synopsis = listOf("wc [-l] [-w] [-c] [file...]"),
            description = "Counts lines, words, and bytes from files or piped stdin. With no flags, prints all three counts.",
            options = listOf(
                "-l" to "Print the newline count.",
                "-w" to "Print the word count.",
                "-c" to "Print the byte count."
            ),
            examples = listOf("grep -i mumps /usr/share/doc/lore.txt | wc -l"),
            seeAlso = listOf("grep(1)", "cat(1)")
        ),
        ManEntry(
            name = "grep",
            summary = "print lines matching a regular expression",
            synopsis = listOf("grep [-i] [-n] [-v] [-r] <pattern> [file...]"),
            description = "Searches files or piped stdin for lines matching a regex pattern.",
            options = listOf(
                "-i" to "Case-insensitive matching.",
                "-n" to "Prefix each matching line with its 1-based line number.",
                "-v" to "Invert match (select non-matching lines).",
                "-r, -R" to "Search directories recursively."
            ),
            examples = listOf("grep -in pdp11 /usr/share/doc/lore.txt", "dmesg | grep -i ipv5"),
            seeAlso = listOf("find(1)", "wc(1)")
        ),
        ManEntry(
            name = "find",
            summary = "search for files in a directory hierarchy",
            synopsis = listOf("find [path] [-name <glob>]"),
            description = "Recursively walks the VFS from path (default '.') and prints matching paths. Supports * and ? wildcards in -name.",
            options = listOf(
                "-name <glob>" to "Match filenames against a wildcard pattern."
            ),
            examples = listOf("find /etc", "find ~ -name '*.m'"),
            seeAlso = listOf("tree(1)", "ls(1)", "grep(1)")
        ),
        ManEntry(
            name = "tree",
            summary = "list contents of directories in a tree format",
            synopsis = listOf("tree [-a] [path]"),
            description = "Displays an ASCII directory tree up to 5 levels deep starting at path (default '.').",
            options = listOf(
                "-a" to "Include hidden dotfiles."
            ),
            examples = listOf("tree /etc", "tree -a ~"),
            seeAlso = listOf("ls(1)", "find(1)")
        ),
        ManEntry(
            name = "sort",
            summary = "sort lines of text",
            synopsis = listOf("sort [-r] [file...]"),
            description = "Sorts lines from files or piped stdin in lexicographical order.",
            options = listOf(
                "-r" to "Reverse the sort order."
            ),
            examples = listOf("ls ~ | sort -r"),
            seeAlso = listOf("uniq(1)", "rev(1)")
        ),
        ManEntry(
            name = "uniq",
            summary = "filter adjacent matching lines",
            synopsis = listOf("uniq [file...]"),
            description = "Collapses consecutive duplicate lines from files or stdin. Pair with sort to deduplicate globally.",
            examples = listOf("cat ~/log.txt | sort | uniq"),
            seeAlso = listOf("sort(1)")
        ),
        ManEntry(
            name = "rev",
            summary = "reverse lines characterwise",
            synopsis = listOf("rev [file...]"),
            description = "Reverses the characters of each line from files or stdin.",
            examples = listOf("echo ipv5 | rev"),
            seeAlso = listOf("tr(1)", "sort(1)")
        ),
        ManEntry(
            name = "tr",
            summary = "translate characters from stdin",
            synopsis = listOf("tr <set1> <set2>"),
            description = "Replaces each character in stdin found in set1 with the corresponding character in set2.",
            examples = listOf("echo ipv5 | tr ipv IPV"),
            seeAlso = listOf("rev(1)", "grep(1)")
        ),
        ManEntry(
            name = "nano",
            summary = "simple inline text editor (alias: edit)",
            synopsis = listOf("nano <file>", "edit <file>"),
            description = "Opens a straightforward full-screen editor overlay with Save and Cancel buttons. Files under /home persist across restarts; /proc files cannot be edited.",
            examples = listOf("nano ~/smoke.sh", "edit ~/.ipv5rc"),
            seeAlso = listOf("vim(1)", "view(1)", "cat(1)")
        ),
        ManEntry(
            name = "vim",
            summary = "Vi IMproved modal text editor (alias: vi)",
            synopsis = listOf("vim [file]", "vi [file]"),
            description = "Opens the IPv5 OS modal Vim editor. Starts in NORMAL mode; press 'i' (or tap INSERT) to edit, tap ESC to return to NORMAL, and type :q<Enter> to quit. Android Back and Ctrl+C will NOT rescue you — you must escape with :q or :q!.",
            options = listOf(
                "i / a / o" to "Enter INSERT mode.",
                "ESC" to "Return to NORMAL mode.",
                ":w [file]" to "Write buffer to disk (use :w! in read-only mode).",
                ":q / :q!" to "Quit (or force quit discarding unsaved changes).",
                ":wq / :x" to "Write and quit.",
                ":set nu" to "Toggle line numbers (:set number / :set nonumber).",
                ":help" to "Show Vim escape instructions."
            ),
            examples = listOf("vim ~/hello.m", "vi ~/notes.txt"),
            seeAlso = listOf("view(1)", "nano(1)")
        ),
        ManEntry(
            name = "view",
            summary = "start Vim in read-only mode (vim -R)",
            synopsis = listOf("view <file>"),
            description = "Opens a file in Vim with the readonly option enabled, just like 'vim -R'. Editing warns W10, normal :w fails with E45, and :w! overrides readonly (except on /proc files). Exit with :q or :q!.",
            examples = listOf("view /usr/share/doc/lore.txt", "view /etc/hosts"),
            seeAlso = listOf("vim(1)", "cat(1)", "nano(1)")
        ),
        ManEntry(
            name = "sh",
            summary = "execute a shell script file",
            synopsis = listOf("sh <script>"),
            description = "Reads a script from the VFS and executes each non-empty, non-comment (#) line sequentially. You can also run files directly with ./script.",
            examples = listOf("sh ~/smoke.sh > ~/smoke.out"),
            seeAlso = listOf("mumps(1)", "nano(1)")
        ),
        ManEntry(
            name = "clip",
            summary = "copy text or piped output to system clipboard (alias: pbcopy)",
            synopsis = listOf("clip [text...]", "<cmd> | clip", "<cmd> | pbcopy"),
            description = "Copies either its arguments or piped standard input to the device clipboard.",
            examples = listOf("cat ~/smoke.out | clip", "ipv5 | pbcopy"),
            seeAlso = listOf("cat(1)", "echo(1)")
        ),

        // === Networking ===
        ManEntry(
            name = "dig",
            summary = "real DNS-over-HTTPS lookup with IPv5 AAA synthesis",
            synopsis = listOf("dig [@server] <domain> [type] [+short] [+quantum]"),
            description = "Checks /etc/hosts first, then performs a real DoH lookup (Cloudflare 1.1.1.1 or Google 8.8.8.8 per /etc/resolv.conf) and synthesizes a 5-octet IPv5 AAA record.",
            options = listOf(
                "@server" to "Override upstream resolver (e.g., @8.8.8.8.8).",
                "type" to "A, AAAA, AAA, MX, TXT, NS, or ANY (default: A+AAAA+AAA).",
                "+short" to "Print terse answers only.",
                "+quantum" to "Generate a fresh quantum IPv5 AAA address instead of deterministic hash."
            ),
            examples = listOf("dig example.com", "dig example.com +short +quantum", "dig @8.8.8.8.8 ipv5.org MX"),
            seeAlso = listOf("nslookup(1)", "ipv5(5)", "whois(1)")
        ),
        ManEntry(
            name = "nslookup",
            summary = "query Internet domain name servers",
            synopsis = listOf("nslookup <domain>"),
            description = "Resolves a domain via real DoH and displays v4, v6, and synthesized 5-octet v5 addresses in classic nslookup format.",
            examples = listOf("nslookup example.com"),
            seeAlso = listOf("dig(1)", "ping(8)")
        ),
        ManEntry(
            name = "ip",
            section = "8",
            summary = "show real device interfaces, routes, and eth5 (alias: ifconfig)",
            synopsis = listOf("ip [a|addr|r|route|neigh]", "ifconfig"),
            description = "Inspects real local network interfaces alongside your emitted public IP, the 5-octet quantum interface eth5 (MTU 5555), and RFC 1149 avian interface pigeon0.",
            options = listOf(
                "a, addr" to "Show all network interfaces and addresses (default).",
                "r, route" to "Show the IPv4/IPv5 routing table.",
                "neigh" to "Show ARP / quantum neighbor table."
            ),
            examples = listOf("ip a", "ip r", "ip neigh", "ifconfig"),
            seeAlso = listOf("ss(8)", "ping(8)", "ipv5(5)")
        ),
        ManEntry(
            name = "ping",
            section = "8",
            summary = "send ICMP / ICMP5 echo requests",
            synopsis = listOf("ping [-c count] <host>"),
            description = "Pings a real IPv4/hostname over the network, or simulates 5-octet ICMP5 pings. Pinging 127.0.0.0.1 triggers predictive MIIS timing (replies arrive before Enter).",
            options = listOf(
                "-c count" to "Stop after sending count packets (default 4, max 10)."
            ),
            examples = listOf("ping -c 2 127.0.0.0.1", "ping -c 3 1.1.1.1"),
            seeAlso = listOf("traceroute(8)", "dig(1)")
        ),
        ManEntry(
            name = "curl",
            summary = "transfer data from a URL over HTTP/HTTPS",
            synopsis = listOf("curl [-I] [-s] <url>"),
            description = "Performs a real HTTP/HTTPS GET or HEAD request and prints headers or body (truncated for terminal readability).",
            options = listOf(
                "-I" to "Fetch HTTP response headers only (HEAD).",
                "-s" to "Silent mode (omit status banner)."
            ),
            examples = listOf("curl -I https://example.com", "curl https://example.com"),
            seeAlso = listOf("dig(1)", "ping(8)")
        ),
        ManEntry(
            name = "whois",
            summary = "client for the IPv5 / DNS directory service",
            synopsis = listOf("whois <domain|ip>"),
            description = "Displays registration, registrar, and chaotic 5-octet ASN ownership info for a domain or IP address.",
            examples = listOf("whois example.com", "whois 10.5.0.0.11"),
            seeAlso = listOf("dig(1)", "ipv5(5)")
        ),
        ManEntry(
            name = "traceroute",
            section = "8",
            summary = "print the route packets trace to a network host",
            synopsis = listOf("traceroute <host>"),
            description = "Traces the hop-by-hop path to a destination through local gateways, MGH basement relays, and 5-octet quantum routers.",
            examples = listOf("traceroute example.com"),
            seeAlso = listOf("ping(8)", "ip(8)")
        ),
        ManEntry(
            name = "ss",
            section = "8",
            summary = "dump socket statistics (alias: netstat)",
            synopsis = listOf("ss", "netstat"),
            description = "Displays active TCP, UDP5, MIIS, and avian (RFC 1149) listening and established sockets. Adapts column layout to terminal width.",
            examples = listOf("ss", "netstat"),
            seeAlso = listOf("ip(8)", "ps(1)")
        ),
        ManEntry(
            name = "ipv5",
            section = "5",
            summary = "generate five-octet quantum IPv5 addresses",
            synopsis = listOf("ipv5 [count]"),
            description = "Generates 1 to 10 five-octet IPv5 addresses complete with flux capacitor voltage and quantum entanglement index. Also see /etc/hosts, /etc/resolv.conf, and /dev/ipv5.",
            examples = listOf("ipv5", "ipv5 5", "cat /dev/ipv5"),
            seeAlso = listOf("dig(1)", "ip(8)", "mumps(1)")
        ),

        // === MUMPS / MIIS ===
        ManEntry(
            name = "mumps",
            summary = "sparse global tree interpreter (alias: miis)",
            synopsis = listOf("mumps", "mumps '<one-liner>'", "mumps <file.m>", "miis [file|code]"),
            description = "Runs the IPv5 MUMPS / MIIS 1969 interpreter. With no arguments, opens an interactive REPL (type H or Ctrl+C to exit). Globals prefixed with ^ persist across app restarts. Math evaluates strictly left-to-right: 1+2*3 is 9.",
            options = listOf(
                "S / W / K / ZW" to "SET, WRITE, KILL, ZWRITE (dump ^GLOBAL tree).",
                "F / I / E / H" to "FOR, IF, ELSE, HALT.",
                "XEC / VIB / GLO / SMR" to "MIIS chaos extensions.",
                "miis" to "Enables 1969 MIIS mode with ASCII 127 truthiness."
            ),
            examples = listOf("mumps ~/hello.m", "mumps 'S ^A(1)=42 ZW ^A'", "miis"),
            seeAlso = listOf("sh(1)", "df(1)")
        ),

        // === System & Extras ===
        ManEntry(
            name = "clear",
            summary = "clear the terminal scrollback",
            synopsis = listOf("clear"),
            description = "Clears all lines from the terminal viewport.",
            seeAlso = listOf("reboot(8)")
        ),
        ManEntry(
            name = "history",
            summary = "display command history list",
            synopsis = listOf("history"),
            description = "Prints numbered commands executed in this session (up to 200 entries). Use the ↑ and ↓ quick-key chips to recall commands.",
            seeAlso = listOf("alias(1)")
        ),
        ManEntry(
            name = "env",
            summary = "print all shell environment variables",
            synopsis = listOf("env"),
            description = "Displays the current environment table (USER, HOME, SHELL, TERM, PATH, HOSTNAME, COLUMNS, etc.).",
            seeAlso = listOf("export(1)", "unset(1)")
        ),
        ManEntry(
            name = "export",
            summary = "set shell environment variables",
            synopsis = listOf("export [KEY=VALUE...]"),
            description = "Sets one or more environment variables for \$VAR expansion. With no arguments, prints the current environment.",
            examples = listOf("export MODE=chaos", "echo \$MODE"),
            seeAlso = listOf("env(1)", "unset(1)")
        ),
        ManEntry(
            name = "unset",
            summary = "remove shell environment variables",
            synopsis = listOf("unset <name>..."),
            description = "Deletes one or more variables from the shell environment.",
            examples = listOf("unset MODE"),
            seeAlso = listOf("export(1)", "env(1)")
        ),
        ManEntry(
            name = "alias",
            summary = "define or display command aliases",
            synopsis = listOf("alias [name[='command']]"),
            description = "Creates a command shorthand expanded at the start of each pipeline stage. Add aliases to ~/.ipv5rc to load them on boot.",
            examples = listOf("alias ll='ls -la'", "alias"),
            seeAlso = listOf("unalias(1)", "nano(1)")
        ),
        ManEntry(
            name = "unalias",
            summary = "remove command aliases",
            synopsis = listOf("unalias <name>..."),
            description = "Removes one or more previously defined command aliases.",
            examples = listOf("unalias ll"),
            seeAlso = listOf("alias(1)")
        ),
        ManEntry(
            name = "help",
            summary = "show shell command index or command manual",
            synopsis = listOf("help [command]"),
            description = "Lists all available commands grouped by category and wrapped to \$COLUMNS. Passing a command name displays its manual page.",
            examples = listOf("help", "help vim"),
            seeAlso = listOf("man(1)")
        ),
        ManEntry(
            name = "man",
            summary = "display on-line reference manual pages",
            synopsis = listOf("man <command>", "man -k <keyword>"),
            description = "Formats and displays the manual page for any IPv5 OS command, wrapped dynamically to the current terminal width (\$COLUMNS).",
            options = listOf(
                "-k <keyword>" to "Search command names and summaries for a keyword."
            ),
            examples = listOf("man dig", "man vim", "man -k network"),
            seeAlso = listOf("help(1)")
        ),
        ManEntry(
            name = "uname",
            summary = "print system information",
            synopsis = listOf("uname [-a]"),
            description = "Prints the OS name, or full kernel, host ABI, and PDP-11/ARM64 build details with -a.",
            options = listOf(
                "-a" to "Print all system information."
            ),
            examples = listOf("uname -a"),
            seeAlso = listOf("neofetch(1)", "hostname(1)")
        ),
        ManEntry(
            name = "whoami",
            summary = "print effective user name",
            synopsis = listOf("whoami"),
            description = "Prints the current \$USER (defaults to root).",
            seeAlso = listOf("sudo(8)", "env(1)")
        ),
        ManEntry(
            name = "hostname",
            summary = "show the system host name",
            synopsis = listOf("hostname"),
            description = "Prints the hostname stored in /etc/hostname.",
            seeAlso = listOf("uname(1)")
        ),
        ManEntry(
            name = "date",
            summary = "print system UTC time and MUMPS \$HOROLOG",
            synopsis = listOf("date"),
            description = "Prints current UTC time along with Unix epoch day and MUMPS \$HOROLOG day,seconds.",
            seeAlso = listOf("uptime(1)", "mumps(1)")
        ),
        ManEntry(
            name = "uptime",
            summary = "tell how long the system has been running",
            synopsis = listOf("uptime"),
            description = "Reads /proc/uptime to display host uptime and chaotic load averages.",
            seeAlso = listOf("top(1)", "date(1)")
        ),
        ManEntry(
            name = "dmesg",
            section = "8",
            summary = "print kernel and PDP-11/MIIS ring buffer",
            synopsis = listOf("dmesg"),
            description = "Dumps boot messages from the IPv5 OS kernel, register 077400 smoke detector, eth5, and live device sensors.",
            examples = listOf("dmesg | tail -n 8"),
            seeAlso = listOf("uname(1)", "systemctl(8)")
        ),
        ManEntry(
            name = "ps",
            summary = "report a snapshot of current processes",
            synopsis = listOf("ps"),
            description = "Lists running IPv5 OS daemons (ipv5d, mumps-tree-gardener, pigeon-carrierd, defunct ipv6-compat, etc.). Adapts columns to \$COLUMNS.",
            seeAlso = listOf("top(1)", "systemctl(8)")
        ),
        ManEntry(
            name = "top",
            summary = "display live device metrics and top processes",
            synopsis = listOf("top"),
            description = "Shows real uptime, battery percentage, CPU cores/ABI, JVM heap usage, and top IPv5 daemons formatted for your screen width.",
            seeAlso = listOf("ps(1)", "free(1)")
        ),
        ManEntry(
            name = "free",
            summary = "display amount of free and used memory",
            synopsis = listOf("free"),
            description = "Displays real app heap usage alongside the 55MiB PDP-11 core swap space.",
            seeAlso = listOf("top(1)", "df(1)")
        ),
        ManEntry(
            name = "df",
            summary = "report filesystem disk space usage",
            synopsis = listOf("df"),
            description = "Shows usage for tmpfs (/), persistent /home store, MUMPS ^GLOBAL tree, and the slightly overfull /dev/ipv5.",
            seeAlso = listOf("resizefs(8)", "free(1)", "ls(1)")
        ),
        ManEntry(
            name = "resizefs",
            section = "8",
            summary = "resize persistent /home quota and show host backing path",
            synopsis = listOf("resizefs", "resizefs <256K..64M>"),
            description = "Displays or adjusts the persistent /home filesystem quota (default 512K, up to 64M). Files in /home are stored as real files on host storage so you can inspect them from a file explorer. Refuses to shrink below current usage.",
            examples = listOf("resizefs", "resizefs 4M", "resizefs 64M", "resizefs 512K"),
            seeAlso = listOf("df(1)", "factory-reset(8)")
        ),
        ManEntry(
            name = "neofetch",
            summary = "display IPv5 OS ASCII logo and host telemetry",
            synopsis = listOf("neofetch"),
            description = "Renders the 5-octet certified IPv5 banner with real device model, Android/iOS version, CPU, display resolution, memory, battery, and session IPv5 address. Stacks vertically on narrow screens (<64 cols).",
            seeAlso = listOf("uname(1)", "top(1)")
        ),
        ManEntry(
            name = "reboot",
            section = "8",
            summary = "restart the IPv5 OS terminal session",
            synopsis = listOf("reboot"),
            description = "Re-runs the PDP-11/70 MIIS-BIOS POST boot sequence and reloads ~/.ipv5rc. Persistent /home files and ^GLOBALs are preserved.",
            seeAlso = listOf("clear(1)", "factory-reset(8)")
        ),
        ManEntry(
            name = "factory-reset",
            section = "8",
            summary = "wipe persistent /home, ^GLOBALs, theme, and fontsize",
            synopsis = listOf("factory-reset --confirm"),
            description = "Restores the default /home files, clears all persistent MUMPS ^GLOBALs, and resets terminal appearance settings.",
            options = listOf(
                "--confirm" to "Required safety flag to actually perform the reset."
            ),
            seeAlso = listOf("reboot(8)")
        ),
        ManEntry(
            name = "fortune",
            summary = "print a random IPv5 / MIIS epigram",
            synopsis = listOf("fortune"),
            description = "Prints a random quote from the 1969-2026 MGH basement and Chaos Foundation archives.",
            examples = listOf("fortune | cowsay"),
            seeAlso = listOf("cowsay(1)")
        ),
        ManEntry(
            name = "cowsay",
            summary = "configurable five-legged speaking cow",
            synopsis = listOf("cowsay [message...]", "<cmd> | cowsay"),
            description = "Wraps a message (from args or stdin) in a speech bubble sized to \$COLUMNS above a certified 5-legged cow.",
            examples = listOf("fortune | cowsay", "cowsay moo in 5 octets"),
            seeAlso = listOf("fortune(1)", "sl(1)")
        ),
        ManEntry(
            name = "sl",
            summary = "cure your bad habit of mistyping ls",
            synopsis = listOf("sl"),
            description = "Sends a 5-octet freight train across your terminal when you accidentally type 'sl' instead of 'ls'.",
            seeAlso = listOf("ls(1)", "cowsay(1)")
        ),
        ManEntry(
            name = "sudo",
            section = "8",
            summary = "execute a command with polite superuser privileges",
            synopsis = listOf("sudo please <command>", "sudo make me a sandwich"),
            description = "Even root is not in the sudoers file unless you ask politely (or request a sandwich).",
            examples = listOf("sudo make me a sandwich", "sudo please uname -a"),
            seeAlso = listOf("whoami(1)")
        ),
        ManEntry(
            name = "ssh",
            summary = "OpenSSH / MIIS-Net remote login client",
            synopsis = listOf("ssh <host>"),
            description = "Attempts a 5-octet quantum SSH handshake. Try connecting to pdp11 (10.5.0.0.11) or localhost.",
            examples = listOf("ssh pdp11", "ssh 127.0.0.0.1"),
            seeAlso = listOf("ping(8)", "ip(8)")
        ),
        ManEntry(
            name = "systemctl",
            section = "8",
            summary = "inspect and control IPv5 OS service units",
            synopsis = listOf("systemctl [status|start|stop|restart] [service]"),
            description = "Lists or changes the state of virtual IPv5 daemons (ipv5d, mumps-tree-gardener, pigeon-carrierd, coffee-daemon, miis-dread).",
            examples = listOf("systemctl status", "systemctl restart coffee-daemon"),
            seeAlso = listOf("ps(1)", "dmesg(8)")
        ),
        ManEntry(
            name = "apt",
            section = "8",
            summary = "IPv5 Chaos package manager",
            synopsis = listOf("apt update", "apt install <package>"),
            description = "Simulates updating package lists from archive.ipv5.notipv6.net and virtually installing packages directly into /dev/null.",
            examples = listOf("apt update", "apt install flux-utils"),
            seeAlso = listOf("systemctl(8)")
        ),
        ManEntry(
            name = "crontab",
            summary = "display scheduled IPv5 cron jobs",
            synopsis = listOf("crontab"),
            description = "Prints the system crontab that maintains register 077400, empties the coffee pot at 3 AM, and checks pigeon0.",
            seeAlso = listOf("systemctl(8)", "date(1)")
        ),
        ManEntry(
            name = "theme",
            summary = "switch persistent terminal color palette",
            synopsis = listOf("theme [green|amber|ice|chaos]"),
            description = "Changes the terminal phosphor color scheme and persists it across restarts. When Accessibility Mode is on, high-contrast black-on-white overrides the theme.",
            examples = listOf("theme amber", "theme chaos"),
            seeAlso = listOf("fontsize(1)")
        ),
        ManEntry(
            name = "fontsize",
            summary = "adjust persistent terminal font size and column width",
            synopsis = listOf("fontsize [10..20]"),
            description = "Sets the terminal monospace font size in sp (10 to 20) and recalculates \$COLUMNS automatically. Persists across restarts.",
            examples = listOf("fontsize 12", "fontsize 15"),
            seeAlso = listOf("theme(1)", "echo(1)")
        )
    ).associateBy { it.name }

    fun render(args: List<String>, columns: Int): String {
        val w = columns.coerceIn(28, 120)
        if (args.isEmpty()) {
            val sb = StringBuilder()
            sb.appendLine("What manual page do you want?")
            wrapLine(
                "All ${entries.size + aliases.size} commands have man pages. Try 'man <cmd>', 'man -k <word>', or 'help'.",
                w
            ).forEach { sb.appendLine(it) }
            return sb.toString()
        }

        if (args[0] == "-k") {
            val query = args.drop(1).joinToString(" ").trim().lowercase()
            if (query.isEmpty()) return "usage: man -k <keyword>\n"
            val hits = entries.values.filter { e ->
                e.name.contains(query) ||
                    e.summary.lowercase().contains(query) ||
                    e.description.lowercase().contains(query)
            }.sortedBy { it.name }
            if (hits.isEmpty()) return "$query: nothing appropriate.\n"
            val sb = StringBuilder()
            for (h in hits) {
                wrapLine("${h.name}(${h.section}) - ${h.summary}", w).forEach { sb.appendLine(it) }
            }
            return sb.toString()
        }

        val rawTopic = args[0].lowercase()
        val canonical = aliases[rawTopic] ?: rawTopic
        val entry = entries[canonical]
            ?: return "No manual entry for $rawTopic.\nTry 'man -k $rawTopic' or 'help'.\n"

        val indent = if (w < 54) "  " else "    "
        val bodyWidth = (w - indent.length).coerceAtLeast(20)
        val sb = StringBuilder()

        // Skinny-screen informed header bar
        val tag = "${entry.name.uppercase()}(${entry.section})"
        val centerFull = "IPv5 OS Manual"
        val centerShort = "IPv5 OS"
        val header = when {
            tag.length * 2 + centerFull.length + 4 <= w -> {
                val gapTotal = w - tag.length * 2 - centerFull.length
                val leftGap = gapTotal / 2
                val rightGap = gapTotal - leftGap
                tag + " ".repeat(leftGap) + centerFull + " ".repeat(rightGap) + tag
            }
            tag.length * 2 + centerShort.length + 2 <= w -> {
                val gapTotal = w - tag.length * 2 - centerShort.length
                val leftGap = gapTotal / 2
                val rightGap = gapTotal - leftGap
                tag + " ".repeat(leftGap) + centerShort + " ".repeat(rightGap) + tag
            }
            tag.length * 2 + 1 <= w -> {
                tag + " ".repeat(w - tag.length * 2) + tag
            }
            else -> "$tag - IPv5 OS"
        }
        sb.appendLine(header)
        sb.appendLine()

        // NAME
        sb.appendLine("NAME")
        val aliasNote = if (rawTopic != canonical) "$rawTopic (alias of $canonical)" else entry.name
        for (line in wrapLine("$aliasNote - ${entry.summary}", bodyWidth)) {
            sb.appendLine("$indent$line")
        }
        sb.appendLine()

        // SYNOPSIS
        sb.appendLine("SYNOPSIS")
        for (syn in entry.synopsis) {
            for (line in wrapLine(syn, bodyWidth)) {
                sb.appendLine("$indent$line")
            }
        }
        sb.appendLine()

        // DESCRIPTION
        sb.appendLine("DESCRIPTION")
        for (line in wrapLine(entry.description, bodyWidth)) {
            sb.appendLine("$indent$line")
        }

        // OPTIONS
        if (entry.options.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("OPTIONS")
            val optIndent = "$indent  "
            val optWidth = (w - optIndent.length).coerceAtLeast(18)
            for ((flag, desc) in entry.options) {
                if (w >= 64 && flag.length <= 16) {
                    val colWidth = 18
                    val descWidth = (w - indent.length - colWidth).coerceAtLeast(20)
                    val wrappedDesc = wrapLine(desc, descWidth)
                    sb.appendLine("$indent${flag.padEnd(colWidth)}${wrappedDesc.first()}")
                    for (extra in wrappedDesc.drop(1)) {
                        sb.appendLine("$indent${" ".repeat(colWidth)}$extra")
                    }
                } else {
                    sb.appendLine("$indent$flag")
                    for (line in wrapLine(desc, optWidth)) {
                        sb.appendLine("$optIndent$line")
                    }
                }
            }
        }

        // EXAMPLES
        if (entry.examples.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("EXAMPLES")
            for (ex in entry.examples) {
                for (line in wrapLine(ex, bodyWidth)) {
                    sb.appendLine("$indent$line")
                }
            }
        }

        // SEE ALSO
        if (entry.seeAlso.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("SEE ALSO")
            for (line in wrapLine(entry.seeAlso.joinToString(", "), bodyWidth)) {
                sb.appendLine("$indent$line")
            }
        }

        return sb.toString()
    }

    private fun wrapLine(text: String, maxWidth: Int): List<String> {
        val width = maxWidth.coerceAtLeast(16)
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        var curr = StringBuilder()
        for (word in words) {
            if (curr.isEmpty()) {
                curr.append(word)
            } else if (curr.length + 1 + word.length <= width) {
                curr.append(' ').append(word)
            } else {
                lines.add(curr.toString())
                curr = StringBuilder(word)
            }
        }
        if (curr.isNotEmpty()) lines.add(curr.toString())
        return lines
    }
}
