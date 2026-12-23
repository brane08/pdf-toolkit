# pdf-toolkit

PDF utilities built on Apache PDFBox.

| Module | What | Build output |
|--------|------|--------------|
| `core` | PDF operations (`PdfOps`, `PdfStamp`, `PdfOverlay`, `PdfMeta`, `PdfSecurity`), no UI deps | jar |
| `cli`  | `pdft` command line (picocli) | fat jar + **native binary** (`-Pnative`) |
| `gui`  | JavaFX desktop app | fat jar (JVM only) |

## Requirements

- JDK 25 and Maven 3.9+ for JVM builds.
- GraalVM 25 (`native-image`) as `JAVA_HOME` for the native CLI.

## Build

```bash
make build          # all modules, runs tests
make native         # cli/target/pdft + AWT .so files
make native-test    # build it, then smoke-test every command
make man            # cli/target/man/*.1 (via Asciidoctor, downloaded by Maven)
make install        # CLI -> ~/.local/lib/pdft, symlink ~/.local/bin/pdft,
                    #   bash completion, man pages
make install-gui    # GUI jar, launcher, .desktop entry under ~/.local/share
```

Override the location with `PREFIX=/opt/pdf-toolkit`.

## CLI

```bash
pdft merge a.pdf b.pdf c.pdf -o out.pdf        # -b: a bookmark per file, its own nested under it
pdft split -n 2 -d parts/ big.pdf              # parts/big-1.pdf, ... (-f to overwrite)
pdft split big.pdf --at 1-3,4-9,10-            # one file per range
pdft split book.pdf --by-bookmark -d chapters  # chapters/book-1-Intro.pdf, ...
pdft text in.pdf -p 2-4                        # UTF-8 to stdout; -o FILE to save
pdft img2pdf *.jpg --page-size a4 -o scans.pdf # also PNG, TIFF, BMP, GIF
pdft pages in.pdf 1-3,7,z -o out.pdf           # keep pages, in the order given
pdft pages in.pdf even --delete -o out.pdf     # drop pages
pdft rotate in.pdf -a 90 -p 1,3 -o out.pdf     # -a -90 = counter-clockwise; no -p = all
pdft reverse in.pdf -o out.pdf
pdft interleave fronts.pdf backs.pdf -o duplex.pdf   # backs read last-first unless --no-reverse
pdft stamp in.pdf -o out.pdf                   # page numbers, bottom centre
pdft stamp in.pdf -t 'Page {n} of {total}' -p 2- --position bottom-right -o out.pdf
pdft stamp in.pdf -t CONFIDENTIAL --diagonal -o out.pdf
pdft overlay letter.pdf letterhead.pdf -o out.pdf              # behind; --on-top for over
pdft overlay letter.pdf continuation.pdf --first letterhead.pdf -o out.pdf
pdft meta in.pdf                                # show
pdft meta in.pdf --title 'Q3 report' --author '' -o out.pdf   # '' removes a field
pdft meta in.pdf --strip -o clean.pdf           # remove all metadata incl. XMP
pdft encrypt in.pdf -O - -U - --no-print -o locked.pdf
pdft decrypt locked.pdf -P - -o open.pdf
pdft info -P - *.pdf
```

- Every command writing a PDF takes `-o FILE`, and `-f` to overwrite it (the output may be
  the input file; it is written to a temp file and moved into place).
- Page ranges: `7`, `1-3`, `5-1` (backwards), `10-` (to end), `-3` (from start), `z` (last
  page), `odd`, `even`, comma-separated.
- Passwords: `-` prompts on the terminal without echo, or reads one line from stdin when piped
  (`pass show pdf | pdft decrypt in.pdf -P - -o out.pdf`). Literal values work too but end up
  in shell history. Encryption is AES-256. Decrypting needs the owner password (or the user
  password if the file restricts nothing).
- Encrypted input: reading commands (`info`, `meta` show) take any password that opens the
  file. Commands that write a changed copy need owner access (`-P`, one password for all
  inputs) if the file restricts anything, and the output is **not** encrypted; they say so.
  The GUI asks you to remove the protection in the Security tab first.
