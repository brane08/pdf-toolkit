package com.github.brane08.pdf.ui;

import com.github.brane08.pdf.core.PdfSecurity;
import javafx.beans.binding.Bindings;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.PasswordField;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;

import java.io.File;

public final class SecurityTab extends ToolTab {

    private Ui.FileField input;
    private RadioButton encrypt;
    private PasswordField owner;
    private PasswordField ownerAgain;
    private PasswordField user;
    private CheckBox print;
    private CheckBox copy;
    private CheckBox modify;
    private CheckBox annotate;

    public SecurityTab(Ui ui) {
        super(ui, "Security",
                "Encrypt with AES-256, or remove encryption with the owner password.", "Save…");
        build();
    }

    @Override
    protected Node body() {
        input = ui.fileField("Select PDF");
        ToggleGroup mode = new ToggleGroup();
        encrypt = new RadioButton("Encrypt");
        RadioButton decrypt = new RadioButton("Remove encryption");
        encrypt.setToggleGroup(mode);
        decrypt.setToggleGroup(mode);
        encrypt.setSelected(true);

        owner = new PasswordField();
        owner.promptTextProperty().bind(Bindings.when(encrypt.selectedProperty())
                .then("Required: full access, needed to decrypt later")
                .otherwise("Owner password of the encrypted file"));
        ownerAgain = new PasswordField();
        ownerAgain.setPromptText("Repeat owner password");
        user = new PasswordField();
        user.setPromptText("Optional: needed to open the file");

        print = new CheckBox("Print");
        copy = new CheckBox("Copy text/images");
        modify = new CheckBox("Edit/assemble");
        annotate = new CheckBox("Annotate/fill forms");
        for (CheckBox c : new CheckBox[]{print, copy, modify, annotate}) c.setSelected(true);
        HBox perms = new HBox(14, print, copy, modify, annotate);

        GridPane form = Ui.form("Input", input, "Mode", new HBox(16, encrypt, decrypt),
                "Owner password", owner, "Repeat", ownerAgain, "User password", user, "Allow", perms);
        for (Node n : new Node[]{ownerAgain, user, perms}) n.disableProperty().bind(decrypt.selectedProperty());
        form.getChildren().stream()
                .filter(n -> GridPane.getColumnIndex(n) == 0 && GridPane.getRowIndex(n) >= 3)
                .forEach(n -> n.disableProperty().bind(decrypt.selectedProperty()));
        return form;
    }

    @Override
    protected void onAction() {
        File in = input.require("a PDF");
        if (in == null) return;
        String ownerPw = owner.getText();
        if (encrypt.isSelected()) {
            if (ownerPw.isEmpty()) {
                ui.info("Enter an owner password.");
                return;
            }
            if (!ownerPw.equals(ownerAgain.getText())) {
                ui.error("Owner passwords do not match.");
                return;
            }
            File out = ui.chooseSave("Save encrypted PDF", Ui.suggestName(in, "encrypted"));
            if (out == null) return;
            String userPw = user.getText();
            var perms = new PdfSecurity.Permissions(print.isSelected(), copy.isSelected(),
                    modify.isSelected(), annotate.isSelected());
            ui.run("Encrypting…", () -> {
                PdfSecurity.encrypt(in.toPath(), out.toPath(), ownerPw, userPw, perms);
                return "Saved " + out.getName();
            }, action);
        } else {
            File out = ui.chooseSave("Save decrypted PDF", Ui.suggestName(in, "decrypted"));
            if (out == null) return;
            ui.run("Decrypting…", () -> {
                PdfSecurity.decrypt(in.toPath(), out.toPath(), ownerPw);
                return "Saved " + out.getName();
            }, action);
        }
    }
}
