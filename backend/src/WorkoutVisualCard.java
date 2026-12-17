import static swing.SwingUi.*;
import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;

@SuppressWarnings("serial")
final class WorkoutVisualCard extends JPanel {
    private Exercise exercise;
    private int animTick = 0;
    private final javax.swing.Timer animTimer;
    private ImageIcon loadedGifIcon;
    private String loadedSourceLabel = "";

    public WorkoutVisualCard() {
        setOpaque(false);
        setPreferredSize(new Dimension(360, 0));
        setLayout(new BorderLayout());

        JPanel bottomBar = transparentPanel(new FlowLayout(FlowLayout.CENTER, 8, 8));
        JButton btnLocalGif = createSecondaryButton("Local GIF / File", VectorIcon.Kind.DOWNLOAD, TEXT_SECONDARY);
        JButton btnUrlGif   = createSecondaryButton("Sync GIF URL", VectorIcon.Kind.REFRESH, TEXT_SECONDARY);
        btnLocalGif.addActionListener(e -> {
            if (exercise == null) return;
            JFileChooser fc = new JFileChooser();
            fc.setDialogTitle("Select Animated Workout GIF or PNG Image");
            if (fc.showOpenDialog(SwingUtilities.getWindowAncestor(WorkoutVisualCard.this)) == JFileChooser.APPROVE_OPTION) {
                exercise.customGifOrImagePath = fc.getSelectedFile().getAbsolutePath();
                loadGifForExercise(exercise);
            }
        });
        btnUrlGif.addActionListener(e -> {
            if (exercise == null) return;
            String urlStr = JOptionPane.showInputDialog(SwingUtilities.getWindowAncestor(WorkoutVisualCard.this),
                    "Paste direct GIF/Image URL to download and cache offline for '" + exercise.name + "':",
                    "Sync Online GIF to Offline Cache", JOptionPane.QUESTION_MESSAGE);
            if (urlStr == null || urlStr.trim().isEmpty()) return;
            final String trimmedUrl = urlStr.trim();
            new SwingWorker<java.io.File, Void>() {
                @Override
                protected java.io.File doInBackground() throws Exception {
                    java.net.URI safeUri = SecurityUtil.validateExternalMediaUri(trimmedUrl);
                    java.io.File imgDir = new java.io.File("images");
                    if (!imgDir.exists()) imgDir.mkdirs();
                    java.io.File dest = new java.io.File(imgDir, exercise.getDefaultGifFilename());
                    java.io.File tmpDest = new java.io.File(imgDir, exercise.getDefaultGifFilename() + ".tmp");
                    java.net.HttpURLConnection conn = (java.net.HttpURLConnection) safeUri.toURL().openConnection();
                    conn.setConnectTimeout(5000);
                    conn.setReadTimeout(10000);
                    conn.setInstanceFollowRedirects(false);
                    conn.setRequestProperty("User-Agent", "GymSync-Desktop/2.0");
                    try {
                        int status = conn.getResponseCode();
                        if (status < 200 || status >= 300) {
                            throw new java.io.IOException("HTTP " + status + " from media server");
                        }
                        long maxBytes = 10L * 1024L * 1024L;
                        long total = 0L;
                        byte[] buf = new byte[8192];
                        try (java.io.InputStream in = conn.getInputStream();
                             java.io.OutputStream out = new java.io.FileOutputStream(tmpDest)) {
                            int n;
                            while ((n = in.read(buf)) != -1) {
                                total += n;
                                if (total > maxBytes) {
                                    throw new java.io.IOException("Media file exceeds 10 MB limit");
                                }
                                out.write(buf, 0, n);
                            }
                        }
                        java.nio.file.Files.move(tmpDest.toPath(), dest.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    } catch (Exception ex) {
                        java.nio.file.Files.deleteIfExists(tmpDest.toPath());
                        throw ex;
                    } finally {
                        conn.disconnect();
                    }
                    return dest;
                }
                @Override
                protected void done() {
                    try {
                        java.io.File dest = get();
                        exercise.customGifOrImagePath = dest.getAbsolutePath();
                        loadGifForExercise(exercise);
                        JOptionPane.showMessageDialog(SwingUtilities.getWindowAncestor(WorkoutVisualCard.this),
                                "Cached offline to:\n" + dest.getPath(),
                                "GIF Synced", JOptionPane.INFORMATION_MESSAGE);
                    } catch (Exception ex) {
                        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                        JOptionPane.showMessageDialog(SwingUtilities.getWindowAncestor(WorkoutVisualCard.this),
                                "Could not download URL (" + cause.getMessage() + "). Using built-in motion preview.",
                                "Offline Fallback", JOptionPane.WARNING_MESSAGE);
                    }
                }
            }.execute();
        });
        bottomBar.add(btnLocalGif);
        bottomBar.add(btnUrlGif);
        add(bottomBar, BorderLayout.SOUTH);

        animTimer = new javax.swing.Timer(45, e -> {
            animTick = (animTick + 1) % 360;
            repaint();
        });
    }

    @Override
    public void addNotify() {
        super.addNotify();
        if (!animTimer.isRunning()) {
            animTimer.start();
        }
    }

    @Override
    public void removeNotify() {
        animTimer.stop();
        super.removeNotify();
    }

    public void setExercise(Exercise ex) {
        this.exercise = ex;
        loadGifForExercise(ex);
        repaint();
    }

    private void loadGifForExercise(Exercise ex) {
        loadedGifIcon = null;
        loadedSourceLabel = "";
        if (ex == null) return;
        java.util.List<java.io.File> candidates = new ArrayList<>();
        if (ex.customGifOrImagePath != null && !ex.customGifOrImagePath.isEmpty()) {
            candidates.add(new java.io.File(ex.customGifOrImagePath));
        }
        candidates.add(new java.io.File("images", ex.getDefaultGifFilename()));
        for (java.io.File f : candidates) {
            if (f.exists() && f.isFile() && f.length() > 0) {
                ImageIcon icon = new ImageIcon(f.getAbsolutePath());
                if (icon.getIconWidth() > 0) {
                    loadedGifIcon = icon;
                    loadedSourceLabel = f.getName();
                    return;
                }
            }
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int w = getWidth();
        int h = getHeight();
        g2.setColor(CARD_SURFACE);
        g2.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);
        g2.setColor(BORDER_SUBTLE);
        g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);

        if (exercise == null) {
            g2.setColor(NEON_EMERALD);
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.drawString("WORKOUT & MUSCLE TARGET PREVIEW", 20, 34);
            g2.setColor(TEXT_SECONDARY);
            g2.setFont(new Font("SansSerif", Font.PLAIN, 13));
            g2.drawString("Select any exercise row to preview", 20, 66);
            g2.drawString("muscle targeting, form cues, and", 20, 86);
            g2.drawString("machine requirements.", 20, 106);
            g2.dispose();
            return;
        }

        boolean needsMachine = exercise.requiresMachine();
        Color headerAccent = needsMachine ? ELECTRIC_INDIGO : NEON_EMERALD;

        g2.setColor(darkMode ? BG_OBSIDIAN : new Color(248, 250, 252));
        g2.fillRoundRect(12, 12, w - 24, 78, 10, 10);
        g2.setColor(BORDER_SUBTLE);
        g2.drawRoundRect(12, 12, w - 24, 78, 10, 10);

        g2.setColor(TEXT_PRIMARY);
        g2.setFont(new Font("SansSerif", Font.BOLD, 15));
        String title = exercise.name.length() > 32 ? exercise.name.substring(0, 29) + "..." : exercise.name;
        g2.drawString(title, 22, 38);

        String machTag = needsMachine
                ? "MACHINE: " + exercise.equipment.replace("Machine: ", "")
                : "NO MACHINE (" + exercise.equipment.toUpperCase(Locale.ROOT) + ")";
        g2.setColor(headerAccent);
        g2.setFont(new Font("SansSerif", Font.BOLD, 11));
        g2.drawString(machTag.length() > 44 ? machTag.substring(0, 41) + "..." : machTag, 22, 62);
        g2.setColor(TEXT_MUTED);
        g2.drawString(exercise.muscleGroup + "  •  " + exercise.difficulty, 22, 79);

        int canvasY = 102;
        int canvasH = 215;
        g2.setColor(darkMode ? new Color(13, 17, 23) : new Color(248, 250, 252));
        g2.fillRoundRect(12, canvasY, w - 24, canvasH, 10, 10);
        g2.setColor(BORDER_SUBTLE);
        g2.drawRoundRect(12, canvasY, w - 24, canvasH, 10, 10);

        g2.setColor(TEXT_MUTED);
        g2.setFont(new Font("SansSerif", Font.BOLD, 10));
        g2.drawString("MUSCLE MAP", 24, canvasY + 18);
        g2.drawString("FORM MOTION", w / 2 + 8, canvasY + 18);
        g2.setColor(BORDER_SUBTLE);
        g2.drawLine(w / 2, canvasY + 10, w / 2, canvasY + canvasH - 10);

        drawMuscleAnatomyDiagram(g2, 24, canvasY + 26, (w / 2) - 34, canvasH - 36, exercise.muscleGroup);

        if (loadedGifIcon != null && loadedGifIcon.getIconWidth() > 0) {
            int imgX = w / 2 + 12;
            int imgY = canvasY + 26;
            int imgW = (w / 2) - 32;
            int imgH = canvasH - 52;
            g2.drawImage(loadedGifIcon.getImage(), imgX, imgY, imgW, imgH, this);
            g2.setColor(NEON_EMERALD);
            g2.setFont(new Font("SansSerif", Font.BOLD, 10));
            g2.drawString(loadedSourceLabel, imgX, canvasY + canvasH - 10);
        } else {
            drawLiveExerciseAnimation(g2, w / 2 + 10, canvasY + 26, (w / 2) - 28, canvasH - 36, exercise.name);
        }

        int infoY = canvasY + canvasH + 12;
        g2.setColor(TEXT_MUTED);
        g2.setFont(new Font("SansSerif", Font.BOLD, 10));
        g2.drawString("EXECUTION CUES", 16, infoY + 12);
        g2.setColor(TEXT_PRIMARY);
        g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
        drawWrappedText(g2, exercise.description, 16, infoY + 30, w - 32, 17);
        g2.dispose();
    }

