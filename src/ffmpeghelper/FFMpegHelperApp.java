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
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.TimeUnit;

public class FFMpegHelperApp extends Application {
    private ListView<File> fileListView = new ListView<>();
    {
        fileListView.setStyle("-fx-control-inner-background: #3c3f41; -fx-text-fill: #dddddd;");
    }
    private ComboBox<String> actionComboBox = new ComboBox<>();
    private ComboBox<String> formatComboBox = new ComboBox<>();
    private TextField startField = new TextField();
    private TextField endField = new TextField();
    private ComboBox<String> resolutionComboBox = new ComboBox<>();
    private Slider qualitySlider = new Slider(1, 51, 23);
    private Label qualityLabel = new Label("Quality: 23");
    private ComboBox<String> compatibilityComboBox = new ComboBox<>();

    private TextArea outputArea = new TextArea();
    {
        outputArea.setStyle("-fx-control-inner-background: #3c3f41; -fx-text-fill: #dddddd;");
    }

    private TextField urlTextField = new TextField();
    private Button downloadButton = new Button("Download");

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("FFmpeg Helper");

        Label dragDropLabel = new Label("Drag and drop files here");
        Button removeButton = new Button("Remove Selected");
        removeButton.setOnAction(e -> {
            File sel = fileListView.getSelectionModel().getSelectedItem();
            if (sel != null) {
                fileListView.getItems().remove(sel);
            }
        });
        HBox fileControls = new HBox(5, removeButton);
        fileControls.setPadding(new Insets(5,0,0,0));

        /* configure yt-dlp download */
        urlTextField.setPromptText("Paste video URL...");
        urlTextField.setOnAction(e -> downloadButton.fire());
        HBox urlInputBox = new HBox(5, urlTextField, downloadButton);
        urlInputBox.setPadding(new Insets(0, 0, 5, 0));
        downloadButton.setOnAction(e -> downloadYtDlp(urlTextField.getText(), urlTextField));

