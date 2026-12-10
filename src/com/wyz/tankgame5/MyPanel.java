package com.wyz.tankgame5;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.Vector;

//为了让panel不停的重绘子弹，要将MyPanel当作线程
public class MyPanel extends JPanel implements KeyListener, Runnable {
    private static final int BATTLE_WIDTH = 1000;
    private static final int BATTLE_HEIGHT = 750;
    private static final long HERO_MOVE_INTERVAL_MS = 45;
    private static final long HERO_FIRE_COOLDOWN_MS = 180;
    private static volatile int activeBattleBottom = BATTLE_HEIGHT;

    // 全局状态标志（供Enemy与Shot线程读取）
    private static volatile boolean roundStarted = false;
    private static volatile boolean paused = false;
    private static volatile boolean roundFinished = false;

    //定义我的坦克
    Hero hero = null;
    //定义敌人坦克，放入到Vector
    Vector<Enemy> enemies = new Vector<>();
    //定义战场障碍物集合
    Vector<Obstacle> obstacles = new Vector<>();
    //定义随机战场道具集合
    Vector<PowerUp> powerUps = new Vector<>();
    //定义Vector存放炸弹
    Vector<Bomb> bombs = new Vector<>();

    //定义三张炸弹图片，用于显示爆炸效果
    Image image1 = null;
    Image image2 = null;
    Image image3 = null;

    // 当前局计时与状态
    private volatile long roundElapsedMillis = 0;
    private volatile String statusText = "待开始";
    private volatile String activeStatusText = "进行中";
    private long lastTickMillis = System.currentTimeMillis();

    // 战场中央开始菜单按钮（仅在未开始游戏时显示）
    private final JButton btnStartOverlay = new JButton("开始游戏");
    private final JButton btnContinueOverlay = new JButton("继续上局");

    // 右侧控制组件
    private final JComboBox<String> difficultyBox = new JComboBox<>(new String[]{"简单", "普通", "困难", "自定义"});
    private final JButton btnCustom = new JButton("自定义设置");
    private final JComboBox<String> heroShotSizeBox = new JComboBox<>(new String[]{"我方弹: 小", "我方弹: 中", "我方弹: 大"});
    private final JComboBox<String> enemyShotSizeBox = new JComboBox<>(new String[]{"敌方弹: 小", "敌方弹: 中", "敌方弹: 大"});
    private final JButton btnContinue = new JButton("继续游戏");
    private final JButton btnRestart = new JButton("开始游戏");
    private final JButton btnPause = new JButton("暂停游戏");
    private final JButton btnClear = new JButton("清除成绩");
    private final JCheckBox chkSound = new JCheckBox("音效", true);
    private final JLabel lblVolume = new JLabel("音量:80%");
    private final JSlider volumeSlider = new JSlider(0, 100, 80);
    private final JLabel lblWallpaper = new JLabel("壁纸:");
    private final JComboBox<String> wallpaperBox = new JComboBox<>(
            new String[]{"夜间雷达", "钢铁基地", "荒漠战场", "草地丛林", "经典黑夜", "自定义图片"}
    );
    private final JLabel lblMapStyle = new JLabel("地形:");
    private final JComboBox<String> mapStyleBox = new JComboBox<>(
            new String[]{"经典要塞", "巷战迷宫", "河道防线", "无障碍"}
    );
    private final JButton btnDefaultSettings = new JButton("默认设置");
    private final JButton btnChooseWallpaper = new JButton("选图");
    private boolean updatingControls = false;
    private BufferedImage wallpaperImage = null;
    private String cachedWallpaperKey = null;
    private final Set<Integer> pressedKeys = new HashSet<>();
    private final List<Integer> moveKeyOrder = new ArrayList<>();
    private long lastHeroMoveMillis = 0;
    private long lastHeroFireMillis = 0;
    private volatile boolean pauseKeyHeld = false;
    private final Random random = new Random();

    public static boolean isPaused() {
        return paused;
    }

    public static boolean isGameFrozen() {
        return !roundStarted || paused || roundFinished;
    }

    public static int getBattleBottom() {
        return activeBattleBottom;
    }

    public boolean isRoundStarted() {
        return roundStarted;
    }

    public MyPanel() {
        //使用绝对定位将控件固定在右侧计分栏及开始菜单位置
        this.setLayout(null);
        initControls();

        //初始化图片对象（使用MyPanel.class并同步加载，避免Java 21模块查找返回null及首次闪烁）
        image1 = new ImageIcon(Objects.requireNonNull(MyPanel.class.getResource("/bomb_1.gif"))).getImage();
        image2 = new ImageIcon(Objects.requireNonNull(MyPanel.class.getResource("/bomb_2.gif"))).getImage();
        image3 = new ImageIcon(Objects.requireNonNull(MyPanel.class.getResource("/bomb_3.gif"))).getImage();

        enterStartScreen();
        syncControlBoxes();
    }

    private void initControls() {
        btnStartOverlay.setFont(new Font("宋体", Font.BOLD, 20));
        btnContinueOverlay.setFont(new Font("宋体", Font.BOLD, 20));
        btnStartOverlay.setFocusable(false);
        btnContinueOverlay.setFocusable(false);
        btnStartOverlay.addActionListener(e -> onStartOrRestartClicked());
        btnContinueOverlay.addActionListener(e -> onContinueClicked());

        difficultyBox.setBounds(1020, 224, 130, 28);
        btnCustom.setBounds(1160, 224, 115, 28);
        heroShotSizeBox.setBounds(1020, 258, 125, 28);
        enemyShotSizeBox.setBounds(1150, 258, 125, 28);
        btnContinue.setBounds(1020, 292, 120, 28);
        btnRestart.setBounds(1155, 292, 120, 28);
        btnPause.setBounds(1020, 326, 120, 28);
        btnClear.setBounds(1155, 326, 120, 28);

        chkSound.setBounds(1020, 360, 65, 26);
        lblVolume.setBounds(1088, 360, 66, 26);
        volumeSlider.setBounds(1154, 360, 122, 26);
        chkSound.setOpaque(false);
        volumeSlider.setOpaque(false);
        lblVolume.setFont(new Font("宋体", Font.PLAIN, 13));
        chkSound.setFont(new Font("宋体", Font.PLAIN, 14));
        lblWallpaper.setBounds(1020, 392, 42, 28);
        lblWallpaper.setFont(new Font("宋体", Font.PLAIN, 14));
        wallpaperBox.setBounds(1062, 392, 130, 28);
        btnChooseWallpaper.setBounds(1198, 392, 78, 28);
        btnChooseWallpaper.setFont(new Font("宋体", Font.PLAIN, 13));
        lblMapStyle.setBounds(1020, 426, 42, 28);
        lblMapStyle.setFont(new Font("宋体", Font.PLAIN, 14));
        mapStyleBox.setBounds(1062, 426, 130, 28);
        btnDefaultSettings.setBounds(1198, 426, 78, 28);
        btnDefaultSettings.setFont(new Font("宋体", Font.PLAIN, 12));
        btnDefaultSettings.setMargin(new Insets(0, 2, 0, 2));

        // 防止控件抢走键盘焦点导致WASD/J失灵
        difficultyBox.setFocusable(false);
        btnCustom.setFocusable(false);
        heroShotSizeBox.setFocusable(false);
        enemyShotSizeBox.setFocusable(false);
        btnContinue.setFocusable(false);
        btnRestart.setFocusable(false);
        btnPause.setFocusable(false);
        btnClear.setFocusable(false);
        chkSound.setFocusable(false);
        volumeSlider.setFocusable(false);
        wallpaperBox.setFocusable(false);
        btnChooseWallpaper.setFocusable(false);
        mapStyleBox.setFocusable(false);
        btnDefaultSettings.setFocusable(false);

        difficultyBox.addActionListener(e -> onDifficultyChanged());
        btnCustom.addActionListener(e -> onCustomClicked());
        heroShotSizeBox.addActionListener(e -> onShotSizeChanged());
        enemyShotSizeBox.addActionListener(e -> onShotSizeChanged());
        btnContinue.addActionListener(e -> onContinueClicked());
        btnRestart.addActionListener(e -> onStartOrRestartClicked());
        btnPause.addActionListener(e -> togglePause());
        btnClear.addActionListener(e -> onClearClicked());
        chkSound.addActionListener(e -> onSoundToggled());
        volumeSlider.addChangeListener(e -> onVolumeChanged());
        wallpaperBox.addActionListener(e -> onWallpaperChanged());
        btnChooseWallpaper.addActionListener(e -> chooseCustomWallpaper(true));
        mapStyleBox.addActionListener(e -> onMapStyleChanged());
        btnDefaultSettings.addActionListener(e -> onDefaultSettingsClicked());

        this.add(btnStartOverlay);
        this.add(btnContinueOverlay);
        this.add(difficultyBox);
        this.add(btnCustom);
        this.add(heroShotSizeBox);
        this.add(enemyShotSizeBox);
        this.add(btnContinue);
        this.add(btnRestart);
        this.add(btnPause);
        this.add(btnClear);
        this.add(chkSound);
        this.add(lblVolume);
        this.add(volumeSlider);
        this.add(lblWallpaper);
        this.add(wallpaperBox);
        this.add(btnChooseWallpaper);
        this.add(lblMapStyle);
        this.add(mapStyleBox);
        this.add(btnDefaultSettings);
    }

    private void enterStartScreen() {
        stopCurrentRoundThreads();
        GameAudio.stopMusic();
        Recorder.resetCurrentRound();
        buildObstaclesForStyle(Recorder.getMapStyle());
        hero = null;
        roundStarted = false;
        paused = false;
        clearPressedKeys();
        roundFinished = false;
        roundElapsedMillis = 0;
        statusText = "待开始";
        btnRestart.setText("开始游戏");
        btnPause.setText("暂停游戏");
        btnPause.setEnabled(false);
        updateStartOverlayButtons();
        repaint();
    }

    private void updateStartOverlayButtons() {
        if (roundStarted) {
            btnStartOverlay.setVisible(false);
            btnContinueOverlay.setVisible(false);
            return;
        }
        boolean hasSave = Recorder.hasSavedGame();
        if (hasSave) {
            btnStartOverlay.setBounds(310, 410, 175, 44);
            btnContinueOverlay.setBounds(515, 410, 175, 44);
            btnStartOverlay.setVisible(true);
            btnContinueOverlay.setVisible(true);
        } else {
            btnStartOverlay.setBounds(410, 410, 180, 44);
            btnStartOverlay.setVisible(true);
            btnContinueOverlay.setVisible(false);
        }
    }