    private void drawMuscleAnatomyDiagram(Graphics2D g2, int x, int y, int w, int h, String muscleGroup) {
        int cx = x + w / 2;
        int top = y + 10;
        double pulse = 0.55 + 0.45 * Math.sin(animTick * 0.14);
        Color glow = new Color(CORAL_RED.getRed(), CORAL_RED.getGreen(), CORAL_RED.getBlue(), (int) (130 + 115 * pulse));
        Color baseBody = darkMode ? new Color(56, 66, 82) : new Color(203, 213, 225);

        g2.setColor(baseBody);
        g2.fillOval(cx - 10, top, 20, 20);
        g2.fillRoundRect(cx - 17, top + 24, 34, 48, 12, 12);
        g2.fillRoundRect(cx - 28, top + 26, 9, 44, 6, 6);
        g2.fillRoundRect(cx + 19, top + 26, 9, 44, 6, 6);
        g2.fillRoundRect(cx - 15, top + 76, 12, 54, 8, 8);
        g2.fillRoundRect(cx + 3, top + 76, 12, 54, 8, 8);

        String mg = muscleGroup != null ? muscleGroup.toLowerCase(Locale.ROOT) : "";
        g2.setColor(glow);
        if (mg.contains("chest")) {
            g2.fillRoundRect(cx - 15, top + 27, 13, 15, 5, 5);
            g2.fillRoundRect(cx + 2, top + 27, 13, 15, 5, 5);
        } else if (mg.contains("back")) {
            g2.fillPolygon(new int[]{cx - 17, cx + 17, cx + 9, cx - 9},
                    new int[]{top + 26, top + 26, top + 58, top + 58}, 4);
        } else if (mg.contains("shoulder")) {
            g2.fillOval(cx - 27, top + 22, 14, 14);
            g2.fillOval(cx + 13, top + 22, 14, 14);
        } else if (mg.contains("arm")) {
            g2.fillRoundRect(cx - 28, top + 30, 10, 24, 6, 6);
            g2.fillRoundRect(cx + 18, top + 30, 10, 24, 6, 6);
        } else if (mg.contains("leg")) {
            g2.fillRoundRect(cx - 16, top + 76, 14, 38, 8, 8);
            g2.fillRoundRect(cx + 2, top + 76, 14, 38, 8, 8);
        } else if (mg.contains("core")) {
            g2.fillRoundRect(cx - 9, top + 40, 18, 28, 6, 6);
        } else {
            g2.fillRoundRect(cx - 14, top + 27, 28, 42, 10, 10);
            g2.fillRoundRect(cx - 14, top + 78, 11, 34, 6, 6);
            g2.fillRoundRect(cx + 3, top + 78, 11, 34, 6, 6);
        }
        g2.setColor(CORAL_RED);
        g2.setFont(new Font("SansSerif", Font.BOLD, 10));
        String tag = "TARGET: " + (muscleGroup != null ? muscleGroup.toUpperCase(Locale.ROOT) : "BODY");
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(tag, cx - fm.stringWidth(tag) / 2, top + 148);
    }