        fileListView.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                File sel = fileListView.getSelectionModel().getSelectedItem();
                if (sel != null) {
                    openFileLocation(sel);
                }
            }
        });

        VBox dragDropBox = new VBox(10, urlInputBox, dragDropLabel, fileListView, fileControls);
        dragDropBox.setPadding(new Insets(10));
        dragDropBox.getStyleClass().add("drag-drop-box");
        dragDropBox.setOnDragOver(event -> {
            if (event.getGestureSource() != dragDropBox && event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY);
            }
            event.consume();
        });
        dragDropBox.setOnDragDropped(this::handleFileDrop);

        /* configure action selector */
        actionComboBox.getItems().addAll(
                "Encode",
                "Trim",
                "Change Resolution",
                "Optimize for Web",
                "Compress",
                "Extract Audio",
                "Convert to GIF",
                "Mute Video"
        );
        actionComboBox.getSelectionModel().selectFirst();

        formatComboBox.getItems().addAll(
                "mp4","avi","mkv","mov","wmv","flv","webm","mpeg","ogv","m4v",
                "mp3","aac","wav","flac","ogg","opus","3gp","ts","m2ts","h264"
        );
        formatComboBox.getSelectionModel().selectFirst();

        startField.setPromptText("0");
        endField.setPromptText("0");

        resolutionComboBox.getItems().addAll("1920x1080","1280x720","640x480","320x240","3840x2160");
        resolutionComboBox.getSelectionModel().selectFirst();

        qualitySlider.setShowTickMarks(true);
        qualitySlider.setShowTickLabels(true);
        qualitySlider.setMajorTickUnit(10);
        qualitySlider.setMinorTickCount(5);
        qualitySlider.setBlockIncrement(1);
        qualitySlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            qualityLabel.setText("Quality: " + newVal.intValue());
        });

        compatibilityComboBox.getItems().addAll(
                "Max compatibility",
                "Balanced",
                "Size optimized"
        );
        compatibilityComboBox.getSelectionModel().selectFirst();

        Button runButton = new Button("Run FFmpeg");
        runButton.setOnAction(e -> runFFmpeg());

        outputArea.setEditable(false);
        outputArea.setPrefRowCount(8);

        VBox actionControls = new VBox(5);
        updateActionControls(actionControls);
        actionComboBox.setOnAction(e -> updateActionControls(actionControls));

        VBox controls = new VBox(10,
                new Label("Action:"), actionComboBox,
                actionControls,
                runButton,
                new Label("Output:"), outputArea
        );
        controls.setPadding(new Insets(10));

        HBox root = new HBox(15, dragDropBox, controls);
        root.setPadding(new Insets(15));

        Scene scene = new Scene(root, 700, 400);
        scene.setFill(javafx.scene.paint.Color.web("#2b2b2b"));
        scene.getStylesheets().add(getClass().getResource("dark-theme.css").toExternalForm());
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
        String action = actionComboBox.getValue();
        boolean optimize = "Optimize for Web".equals(action);
        String compatibility = compatibilityComboBox.getValue();

        new Thread(() -> {
            for (File file : files) {
                if (optimize) {
                    runOptimize(file, compatibility);
                } else {
                    String command = buildFFmpegCommand(file, action);
                    javafx.application.Platform.runLater(() -> outputArea.appendText("Running: " + command + "\n"));
                    List<String> tokens = tokenize(command);
                    ProcessBuilder pb = new ProcessBuilder(tokens);
                    pb.command().add(1, "-y");
                    try {
                        Process process = pb.start();
                        StreamGobbler outGobbler = new StreamGobbler(process.getInputStream(), outputArea);
                        StreamGobbler errGobbler = new StreamGobbler(process.getErrorStream(), outputArea);
                        new Thread(outGobbler).start();
                        new Thread(errGobbler).start();
                        int exit = process.waitFor();
                        javafx.application.Platform.runLater(() -> outputArea.appendText("Done: " + file.getName() + " (exit=" + exit + ")\n"));
                    } catch (IOException | InterruptedException ex) {
                        javafx.application.Platform.runLater(() -> outputArea.appendText("Error: " + ex.getMessage() + "\n"));
                    }
                }
            }
        }).start();
    }

    private String buildFFmpegCommand(File file, String action) {
        String base = file.getAbsolutePath();
        String nameNoExt = base;
        String ext = "";
        int idx = base.lastIndexOf('.');
        if (idx >= 0) {
            nameNoExt = base.substring(0, idx);
            ext = base.substring(idx + 1);
        }
        String quotedIn = '"' + base + '"';
        String quotedOut;
        switch (action) {
            case "Encode":
                String fmt = formatComboBox.getValue();
                quotedOut = '"' + nameNoExt + "." + fmt + '"';
                return "ffmpeg -i " + quotedIn + " " + quotedOut;
            case "Trim":
                String start = startField.getText().isEmpty() ? "0" : startField.getText();
                String end = endField.getText().isEmpty() ? "0" : endField.getText();
                quotedOut = '"' + nameNoExt + "_trim." + (ext.isEmpty() ? "mp4" : ext) + '"';
                return "ffmpeg -i " + quotedIn + " -ss " + start + " -to " + end + " " + quotedOut;
            case "Change Resolution":
                String res = resolutionComboBox.getValue();
                quotedOut = '"' + nameNoExt + "_" + res + "." + (ext.isEmpty() ? "mp4" : ext) + '"';
                return "ffmpeg -i " + quotedIn + " -s " + res + " " + quotedOut;
            case "Optimize for Web":
                quotedOut = '"' + nameNoExt + "_web.mp4" + '"';
                return ""; // placeholder
            case "Compress":
                int quality = (int) qualitySlider.getValue();
                quotedOut = '"' + nameNoExt + "_compressed." + (ext.isEmpty() ? "mp4" : ext) + '"';
                return "ffmpeg -i " + quotedIn + " -crf " + quality + " " + quotedOut;
            case "Extract Audio":
                quotedOut = '"' + nameNoExt + ".mp3" + '"';
                return "ffmpeg -i " + quotedIn + " -q:a 0 -map a " + quotedOut;
            case "Convert to GIF":
                quotedOut = '"' + nameNoExt + ".gif" + '"';
                return "ffmpeg -i " + quotedIn + " " + quotedOut;
            case "Mute Video":
                quotedOut = '"' + nameNoExt + "_muted." + (ext.isEmpty() ? "mp4" : ext) + '"';
                return "ffmpeg -i " + quotedIn + " -c copy -an " + quotedOut;
            default:
                return "";
        }
    }

    private void updateActionControls(VBox container) {
        container.getChildren().clear();
        String action = actionComboBox.getValue();
        switch (action) {
            case "Encode":
                container.getChildren().addAll(new Label("Format:"), formatComboBox);
                break;
            case "Trim":
                container.getChildren().addAll(new Label("Start (sec):"), startField,
                        new Label("End (sec):"), endField);
                break;
            case "Change Resolution":
                container.getChildren().addAll(new Label("Resolution:"), resolutionComboBox);
                break;
            case "Compress":
                container.getChildren().addAll(qualityLabel, qualitySlider);
                break;
            case "Optimize for Web":
                container.getChildren().addAll(new Label("Compatibility:"), compatibilityComboBox);
                break;
        }
    }

    private static class StreamGobbler implements Runnable {
        private final InputStream stream;
        private final TextArea target;

        StreamGobbler(InputStream stream, TextArea target) {
            this.stream = stream;
            this.target = target;
        }

        @Override
        public void run() {
            try (Scanner scanner = new Scanner(stream)) {
                while (scanner.hasNextLine()) {
                    String line = scanner.nextLine();
                    // append on JavaFX thread
                    javafx.application.Platform.runLater(() -> target.appendText(line + "\n"));
                }
            }
        }
    }

    private List<String> tokenize(String command) {
        List<String> tokens = new ArrayList<>();
        boolean inQuote = false;
        StringBuilder sb = new StringBuilder();
        for (char c : command.toCharArray()) {
            if (c == '"') {
                inQuote = !inQuote;
                sb.append(c);
            } else if (c == ' ' && !inQuote) {
                if (sb.length() > 0) {
                    tokens.add(sb.toString());
                    sb.setLength(0);
                }
            } else {
                sb.append(c);
            }
        }
        if (sb.length() > 0) {
            tokens.add(sb.toString());
        }
        return tokens;
    }

    private long probeVideoBitrate(File file) {
        try {
            String cmd = "ffprobe -v error -select_streams v:0 -show_entries stream=bit_rate " +
                         "-of default=noprint_wrappers=1:nokey=1 " + '"' + file.getAbsolutePath() + '"';
            List<String> tokens = tokenize(cmd);
            ProcessBuilder pb = new ProcessBuilder(tokens);
            Process p = pb.start();
            try (Scanner sc = new Scanner(p.getInputStream())) {
                if (sc.hasNextLong()) {
                    return sc.nextLong();
                }
            }
            p.waitFor();
        } catch (IOException | InterruptedException ignored) {
        }
        return -1;
    }

    private void runOptimize(File file, String compatibility) {
        String base = file.getAbsolutePath();
        String nameNoExt = base;
        int idx = base.lastIndexOf('.');
        if (idx >= 0) {
            nameNoExt = base.substring(0, idx);
        }
        String quotedIn = '"' + base + '"';
        String output = '"' + nameNoExt + "_web.mp4" + '"';
        long inBitrate = probeVideoBitrate(file);
        String bitrateArg = inBitrate > 0 ? ("-b:v " + (inBitrate / 1000) + "k") : "";
        String codec;
        String preset = "slow";
        String extraCrf = "";
        switch (compatibility) {
            case "Max compatibility":
                codec = "libx264";
                preset = "medium";
                break;
            case "Balanced":
                codec = "libx265";
                break;
            case "Size optimized":
                codec = "libx265";
                extraCrf = " -crf 28";
                break;
            default:
                codec = "libx265";
        }
        String pass1 = "ffmpeg -y -i " + quotedIn +
                " -c:v " + codec + " -preset " + preset + extraCrf + " " + bitrateArg +
                " -pix_fmt yuv420p -g 48 -keyint_min 48 -sc_threshold 0 -pass 1 -an -f null NUL";
        String pass2 = "ffmpeg -y -i " + quotedIn +
                " -c:v " + codec + " -preset " + preset + extraCrf + " " + bitrateArg +
                " -pix_fmt yuv420p -g 48 -keyint_min 48 -sc_threshold 0 -pass 2 -c:a aac -b:a 128k -movflags +faststart " + output;

        List<String> commands = Arrays.asList(pass1, pass2);
        for (String cmd : commands) {
            javafx.application.Platform.runLater(() -> outputArea.appendText("Running: " + cmd + "\n"));
            List<String> tokens = tokenize(cmd);
            ProcessBuilder pb = new ProcessBuilder(tokens);
            try {
                Process p = pb.start();
                StreamGobbler outG = new StreamGobbler(p.getInputStream(), outputArea);
                StreamGobbler errG = new StreamGobbler(p.getErrorStream(), outputArea);
                new Thread(outG).start();
                new Thread(errG).start();
                int rc = p.waitFor();
                javafx.application.Platform.runLater(() -> outputArea.appendText("Pass exit=" + rc + "\n"));
            } catch (IOException | InterruptedException ex) {
                javafx.application.Platform.runLater(() -> outputArea.appendText("Error: " + ex.getMessage() + "\n"));
                break;
            }
        }
    }

    private boolean isYtDlpAvailable() {
        try {
            ProcessBuilder pb = new ProcessBuilder("yt-dlp", "--version");
            Process p = pb.start();
            boolean completed = p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS);
            return completed && p.exitValue() == 0;
        } catch (IOException | InterruptedException ignored) {
        }
        return false;
    }

    private List<String> buildYtDlpCommand(String url, File outputDir) {
        List<String> cmd = new ArrayList<>();
        cmd.add("yt-dlp");
        String outputTemplate = outputDir.getAbsolutePath() + File.separator + "%(title)s.%(ext)s";
        cmd.add("-o");
        cmd.add(outputTemplate);
        cmd.add(url);
        return cmd;
    }

    private File findDownloadedFile(File outputDir, long startTime, String urlHint) {
        if (!outputDir.exists()) {
            return null;
        }
        File[] files = outputDir.listFiles();
        if (files == null) {
            return null;
        }
        File newest = null;
        long newestTime = startTime;
        for (File f : files) {
            if (f.isFile() && f.lastModified() > newestTime) {
                newestTime = f.lastModified();
                newest = f;
            }
        }
        return newest;
    }

    private void downloadYtDlp(String url, TextField urlField) {
        if (url == null || url.trim().isEmpty()) {
            javafx.application.Platform.runLater(() -> outputArea.appendText("Please enter a URL.\n"));
            return;
        }

        new Thread(() -> {
            if (!isYtDlpAvailable()) {
                javafx.application.Platform.runLater(() -> 
                    outputArea.appendText("Error: yt-dlp not found. Install from https://github.com/yt-dlp/yt-dlp\n"));
                return;
            }

            File downloadsDir = new File(System.getProperty("user.home"), "Downloads");
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs();
            }

            long startTime = System.currentTimeMillis();
            List<String> command = buildYtDlpCommand(url, downloadsDir);
            javafx.application.Platform.runLater(() -> 
                outputArea.appendText("Downloading: " + url + "\n"));

            try {
                ProcessBuilder pb = new ProcessBuilder(command);
                Process process = pb.start();
                StreamGobbler outGobbler = new StreamGobbler(process.getInputStream(), outputArea);
                StreamGobbler errGobbler = new StreamGobbler(process.getErrorStream(), outputArea);
                new Thread(outGobbler).start();
                new Thread(errGobbler).start();
                int exit = process.waitFor();

                if (exit == 0) {
                    File downloadedFile = findDownloadedFile(downloadsDir, startTime - 1000, url);
                    if (downloadedFile != null && downloadedFile.exists()) {
                        javafx.application.Platform.runLater(() -> {
                            fileListView.getItems().add(downloadedFile);
                            outputArea.appendText("Added to file list: " + downloadedFile.getName() + "\n");
                            urlField.clear();
                        });
                    } else {
                        javafx.application.Platform.runLater(() -> 
                            outputArea.appendText("Download completed but file not found in Downloads. (exit=" + exit + ")\n"));
                    }
                } else {
                    javafx.application.Platform.runLater(() -> 
                        outputArea.appendText("yt-dlp download failed. (exit=" + exit + ")\n"));
                }
            } catch (IOException | InterruptedException ex) {
                javafx.application.Platform.runLater(() -> 
                    outputArea.appendText("Error: " + ex.getMessage() + "\n"));
            }
        }).start();
    }

    private void openFileLocation(File file) {
        if (file == null) {
            return;
        }
        File parent = file.getParentFile();
        if (parent == null || !parent.exists()) {
            javafx.application.Platform.runLater(() -> outputArea.appendText("Unable to open location for: " + file.getName() + "\n"));
            return;
        }
        try {
            String os = System.getProperty("os.name").toLowerCase();
            if (os.contains("win")) {
                new ProcessBuilder("explorer.exe", "/select,", file.getAbsolutePath()).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", parent.getAbsolutePath()).start();
            } else {
                new ProcessBuilder("xdg-open", parent.getAbsolutePath()).start();
            }
        } catch (IOException ex) {
            javafx.application.Platform.runLater(() -> outputArea.appendText("Error opening file location: " + ex.getMessage() + "\n"));
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
