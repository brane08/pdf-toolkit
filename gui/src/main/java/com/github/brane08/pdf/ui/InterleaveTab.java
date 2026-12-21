package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfOps;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;

import java.io.File;

public final class InterleaveTab extends ToolTab {

    private Ui.FileField fronts;
    private Ui.FileField backs;
    private CheckBox reverseBacks;

    public InterleaveTab(Ui ui) {
        super(ui, "Interleave",
                "Combine two single-sided scans (all fronts, then all backs) into one double-sided document.",
                "Save…");
        build();
    }

    @Override
    protected Node body() {
        fronts = ui.fileField("Select fronts PDF");
        backs = ui.fileField("Select backs PDF");
        reverseBacks = new CheckBox("Backs were scanned last page first (flipped stack)");
        reverseBacks.setSelected(true);
        return Ui.form("Fronts", fronts, "Backs", backs, null, reverseBacks);
    }

    @Override
    protected void onAction() {
        File f = fronts.require("the fronts PDF");
        if (f == null) return;
        File b = backs.require("the backs PDF");
        if (b == null) return;
        File out = ui.chooseSave("Save combined PDF", Ui.suggestName(f, "duplex"));
        if (out == null) return;
        boolean reverse = reverseBacks.isSelected();
        ui.run("Interleaving…", () -> {
            PdfOps.interleave(f.toPath(), b.toPath(), reverse, out.toPath());
            return "Saved " + out.getName();
        }, action);
    }
}