    private void syncControlBoxes() {
        updatingControls = true;
        try {
            Recorder.GameConfig cfg = Recorder.getCurrentConfig();
            difficultyBox.setSelectedItem(cfg.getDifficultyName());
            heroShotSizeBox.setSelectedIndex(sizeToIndex(cfg.getHeroShotSize()));
            enemyShotSizeBox.setSelectedIndex(sizeToIndex(cfg.getEnemyShotSize()));
            chkSound.setSelected(GameAudio.isEnabled());
            int vol = GameAudio.getVolume();
            volumeSlider.setValue(vol);
            lblVolume.setText("音量:" + vol + "%");
            wallpaperBox.setSelectedItem(Recorder.getWallpaperStyle());
            mapStyleBox.setSelectedItem(Recorder.getMapStyle());
            ensureWallpaperLoaded();
        } finally {
            updatingControls = false;
        }
    }

    private static int sizeToIndex(int size) {
        int normalized = Shot.normalizeSize(size);
        if (normalized == Shot.SIZE_LARGE) {
            return 2;
        } else if (normalized == Shot.SIZE_MEDIUM) {
            return 1;
        }
        return 0;
    }

    private static int indexToSize(int index) {
        if (index == 2) {
            return Shot.SIZE_LARGE;
        } else if (index == 1) {
            return Shot.SIZE_MEDIUM;
        }
        return Shot.SIZE_SMALL;
    }

    private boolean isMusicActiveState() {
        return roundStarted && !paused && !roundFinished;
    }

    private void setPausedState(boolean pause) {
        paused = pause;
        if (!roundStarted) {
            btnPause.setText("暂停游戏");
            statusText = "待开始";
            GameAudio.stopMusic();
            clearPressedKeys();
            repaint();
            return;
        }
        if (pause) {
            btnPause.setText("继续运行");
            if (!roundFinished) {
                statusText = "已暂停";
            }
            clearPressedKeys();
            GameAudio.pauseMusic();
        } else {
            btnPause.setText("暂停游戏");
            lastTickMillis = System.currentTimeMillis();
            if (!roundFinished) {
                statusText = activeStatusText;
                GameAudio.resumeMusic();
            }
        }
        repaint();
    }

    private void togglePause() {
        if (!roundStarted || roundFinished) {
            return;
        }
        setPausedState(!paused);
        restoreWindowFocus();
    }

    private void onSoundToggled() {
        if (updatingControls) {
            return;
        }
        GameAudio.setEnabled(chkSound.isSelected(), isMusicActiveState());
        restoreWindowFocus();
    }

    private void onVolumeChanged() {
        if (updatingControls) {
            return;
        }
        int vol = volumeSlider.getValue();
        lblVolume.setText("音量:" + vol + "%");
        GameAudio.setVolume(vol, isMusicActiveState());
        restoreWindowFocus();
    }

    private void onWallpaperChanged() {
        if (updatingControls) {
            return;
        }
        String selected = (String) wallpaperBox.getSelectedItem();
        if (selected == null) {
            return;
        }
        if ("自定义图片".equals(selected)) {
            String existingPath = Recorder.getCustomWallpaperPath();
            if (existingPath.isEmpty() || !new File(existingPath).isFile()) {
                chooseCustomWallpaper(false);
                return;
            }
        }
        Recorder.setWallpaperStyle(selected);
        ensureWallpaperLoaded();
        repaint();
        restoreWindowFocus();
    }

    private void chooseCustomWallpaper(boolean fromButton) {
        boolean wasPaused = paused;
        if (roundStarted) {
            setPausedState(true);
        }

        String previousStyle = Recorder.getWallpaperStyle();
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择战场背景壁纸图片");
        chooser.setFileFilter(new FileNameExtensionFilter("图片文件 (png, jpg, jpeg, gif, bmp)", "png", "jpg", "jpeg", "gif", "bmp"));
        String currentPath = Recorder.getCustomWallpaperPath();
        if (!currentPath.isEmpty()) {
            File currentFile = new File(currentPath);
            if (currentFile.getParentFile() != null && currentFile.getParentFile().exists()) {
                chooser.setCurrentDirectory(currentFile.getParentFile());
            }
        }

        int result = chooser.showOpenDialog(this);
        if (result == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile() != null) {
            File selectedFile = chooser.getSelectedFile();
            BufferedImage img = loadScaledCustomWallpaper(selectedFile);
            if (img != null) {
                Recorder.setCustomWallpaperPath(selectedFile.getAbsolutePath());
                Recorder.setWallpaperStyle("自定义图片");
                wallpaperImage = img;
                cachedWallpaperKey = "自定义图片|" + selectedFile.getAbsolutePath();
                updatingControls = true;
                try {
                    wallpaperBox.setSelectedItem("自定义图片");
                } finally {
                    updatingControls = false;
                }
            } else {
                JOptionPane.showMessageDialog(this, "无法读取所选图片文件，请选择有效的图片！", "壁纸加载失败", JOptionPane.WARNING_MESSAGE);
                revertWallpaperSelection(previousStyle);
            }
        } else if (!fromButton) {
            revertWallpaperSelection(previousStyle);
        }

        if (roundStarted) {
            setPausedState(wasPaused);
        } else {
            repaint();
        }
        restoreWindowFocus();
    }

    private void revertWallpaperSelection(String previousStyle) {
        String fallback = ("自定义图片".equals(previousStyle) && Recorder.getCustomWallpaperPath().isEmpty())
                ? "夜间雷达"
                : previousStyle;
        Recorder.setWallpaperStyle(fallback);
        updatingControls = true;
        try {
            wallpaperBox.setSelectedItem(fallback);
        } finally {
            updatingControls = false;
        }
        ensureWallpaperLoaded();
    }

    private void onMapStyleChanged() {
        if (updatingControls) {
            return;
        }
        String selected = (String) mapStyleBox.getSelectedItem();
        if (selected == null || selected.equals(Recorder.getMapStyle())) {
            return;
        }
        if (!roundStarted) {
            Recorder.setMapStyle(selected);
            buildObstaclesForStyle(selected);
            repaint();
            restoreWindowFocus();
            return;
        }
        boolean wasPaused = paused;
        setPausedState(true);
        boolean needArchive = hasActiveProgress();
        if (needArchive) {
            int choice = JOptionPane.showConfirmDialog(
                    this,
                    "切换地形障碍将在新一局生效，是否立即重开一局？",
                    "确认切换地形",
                    JOptionPane.YES_NO_OPTION
            );
            if (choice != JOptionPane.YES_OPTION) {
                syncControlBoxes();
                setPausedState(wasPaused);
                restoreWindowFocus();
                return;
            }
        }
        Recorder.setMapStyle(selected);
        syncControlBoxes();
        startNewRound(needArchive);
        Recorder.keepRecord();
        restoreWindowFocus();
    }

    private void onDefaultSettingsClicked() {
        boolean wasPaused = paused;
        if (roundStarted) {
            setPausedState(true);
            int choice = JOptionPane.showConfirmDialog(
                    this,
                    "确定恢复全部默认设置（普通难度、中号子弹、音效80%、夜间雷达、经典要塞）？\n对局中恢复默认将按默认配置重新开始一局。",
                    "恢复默认设置",
                    JOptionPane.YES_NO_OPTION
            );
            if (choice != JOptionPane.YES_OPTION) {
                setPausedState(wasPaused);
                restoreWindowFocus();
                return;
            }
        }
        boolean needArchive = roundStarted && hasActiveProgress();
        Recorder.resetToDefaultSettings();
        GameAudio.setEnabled(Recorder.DEFAULT_SOUND_ENABLED, false);
        GameAudio.setVolume(Recorder.DEFAULT_SOUND_VOLUME, false);
        cachedWallpaperKey = null;
        syncControlBoxes();
        if (roundStarted) {
            startNewRound(needArchive);
            Recorder.keepRecord();
        } else {
            Recorder.savePreferencesOnly();
            buildObstaclesForStyle(Recorder.getMapStyle());
            repaint();
            JOptionPane.showMessageDialog(this, "已恢复全部默认设置！", "默认设置", JOptionPane.INFORMATION_MESSAGE);
        }
        restoreWindowFocus();
    }

