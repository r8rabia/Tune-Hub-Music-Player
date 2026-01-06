import javazoom.jl.player.advanced.AdvancedPlayer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Stack;
import java.util.stream.Collectors;

public class Mp3Player extends JPanel implements ActionListener {
    // --- Theme Colors ---
    private static final Color BG_DARK = new Color(10, 10, 15);
    private static final Color GLASS = new Color(30, 30, 45, 170);
    private static final Color ACCENT = new Color(0, 200, 255);
    private static final Color ACCENT2 = new Color(180, 0, 255);
    private static final Color TEXT_PRIMARY = new Color(240, 240, 240);
    private static final Color TEXT_SECONDARY = new Color(160, 160, 180);
    private static final Color DIVIDER = new Color(55, 55, 80);

    // --- UI Components ---
    private JButton play, stop, next;
    private JLabel songLabel, statusLabel;
    private JList<String> songListUI;
    private DefaultListModel<String> listModel;
    private JSlider volumeSlider;
    private JProgressBar progressBar;
    private JTextField searchField;

    // --- Playback threading ---
    private PlayThread playerThread;
    private Thread t;

    // --- Data ---
    private LinkedList<String> songs;  // LinkedList as one DS
    private List<String> filteredSongs;  // ArrayList as another DS
    private Stack<String> recentSongs;  // Stack as third DS for recently played songs
    private int selectedSong = 0;

    // --- Animation ---
    private Timer visualizerTimer;
    private Timer progressTimer;
    private float phase = 0f;
    private boolean isPlaying = false;

    public Mp3Player() {
        songs = new LinkedList<>();
        songs.add("barbie_girl.mp3");
        songs.add("call_me_maybe.mp3");
        songs.add("chandelier.mp3");
        songs.add("mmmbop.mp3");
        songs.add("macarena.mp3");
        songs.add("who_let_the_dogs_out.mp3");

        filteredSongs = new ArrayList<>(songs);  // ArrayList as another DS
        recentSongs = new Stack<>();  // Stack for recently played songs

        visualizerTimer = new Timer(35, e -> {
            phase += 0.18f;
            if (phase > Math.PI * 2) phase = 0;
            repaint();
        });
        visualizerTimer.start();

        progressBar = new JProgressBar(0, 100);
        progressBar.setValue(0);
        progressBar.setForeground(ACCENT);
        progressBar.setBackground(new Color(30, 30, 45));
        progressBar.setBorderPainted(false);

        progressTimer = new Timer(1000, e -> {
            if (isPlaying) {
                int v = progressBar.getValue();
                if (v < 100) {
                    progressBar.setValue(v + 2);
                } else {
                    progressBar.setValue(0);
                    nextSong(); // auto advance sequentially
                }
            }
        });
        progressTimer.start();

        setLayout(new BorderLayout());
        setBackground(BG_DARK);
        setPreferredSize(new Dimension(980, 600));

        add(createHeader(), BorderLayout.NORTH);
        add(createMain(), BorderLayout.CENTER);
        add(createSidebar(), BorderLayout.EAST);
        add(createFooter(), BorderLayout.SOUTH);
    }

