# Legacy Migration Companion

**You code, it watches and advises — no prompting needed.**

Migrating a legacy Java application (the kind that lives in banks and public
administration for a decade) is mostly watching for the hundred small things
that break between versions: `javax` imports, a removed security adapter, a
renamed property that now silently does nothing. This companion sits in a side
floating panel and watches **your screen while you write and act** — like a
pair programmer looking over your shoulder who never touches your keyboard,
but taps you on the shoulder when something relevant appears: a compilation
error, failing tests, a `javax` import you just typed. **Your code does not
need to be on this disk at all**: work in GitHub Codespaces, a remote IDE or
a browser, because the companion watches your screen, not your filesystem. A
local AI model reads what changed on screen and proactively
tells you what it sees, what to do now, and gives you the corrected snippet
ready to copy and paste. You never have to ask it anything. A chat exists,
but only as an optional extra.

## What it does

- **Screen pair programming first** (see below): a small floating
  always-on-top HTML panel with a robot companion avatar that visibly
  reacts — watching 👀, thinking 🤔, celebrating a green build 🎉,
  doubting 🧐, alerting ⚠️, paused ⏸️ — and a chat-style feed of advice
  bubbles that arrive on their own while you code, wherever your code
  lives. It talks like a pair programmer: *"I see that `javax` import —
  that should already be `jakarta`, paste this"*, *"BUILD SUCCESS, that
  looks right! Now run the tests: `mvn -q test`"*, with copy-paste
  snippets and commands in every bubble that needs one.
- **Honest uncertainty + check online**: when the companion is not sure
  (the model says so, or no rule matched what it saw), the bubble says
  *"Not sure about this one — let me check"* and offers a **Check
  online 🔎** button that opens the suggested search query in
  DuckDuckGo. It never searches by itself and never claims it did —
  you click, you see the results, no API keys involved.
- **Optional local project scan**: if you also point it at a project
  directory on this disk, every save triggers a rescan and the findings
  become extra context (checklist, copy-paste fixes). Never required.
- **Any Java migration jump, not one fixed leap.** It detects your current
  Spring Boot and Java versions from the build file and applies the rules for
  your source → destination path:
  - Spring Boot **2 → 3**: Jakarta namespace, Spring Security 6
    (`WebSecurityConfigurerAdapter`, `antMatchers`, method security),
    `spring.factories` → `AutoConfiguration.imports`, renamed properties
    (`spring.data.redis`, `spring.sql.init`), end-of-life dependencies
    (Springfox, Hystrix, Zuul, Log4j 1), JUnit 4 → 5, PowerMock.
  - Spring Boot **3 → 4** (initial set): JSpecify nullability, Jackson 3,
    `RestTemplate` → `RestClient`, Undertow removal, `@MockBean` →
    `@MockitoBean`.
  - Java **8/11 → 17 → 21**: internal APIs, `Observable`, `finalize()`,
    legacy date APIs, `StringBuffer`.
  - Destination is configurable: `--companion.target.boot=4 --companion.target.java=21`
    (default: next step from what is detected). Jumping 2 → 4 applies both
    rule sets in order.
- **Copy-paste fixes.** Each finding card carries the corrected code — the
  `jakarta` import, the `SecurityFilterChain` bean replacing your adapter,
  the renamed property — with a **Copy** button.
- **Live checklist** that ticks itself off as categories clear, always
  pointing at the next step. Advice is prioritised by severity, grouped,
  and never repeated if nothing changed.
- **Build validation** on demand from the panel (configurable command,
  default `mvn -o -q compile`), reported back into the feed.
- **Git diff awareness**: if the project is a repo, it advises on the diff
  as a whole — giant uncommitted diffs, config changes without tests,
  good commit checkpoints.
