package com.plagiarism.ui;

import com.plagiarism.application.ImportService.ImportEntry;
import com.plagiarism.domain.Student;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.util.List;

final class FxImportDialog extends Dialog<List<Student>> {
    private static final Student NEW_STUDENT = new Student(0, "", "");

    private final List<Student> existing;
    private final List<Row> rows;
    private final TableView<Row> table = new TableView<>();
    private final TextField firstName = new TextField();
    private final TextField lastName = new TextField();
    private final ComboBox<Student> identity = new ComboBox<>();
    private final ButtonType confirm = new ButtonType("Confirm import", ButtonBar.ButtonData.OK_DONE);
    private boolean updating;

    FxImportDialog(Stage owner, List<ImportEntry> entries, List<Student> existing) {
        this.existing = existing;
        rows = entries.stream().map(Row::new).toList();
        for (Row row : rows) {
            row.identity = proposedIdentity(row);
        }
        initOwner(owner);
        setTitle("Review students");
        getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
        getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, confirm);
        getDialogPane().lookupButton(confirm).getStyleClass().add("primary");
        configureTable();
        configureEditor();
        int files = entries.stream().mapToInt(entry -> entry.files().size()).sum();
        int skipped = entries.stream().mapToInt(ImportEntry::skippedFiles).sum();
        Label summary = FxWorkspace.label(entries.size() + " folders · " + files
                + " source files · " + skipped + " unsupported files skipped", "muted");
        HBox names = new HBox(9, field("First name", firstName), field("Last name", lastName));
        VBox form = new VBox(10, summary, table, names, field("Student record", identity));
        form.setPadding(new Insets(4));
        VBox.setVgrow(table, Priority.ALWAYS);
        getDialogPane().setContent(form);
        getDialogPane().setPrefSize(620, 490);
        setResultConverter(type -> type == confirm
                ? rows.stream().map(row -> new Student(row.identity.id(), row.first.strip(), row.last.strip())).toList()
                : null);
        table.getSelectionModel().selectFirst();
        updateConfirm();
    }

    private void configureTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        TableColumn<Row, String> folder = new TableColumn<>("Submission folder");
        folder.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().entry.folder()));
        TableColumn<Row, String> name = new TableColumn<>("Student");
        name.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                (cell.getValue().first + " " + cell.getValue().last).strip()));
        TableColumn<Row, String> record = new TableColumn<>("Record");
        record.setCellValueFactory(cell -> {
            Row row = cell.getValue();
            return new ReadOnlyStringWrapper(row.identity == null || row.first.isBlank() || row.last.isBlank()
                    ? "Review required" : row.identity.id() == 0 ? "New student" : "#" + row.identity.id());
        });
        table.getColumns().add(folder);
        table.getColumns().add(name);
        table.getColumns().add(record);
        table.getItems().setAll(rows);
        table.getSelectionModel().selectedItemProperty().addListener((property, before, selected) -> loadEditor(selected));
    }

    private void configureEditor() {
        identity.setConverter(new StringConverter<>() {
            @Override
            public String toString(Student student) {
                if (student == null) {
                    return "";
                }
                return student.id() == 0 ? "Create a new student"
                        : student.firstName() + " " + student.lastName() + " (#" + student.id() + ")";
            }

            @Override
            public Student fromString(String value) {
                throw new UnsupportedOperationException();
            }
        });
        identity.setPromptText("Choose a student record");
        firstName.textProperty().addListener((property, before, value) -> changeNames());
        lastName.textProperty().addListener((property, before, value) -> changeNames());
        identity.valueProperty().addListener((property, before, value) -> {
            if (!updating && selected() != null) {
                selected().identity = value;
                table.refresh();
                updateConfirm();
            }
        });
    }

    private void loadEditor(Row row) {
        if (row == null) {
            return;
        }
        updating = true;
        firstName.setText(row.first);
        lastName.setText(row.last);
        updateChoices(row);
        updating = false;
    }

    private void changeNames() {
        Row row = selected();
        if (updating || row == null) {
            return;
        }
        row.first = firstName.getText();
        row.last = lastName.getText();
        row.identity = proposedIdentity(row);
        updating = true;
        updateChoices(row);
        updating = false;
        table.refresh();
        updateConfirm();
    }

    private void updateChoices(Row row) {
        identity.getItems().setAll(matching(row));
        identity.getItems().add(NEW_STUDENT);
        identity.setValue(row.identity);
    }

    private List<Student> matching(Row row) {
        String first = row.first.strip();
        String last = row.last.strip();
        return existing.stream().filter(student -> student.firstName().equals(first) && student.lastName().equals(last)).toList();
    }

    private Student proposedIdentity(Row row) {
        List<Student> matches = matching(row);
        return matches.isEmpty() ? NEW_STUDENT : matches.size() == 1 ? matches.get(0) : null;
    }

    private void updateConfirm() {
        getDialogPane().lookupButton(confirm).setDisable(rows.stream()
                .anyMatch(row -> row.identity == null || row.first.isBlank() || row.last.isBlank()));
    }

    private Row selected() {
        return table.getSelectionModel().getSelectedItem();
    }

    private VBox field(String text, javafx.scene.control.Control control) {
        Label label = FxWorkspace.label(text, "muted");
        label.setLabelFor(control);
        control.setMaxWidth(Double.MAX_VALUE);
        VBox field = new VBox(4, label, control);
        HBox.setHgrow(field, Priority.ALWAYS);
        return field;
    }

    private static final class Row {
        private final ImportEntry entry;
        private String first;
        private String last;
        private Student identity;

        private Row(ImportEntry entry) {
            this.entry = entry;
            first = entry.proposedStudent().firstName();
            last = entry.proposedStudent().lastName();
        }
    }
}