    private JPanel createHeader() {
        JPanel header = new GradientPanel();
        header.setLayout(new BorderLayout());
        header.setBorder(new EmptyBorder(20, 24, 16, 24));

        JLabel title = new JLabel("Tune Hub Music");
        title.setFont(new Font("Segoe UI", Font.BOLD, 22));
        title.setForeground(ACCENT);
        header.add(title, BorderLayout.WEST);

        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        tools.setOpaque(false);

        searchField = new JTextField(18);
        styleTextField(searchField);
        searchField.setToolTipText("Search playlist...");
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { filterSongs(); }
            public void removeUpdate(DocumentEvent e) { filterSongs(); }
            public void changedUpdate(DocumentEvent e) { filterSongs(); }
        });

        tools.add(searchField);
        header.add(tools, BorderLayout.EAST);

        return header;
    }

    private JPanel createMain() {
        JPanel main = new JPanel(new BorderLayout());
        main.setOpaque(false);
        main.setBorder(new EmptyBorder(24, 24, 24, 24));

        JPanel displayPanel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                drawVisualizer(g, getWidth(), getHeight());
            }
        };
        displayPanel.setOpaque(false);
        displayPanel.setPreferredSize(new Dimension(0, 260));
        displayPanel.setLayout(new BorderLayout());

        songLabel = new JLabel(songs.get(selectedSong).toUpperCase().replace(".MP3", ""));
        songLabel.setFont(new Font("Segoe UI", Font.BOLD, 28));
        songLabel.setForeground(TEXT_PRIMARY);
        songLabel.setHorizontalAlignment(SwingConstants.CENTER);
        songLabel.setBorder(new EmptyBorder(0, 0, 12, 0));

        displayPanel.add(songLabel, BorderLayout.CENTER);

        JPanel controls = new JPanel(new GridBagLayout());
        controls.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 8, 6, 8);

        play = createButton("▶ Play");
        stop = createButton("⏹ Stop");
        next = createButton("⏭ Next");

        stop.setEnabled(false);
        setButtonEnabledStyle(stop, false);

        play.addActionListener(this);
        stop.addActionListener(this);
        next.addActionListener(this);

        volumeSlider = new JSlider(0, 100, 70);
        styleSlider(volumeSlider);
        JLabel volLabel = new JLabel("Volume");
        volLabel.setForeground(TEXT_SECONDARY);
        volLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));

        gbc.gridx = 0; gbc.gridy = 0; controls.add(play, gbc);
        gbc.gridx = 1; gbc.gridy = 0; controls.add(stop, gbc);
        gbc.gridx = 2; gbc.gridy = 0; controls.add(next, gbc);

        gbc.gridx = 0; gbc.gridy = 1; gbc.gridwidth = 3;
        JPanel volPanel = new JPanel(new BorderLayout(10, 0));
        volPanel.setOpaque(false);
        volPanel.add(volLabel, BorderLayout.WEST);
        volPanel.add(volumeSlider, BorderLayout.CENTER);
        controls.add(volPanel, gbc);

        JPanel nowPlaying = new JPanel(new BorderLayout(0, 8));
        nowPlaying.setOpaque(false);
        nowPlaying.add(displayPanel, BorderLayout.CENTER);
        nowPlaying.add(controls, BorderLayout.SOUTH);

        main.add(nowPlaying, BorderLayout.CENTER);

        JPanel progressPanel = new JPanel(new BorderLayout());
        progressPanel.setOpaque(false);
        JLabel elapsed = new JLabel("0:00");
        styleSmallLabel(elapsed);
        JLabel duration = new JLabel("—:—");
        styleSmallLabel(duration);

        progressPanel.add(elapsed, BorderLayout.WEST);
        progressPanel.add(progressBar, BorderLayout.CENTER);
        progressPanel.add(duration, BorderLayout.EAST);
        progressPanel.setBorder(new EmptyBorder(8, 4, 0, 4));

        main.add(progressPanel, BorderLayout.SOUTH);

        return main;
    }

    private JPanel createSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(GLASS);
        sidebar.setPreferredSize(new Dimension(280, 0));
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, DIVIDER));

        JLabel playlistTitle = new JLabel("Playlist");
        playlistTitle.setFont(new Font("Segoe UI", Font.BOLD, 14));
        playlistTitle.setForeground(TEXT_SECONDARY);
        playlistTitle.setBorder(new EmptyBorder(18, 16, 10, 16));
        sidebar.add(playlistTitle, BorderLayout.NORTH);

        listModel = new DefaultListModel<>();
        filteredSongs.forEach(listModel::addElement);

        songListUI = new JList<>(listModel);
        songListUI.setBackground(new Color(24, 24, 34));
        songListUI.setForeground(TEXT_PRIMARY);
        songListUI.setSelectionBackground(new Color(40, 40, 60));
        songListUI.setSelectionForeground(ACCENT);
        songListUI.setFixedCellHeight(36);
        songListUI.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        songListUI.setBorder(new EmptyBorder(8, 8, 8, 8));
        songListUI.setSelectedIndex(0);

        // Add mouse listener for double-click to play
        songListUI.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int index = songListUI.locationToIndex(e.getPoint());
                    if (index >= 0) {
                        selectedSong = index;
                        playSong();
                    }
                }
            }
        });

        JScrollPane scrollPane = new JScrollPane(songListUI);
        scrollPane.setBorder(null);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        sidebar.add(scrollPane, BorderLayout.CENTER);

        return sidebar;
    }

    private JPanel createFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.setBorder(new EmptyBorder(12, 24, 18, 24));

        statusLabel = new JLabel("Ready");
        styleSmallLabel(statusLabel);
        footer.add(statusLabel, BorderLayout.WEST);

        JLabel brand = new JLabel("Neon theme • Animated visualizer");
        brand.setForeground(TEXT_SECONDARY);
        brand.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        footer.add(brand, BorderLayout.EAST);

        return footer;
    }

    // --- UI helpers ---
    private JButton createButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btn.setPreferredSize(new Dimension(120, 40));
        setButtonEnabledStyle(btn, true);

        btn.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) {
                if (btn.isEnabled()) {
                    btn.setBackground(ACCENT);
                    btn.setForeground(Color.BLACK);
                }
            }
            public void mouseExited(MouseEvent e) {
                if (btn.isEnabled()) setButtonEnabledStyle(btn, true);
            }
        });
        return btn;
    }

    private void setButtonEnabledStyle(AbstractButton btn, boolean enabled) {
        if (enabled) {
            btn.setBackground(new Color(40, 40, 60));
            btn.setForeground(Color.WHITE);
        } else {
            btn.setBackground(new Color(26, 26, 36));
            btn.setForeground(new Color(120, 120, 140));
        }
    }

    private void styleSlider(JSlider s) {
        s.setBackground(new Color(24, 24, 34));
        s.setForeground(ACCENT);
        s.setPaintTicks(false);
        s.setPaintTrack(true);
    }

    private void styleTextField(JTextField tf) {
        tf.setBackground(new Color(24, 24, 34));
        tf.setForeground(TEXT_PRIMARY);
        tf.setCaretColor(ACCENT);
        tf.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(DIVIDER),
                new EmptyBorder(6, 8, 6, 8)
        ));
    }

    private void styleSmallLabel(JLabel l) {
        l.setForeground(TEXT_SECONDARY);
        l.setFont(new Font("Segoe UI", Font.PLAIN, 12));
    }

    // --- Visualizer ---
    private void drawVisualizer(Graphics g, int w, int h) {
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        GradientPaint bg = new GradientPaint(0, 0, new Color(18, 18, 26),
                0, h, new Color(12, 12, 18));
        g2.setPaint(bg);
        g2.fillRoundRect(16, 16, w - 32, h - 32, 24, 24);

        int barCount = 42;
        int barWidth = (w - 64) / barCount;
        int baseY = h / 2 + 40;
        for (int i = 0; i < barCount; i++) {
            double pulse = Math.sin(phase + i * 0.25);
            int height = (int) ((isPlaying ? 90 : 26) * Math.abs(pulse) + 40);
            GradientPaint gp = new GradientPaint(0, baseY - height, ACCENT, 0, baseY, ACCENT2);
            g2.setPaint(gp);
            int x = 32 + i * barWidth;
            g2.fillRoundRect(x, baseY - height, barWidth - 3, height, 8, 8);
        }

        int glowY = h / 2 - 60;
        g2.setPaint(new GradientPaint(30, glowY, ACCENT, w - 30, glowY, ACCENT2));
        g2.setStroke(new BasicStroke(isPlaying ? 3f : 1.5f));
        g2.drawLine(40, glowY, w - 40, glowY);
    }

    // --- Actions ---
    @Override
    public void actionPerformed(ActionEvent e) {
        Object src = e.getSource();
        if (src == play) playSong();
        else if (src == stop) stopSong();
        else if (src == next) nextSong();
    }

    private void playSong() {
        int idx = songListUI.getSelectedIndex();
        if (idx >= 0) selectedSong = idx;

        String name = filteredSongs.get(selectedSong);
        songLabel.setText(name.toUpperCase().replace(".MP3", ""));
        statusLabel.setText("Playing: " + name);

        // Add to recent songs stack
        recentSongs.push(name);
        if (recentSongs.size() > 10) recentSongs.remove(0);  // Limit to 10 recent songs

        stopCurrentSong();

        playerThread = new PlayThread(this, name);
        t = new Thread(playerThread);
        t.start();

        progressBar.setValue(0);
        isPlaying = true;

        play.setEnabled(false);
        stop.setEnabled(true);
        setButtonEnabledStyle(play, false);
        setButtonEnabledStyle(stop, true);
    }

    private void stopSong() {
        stopCurrentSong();
        isPlaying = false;
        statusLabel.setText("Stopped");
        repaint();
    }

    private void nextSong() {
        stopCurrentSong();
        selectedSong = (selectedSong + 1) % filteredSongs.size();
        songListUI.setSelectedIndex(selectedSong);
        playSong();
    }

    private void stopCurrentSong() {
        if (playerThread != null) {
            playerThread.stop();
        }
        play.setEnabled(true);
        stop.setEnabled(false);
        setButtonEnabledStyle(play, true);
        setButtonEnabledStyle(stop, false);
    }

    private void filterSongs() {
        String q = searchField.getText().trim().toLowerCase();
        filteredSongs = songs.stream()
                .filter(s -> s.toLowerCase().contains(q))
                .collect(Collectors.toList());

        listModel.clear();
        filteredSongs.forEach(listModel::addElement);

        if (!filteredSongs.isEmpty()) {
            selectedSong = 0;
            songListUI.setSelectedIndex(0);
            songLabel.setText(filteredSongs.get(0).toUpperCase().replace(".MP3", ""));
        } else {
            songLabel.setText("NO MATCH");
        }
    }

    // --- Main + Splash Screen ---
    public static void main(String[] args) {
        JWindow splash = new JWindow();
        splash.setSize(520, 320);
        splash.setLocationRelativeTo(null);

        JPanel splashContent = new JPanel() {
            float spin = 0f;
            Timer tmr = new Timer(20, e -> {
                spin += 0.05f;
                repaint();
            });

            {
                setOpaque(true);
                setBackground(new Color(12, 12, 18));
                tmr.start();
            }

            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g;
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                int w = getWidth(), h = getHeight();

                GradientPaint bg = new GradientPaint(0, 0, new Color(18, 18, 26),
                        0, h, new Color(10, 10, 15));
                g2.setPaint(bg);
                g2.fillRect(0, 0, w, h);

                int cx = w / 2, cy = h / 2 - 10;
                int r = 80;
                g2.setColor(new Color(24, 24, 34));
                g2.fillOval(cx - r, cy - r, r * 2, r * 2);

                g2.setColor(new Color(60, 60, 80));
                for (int i = 0; i < 16; i++) {
                    int rr = r - i * 4;
                    if (rr > 10) g2.drawOval(cx - rr, cy - rr, rr * 2, rr * 2);
                }

                g2.setColor(ACCENT);
                g2.fillOval(cx - 12, cy - 12, 24, 24);

                AffineTransform at = g2.getTransform();
                g2.translate(cx, cy);
                g2.rotate(spin);
                Path2D playTri = new Path2D.Float();
                playTri.moveTo(-8, -20);
                playTri.lineTo(22, 0);
                playTri.lineTo(-8, 20);
                playTri.closePath();
                g2.setColor(Color.WHITE);
                g2.fill(playTri);
                g2.setTransform(at);

                // App name
                // App name
                g2.setFont(new Font("Segoe UI", Font.BOLD, 22));
                String appName = "Tune Hub Music";
                FontMetrics fm = g2.getFontMetrics();
                int textX = (w - fm.stringWidth(appName)) / 2;
                g2.setColor(ACCENT);
                g2.drawString(appName, textX, cy + r + 38);
            }
        };

        splash.add(splashContent, BorderLayout.CENTER);

        JProgressBar splashProgress = new JProgressBar();
        splashProgress.setForeground(ACCENT);
        splashProgress.setBackground(new Color(30, 30, 45));
        splashProgress.setBorderPainted(false);
        splash.add(splashProgress, BorderLayout.SOUTH);

        splash.setVisible(true);

        try {
            for (int i = 0; i <= 100; i++) {
                splashProgress.setValue(i);
                Thread.sleep(18);
            }
        } catch (InterruptedException ignored) {}

        splash.dispose();

        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {}

            JFrame frame = new JFrame("Tune Hub Music");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(new Mp3Player());
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setResizable(false);
            frame.setVisible(true);
        });
    }

    // --- Custom gradient panel ---
    class GradientPanel extends JPanel {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            GradientPaint gp = new GradientPaint(
                    0, 0, new Color(16, 16, 24),
                    0, getHeight(), new Color(10, 10, 16)
            );
            g2.setPaint(gp);
            g2.fillRect(0, 0, getWidth(), getHeight());
        }
    }

    // ================= PLAY THREAD =================
    class PlayThread implements Runnable {
        private String song;
        private AdvancedPlayer player;
        private Mp3Player ui;

        public PlayThread(Mp3Player ui, String song) {
            this.ui = ui;
            this.song = song;
        }

        public void stop() {
            if (player != null) {
                player.close();
            }
        }

        @Override
        public void run() {
            try {
                String basePath = System.getProperty("user.dir");
                String fullPath =
                        basePath +
                                "\\Ds\\mp3\\MP3-Player-Project-for-Data-Structures-Course-master" +
                                "\\Necessary Input Files\\" +
                                song;

                FileInputStream fis = new FileInputStream(fullPath);
                player = new AdvancedPlayer(fis);
                player.play();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}


