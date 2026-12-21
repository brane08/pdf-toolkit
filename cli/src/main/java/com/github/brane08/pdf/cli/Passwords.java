package com.github.brane08.pdf.cli;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Arrays;

/**
 * Resolves password option values. {@code -} means "ask": prompt on the terminal (without echo),
 * or read one line from stdin when it is not a terminal, so scripts can pipe passwords in
 * instead of putting them on the command line.
 */
final class Passwords {

    private static BufferedReader stdin;

    private Passwords() {}

    static String resolve(String value, String label, boolean confirm) throws IOException {
        if (!"-".equals(value)) return value;
        Console console = System.console();
        if (console == null) return readLine(label);
        char[] first = console.readPassword("%s: ", label);
        if (first == null) throw new IllegalArgumentException("No " + label.toLowerCase() + " given");
        if (confirm) {
            char[] again = console.readPassword("Repeat %s: ", label.toLowerCase());
            if (!Arrays.equals(first, again)) throw new IllegalArgumentException("Passwords do not match");
        }
        return new String(first);
    }

    private static String readLine(String label) throws IOException {
        if (stdin == null) stdin = new BufferedReader(new InputStreamReader(System.in));
        String line = stdin.readLine();
        if (line == null) throw new IllegalArgumentException("No " + label.toLowerCase() + " on stdin");
        return line;
    }
}
