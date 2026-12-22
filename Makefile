# Local build/install. No CI involved.
#   make native        -> cli/target/pdft (+ AWT .so files it loads at runtime)
#   make native-test   -> smoke test of the native binary
#   make man           -> cli/target/man/*.1
#   make install       -> CLI to $(PREFIX)/lib/pdft, symlink in $(PREFIX)/bin,
#                         bash completion and man pages
#   make install-gui   -> GUI jar + launcher + .desktop entry
# Native build needs GraalVM 25 as JAVA_HOME.

PREFIX ?= $(HOME)/.local
MVN    ?= mvn -B
CLI_DIR = cli/target

.PHONY: all build test native native-test man install uninstall install-gui uninstall-gui native-metadata clean

all: build

build:
	$(MVN) package

test:
	$(MVN) test

native:
	$(MVN) -Pnative -pl cli -am package

native-test: native
	./scripts/native-test.sh $(CLI_DIR)/pdft

man:
	$(MVN) -Pman -pl cli -am package -DskipTests

# Re-run after adding commands or touching new PDFBox code paths; commit the result.
native-metadata:
	$(MVN) -pl cli -am package -DskipTests
	./scripts/native-metadata.sh

COMPLETION_DIR = $(PREFIX)/share/bash-completion/completions
MAN_DIR        = $(PREFIX)/share/man/man1

install: native man
	install -d $(PREFIX)/lib/pdft $(PREFIX)/bin $(COMPLETION_DIR) $(MAN_DIR)
	install -m 755 $(CLI_DIR)/pdft $(PREFIX)/lib/pdft/pdft
	install -m 644 $(CLI_DIR)/*.so $(PREFIX)/lib/pdft/
	ln -sf $(PREFIX)/lib/pdft/pdft $(PREFIX)/bin/pdft
	$(CLI_DIR)/pdft generate-completion > $(COMPLETION_DIR)/pdft
	install -m 644 $(CLI_DIR)/man/*.1 $(MAN_DIR)/

uninstall:
	rm -rf $(PREFIX)/lib/pdft $(PREFIX)/bin/pdft $(COMPLETION_DIR)/pdft $(MAN_DIR)/pdft.1 $(MAN_DIR)/pdft-*.1

install-gui:
	$(MVN) -pl gui -am package -DskipTests
	install -d $(PREFIX)/share/pdf-tools $(PREFIX)/share/applications
	install -m 644 gui/target/pdf-tools.jar $(PREFIX)/share/pdf-tools/pdf-tools.jar
	install -m 755 pdf-tools.sh $(PREFIX)/share/pdf-tools/pdf-tools.sh
	sed 's#@PREFIX@#$(PREFIX)#g' pdf-tools.desktop.in > $(PREFIX)/share/applications/pdf-tools.desktop

uninstall-gui:
	rm -rf $(PREFIX)/share/pdf-tools $(PREFIX)/share/applications/pdf-tools.desktop

clean:
	$(MVN) clean