    private void restoreWindowFocus() {
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            window.requestFocus();
        }
    }

    private void stopCurrentRoundThreads() {
        if (hero != null) {
            hero.isLive = false;
            synchronized (hero.shots) {
                for (int i = 0; i < hero.shots.size(); i++) {
                    hero.shots.get(i).isLive = false;
                }
                hero.shots.clear();
            }
        }
        synchronized (enemies) {
            for (int i = 0; i < enemies.size(); i++) {
                Enemy enemy = enemies.get(i);
                enemy.isLive = false;
                synchronized (enemy.shots) {
                    for (int j = 0; j < enemy.shots.size(); j++) {
                        enemy.shots.get(j).isLive = false;
                    }
                    enemy.shots.clear();
                }
            }
            enemies.clear();
        }
        synchronized (powerUps) {
            powerUps.clear();
        }
        synchronized (bombs) {
            bombs.clear();
        }
    }

    private Enemy createConfiguredEnemy(int x, int y, int direct, Recorder.GameConfig cfg) {
        Enemy enemy = new Enemy(x, y);
        enemy.setDirect(direct);
        enemy.setSpeed(cfg.getEnemySpeed());
        enemy.setShotSpeed(cfg.getEnemyShotSpeed());
        enemy.setMaxShots(cfg.getEnemyMaxShots());
        enemy.setShotSize(cfg.getEnemyShotSize());
        enemy.setEnemies(enemies);
        enemy.setObstacles(obstacles);
        enemy.setHero(hero);
        return enemy;
    }

    private void startNewRound(boolean archivePreviousIfActive) {
        if (archivePreviousIfActive && hasActiveProgress()) {
            Recorder.setCurrentRoundSeconds(roundElapsedMillis / 1000);
            Recorder.archiveCurrentRound("中途重开");
        }

        stopCurrentRoundThreads();
        Recorder.resetCurrentRound();

        clearPressedKeys();
        Recorder.GameConfig cfg = Recorder.getCurrentConfig();
        hero = new Hero(480, 580);//初始化在底部中间安全位置
        hero.setSpeed(cfg.getHeroSpeed());
        hero.setShotSpeed(cfg.getHeroShotSpeed());
        hero.setShotSize(cfg.getHeroShotSize());
        hero.setMaxHp(cfg.getHeroMaxHp());
        hero.setHp(cfg.getHeroMaxHp());
        Recorder.setHero(hero);

        buildObstaclesForStyle(Recorder.getMapStyle());
        Recorder.setObstacles(obstacles);

        int count = cfg.getEnemyCount();
        int firstRowCount = Math.min(count, 8);
        int secondRowCount = Math.max(0, count - 8);

        synchronized (enemies) {
            // 第一行最多8辆，均匀分布在 0..1000 区间内（每辆宽40，互不重叠）
            int spacing1 = 1000 / (firstRowCount + 1);
            for (int i = 0; i < firstRowCount; i++) {
                int x = Math.min(spacing1 * (i + 1) - 20, 960);
                x = Math.max(0, x);
                enemies.add(createConfiguredEnemy(x, 0, 2, cfg));
            }
            // 超出8辆时在第二行 y=90 均匀分布
            if (secondRowCount > 0) {
                int spacing2 = 1000 / (secondRowCount + 1);
                for (int i = 0; i < secondRowCount; i++) {
                    int x = Math.min(spacing2 * (i + 1) - 20, 960);
                    x = Math.max(0, x);
                    enemies.add(createConfiguredEnemy(x, 90, 2, cfg));
                }
            }
            Recorder.setEnemies(enemies);
            for (int i = 0; i < enemies.size(); i++) {
                new Thread(enemies.get(i)).start();
            }
        }

        roundStarted = true;
        roundElapsedMillis = 0;
        roundFinished = false;
        activeStatusText = "进行中";
        btnRestart.setText("重新开始");
        btnPause.setEnabled(true);
        updateStartOverlayButtons();
        setPausedState(false);
        GameAudio.startMusicFromBeginning();
    }

    private void restoreSavedRound() {
        stopCurrentRoundThreads();

        clearPressedKeys();
        Recorder.GameConfig cfg = Recorder.getCurrentConfig();
        hero = new Hero(Recorder.getSavedHeroX(), Recorder.getSavedHeroY());
        hero.setDirect(Recorder.getSavedHeroDirect());
        hero.setSpeed(cfg.getHeroSpeed());
        hero.setShotSpeed(cfg.getHeroShotSpeed());
        hero.setShotSize(cfg.getHeroShotSize());
        hero.setMaxHp(cfg.getHeroMaxHp());
        hero.setHp(Recorder.getSavedHeroHp());
        Recorder.setHero(hero);

        List<Recorder.Node> nodes = Recorder.getSavedEnemyNodes();
        synchronized (enemies) {
            for (Recorder.Node node : nodes) {
                enemies.add(createConfiguredEnemy(node.getX(), node.getY(), node.getDirect(), cfg));
            }
            Recorder.setEnemies(enemies);
            for (int i = 0; i < enemies.size(); i++) {
                new Thread(enemies.get(i)).start();
            }
        }

        restoreObstaclesForSavedRound();
        Recorder.setObstacles(obstacles);

        roundStarted = true;
        roundElapsedMillis = Recorder.getCurrentRoundSeconds() * 1000L;
        roundFinished = false;
        activeStatusText = "进行中（已读档）";
        btnRestart.setText("重新开始");
        btnPause.setEnabled(true);
        updateStartOverlayButtons();
        setPausedState(false);
        syncControlBoxes();
        GameAudio.startMusicFromBeginning();
    }

    private boolean hasActiveProgress() {
        return roundStarted && !roundFinished
                && (Recorder.getRoundEnemyTankNum() > 0 || roundElapsedMillis >= 2000);
    }

    private void applyConfig(Recorder.GameConfig newConfig) {
        if (!roundStarted) {
            Recorder.setCurrentConfig(newConfig);
            syncControlBoxes();
            repaint();
            restoreWindowFocus();
            return;
        }
        boolean wasPaused = paused;
        setPausedState(true);
        boolean needArchive = hasActiveProgress();
        if (needArchive) {
            int choice = JOptionPane.showConfirmDialog(
                    this,
                    "切换难度或自定义设置将开始新一局，是否立即生效？",
                    "确认切换",
                    JOptionPane.YES_NO_OPTION
            );
            if (choice != JOptionPane.YES_OPTION) {
                syncControlBoxes();
                setPausedState(wasPaused);
                restoreWindowFocus();
                return;
            }
        }
        Recorder.setCurrentConfig(newConfig);
        syncControlBoxes();
        startNewRound(needArchive);
        Recorder.keepRecord();
        restoreWindowFocus();
    }

    private void onDifficultyChanged() {
        if (updatingControls) {
            return;
        }
        String selected = (String) difficultyBox.getSelectedItem();
        if (selected == null) {
            return;
        }
        if ("自定义".equals(selected)) {
            onCustomClicked();
            return;
        }
        if (!selected.equals(Recorder.getCurrentConfig().getDifficultyName())) {
            applyConfig(Recorder.GameConfig.presetByName(selected));
        }
    }

    private void onShotSizeChanged() {
        if (updatingControls) {
            return;
        }
        int newHeroSize = indexToSize(heroShotSizeBox.getSelectedIndex());
        int newEnemySize = indexToSize(enemyShotSizeBox.getSelectedIndex());
        Recorder.GameConfig updated = Recorder.getCurrentConfig().withShotSizes(newHeroSize, newEnemySize);
        Recorder.setCurrentConfig(updated);

        if (hero != null) {
            hero.setShotSize(newHeroSize);
        }
        synchronized (enemies) {
            for (int i = 0; i < enemies.size(); i++) {
                enemies.get(i).setShotSize(newEnemySize);
            }
        }
        repaint();
        restoreWindowFocus();
    }

    private void onCustomClicked() {
        boolean wasPaused = paused;
        if (roundStarted) {
            setPausedState(true);
        }

        Recorder.GameConfig cur = Recorder.getCurrentConfig();
        JSpinner spEnemyCount = new JSpinner(new SpinnerNumberModel(cur.getEnemyCount(), 1, 12, 1));
        JSpinner spEnemySpeed = new JSpinner(new SpinnerNumberModel(cur.getEnemySpeed(), 1, 6, 1));
        JSpinner spEnemyShotSpeed = new JSpinner(new SpinnerNumberModel(cur.getEnemyShotSpeed(), 3, 15, 1));
        JSpinner spEnemyMaxShots = new JSpinner(new SpinnerNumberModel(cur.getEnemyMaxShots(), 1, 5, 1));
        JSpinner spHeroSpeed = new JSpinner(new SpinnerNumberModel(cur.getHeroSpeed(), 2, 10, 1));
        JSpinner spHeroShotSpeed = new JSpinner(new SpinnerNumberModel(cur.getHeroShotSpeed(), 4, 15, 1));
        JSpinner spHeroMaxHp = new JSpinner(new SpinnerNumberModel(cur.getHeroMaxHp(), 1, 5, 1));
        JComboBox<String> cbHeroSize = new JComboBox<>(new String[]{"小 (6px)", "中 (10px)", "大 (16px)"});
        JComboBox<String> cbEnemySize = new JComboBox<>(new String[]{"小 (6px)", "中 (10px)", "大 (16px)"});
        cbHeroSize.setSelectedIndex(sizeToIndex(cur.getHeroShotSize()));
        cbEnemySize.setSelectedIndex(sizeToIndex(cur.getEnemyShotSize()));

        JPanel form = new JPanel(new GridLayout(10, 2, 10, 8));
        form.add(new JLabel("敌方坦克数量 (1-12):"));
        form.add(spEnemyCount);
        form.add(new JLabel("敌方移动速度 (1-6):"));
        form.add(spEnemySpeed);
        form.add(new JLabel("敌方子弹速度 (3-15):"));
        form.add(spEnemyShotSpeed);
        form.add(new JLabel("敌方连发上限 (1-5):"));
        form.add(spEnemyMaxShots);
        form.add(new JLabel("我方移动速度 (2-10):"));
        form.add(spHeroSpeed);
        form.add(new JLabel("我方子弹速度 (4-15):"));
        form.add(spHeroShotSpeed);
        form.add(new JLabel("我方坦克生命值 (1-5):"));
        form.add(spHeroMaxHp);
        form.add(new JLabel("我方子弹大小:"));
        form.add(cbHeroSize);
        form.add(new JLabel("敌方子弹大小:"));
        form.add(cbEnemySize);

        JButton btnFillDefault = new JButton("恢复默认参数");
        btnFillDefault.addActionListener(e -> {
            Recorder.GameConfig def = Recorder.GameConfig.normal();
            spEnemyCount.setValue(def.getEnemyCount());
            spEnemySpeed.setValue(def.getEnemySpeed());
            spEnemyShotSpeed.setValue(def.getEnemyShotSpeed());
            spEnemyMaxShots.setValue(def.getEnemyMaxShots());
            spHeroSpeed.setValue(def.getHeroSpeed());
            spHeroShotSpeed.setValue(def.getHeroShotSpeed());
            spHeroMaxHp.setValue(def.getHeroMaxHp());
            cbHeroSize.setSelectedIndex(sizeToIndex(def.getHeroShotSize()));
            cbEnemySize.setSelectedIndex(sizeToIndex(def.getEnemyShotSize()));
        });
        form.add(new JLabel("快捷重置:"));
        form.add(btnFillDefault);

        int result = JOptionPane.showConfirmDialog(
                this,
                form,
                "自定义游戏设置",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
        );
        if (result == JOptionPane.OK_OPTION) {
            Recorder.GameConfig customCfg = new Recorder.GameConfig(
                    "自定义",
                    (Integer) spEnemyCount.getValue(),
                    (Integer) spEnemySpeed.getValue(),
                    (Integer) spEnemyShotSpeed.getValue(),
                    (Integer) spEnemyMaxShots.getValue(),
                    (Integer) spHeroSpeed.getValue(),
                    (Integer) spHeroShotSpeed.getValue(),
                    indexToSize(cbHeroSize.getSelectedIndex()),
                    indexToSize(cbEnemySize.getSelectedIndex()),
                    (Integer) spHeroMaxHp.getValue()
            );
            if (roundStarted) {
                setPausedState(wasPaused);
            }
            applyConfig(customCfg);
        } else {
            syncControlBoxes();
            if (roundStarted) {
                setPausedState(wasPaused);
            }
            restoreWindowFocus();
        }
    }

    private void onContinueClicked() {
        boolean wasPaused = paused;
        if (roundStarted) {
            setPausedState(true);
        }
        if (Recorder.applySavedGame()) {
            restoreSavedRound();
        } else {
            JOptionPane.showMessageDialog(this, "暂无可继续的游戏存档！", "提示", JOptionPane.INFORMATION_MESSAGE);
            if (roundStarted) {
                setPausedState(wasPaused);
            }
            updateStartOverlayButtons();
        }
        restoreWindowFocus();
    }

    private void onStartOrRestartClicked() {
        startNewRound(roundStarted);
        Recorder.keepRecord();
        restoreWindowFocus();
    }

    private void onClearClicked() {
        boolean wasPaused = paused;
        if (roundStarted) {
            setPausedState(true);
        }
        int choice = JOptionPane.showConfirmDialog(
                this,
                "确定要清除所有总成绩、每局成绩和游戏存档吗？",
                "清除成绩",
                JOptionPane.YES_NO_OPTION
        );
        if (choice == JOptionPane.YES_OPTION) {
            Recorder.clearRecord();
            roundElapsedMillis = 0;
            lastTickMillis = System.currentTimeMillis();
            updateStartOverlayButtons();
        }
        if (roundStarted) {
            setPausedState(wasPaused);
        } else {
            repaint();
        }
        restoreWindowFocus();
    }

    //编写方法，显示我方击毁敌方坦克的信息、难度参数、时间与历史每局成绩
    public void showInfo(Graphics g) {
        g.setColor(Color.BLACK);
        g.setFont(new Font("宋体", Font.BOLD, 20));
        g.drawString("总成绩（累积击毁）", 1020, 30);

        drawTank(1020, 46, g, 0, 0);//画出一个敌方坦克图标
        g.setColor(Color.BLACK);//drawTank会修改画笔颜色，这里重设为黑色
        g.setFont(new Font("宋体", Font.BOLD, 26));
        g.drawString(Recorder.getTotalEnemyTankNum() + "", 1080, 86);

        g.setFont(new Font("宋体", Font.BOLD, 18));
        g.drawString("本局成绩: " + Recorder.getRoundEnemyTankNum(), 1020, 132);
        g.drawString("游戏时间: " + Recorder.formatDuration(roundElapsedMillis / 1000), 1020, 160);

        Recorder.GameConfig cfg = Recorder.getCurrentConfig();
        int displayHp = (hero != null) ? (hero.isLive ? hero.getHp() : 0) : cfg.getHeroMaxHp();
        int displayMaxHp = (hero != null) ? hero.getMaxHp() : cfg.getHeroMaxHp();
        g.setFont(new Font("宋体", Font.BOLD, 16));
        g.setColor(displayHp <= 1 ? new Color(195, 45, 45) : new Color(25, 125, 60));
        g.drawString("生命: " + displayHp + "/" + displayMaxHp, 1165, 132);

        g.setFont(new Font("宋体", Font.PLAIN, 14));
        String buffText = buildHeroBuffText(System.currentTimeMillis());
        g.setColor(buffText.equals("增益: 无") ? Color.DARK_GRAY : new Color(25, 95, 175));
        g.drawString(buffText, 1165, 160);
        g.setColor(Color.BLACK);

        g.setFont(new Font("宋体", Font.PLAIN, 15));
        String pauseHint = (roundStarted && !roundFinished) ? "（P键暂停）" : "";
        g.drawString("状态: " + statusText + pauseHint, 1020, 188);

        g.drawString(
                "难度: " + cfg.getDifficultyName()
                        + " (敌" + cfg.getEnemyCount()
                        + " 速" + cfg.getEnemySpeed()
                        + " 弹" + Shot.sizeLabel(cfg.getHeroShotSize())
                        + "/" + Shot.sizeLabel(cfg.getEnemyShotSize())
                        + " 血" + cfg.getHeroMaxHp() + ")",
                1020,
                216
        );

        g.setFont(new Font("宋体", Font.BOLD, 18));
        g.drawString("每局成绩记录:", 1020, 478);

        g.setFont(new Font("宋体", Font.PLAIN, 13));
        List<String> history = Recorder.getRoundHistory();
        if (history.isEmpty()) {
            g.setColor(Color.DARK_GRAY);
            g.drawString("暂无历史记录", 1020, 504);
        } else {
            int maxRows = Math.min(history.size(), 10);
            for (int i = 0; i < maxRows; i++) {
                g.drawString((i + 1) + ". " + history.get(i), 1020, 504 + i * 24);
            }
        }
    }

    private void addTileRow(int startX, int count, int y, int type) {
        for (int i = 0; i < count; i++) {
            obstacles.add(new Obstacle(startX + i * Obstacle.TILE_SIZE, y, type));
        }
    }

    private void buildObstaclesForStyle(String style) {
        synchronized (obstacles) {
            obstacles.clear();
            if ("无障碍".equals(style)) {
                return;
            }
            if ("巷战迷宫".equals(style)) {
                addTileRow(120, 2, 190, Obstacle.TYPE_BRICK);
                addTileRow(320, 1, 190, Obstacle.TYPE_BRICK);
                addTileRow(360, 1, 190, Obstacle.TYPE_STEEL);
                addTileRow(560, 1, 190, Obstacle.TYPE_STEEL);
                addTileRow(600, 1, 190, Obstacle.TYPE_BRICK);
                addTileRow(760, 2, 190, Obstacle.TYPE_BRICK);

                addTileRow(60, 2, 310, Obstacle.TYPE_BRICK);
                obstacles.add(new Obstacle(220, 310, Obstacle.TYPE_STEEL));
                obstacles.add(new Obstacle(220, 350, Obstacle.TYPE_STEEL));
                obstacles.add(new Obstacle(480, 310, Obstacle.TYPE_STEEL));
                obstacles.add(new Obstacle(480, 350, Obstacle.TYPE_STEEL));
                obstacles.add(new Obstacle(740, 310, Obstacle.TYPE_STEEL));
                obstacles.add(new Obstacle(740, 350, Obstacle.TYPE_STEEL));
                addTileRow(860, 2, 310, Obstacle.TYPE_BRICK);

                addTileRow(140, 2, 470, Obstacle.TYPE_BRICK);
                addTileRow(340, 2, 470, Obstacle.TYPE_BRICK);
                addTileRow(580, 2, 470, Obstacle.TYPE_BRICK);
                addTileRow(780, 2, 470, Obstacle.TYPE_BRICK);
                return;
            }
            if ("河道防线".equals(style)) {
                addTileRow(0, 5, 340, Obstacle.TYPE_WATER);
                addTileRow(320, 9, 340, Obstacle.TYPE_WATER);
                addTileRow(800, 5, 340, Obstacle.TYPE_WATER);

                addTileRow(160, 2, 220, Obstacle.TYPE_BRICK);
                obstacles.add(new Obstacle(320, 220, Obstacle.TYPE_BRICK));
                obstacles.add(new Obstacle(440, 220, Obstacle.TYPE_STEEL));
                obstacles.add(new Obstacle(520, 220, Obstacle.TYPE_STEEL));
                obstacles.add(new Obstacle(640, 220, Obstacle.TYPE_BRICK));
                addTileRow(760, 2, 220, Obstacle.TYPE_BRICK);

                addTileRow(160, 2, 460, Obstacle.TYPE_BRICK);
                obstacles.add(new Obstacle(320, 460, Obstacle.TYPE_BRICK));
                obstacles.add(new Obstacle(440, 460, Obstacle.TYPE_STEEL));
                obstacles.add(new Obstacle(520, 460, Obstacle.TYPE_STEEL));
                obstacles.add(new Obstacle(640, 460, Obstacle.TYPE_BRICK));
                addTileRow(760, 2, 460, Obstacle.TYPE_BRICK);
                return;
            }
            // 默认：经典要塞
            addTileRow(120, 4, 200, Obstacle.TYPE_BRICK);
            obstacles.add(new Obstacle(440, 200, Obstacle.TYPE_STEEL));
            obstacles.add(new Obstacle(480, 200, Obstacle.TYPE_BRICK));
            obstacles.add(new Obstacle(520, 200, Obstacle.TYPE_STEEL));
            addTileRow(720, 4, 200, Obstacle.TYPE_BRICK);

            addTileRow(80, 2, 320, Obstacle.TYPE_STEEL);
            addTileRow(840, 2, 320, Obstacle.TYPE_STEEL);

            addTileRow(360, 2, 320, Obstacle.TYPE_BRICK);
            addTileRow(560, 2, 320, Obstacle.TYPE_BRICK);
            obstacles.add(new Obstacle(440, 360, Obstacle.TYPE_BRICK));
            obstacles.add(new Obstacle(480, 360, Obstacle.TYPE_STEEL));
            obstacles.add(new Obstacle(520, 360, Obstacle.TYPE_BRICK));
            addTileRow(360, 2, 400, Obstacle.TYPE_BRICK);
            addTileRow(560, 2, 400, Obstacle.TYPE_BRICK);

            addTileRow(200, 3, 520, Obstacle.TYPE_BRICK);
            obstacles.add(new Obstacle(320, 520, Obstacle.TYPE_STEEL));
            obstacles.add(new Obstacle(640, 520, Obstacle.TYPE_STEEL));
            addTileRow(680, 3, 520, Obstacle.TYPE_BRICK);
        }
    }

    private void restoreObstaclesForSavedRound() {
        if (Recorder.hasSavedObstacles()) {
            synchronized (obstacles) {
                obstacles.clear();
                for (Recorder.ObstacleNode node : Recorder.getSavedObstacleNodes()) {
                    obstacles.add(new Obstacle(node.getX(), node.getY(), node.getType(), node.getHp()));
                }
            }
            return;
        }
        buildObstaclesForStyle(Recorder.getMapStyle());
        synchronized (enemies) {
            synchronized (obstacles) {
                for (int i = obstacles.size() - 1; i >= 0; i--) {
                    Obstacle obs = obstacles.get(i);
                    boolean overlap = false;
                    if (hero != null && hero.isLive
                            && Tank.rectsOverlap(obs.getX(), obs.getY(), obs.getWidth(), obs.getHeight(),
                            hero.getX(), hero.getY(), hero.getWidth(), hero.getHeight())) {
                        overlap = true;
                    }
                    if (!overlap) {
                        for (int j = 0; j < enemies.size(); j++) {
                            Enemy enemy = enemies.get(j);
                            if (enemy != null && enemy.isLive
                                    && Tank.rectsOverlap(obs.getX(), obs.getY(), obs.getWidth(), obs.getHeight(),
                                    enemy.getX(), enemy.getY(), enemy.getWidth(), enemy.getHeight())) {
                                overlap = true;
                                break;
                            }
                        }
                    }
                    if (overlap) {
                        obstacles.remove(i);
                    }
                }
            }
        }
    }

    private void ensureWallpaperLoaded() {
        String style = Recorder.getWallpaperStyle();
        String customPath = Recorder.getCustomWallpaperPath();
        String key = style + "|" + customPath;
        if (wallpaperImage != null && key.equals(cachedWallpaperKey)) {
            return;
        }
        if ("自定义图片".equals(style) && !customPath.isEmpty()) {
            BufferedImage customImg = loadScaledCustomWallpaper(new File(customPath));
            if (customImg != null) {
                wallpaperImage = customImg;
                cachedWallpaperKey = key;
                return;
            }
        }
        wallpaperImage = createPresetWallpaper(style);
        cachedWallpaperKey = key;
    }

    private BufferedImage loadScaledCustomWallpaper(File file) {
        if (file == null || !file.isFile()) {
            return null;
        }
        try {
            BufferedImage src = ImageIO.read(file);
            if (src == null || src.getWidth() <= 0 || src.getHeight() <= 0) {
                return null;
            }
            BufferedImage canvas = new BufferedImage(BATTLE_WIDTH, BATTLE_HEIGHT, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = canvas.createGraphics();
            try {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                double scale = Math.max((double) BATTLE_WIDTH / src.getWidth(), (double) BATTLE_HEIGHT / src.getHeight());
                int drawW = (int) Math.round(src.getWidth() * scale);
                int drawH = (int) Math.round(src.getHeight() * scale);
                int dx = (BATTLE_WIDTH - drawW) / 2;
                int dy = (BATTLE_HEIGHT - drawH) / 2;
                g2.drawImage(src, dx, dy, drawW, drawH, null);
                // 轻微暗化遮罩，保证坦克与子弹在任何壁纸上都清晰可见
                g2.setColor(new Color(0, 0, 0, 75));
                g2.fillRect(0, 0, BATTLE_WIDTH, BATTLE_HEIGHT);
                g2.setColor(new Color(255, 255, 255, 45));
                g2.drawRect(1, 1, BATTLE_WIDTH - 3, BATTLE_HEIGHT - 3);
            } finally {
                g2.dispose();
            }
            return canvas;
        } catch (Exception e) {
            return null;
        }
    }

    private BufferedImage createPresetWallpaper(String style) {
        BufferedImage canvas = new BufferedImage(BATTLE_WIDTH, BATTLE_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = canvas.createGraphics();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if ("经典黑夜".equals(style)) {
                g2.setColor(Color.BLACK);
                g2.fillRect(0, 0, BATTLE_WIDTH, BATTLE_HEIGHT);
                return canvas;
            }

            if ("钢铁基地".equals(style)) {
                g2.setPaint(new GradientPaint(0, 0, new Color(25, 30, 38), BATTLE_WIDTH, BATTLE_HEIGHT, new Color(16, 20, 26)));
                g2.fillRect(0, 0, BATTLE_WIDTH, BATTLE_HEIGHT);
                int tileW = 100;
                int tileH = 75;
                for (int ty = 0; ty < BATTLE_HEIGHT; ty += tileH) {
                    for (int tx = 0; tx < BATTLE_WIDTH; tx += tileW) {
                        g2.setColor(new Color(255, 255, 255, 16));
                        g2.drawLine(tx, ty, tx + tileW - 1, ty);
                        g2.drawLine(tx, ty, tx, ty + tileH - 1);
                        g2.setColor(new Color(0, 0, 0, 90));
                        g2.drawRect(tx, ty, tileW, tileH);
                        g2.setColor(new Color(120, 140, 165, 55));
                        g2.fillOval(tx + 5, ty + 5, 3, 3);
                        g2.fillOval(tx + tileW - 9, ty + 5, 3, 3);
                        g2.fillOval(tx + 5, ty + tileH - 9, 3, 3);
                        g2.fillOval(tx + tileW - 9, ty + tileH - 9, 3, 3);
                    }
                }
                g2.setColor(new Color(210, 170, 50, 55));
                g2.drawRect(4, 4, BATTLE_WIDTH - 9, BATTLE_HEIGHT - 9);
                return canvas;
            }

            if ("荒漠战场".equals(style)) {
                g2.setPaint(new GradientPaint(0, 0, new Color(40, 32, 22), 0, BATTLE_HEIGHT, new Color(24, 19, 13)));
                g2.fillRect(0, 0, BATTLE_WIDTH, BATTLE_HEIGHT);
                Random rnd = new Random(202601L);
                g2.setColor(new Color(95, 76, 52, 35));
                for (int i = 0; i < 16; i++) {
                    int w = 180 + rnd.nextInt(260);
                    int h = 80 + rnd.nextInt(140);
                    int sx = rnd.nextInt(BATTLE_WIDTH - w / 2) - w / 4;
                    int sy = rnd.nextInt(BATTLE_HEIGHT - h / 2) - h / 4;
                    g2.drawArc(sx, sy, w, h, 15, 150);
                }
                for (int i = 0; i < 220; i++) {
                    int px = rnd.nextInt(BATTLE_WIDTH);
                    int py = rnd.nextInt(BATTLE_HEIGHT);
                    int sz = 2 + rnd.nextInt(3);
                    g2.setColor(i % 2 == 0 ? new Color(130, 105, 72, 35) : new Color(10, 8, 5, 55));
                    g2.fillOval(px, py, sz, sz);
                }
                g2.setColor(new Color(165, 132, 82, 45));
                g2.drawRect(3, 3, BATTLE_WIDTH - 7, BATTLE_HEIGHT - 7);
                return canvas;
            }

            if ("草地丛林".equals(style)) {
                g2.setPaint(new GradientPaint(0, 0, new Color(16, 33, 21), 0, BATTLE_HEIGHT, new Color(11, 22, 14)));
                g2.fillRect(0, 0, BATTLE_WIDTH, BATTLE_HEIGHT);
                Random rnd = new Random(202602L);
                g2.setColor(new Color(52, 92, 58, 32));
                for (int i = 0; i < 38; i++) {
                    int rx = rnd.nextInt(BATTLE_WIDTH);
                    int ry = rnd.nextInt(BATTLE_HEIGHT);
                    int rad = 35 + rnd.nextInt(70);
                    g2.fillOval(rx - rad, ry - rad, rad * 2, rad * 2);
                }
                g2.setColor(new Color(88, 145, 92, 48));
                for (int i = 0; i < 180; i++) {
                    int gx = rnd.nextInt(BATTLE_WIDTH);
                    int gy = rnd.nextInt(BATTLE_HEIGHT);
                    g2.drawLine(gx, gy, gx - 2, gy - 5);
                    g2.drawLine(gx, gy, gx + 2, gy - 4);
                }
                g2.setColor(new Color(95, 155, 100, 45));
                g2.drawRect(3, 3, BATTLE_WIDTH - 7, BATTLE_HEIGHT - 7);
                return canvas;
            }

            // 默认：夜间雷达
            g2.setPaint(new GradientPaint(0, 0, new Color(10, 19, 28), BATTLE_WIDTH, BATTLE_HEIGHT, new Color(16, 30, 42)));
            g2.fillRect(0, 0, BATTLE_WIDTH, BATTLE_HEIGHT);
            g2.setColor(new Color(55, 130, 160, 30));
            for (int gx = 50; gx < BATTLE_WIDTH; gx += 50) {
                g2.drawLine(gx, 0, gx, BATTLE_HEIGHT);
            }
            for (int gy = 50; gy < BATTLE_HEIGHT; gy += 50) {
                g2.drawLine(0, gy, BATTLE_WIDTH, gy);
            }
            g2.setColor(new Color(70, 165, 195, 55));
            for (int gx = 200; gx < BATTLE_WIDTH; gx += 200) {
                g2.drawLine(gx, 0, gx, BATTLE_HEIGHT);
            }
            for (int gy = 200; gy < BATTLE_HEIGHT; gy += 200) {
                g2.drawLine(0, gy, BATTLE_WIDTH, gy);
            }
            // 中心雷达距离环
            g2.setColor(new Color(65, 175, 200, 38));
            int cx = BATTLE_WIDTH / 2;
            int cy = BATTLE_HEIGHT / 2;
            for (int r = 120; r <= 360; r += 120) {
                g2.drawOval(cx - r, cy - r, r * 2, r * 2);
            }
            g2.drawLine(cx - 12, cy, cx + 12, cy);
            g2.drawLine(cx, cy - 12, cx, cy + 12);
            g2.setColor(new Color(80, 190, 220, 75));
            g2.drawRect(3, 3, BATTLE_WIDTH - 7, BATTLE_HEIGHT - 7);
        } finally {
            g2.dispose();
        }
        return canvas;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        int panelHeight = getHeight();
        if (panelHeight > 0) {
            activeBattleBottom = Math.min(panelHeight, BATTLE_HEIGHT);
        }
        ensureWallpaperLoaded();
        g.drawImage(wallpaperImage, 0, 0, BATTLE_WIDTH, BATTLE_HEIGHT, this);
        showInfo(g);

        drawObstacles(g);
        long now = System.currentTimeMillis();

        if (!roundStarted) {
            g.setColor(new Color(0, 0, 0, 90));
            g.fillRect(0, 0, BATTLE_WIDTH, BATTLE_HEIGHT);
            g.setColor(Color.YELLOW);
            g.setFont(new Font("宋体", Font.BOLD, 52));
            g.drawString("坦克大战", 390, 260);
            g.setColor(Color.LIGHT_GRAY);
            g.setFont(new Font("宋体", Font.PLAIN, 20));
            g.drawString("可在右侧选择难度、子弹大小、音效、壁纸及地形", 265, 320);
            g.drawString("操作说明：WASD/方向键 移动，J/空格 发射子弹，P 暂停", 255, 355);
            return;
        }

        drawPowerUps(g, now);

        if (hero != null && hero.isLive) {
            if (!hero.isHitInvincible(now) || ((now / 110L) % 2 == 0)) {
                drawTank(hero.getX(), hero.getY(), g, hero.getDirect(), 1);
            }
            drawHeroOverlay(g, hero, now);
        }

        //将hero子弹遍历取出
        if (hero != null) {
            synchronized (hero.shots) {
                for (int i = 0; i < hero.shots.size(); i++) {
                    Shot shot = hero.shots.get(i);
                    if (shot != null && shot.isLive) {
                        g.setColor(Color.yellow);
                        int r = shot.size / 2;
                        g.fillOval(shot.x - r, shot.y - r, shot.size, shot.size);
                    } else {//如果shot对象已经无效，就从shots集合中拿掉并回退下标
                        hero.shots.remove(i);
                        i--;
                    }
                }
            }
        }

        //如果bombs集合中有对象，就画出
        synchronized (bombs) {
            for (int i = 0; i < bombs.size(); i++) {
                //取出炸弹
                Bomb bomb = bombs.get(i);
                //根据当前这个bomb对象的life值去画对应的图片
                if (bomb.life > 6) {
                    g.drawImage(image1, bomb.x, bomb.y, 60, 60, this);
                } else if (bomb.life > 3) {
                    g.drawImage(image2, bomb.x, bomb.y, 60, 60, this);
                } else {
                    g.drawImage(image3, bomb.x, bomb.y, 60, 60, this);
                }
                if (!paused) {
                    //生命值减少（本局结束后仍允许炸弹播放完）
                    bomb.lifeDown();
                }
                //如果life为0就删除，并回退下标避免跳过下一个元素
                if (bomb.life == 0) {
                    bombs.remove(i);
                    i--;
                }
            }
        }

        synchronized (enemies) {
            for (int i = 0; i < enemies.size(); i++) {
                //取出坦克
                Enemy enemy = enemies.get(i);
                //判断坦克存活
                if (enemy.isLive) {
                    drawTank(enemy.getX(), enemy.getY(), g, enemy.getDirect(), 0);
                    synchronized (enemy.shots) {
                        for (int j = 0; j < enemy.shots.size(); j++) {
                            //取出子弹
                            Shot shot = enemy.shots.get(j);
                            //绘制
                            if (shot.isLive) {
                                g.setColor(Color.white);
                                int r = shot.size / 2;
                                g.fillOval(shot.x - r, shot.y - r, shot.size, shot.size);
                            } else {
                                //移除后回退下标，避免跳过下一个元素
                                enemy.shots.remove(j);
                                j--;
                            }
                        }
                    }
                } else {
                    enemies.remove(i);
                    i--;
                }
            }
        }

        // 暂停或本局结束时在左侧战场绘制提示遮罩
        if (roundFinished) {
            g.setColor(new Color(0, 0, 0, 130));
            g.fillRect(0, 0, 1000, 750);
            boolean heroWin = (hero != null && hero.isLive);
            g.setColor(heroWin ? Color.YELLOW : Color.RED);
            g.setFont(new Font("宋体", Font.BOLD, 44));
            g.drawString(heroWin ? "本局胜利！" : "游戏结束", 390, 350);
            g.setColor(Color.WHITE);
            g.setFont(new Font("宋体", Font.PLAIN, 20));
            g.drawString("各方坦克已停止，点击右侧“重新开始”再来一局", 280, 400);
        } else if (paused) {
            g.setColor(new Color(0, 0, 0, 140));
            g.fillRect(0, 0, 1000, 750);
            g.setColor(Color.WHITE);
            g.setFont(new Font("宋体", Font.BOLD, 42));
            g.drawString("游戏已暂停", 390, 355);
            g.setFont(new Font("宋体", Font.PLAIN, 20));
            g.drawString("按 P 键或点击右侧“继续运行”恢复游戏", 320, 405);
        }
    }

    private void drawObstacles(Graphics g) {
        synchronized (obstacles) {
            for (int i = 0; i < obstacles.size(); i++) {
                Obstacle obs = obstacles.get(i);
                if (obs != null && obs.isLive) {
                    obs.draw(g);
                } else {
                    obstacles.remove(i);
                    i--;
                }
            }
        }
    }

    private String buildHeroBuffText(long now) {
        if (hero == null || !hero.isLive) {
            return "增益: 无";
        }
        StringBuilder sb = new StringBuilder();
        if (hero.hasShield(now)) {
            sb.append("盾");
        }
        if (hero.hasSpeedBoost(now)) {
            sb.append("速");
        }
        if (hero.hasRapidFire(now)) {
            sb.append("火");
        }
        return sb.length() == 0 ? "增益: 无" : "增益: " + sb;
    }

    private void drawPowerUps(Graphics g, long now) {
        synchronized (powerUps) {
            for (int i = 0; i < powerUps.size(); i++) {
                PowerUp pu = powerUps.get(i);
                if (pu == null || !pu.isLive || pu.isExpired(now)) {
                    powerUps.remove(i);
                    i--;
                } else {
                    pu.draw(g, now);
                }
            }
        }
    }

    private void drawHeroOverlay(Graphics g, Hero h, long now) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = h.getWidth();
            int ht = h.getHeight();

            // 护盾光环
            if (h.hasShield(now)) {
                int pad = 5;
                g2.setColor(new Color(80, 210, 255, 60));
                g2.fillOval(h.getX() - pad, h.getY() - pad, w + pad * 2, ht + pad * 2);
                g2.setColor(new Color(145, 235, 255, 210));
                g2.setStroke(new BasicStroke(2.0f));
                g2.drawOval(h.getX() - pad, h.getY() - pad, w + pad * 2, ht + pad * 2);
            }

            // 头顶血条（仅在面板上方空间足够时画在上方，否则画在底部内侧）
            int maxHp = Math.max(1, h.getMaxHp());
            int curHp = Math.max(0, Math.min(maxHp, h.getHp()));
            int barW = 36;
            int barH = 5;
            int bx = h.getX() + (w - barW) / 2;
            int by = (h.getY() >= 9) ? (h.getY() - 8) : (h.getY() + ht + 3);
            g2.setColor(new Color(0, 0, 0, 175));
            g2.fillRect(bx - 1, by - 1, barW + 2, barH + 2);
            int fillW = (int) Math.round(barW * (curHp / (double) maxHp));
            Color hpColor;
            if (curHp == 1 && maxHp > 1) {
                hpColor = new Color(235, 68, 68);
            } else if (curHp * 2 <= maxHp) {
                hpColor = new Color(245, 180, 45);
            } else {
                hpColor = new Color(68, 215, 105);
            }
            g2.setColor(hpColor);
            g2.fillRect(bx, by, fillW, barH);
        } finally {
            g2.dispose();
        }
    }

    //编写方法：绘制精细装甲坦克（保持 40x60 / 60x40 碰撞边界不变）
    public void drawTank(int x, int y, Graphics g, int direct, int type) {
        if (direct < 0 || direct > 3) {
            System.out.println("暂时没有处理");
            return;
        }

        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

            // 敌方(0)：青钢涂装；我方(1)：金珀涂装
            boolean isHero = (type == 1);
            Color trackBody = isHero ? new Color(54, 47, 30) : new Color(30, 52, 60);
            Color trackEdge = isHero ? new Color(24, 20, 12) : new Color(14, 26, 32);
            Color treadHighlight = isHero ? new Color(110, 94, 58) : new Color(76, 118, 134);

            Color hullLight = isHero ? new Color(250, 214, 78) : new Color(92, 226, 244);
            Color hullDark = isHero ? new Color(184, 134, 22) : new Color(24, 136, 160);
            Color hullBorder = isHero ? new Color(96, 68, 12) : new Color(12, 72, 88);
            Color deckDark = isHero ? new Color(116, 84, 18) : new Color(18, 86, 104);

            Color turretLight = isHero ? new Color(255, 232, 118) : new Color(132, 240, 252);
            Color turretDark = isHero ? new Color(204, 150, 28) : new Color(36, 160, 184);
            Color hatchFill = isHero ? new Color(224, 174, 48) : new Color(64, 188, 210);

            Color barrelColor = isHero ? new Color(222, 172, 46) : new Color(68, 192, 212);
            Color barrelHighlight = isHero ? new Color(255, 242, 168) : new Color(184, 248, 255);
            Color lightColor = isHero ? new Color(255, 248, 190) : new Color(210, 252, 255);

            // 保持原碰撞框中心对齐：纵向(0,2)为 40x60，横向(1,3)为 60x40
            double cx = (direct == 0 || direct == 2) ? x + 20.0 : x + 30.0;
            double cy = (direct == 0 || direct == 2) ? y + 30.0 : y + 20.0;
            g2.translate(cx, cy);
            g2.rotate(direct * Math.PI / 2.0);

            // 1. 左右履带（x: [-20,-11] 与 [11,20], y: [-27,27]）
            g2.setColor(trackBody);
            g2.fillRoundRect(-20, -27, 9, 54, 4, 4);
            g2.fillRoundRect(11, -27, 9, 54, 4, 4);

            g2.setColor(treadHighlight);
            for (int ty = -23; ty <= 25; ty += 6) {
                g2.fillRect(-19, ty, 7, 2);
                g2.fillRect(12, ty, 7, 2);
            }

            g2.setColor(trackEdge);
            g2.setStroke(new BasicStroke(1.2f));
            g2.drawRoundRect(-20, -27, 9, 54, 4, 4);
            g2.drawRoundRect(11, -27, 9, 54, 4, 4);

            // 2. 装甲车体（x: [-11,11], y: [-21,23]）
            g2.setPaint(new GradientPaint(0, -21, hullLight, 0, 23, hullDark));
            g2.fillRoundRect(-11, -21, 22, 44, 6, 6);
            g2.setColor(hullBorder);
            g2.drawRoundRect(-11, -21, 22, 44, 6, 6);

            // 首上倾斜装甲线与前大灯
            g2.drawLine(-10, -14, 10, -14);
            g2.setColor(lightColor);
            g2.fillRect(-8, -20, 3, 2);
            g2.fillRect(5, -20, 3, 2);

            // 车尾引擎散热格栅
            g2.setColor(deckDark);
            g2.fillRoundRect(-8, 11, 16, 9, 3, 3);
            g2.setColor(trackEdge);
            for (int vy = 13; vy <= 18; vy += 2) {
                g2.drawLine(-6, vy, 6, vy);
            }

            // 3. 炮塔尾舱与阴影
            g2.setColor(new Color(0, 0, 0, 85));
            g2.fillOval(-9, -8, 20, 20);
            g2.fillRoundRect(-5, 6, 12, 7, 4, 4);

            g2.setColor(hullDark);
            g2.fillRoundRect(-6, 5, 12, 7, 4, 4);
            g2.setColor(hullBorder);
            g2.drawRoundRect(-6, 5, 12, 7, 4, 4);

            // 主炮塔（中心圆形装甲）
            g2.setPaint(new GradientPaint(-6, -10, turretLight, 6, 10, turretDark));
            g2.fillOval(-10, -10, 20, 20);
            g2.setColor(hullBorder);
            g2.drawOval(-10, -10, 20, 20);

            // 指挥塔舱盖与潜望镜
            g2.setColor(hullBorder);
            g2.drawOval(-5, -4, 10, 10);
            g2.setColor(hatchFill);
            g2.fillOval(-4, -3, 8, 8);
            g2.setColor(trackEdge);
            g2.fillRect(-3, -8, 6, 2);

            // 4. 炮盾、主炮管与炮口制退器（顶部到达 y = -30）
            g2.setColor(barrelColor);
            g2.fillRoundRect(-2, -27, 4, 17, 2, 2);
            g2.setColor(barrelHighlight);
            g2.drawLine(0, -26, 0, -11);
            g2.setColor(hullBorder);
            g2.drawRoundRect(-2, -27, 4, 17, 2, 2);

            // 炮盾
            g2.setColor(turretDark);
            g2.fillRoundRect(-4, -13, 8, 5, 3, 3);
            g2.setColor(hullBorder);
            g2.drawRoundRect(-4, -13, 8, 5, 3, 3);

            // 炮口制退器
            g2.setColor(barrelColor);
            g2.fillRoundRect(-3, -30, 6, 4, 2, 2);
            g2.setColor(hullBorder);
            g2.drawRoundRect(-3, -30, 6, 4, 2, 2);
            g2.setColor(trackEdge);
            g2.drawLine(-1, -30, 1, -30);
        } finally {
            g2.dispose();
        }
    }

    // 子弹相撞判定（大子弹摧毁小子弹并继续飞行，同大小相互抵消）
    public void hitShots() {
        if (hero == null) {
            return;
        }
        synchronized (hero.shots) {
            for (int j = 0; j < hero.shots.size(); j++) {
                Shot heroShot = hero.shots.get(j);
                if (heroShot == null || !heroShot.isLive) {
                    continue;
                }
                synchronized (enemies) {
                    for (int i = 0; i < enemies.size(); i++) {
                        Enemy enemy = enemies.get(i);
                        synchronized (enemy.shots) {
                            for (int k = 0; k < enemy.shots.size(); k++) {
                                Shot enemyShot = enemy.shots.get(k);
                                if (enemyShot == null || !enemyShot.isLive) {
                                    continue;
                                }
                                if (isShotsCollide(heroShot, enemyShot)) {
                                    if (heroShot.size > enemyShot.size) {
                                        // 我方大子弹挡下并摧毁敌方小子弹，大子弹继续飞行
                                        enemyShot.isLive = false;
                                        GameAudio.playBulletClashSound();
                                    } else if (enemyShot.size > heroShot.size) {
                                        // 敌方大子弹挡下并摧毁我方小子弹，大子弹继续飞行
                                        heroShot.isLive = false;
                                        GameAudio.playBulletClashSound();
                                        break;
                                    } else {
                                        // 相同大小子弹相撞相互抵消
                                        heroShot.isLive = false;
                                        enemyShot.isLive = false;
                                        GameAudio.playBulletClashSound();
                                        break;
                                    }
                                }
                            }
                        }
                        if (!heroShot.isLive) {
                            break;
                        }
                    }
                }
            }
        }
    }

    // 使用两颗子弹在一个tick内的相对位移线段计算最近距离，避免高速子弹互相穿透漏判
    private boolean isShotsCollide(Shot s1, Shot s2) {
        double x0 = s1.prevX - s2.prevX;
        double y0 = s1.prevY - s2.prevY;
        double x1 = s1.x - s2.x;
        double y1 = s1.y - s2.y;
        double dx = x1 - x0;
        double dy = y1 - y0;
        double lenSq = dx * dx + dy * dy;
        double t = (lenSq == 0) ? 0 : Math.max(0, Math.min(1, -(x0 * dx + y0 * dy) / lenSq));
        double cx = x0 + t * dx;
        double cy = y0 + t * dy;
        double hitRadius = (s1.size + s2.size) / 2.0;
        return cx * cx + cy * cy <= hitRadius * hitRadius;
    }

    // 子弹撞击障碍物判定（砖墙可摧毁，钢墙不可摧毁，河流可飞越）
    public void hitObstacles() {
        if (hero != null) {
            synchronized (hero.shots) {
                for (int i = 0; i < hero.shots.size(); i++) {
                    checkShotHitObstacles(hero.shots.get(i));
                }
            }
        }
        synchronized (enemies) {
            for (int i = 0; i < enemies.size(); i++) {
                Enemy enemy = enemies.get(i);
                synchronized (enemy.shots) {
                    for (int j = 0; j < enemy.shots.size(); j++) {
                        checkShotHitObstacles(enemy.shots.get(j));
                    }
                }
            }
        }
    }

    private void checkShotHitObstacles(Shot shot) {
        if (shot == null || !shot.isLive) {
            return;
        }
        double r = shot.size / 2.0;
        Obstacle nearest = null;
        double bestT = Double.MAX_VALUE;
        synchronized (obstacles) {
            for (int i = 0; i < obstacles.size(); i++) {
                Obstacle obs = obstacles.get(i);
                if (obs == null || !obs.blocksShot()) {
                    continue;
                }
                double t = segmentHitBoxT(
                        shot.prevX, shot.prevY, shot.x, shot.y,
                        obs.getX() - r, obs.getY() - r,
                        obs.getX() + obs.getWidth() + r, obs.getY() + obs.getHeight() + r
                );
                if (t >= 0.0 && t < bestT) {
                    bestT = t;
                    nearest = obs;
                }
            }
            if (nearest != null) {
                shot.isLive = false;
                boolean destroyed = nearest.hitByShot(shot.size);
                if (destroyed) {
                    obstacles.remove(nearest);
                    synchronized (bombs) {
                        bombs.add(new Bomb(nearest.getX() - 10, nearest.getY() - 10));
                    }
                    GameAudio.playExplosionSound(false);
                    maybeSpawnPowerUp(nearest.getX() + 4, nearest.getY() + 4, 0.12);
                } else {
                    GameAudio.playHitArmorSound();
                }
            }
        }
    }

    private static double segmentHitBoxT(double x0, double y0, double x1, double y1,
                                         double minX, double minY, double maxX, double maxY) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double tMin = 0.0;
        double tMax = 1.0;

        if (dx == 0.0) {
            if (x0 <= minX || x0 >= maxX) {
                return -1.0;
            }
        } else {
            double inv = 1.0 / dx;
            double t1 = (minX - x0) * inv;
            double t2 = (maxX - x0) * inv;
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
                return -1.0;
            }
        }

        if (dy == 0.0) {
            if (y0 <= minY || y0 >= maxY) {
                return -1.0;
            }
        } else {
            double inv = 1.0 / dy;
            double t1 = (minY - y0) * inv;
            double t2 = (maxY - y0) * inv;
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) {
                return -1.0;
            }
        }
        return tMin;
    }

    //判断我方多颗子弹是否击中敌方坦克
    public void hitEnemyTank() {
        if (hero == null || !hero.isLive) {
            return;
        }
        synchronized (hero.shots) {
            for (int j = 0; j < hero.shots.size(); j++) {
                Shot shot = hero.shots.get(j);
                if (shot != null && shot.isLive) {
                    synchronized (enemies) {
                        for (int i = 0; i < enemies.size(); i++) {
                            Enemy enemy = enemies.get(i);
                            if (enemy.isLive) {
                                hitTank(shot, enemy);
                                if (!enemy.isLive) {
                                    enemies.remove(i);
                                    i--;
                                    Recorder.addAllEnemyTankNum();
                                    Recorder.addHitEnemyInfo(enemy, shot);
                                    maybeSpawnPowerUp(enemy.getX() + enemy.getWidth() / 2 - PowerUp.SIZE / 2, enemy.getY() + enemy.getHeight() / 2 - PowerUp.SIZE / 2, 0.35);
                                }
                                if (!shot.isLive) {
                                    break;
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    //编写方法，判断敌人坦克是否击中我的坦克
    public void hitHero() {
        if (hero == null || !hero.isLive) {
            return;
        }
        synchronized (enemies) {
            //遍历所有敌人坦克
            for (int i = 0; i < enemies.size(); i++) {
                //取出敌人坦克
                Enemy enemy = enemies.get(i);
                //遍历enemy对象的所有子弹
                synchronized (enemy.shots) {
                    for (int j = 0; j < enemy.shots.size(); j++) {
                        //取出子弹
                        Shot shot = enemy.shots.get(j);
                        //判断是否击中
                        if (hero.isLive && shot.isLive) {
                            hitTank(shot, hero);
                        }
                        if (!hero.isLive) {
                            return;
                        }
                    }
                }
            }
        }
    }

    public void hitTank(Shot s, Tank tank) {
        if (s == null || !s.isLive || tank == null || !tank.isLive) {
            return;
        }
        int r = s.size / 2;
        int tw = tank.getWidth();
        int th = tank.getHeight();
        // 使用子弹帧内位移线段判定，防止高速子弹穿透坦克
        double t = segmentHitBoxT(
                s.prevX, s.prevY, s.x, s.y,
                tank.getX() - r, tank.getY() - r,
                tank.getX() + tw + r, tank.getY() + th + r
        );
        if (t < 0.0) {
            return;
        }
        s.isLive = false;
        if (tank instanceof Hero) {
            Hero h = (Hero) tank;
            long now = System.currentTimeMillis();
            if (h.isProtected(now)) {
                GameAudio.playHitArmorSound();
                return;
            }
            int remain = h.getHp() - 1;
            h.setHp(remain);
            if (remain > 0) {
                h.triggerHitInvincible(1500L);
                GameAudio.playHitArmorSound();
                return;
            }
            h.isLive = false;
        } else {
            tank.isLive = false;
        }
        Bomb bomb = new Bomb(tank.getX(), tank.getY());
        synchronized (bombs) {
            bombs.add(bomb);
        }
        GameAudio.playExplosionSound(true);
    }

    private void maybeSpawnPowerUp(int x, int y, double chance) {
        if (random.nextDouble() > chance) {
            return;
        }
        int type = random.nextInt(4);
        synchronized (powerUps) {
            if (powerUps.size() >= 4) {
                return;
            }
            powerUps.add(new PowerUp(x, y, type));
        }
    }

    private void checkPowerUps() {
        Hero currentHero = this.hero;
        if (currentHero == null || !currentHero.isLive) {
            return;
        }
        long now = System.currentTimeMillis();
        synchronized (powerUps) {
            for (int i = 0; i < powerUps.size(); i++) {
                PowerUp pu = powerUps.get(i);
                if (pu == null || !pu.isLive || pu.isExpired(now)) {
                    powerUps.remove(i);
                    i--;
                    continue;
                }
                if (Tank.rectsOverlap(
                        currentHero.getX(), currentHero.getY(), currentHero.getWidth(), currentHero.getHeight(),
                        pu.getX(), pu.getY(), pu.getSize(), pu.getSize())) {
                    pu.isLive = false;
                    powerUps.remove(i);
                    i--;
                    applyPowerUp(currentHero, pu.getType());
                    GameAudio.playPowerUpSound();
                }
            }
        }
    }

    private void applyPowerUp(Hero h, int type) {
        switch (type) {
            case PowerUp.TYPE_SHIELD:
                h.activateShield(6000L);
                break;
            case PowerUp.TYPE_SPEED:
                h.activateSpeedBoost(8000L);
                break;
            case PowerUp.TYPE_RAPID:
                h.activateRapidFire(8000L);
                break;
            case PowerUp.TYPE_REPAIR:
                if (h.getHp() < h.getMaxHp()) {
                    h.heal(1);
                } else {
                    h.activateShield(3000L);
                }
                break;
        }
    }

    private void updateRoundState() {
        long now = System.currentTimeMillis();
        if (roundStarted && !roundFinished && !paused) {
            roundElapsedMillis += Math.max(0, now - lastTickMillis);
            Recorder.setCurrentRoundSeconds(roundElapsedMillis / 1000);

            boolean heroDead = (hero == null || !hero.isLive);
            boolean allEnemiesCleared;
            synchronized (enemies) {
                allEnemiesCleared = enemies.isEmpty();
            }

            if (heroDead || allEnemiesCleared) {
                roundFinished = true;
                paused = false;
                clearPressedKeys();
                SwingUtilities.invokeLater(() -> {
                    btnPause.setText("暂停游戏");
                    btnPause.setEnabled(false);
                });
                statusText = heroDead ? "游戏结束（阵亡）" : "本局胜利！";
                GameAudio.stopMusic();
                GameAudio.playRoundEndSound(!heroDead);
                Recorder.archiveCurrentRound(heroDead ? "阵亡" : "胜利");
                Recorder.keepRecord();
            }
        }
        lastTickMillis = now;
    }

    private void clearPressedKeys() {
        synchronized (pressedKeys) {
            pressedKeys.clear();
            moveKeyOrder.clear();
        }
        pauseKeyHeld = false;
    }

    private static int keyCodeToDirect(int keyCode) {
        switch (keyCode) {
            case KeyEvent.VK_W:
            case KeyEvent.VK_UP:
                return 0;
            case KeyEvent.VK_D:
            case KeyEvent.VK_RIGHT:
                return 1;
            case KeyEvent.VK_S:
            case KeyEvent.VK_DOWN:
                return 2;
            case KeyEvent.VK_A:
            case KeyEvent.VK_LEFT:
                return 3;
            default:
                return -1;
        }
    }

    private static boolean isFireKey(int keyCode) {
        return keyCode == KeyEvent.VK_J || keyCode == KeyEvent.VK_SPACE;
    }

    private boolean wouldHeroOverlapEnemiesLocked(int x, int y, int width, int height) {
        for (int i = 0; i < enemies.size(); i++) {
            Enemy enemy = enemies.get(i);
            if (enemy != null && enemy.isLive
                    && Tank.rectsOverlap(x, y, width, height,
                    enemy.getX(), enemy.getY(), enemy.getWidth(), enemy.getHeight())) {
                return true;
            }
        }
        synchronized (obstacles) {
            for (int i = 0; i < obstacles.size(); i++) {
                Obstacle obs = obstacles.get(i);
                if (obs != null && obs.blocksTank()
                        && Tank.rectsOverlap(x, y, width, height,
                        obs.getX(), obs.getY(), obs.getWidth(), obs.getHeight())) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isHeroBoundsAndFreeLocked(int x, int y, int width, int height, int maxBottom) {
        return x >= 0 && y >= 0
                && x + width <= BATTLE_WIDTH
                && y + height <= maxBottom
                && !wouldHeroOverlapEnemiesLocked(x, y, width, height);
    }

    private void moveHeroInDirection(int dir) {
        Hero currentHero = this.hero;
        if (currentHero == null || !currentHero.isLive || isGameFrozen()) {
            return;
        }
        int panelHeight = getHeight();
        int maxBottom = (panelHeight > 0) ? Math.min(panelHeight, BATTLE_HEIGHT) : BATTLE_HEIGHT;

        synchronized (enemies) {
            if (currentHero.getDirect() != dir) {
                int newW = (dir == 0 || dir == 2) ? 40 : 60;
                int newH = (dir == 0 || dir == 2) ? 60 : 40;
                int curX = currentHero.getX();
                int curY = currentHero.getY();
                int[][] candidates;
                if (newW == 60) {
                    int clampedX = Math.max(0, Math.min(curX, BATTLE_WIDTH - newW));
                    candidates = new int[][]{{curX, curY}, {clampedX, curY}, {curX - 20, curY}};
                } else {
                    int clampedY = Math.max(0, Math.min(curY, maxBottom - newH));
                    candidates = new int[][]{{curX, curY}, {curX, clampedY}, {curX, curY - 20}};
                }
                boolean turned = false;
                for (int[] c : candidates) {
                    if (isHeroBoundsAndFreeLocked(c[0], c[1], newW, newH, maxBottom)) {
                        currentHero.setX(c[0]);
                        currentHero.setY(c[1]);
                        currentHero.setDirect(dir);
                        turned = true;
                        break;
                    }
                }
                if (!turned) {
                    return;
                }
            }

            int w = currentHero.getWidth();
            int h = currentHero.getHeight();
            int steps = Math.max(1, currentHero.getEffectiveSpeed(System.currentTimeMillis()));
            int dx = (dir == 1) ? 1 : (dir == 3 ? -1 : 0);
            int dy = (dir == 2) ? 1 : (dir == 0 ? -1 : 0);
            for (int s = 0; s < steps; s++) {
                int nx = currentHero.getX() + dx;
                int ny = currentHero.getY() + dy;
                if (isHeroBoundsAndFreeLocked(nx, ny, w, h, maxBottom)) {
                    currentHero.setX(nx);
                    currentHero.setY(ny);
                } else {
                    break;
                }
            }
        }
    }

    private void tryHeroFire(long now) {
        Hero currentHero = this.hero;
        if (currentHero == null || !currentHero.isLive || isGameFrozen()) {
            return;
        }
        long cooldown = currentHero.hasRapidFire(now) ? (HERO_FIRE_COOLDOWN_MS / 2) : HERO_FIRE_COOLDOWN_MS;
        synchronized (pressedKeys) {
            if (now - lastHeroFireMillis < cooldown) {
                return;
            }
            lastHeroFireMillis = now;
        }
        currentHero.shotEnemyTank();
    }

    private void processHeroInput(long now) {
        Window win = SwingUtilities.getWindowAncestor(this);
        if (win != null && !win.isFocused()) {
            clearPressedKeys();
            return;
        }
        int activeDir = -1;
        boolean fireHeld;
        synchronized (pressedKeys) {
            if (!moveKeyOrder.isEmpty()) {
                activeDir = keyCodeToDirect(moveKeyOrder.get(moveKeyOrder.size() - 1));
            }
            fireHeld = pressedKeys.contains(KeyEvent.VK_J) || pressedKeys.contains(KeyEvent.VK_SPACE);
        }
        if (activeDir != -1 && now - lastHeroMoveMillis >= HERO_MOVE_INTERVAL_MS) {
            moveHeroInDirection(activeDir);
            lastHeroMoveMillis = now;
        }
        if (fireHeld) {
            tryHeroFire(now);
        }
    }

    @Override
    public void keyTyped(KeyEvent e) {

    }

    //处理移动(WASD/方向键)、发射(J/空格)与暂停(P)按键按下状态
    @Override
    public void keyPressed(KeyEvent e) {
        if (!roundStarted || roundFinished) {
            return;
        }
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_P) {
            if (!pauseKeyHeld) {
                pauseKeyHeld = true;
                togglePause();
                pauseKeyHeld = true;
            }
            return;
        }
        if (paused || hero == null || !hero.isLive) {
            return;
        }
        int dir = keyCodeToDirect(code);
        if (dir != -1) {
            boolean firstPress;
            synchronized (pressedKeys) {
                firstPress = pressedKeys.add(code);
                if (firstPress) {
                    moveKeyOrder.remove(Integer.valueOf(code));
                    moveKeyOrder.add(code);
                }
            }
            if (firstPress) {
                moveHeroInDirection(dir);
                lastHeroMoveMillis = System.currentTimeMillis();
                this.repaint();
            }
        } else if (isFireKey(code)) {
            boolean firstPress;
            synchronized (pressedKeys) {
                firstPress = pressedKeys.add(code);
            }
            if (firstPress) {
                tryHeroFire(System.currentTimeMillis());
                this.repaint();
            }
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_P) {
            pauseKeyHeld = false;
        }
        synchronized (pressedKeys) {
            pressedKeys.remove(code);
            moveKeyOrder.remove(Integer.valueOf(code));
        }
    }

    @Override
    public void run() {//每隔50ms重绘,刷新绘图区域
        while (true) {
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            if (!isGameFrozen()) {
                //平滑处理多键移动与开火
                processHeroInput(System.currentTimeMillis());
                //判定随机道具拾取
                checkPowerUps();
                //先判定子弹相撞（大子弹挡下小子弹）
                hitShots();
                //再判定子弹撞击障碍物（砖墙/钢墙阻挡掩体后方的坦克）
                hitObstacles();
                //判断是否击中了敌人坦克
                hitEnemyTank();
                //判断敌人坦克是否击中了我方坦克
                hitHero();
            }
            //更新游戏时间与本局结束归档状态
            updateRoundState();
            this.repaint();
        }
    }
}
