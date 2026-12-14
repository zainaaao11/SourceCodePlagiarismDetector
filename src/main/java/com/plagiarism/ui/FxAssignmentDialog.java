package com.plagiarism.ui;

import com.plagiarism.domain.Assignment;
import com.plagiarism.persistence.dao.JdbcWorkspaceDAO;
import com.plagiarism.persistence.dao.JdbcWorkspaceDAO.CourseChoice;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.util.List;

final class FxAssignmentDialog extends Dialog<Assignment> {
    private static final CourseChoice NEW_COURSE = new CourseChoice(0, "Create a course…");

    private final ComboBox<CourseChoice> course = new ComboBox<>();
    private final TextField courseName = new TextField();
    private final TextField title = new TextField();
    private final TextField academicYear = new TextField();
    private final Label message = FxWorkspace.label("", "status-error");
    private final BooleanProperty saving = new SimpleBooleanProperty();

    FxAssignmentDialog(Stage owner, JdbcWorkspaceDAO data, List<CourseChoice> courses, long preferredCourseId) {
        initOwner(owner);
        setTitle("New assignment");
        setResultConverter(buttonType -> null);
        getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
        getDialogPane().setPrefWidth(440);

        course.getItems().setAll(courses);
        course.getItems().add(NEW_COURSE);
        CourseChoice initialCourse = courses.stream()
                .filter(choice -> choice.id() == preferredCourseId)
                .findFirst().orElse(courses.isEmpty() ? NEW_COURSE : courses.get(0));
        course.setValue(initialCourse);
        course.setMaxWidth(Double.MAX_VALUE);
        var creatingCourse = course.valueProperty().isEqualTo(NEW_COURSE);

        VBox courseNameField = field("New course name", courseName);
        courseNameField.visibleProperty().bind(creatingCourse);
        courseNameField.managedProperty().bind(creatingCourse);
        academicYear.setPromptText("2026-2027");
        message.setWrapText(true);
        message.managedProperty().bind(message.textProperty().isNotEmpty());
        VBox form = new VBox(11, field("Course", course), courseNameField,
                field("Assignment title", title), field("Academic year", academicYear), message);
        form.disableProperty().bind(saving);
        getDialogPane().setContent(form);

        ButtonType saveType = new ButtonType("Save assignment", ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().setAll(ButtonType.CANCEL, saveType);
        Button save = (Button) getDialogPane().lookupButton(saveType);
        save.getStyleClass().add("primary");
        save.disableProperty().bind(saving.or(Bindings.createBooleanBinding(
                () -> title.getText().isBlank() || academicYear.getText().isBlank()
                        || (creatingCourse.get() && courseName.getText().isBlank()),
                title.textProperty(), academicYear.textProperty(), creatingCourse, courseName.textProperty())));
        save.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            save(data);
        });
        Button cancel = (Button) getDialogPane().lookupButton(ButtonType.CANCEL);
        cancel.disableProperty().bind(saving);
        setOnCloseRequest(event -> {
            if (saving.get()) {
                event.consume();
            }
        });
        setOnShown(event -> Platform.runLater(
                (initialCourse == NEW_COURSE ? courseName : title)::requestFocus));
    }

    private void save(JdbcWorkspaceDAO data) {
        long courseId = course.getValue().id();
        String enteredCourse = courseName.getText();
        String enteredTitle = title.getText();
        String enteredYear = academicYear.getText();
        saving.set(true);
        message.setText("");
        Task<Assignment> save = new Task<>() {
            @Override
            protected Assignment call() throws Exception {
                return data.createAssignment(courseId, enteredCourse, enteredTitle, enteredYear);
            }
        };
        save.setOnSucceeded(event -> {
            saving.set(false);
            setResult(save.getValue());
            close();
        });
        save.setOnFailed(event -> {
            saving.set(false);
            message.setText(FxWorkspace.errorMessage(save.getException()));
        });
        FxWorkspace.start(save, "plagiarism-save-assignment");
    }

    private static VBox field(String caption, Control control) {
        Label label = FxWorkspace.label(caption, "muted");
        label.setLabelFor(control);
        return new VBox(5, label, control);
    }
}