- **Live screen watching with local AI** (opt-in, see below): every few
  seconds it captures your desktop, OCRs it locally with Tesseract, diffs
  the text against the previous snapshot, and when a relevant change
  appears — error, stack trace, failing tests, migration-relevant code —
  it immediately asks a **local [Ollama](https://ollama.com) model** for
  brief, actionable advice grounded in what is on screen (plus local
  project findings, only if you configured that optional scan). Advice
  cards appear on their own in the panel, with a
  cooldown so the same warning is never repeated while you fix it.
- **Honest fallback**: if Ollama is not running or the model is not pulled,
  the rule engine answers instead and the card is labelled
  `[Rules — Ollama not reachable]`. The companion never pretends an LLM
  answered when it didn't. The panel always shows whether screen watching
  is active or paused, when it last analysed your screen, and which brain
  (AI model or rules) gave the last advice.

## Windows one-click (start-companion.bat)

On Windows you do not need to install anything by hand first. Download
[`start-companion.bat`](start-companion.bat) (or clone the repo and use the
copy in its root) and **double-click it**. It is a plain `.bat`, so there
is no PowerShell execution-policy to change and no admin rights needed.

Step by step, the script:

1. Checks for **Java 21+**; if missing, offers to install Microsoft
   OpenJDK 21 with `winget` — only if you say yes.
2. Checks for **Maven**; if missing, downloads a portable copy into a
   local `.companion-tools` folder (no install, no admin).
3. Gets the code: uses the checkout the script sits in, `git pull`s an
   existing clone, clones with Git, or — with no Git at all — downloads
   and unzips the GitHub ZIP.
4. Checks **Tesseract OCR** (reads your screen locally); if missing,
   offers a `winget` install. Say no and it still starts, but screen
   watching will report OCR unavailable.
5. Checks **Ollama** and the `qwen2.5-coder:1.5b` model (about 1 GB);
   offers the `winget` install and the model download, starts the
   Ollama server if needed. Say no and advice comes from the rule
   engine only, clearly labelled in the panel.
6. Builds the jar (`mvn -DskipTests package` — tests are skipped here
   for a fast start; the full suite runs in CI), starts it with
   `--companion.screen.enabled=true`, opens <http://localhost:8090> in
   your browser once it answers, and keeps the logs in the window.
   Press **Ctrl+C** there to stop.

Nothing is installed without your explicit yes at each step, and every
failure message says what happened and what to do next. Requirements:
Windows 10/11 (for `winget`, `curl.exe` and `tar.exe`, all shipped with
Windows) and an internet connection for the first run.

## Windows portable, no admin (start-companion-portable.bat)

No admin rights on the machine, or you simply do not want anything
installed? Download
[`start-companion-portable.bat`](start-companion-portable.bat) and
**double-click it**. It never runs an installer, never touches the
system `PATH` or the registry: everything it downloads goes into a
`.companion-tools` folder next to the `.bat`, and every environment
variable (`JAVA_HOME`, `PATH`, `TESSDATA_PREFIX`, `OLLAMA_MODELS`)
exists only inside that console window. **Delete `.companion-tools`
and every download is gone.**

What it fetches, only with your explicit yes at each step, and only
from official sources:

| Piece | Source | Size | Skipped when |
|---|---|---|---|
| Java 21 (Eclipse Temurin zip) | [Adoptium API](https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse) | ~205 MB | Java 21+ already on the PC |
| Maven 3.9.11 zip | [Apache archive](https://archive.apache.org/dist/maven/maven-3/3.9.11/binaries/apache-maven-3.9.11-bin.zip) | ~9 MB | Maven already on the PC |
| Companion code | GitHub ZIP of this repo (no Git needed) | small | the `.bat` sits inside a checkout |
| Ollama zip | [ollama/ollama GitHub releases](https://github.com/ollama/ollama/releases/latest/download/ollama-windows-amd64.zip) | ~1.6–1.8 GB (bundles GPU libraries) | you say no → rules-only advice, labelled |
| `qwen2.5-coder:1.5b` model | Ollama registry, stored in `.companion-tools\ollama-models` | ~1 GB | you say no → rules-only advice, labelled |

First run with everything accepted: about **3 GB** of downloads.
Without Ollama and the model: about **215 MB**. Later runs reuse
`.companion-tools` and download nothing.

One honest exception: **Tesseract OCR has no official portable
Windows build** (only an installer), and this launcher will not fetch
binaries from unofficial mirrors. So in portable mode Tesseract is
optional: it is used if already installed on the PC or if you drop a
portable copy into `.companion-tools\tesseract\` (`tesseract.exe` plus
`tessdata`). Without it the panel still opens, but screen advice
stays off and says so instead of guessing at your screen. If you can
install software, `start-companion.bat` above sets Tesseract up for
you via `winget`.

Portable vs installer launcher, in short: the installer one is the
shortest path on your own PC (winget handles Java, Tesseract and
Ollama); the portable one changes nothing on the machine and is the
one to use without admin rights, accepting the Tesseract caveat.

## Quickstart (screen-only, minimal)

Requires Java 21, Maven, Tesseract and Ollama (details below). No local
project needed — your code can be in Codespaces:

```bash
git clone https://github.com/ar-engineering-dev/legacy-migration-companion.git
cd legacy-migration-companion
mvn spring-boot:run -Dspring-boot.run.arguments="--companion.screen.enabled=true"
# open http://localhost:8090, click Float, then code in Codespaces/your IDE
```

Optional extra context from a local checkout:
`--companion.project-dir=/path/to/your/legacy-app`.

## Demo

A synthetic Boot 2.7 / Java 11 app with typical problems lives in
`examples/legacy-demo`:

```bash
./examples/demo.sh
```

Open http://localhost:8090. You will see blockers for `javax.persistence`,
`WebSecurityConfigurerAdapter`, `spring.factories`, Springfox and the old
Java version, each with a copy-ready fix. Now change one `javax` import to
`jakarta` in your editor and save — without touching the chat, a card
appears: *Fixed*, plus the suggested next step. That is the whole idea.

## Screen watching: the pair-programming flow

Screen watching is **off by default** for privacy. One flag turns it on:

```bash
--companion.screen.enabled=true
```

### What you need on your machine (Windows example)

1. **Java 21 + Maven** (to run this app).
2. **Tesseract OCR** — the eyes. On Windows:
   `winget install UB-Mannheim.TesseractOCR`
   (or the installer from the Tesseract wiki). If `tesseract` is not on
   your PATH, point at it explicitly:
   `--companion.screen.tesseract-path="C:\Program Files\Tesseract-OCR\tesseract.exe"`
3. **Ollama + a lightweight code model** — the brain. Install
   [Ollama](https://ollama.com), then:
   ```bash
   ollama pull qwen2.5-coder:1.5b
   ```
   About 1 GB, runs on CPU. If your machine has RAM to spare,
   `qwen2.5-coder:3b` gives noticeably better advice:
   `--companion.ollama.model=qwen2.5-coder:3b`.
   Without Ollama the flow still works, but advice comes from the rule
   engine and is labelled as such.

### Run it and float the panel

```bash
mvn spring-boot:run -Dspring-boot.run.arguments="--companion.screen.enabled=true"
# open http://localhost:8090 and click "Float"
```

**Float** opens the panel as a small always-on-top window using the
Document Picture-in-Picture API (Chrome/Edge). If your browser does not
support it, Float opens a small popup window instead (not always-on-top)
and says so. Then code as usual — in Codespaces, a remote IDE, or a local
editor. When an error or relevant code appears on screen, an
advice bubble lands in the chat feed by itself: *I see… / Try this…*
plus a copy-paste snippet or command when one applies, and the avatar
changes mood with what is happening (thinking while the model works,
celebrating a green build, doubting when it is not sure — with a
**Check online** button carrying the query it suggests). Pause/resume any time from the panel;
stopping the app stops everything. The companion never types, clicks or
edits your files — it only advises.

### Configuration

| Property | Default | Meaning |
|---|---|---|
| `companion.screen.enabled` | `false` | Master switch (opt-in) |
| `companion.screen.interval-seconds` | `10` | Capture + OCR cadence |
| `companion.screen.cooldown-seconds` | `120` | Same visible situation advised at most once per window |
| `companion.screen.min-advice-gap-seconds` | `20` | Minimum gap between advice cards |
| `companion.screen.ai-enabled` | `true` | Ask the local LLM first (rules fallback) |
| `companion.screen.tesseract-path` | `tesseract` | Tesseract executable |
| `companion.ollama.model` | `qwen2.5-coder:1.5b` | Local model for screen advice and chat |
| `companion.ollama.base-url` | `http://localhost:11434` | Ollama endpoint |
| `companion.ollama.timeout-seconds` | `45` | Give up on the model after this, use rules |
| `companion.project-dir` | *(empty)* | Optional local project to scan for extra context; empty = screen-only |

### Privacy

- Captures are taken locally (Java Robot, all monitors), written to a temp
  file, OCR'd locally, analysed, and **deleted**. Nothing is uploaded
  anywhere; there is no cloud component in this project at all. The OCR
  text goes only to your local Ollama.
- If Tesseract is not installed, screen advice stays off and the panel
  says so — the companion does not guess at what is on your screen.

## Architecture

```
your screen (Codespaces / remote IDE / local editor)
        │  Robot capture ──> Tesseract OCR ──> diff vs previous snapshot
        │  relevant change? ──> cooldown gate
        ▼
AdvisorService ──> Ollama (local AI) first, screen rules fallback (labelled)
        ▼
advice cards ──SSE──> floating panel (Document PiP, Copy buttons)

optional: local project-dir ──save──> WatchService ──> RuleEngine findings
          (extra context only; absent = screen-only, nothing breaks)
```

Java 21 + Spring Boot 3 WebFlux, no paid dependencies, no build step for
the panel (plain HTML/JS served by the app).

## Honest limitations

- Rules are line-based and explainable, not a compiler: they can miss
  multi-line constructs and cannot see behaviour changes (that is what your
  test suite is for). Treat advice as a senior colleague's glance, not proof.
- Boot 3 → 4 rules are an initial set, marked preview; expect additions as
  Boot 4 settles.
- Screen watching reads your screen with OCR, not with human eyes: small
  fonts, low contrast themes and dense IDE layouts degrade it, and OCR can
  misread characters (the model is told not to invent what it cannot see).
  It reacts to *text* changes; it does not understand layout, colours or
  icons. A local vision model would be the next step.
- Real desktop capture cannot be exercised in CI/headless environments;
  the diff/cooldown/prompt logic is unit-tested on simulated OCR text, and
  capture itself is plain `java.awt.Robot` on your machine.
- The floating always-on-top window needs Chrome/Edge (Document
  Picture-in-Picture); other browsers get a small popup that is not
  always-on-top.
- The avatar's moods reflect real backend activity (capture, analysis,
  advice, pause), but they are a friendly signal, not extra information:
  the bubble text is the advice.
- "Check online" only opens a search in your browser with the suggested
  query. The companion does not fetch, read or summarise web results.
- Java migrations only, for now.

## Roadmap

- More Boot 3 → 4 rules; Gradle version-catalog detection.
- One-click apply for safe mechanical fixes (imports, properties).
- Characterization-test suggestions before risky steps.
- Vision-model screen analysis via local Ollama as an OCR alternative
  (layout/colour awareness, no Tesseract needed).

## License

MIT. Personal project; all example code is synthetic.