    private void drawLiveExerciseAnimation(Graphics2D g2, int x, int y, int w, int h, String exName) {
        int cx = x + w / 2;
        int my = y + h / 2 - 14;
        double phase = 0.5 * (1.0 - Math.cos(animTick * 0.11));
        int off = (int) (phase * 22);

        g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        String n = exName != null ? exName.toLowerCase(Locale.ROOT) : "";
        if (n.contains("squat") || n.contains("leg") || n.contains("lunge") || n.contains("calf")) {
            int drop = (int) (phase * 22);
            g2.setColor(TEXT_PRIMARY);
            g2.fillOval(cx - 9, my - 36 + drop, 18, 18);
            g2.setColor(NEON_EMERALD);
            g2.drawLine(cx, my - 18 + drop, cx, my + 12 + drop);
            g2.setColor(CORAL_RED);
            g2.drawLine(cx, my + 12 + drop, cx - 18, my + 24 + drop / 2);
            g2.drawLine(cx - 18, my + 24 + drop / 2, cx - 14, my + 48);
            g2.drawLine(cx, my + 12 + drop, cx + 18, my + 24 + drop / 2);
            g2.drawLine(cx + 18, my + 24 + drop / 2, cx + 14, my + 48);
        } else if (n.contains("pulldown") || n.contains("row") || n.contains("pull") || n.contains("dip")) {
            int hy = my - 36 + off;
            g2.setColor(TEXT_PRIMARY);
            g2.fillOval(cx - 9, my - 30, 18, 18);
            g2.setColor(ELECTRIC_INDIGO);
            g2.fillRoundRect(cx - 12, my - 12, 24, 30, 6, 6);
            g2.setColor(CORAL_RED);
            g2.drawLine(cx - 12, my - 6, cx - 22, hy);
            g2.drawLine(cx + 12, my - 6, cx + 22, hy);
            g2.setColor(NEON_EMERALD);
            g2.drawLine(cx - 28, hy, cx + 28, hy);
        } else {
            int by = my - 12 - off;
            g2.setColor(TEXT_PRIMARY);
            g2.fillOval(cx - 9, my - 14, 18, 18);
            g2.setColor(CORAL_RED);
            g2.fillRoundRect(cx - 14, my + 6, 28, 32, 6, 6);
            g2.drawLine(cx - 14, my + 12, cx - 26, by);
            g2.drawLine(cx + 14, my + 12, cx + 26, by);
            g2.setColor(ELECTRIC_INDIGO);
            g2.drawLine(cx - 34, by, cx + 34, by);
            g2.setColor(NEON_EMERALD);
            g2.fillRoundRect(cx - 38, by - 7, 6, 14, 3, 3);
            g2.fillRoundRect(cx + 32, by - 7, 6, 14, 3, 3);
        }

        g2.setColor(BORDER_SUBTLE);
        g2.fillRoundRect(cx - 46, my + 58, 92, 8, 6, 6);
        g2.setColor(NEON_EMERALD);
        g2.fillRoundRect(cx - 46, my + 58, Math.max(10, (int) (92 * (1.0 - phase))), 8, 6, 6);
    }

    private void drawWrappedText(Graphics2D g2, String text, int x, int y, int maxW, int lineH) {
        if (text == null) return;
        FontMetrics fm = g2.getFontMetrics();
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();
        int curY = y;
        for (String w : words) {
            String test = line.length() == 0 ? w : line + " " + w;
            if (fm.stringWidth(test) > maxW) {
                g2.drawString(line.toString(), x, curY);
                line = new StringBuilder(w);
                curY += lineH;
            } else {
                line = new StringBuilder(test);
            }
        }
        if (line.length() > 0) g2.drawString(line.toString(), x, curY);
    }
}
