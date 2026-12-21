package com.github.brane08.pdf.cli;

import picocli.codegen.docgen.manpage.ManPageGenerator;

import java.io.File;

/** Build-time tool (mvn -Pman): writes AsciiDoc man pages for pdft and each subcommand. */
public final class ManPages {

    private ManPages() {}

    public static void main(String[] args) throws Exception {
        File out = new File(args[0]);
        int rc = ManPageGenerator.generateManPage(out, null, new boolean[0], true, Main.commandLine().getCommandSpec());
        if (rc != 0) System.exit(rc);
    }
}
