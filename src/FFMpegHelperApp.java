package ffmpeghelper;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class FFMpegHelperApp extends Application {
    private ListView<File> fileListView = new ListView<>();
    private ComboBox<String> optionsComboBox = new ComboBox<>();
    private TextArea outputArea = new TextArea();

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("FFmpeg Helper");

        Label dragDropLabel = new Label("Drag and drop files here");
        VBox dragDropBox = new VBox(10, dragDropLabel, fileListView);
        dragDropBox.setPadding(new Insets(10));
        dragDropBox.setStyle("-fx-border-color: #888; -fx-border-width: 2; -fx-background-color: #f9f9f9;");
        dragDropBox.setOnDragOver(event -> {
            if (event.getGestureSource() != dragDropBox && event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });
        dragDropBox.setOnDragDropped(this::handleFileDrop);

        optionsComboBox.getItems().addAll(
                "Convert to MP4",
                "Extract Audio (MP3)",
                "Resize to 720p"
        );
        optionsComboBox.getSelectionModel().selectFirst();

        Button runButton = new Button("Run FFmpeg");
        runButton.setOnAction(e -> runFFmpeg());

        outputArea.setEditable(false);
        outputArea.setPrefRowCount(8);

        VBox controls = new VBox(10, new Label("FFmpeg Option:"), optionsComboBox, runButton, new Label("Output:"), outputArea);
        controls.setPadding(new Insets(10));

        HBox root = new HBox(15, dragDropBox, controls);
        root.setPadding(new Insets(15));

        Scene scene = new Scene(root, 700, 400);
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    private void handleFileDrop(DragEvent event) {
        Dragboard db = event.getDragboard();
        boolean success = false;
        if (db.hasFiles()) {
            fileListView.getItems().addAll(db.getFiles());
            success = true;
        }
        event.setDropCompleted(success);
        event.consume();
    }

    private void runFFmpeg() {
        List<File> files = new ArrayList<>(fileListView.getItems());
        if (files.isEmpty()) {
            outputArea.appendText("No files selected.\n");
            return;
        }
        String option = optionsComboBox.getValue();
        for (File file : files) {
            String command = buildFFmpegCommand(file, option);
            outputArea.appendText("Running: " + command + "\n");
            try {
                Process process = Runtime.getRuntime().exec(command);
                process.waitFor();
                outputArea.appendText("Done: " + file.getName() + "\n");
            } catch (IOException | InterruptedException ex) {
                outputArea.appendText("Error: " + ex.getMessage() + "\n");
            }
        }
    }

    private String buildFFmpegCommand(File file, String option) {
        String inputPath = '"' + file.getAbsolutePath() + '"';
        String outputPath;
        switch (option) {
            case "Convert to MP4":
                outputPath = inputPath.replaceAll("\\.[^.]+$", ".mp4");
                return "ffmpeg -i " + inputPath + " " + outputPath;
            case "Extract Audio (MP3)":
                outputPath = inputPath.replaceAll("\\.[^.]+$", ".mp3");
                return "ffmpeg -i " + inputPath + " -q:a 0 -map a " + outputPath;
            case "Resize to 720p":
                outputPath = inputPath.replaceAll("\\.[^.]+$", "_720p.mp4");
                return "ffmpeg -i " + inputPath + " -vf scale=-1:720 " + outputPath;
            default:
                return "";
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