- `merge` and `interleave` keep each file's named destinations; names used by more than one
  input are renamed (`section.1~2`) so links stay inside their own file.
- `split`, `pages`, `reverse` and `interleave` keep bookmarks, links, form fields and named
  destinations. Anything pointing at a removed page is dropped (a bookmark with children
  stays, without a target). Removing pages also drops the tag tree of tagged PDFs and page
  labels.
- `stamp` places text relative to the page as displayed (rotated pages included). Built-in
  fonts cover Latin-1 only; use `--font-file some.ttf` for anything else (CFF-based `.otf`
  fonts can't be embedded).
- `img2pdf` embeds JPEGs as they are (no recompression) and follows their EXIF orientation.
  `text` extracts what is in the file; there is no OCR for scans.
- `split` leaves out files attached to the document, and says so.
- `meta` edits the Info dictionary. If the file also has an XMP packet (which many viewers
  prefer), it says so; `--strip-xmp` removes it.
- Exit codes: 0 ok, 1 operation failed, 2 bad arguments.

The JVM jar works the same: `java -jar cli/target/pdft.jar merge ...`.

Shell completion: `make install` puts a bash completion script in
`~/.local/share/bash-completion/completions/pdft`. For zsh, add to `~/.zshrc`:
`autoload -U bashcompinit && bashcompinit && source <(pdft generate-completion)`.
Man pages: `man pdft`, `man pdft-stamp`, ... (make sure `~/.local/share/man` is on `MANPATH`).

### Native image notes

- PDFBox's `PDDocument` touches `java.awt.image` during class init, so the binary
  loads `libawt*.so` and friends at runtime. They must stay in the same directory as
  `pdft` (`make install` handles it; run through the symlink is fine). Runtime deps
  on the host are only `libc` and `libz`.
- Reflection/JNI/resource metadata lives in
  `cli/src/main/resources/META-INF/native-image/`:
  - `pdf-toolkit-cli/` is generated: after adding a subcommand or a new PDFBox code path,
    exercise it in `scripts/native-metadata.sh`, run `make native-metadata`, and commit
    the updated JSON.
  - `pdf-toolkit-cli-resources/` is hand-written: it bundles all of PDFBox's font
    metrics, glyph lists, CMaps and ICC profiles, which are loaded per font and so can't be
    traced reliably.
- The binary is built for the host OS/arch only; build it on each platform you need.

## Tests

`mvn package` runs them all. The GUI end-to-end test needs a display (`xvfb-run -a mvn package`
on a headless machine) and is skipped without one. CI (`.github/workflows/build.yml`) does the
JVM build on pushes and pull requests; start it by hand to also build and test the native binary.

## GUI

Tabs for Merge, Organize, Split, Pages (keep/delete/reverse), Rotate, Interleave, Stamp,
Overlay, Metadata, Images (to PDF) and Security (encrypt/decrypt); all call the same `core` operations as the CLI.

The Theme box in the status bar switches between light and dark
([AtlantaFX](https://github.com/mkpaz/atlantafx) Cupertino); "System" (the default) follows the desktop's light/dark setting where JavaFX can detect it.

**Organize** is a thumbnail page editor: open a PDF (button or drop the file on the grid),
then select, drag to reorder, rotate, duplicate or delete pages. Edits stay in memory with
undo/redo and are written in a single save (`PdfOps.editPages`), which keeps bookmarks,
links and named destinations pointing at the right pages.

| Action | Mouse / key |
|--------|-------------|
| Select / add / range | click / Ctrl+click / Shift+click |
| Reorder | drag selected pages to the insertion bar |
| Rotate right / left | `R` / `Shift+R` |
| Duplicate | `Ctrl+D` |
| Delete | `Delete` / `Backspace` |
| Undo / redo | `Ctrl+Z` / `Ctrl+Shift+Z`, `Ctrl+Y` |
| Select all / clear | `Ctrl+A` / `Esc` |

```bash
./pdf-tools.sh                  # from a checkout, after make build
UI_SCALE=2 ./pdf-tools.sh       # HiDPI scale for GTK (default: the system's)
```
