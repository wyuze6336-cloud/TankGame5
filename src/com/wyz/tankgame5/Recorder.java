package com.wyz.tankgame5;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Vector;

public class Recorder {

    public static class Node {
        private final int x;
        private final int y;
        private final int direct;

        public Node(int x, int y, int direct) {
            this.x = x;
            this.y = y;
            this.direct = direct;
        }

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public int getDirect() {
            return direct;
        }
    }

    public static class ObstacleNode {
        private final int x;
        private final int y;
        private final int type;
        private final int hp;

        public ObstacleNode(int x, int y, int type, int hp) {
            this.x = x;
            this.y = y;
            this.type = type;
            this.hp = hp;
        }

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public int getType() {
            return type;
        }

        public int getHp() {
            return hp;
        }
    }

    public static class GameConfig {
        private final String difficultyName;
        private final int enemyCount;
        private final int enemySpeed;
        private final int enemyShotSpeed;
        private final int enemyMaxShots;
        private final int heroSpeed;
        private final int heroShotSpeed;
        private final int heroShotSize;
        private final int enemyShotSize;
        private final int heroMaxHp;

        public GameConfig(String difficultyName, int enemyCount, int enemySpeed,
                          int enemyShotSpeed, int enemyMaxShots, int heroSpeed, int heroShotSpeed) {
            this(difficultyName, enemyCount, enemySpeed, enemyShotSpeed, enemyMaxShots,
                    heroSpeed, heroShotSpeed, Shot.SIZE_MEDIUM, Shot.SIZE_MEDIUM, 3);
        }

        public GameConfig(String difficultyName, int enemyCount, int enemySpeed,
                          int enemyShotSpeed, int enemyMaxShots, int heroSpeed, int heroShotSpeed,
                          int heroShotSize, int enemyShotSize) {
            this(difficultyName, enemyCount, enemySpeed, enemyShotSpeed, enemyMaxShots,
                    heroSpeed, heroShotSpeed, heroShotSize, enemyShotSize, 3);
        }

        public GameConfig(String difficultyName, int enemyCount, int enemySpeed,
                          int enemyShotSpeed, int enemyMaxShots, int heroSpeed, int heroShotSpeed,
                          int heroShotSize, int enemyShotSize, int heroMaxHp) {
            this.difficultyName = difficultyName;
            this.enemyCount = clamp(enemyCount, 1, 12);
            this.enemySpeed = clamp(enemySpeed, 1, 6);
            this.enemyShotSpeed = clamp(enemyShotSpeed, 3, 15);
            this.enemyMaxShots = clamp(enemyMaxShots, 1, 5);
            this.heroSpeed = clamp(heroSpeed, 2, 10);
            this.heroShotSpeed = clamp(heroShotSpeed, 4, 15);
            this.heroShotSize = Shot.normalizeSize(heroShotSize);
            this.enemyShotSize = Shot.normalizeSize(enemyShotSize);
            this.heroMaxHp = clamp(heroMaxHp, 1, 5);
        }

        public static GameConfig easy() {
            return new GameConfig("简单", 3, 1, 5, 1, 6, 8, Shot.SIZE_MEDIUM, Shot.SIZE_SMALL, 4);
        }

        public static GameConfig normal() {
            return new GameConfig("普通", 4, 2, 7, 1, 5, 7, Shot.SIZE_MEDIUM, Shot.SIZE_MEDIUM, 3);
        }

        public static GameConfig hard() {
            return new GameConfig("困难", 6, 3, 9, 2, 5, 7, Shot.SIZE_MEDIUM, Shot.SIZE_LARGE, 2);
        }

        public static GameConfig presetByName(String name) {
            if ("简单".equals(name)) {
                return easy();
            } else if ("困难".equals(name)) {
                return hard();
            }
            return normal();
        }

        public GameConfig withShotSizes(int newHeroShotSize, int newEnemyShotSize) {
            return new GameConfig(
                    this.difficultyName,
                    this.enemyCount,
                    this.enemySpeed,
                    this.enemyShotSpeed,
                    this.enemyMaxShots,
                    this.heroSpeed,
                    this.heroShotSpeed,
                    newHeroShotSize,
                    newEnemyShotSize,
                    this.heroMaxHp
            );
        }

        public String getDifficultyName() {
            return difficultyName;
        }

        public int getEnemyCount() {
            return enemyCount;
        }

        public int getEnemySpeed() {
            return enemySpeed;
        }

        public int getEnemyShotSpeed() {
            return enemyShotSpeed;
        }

        public int getEnemyMaxShots() {
            return enemyMaxShots;
        }

        public int getHeroSpeed() {
            return heroSpeed;
        }

        public int getHeroShotSpeed() {
            return heroShotSpeed;
        }

        public int getHeroShotSize() {
            return heroShotSize;
        }

        public int getEnemyShotSize() {
            return enemyShotSize;
        }

        public int getHeroMaxHp() {
            return heroMaxHp;
        }

        private static int clamp(int value, int min, int max) {
            return Math.max(min, Math.min(max, value));
        }
    }

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter SHORT_TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    // 总成绩（累计击毁敌方坦克数）与本局成绩
    private static int totalEnemyTankNum = 0;
    private static int roundEnemyTankNum = 0;

    // 当前局游玩秒数
    private static long currentRoundSeconds = 0;

    // 当前游戏难度与自定义参数
    private static GameConfig currentConfig = GameConfig.normal();

    public static final String DEFAULT_WALLPAPER_STYLE = "夜间雷达";
    public static final String DEFAULT_MAP_STYLE = "经典要塞";
    public static final boolean DEFAULT_SOUND_ENABLED = true;
    public static final int DEFAULT_SOUND_VOLUME = 80;

    // 战场背景壁纸配置
    private static String wallpaperStyle = DEFAULT_WALLPAPER_STYLE;
    private static String customWallpaperPath = "";

    // 战场地形障碍物配置
    private static String mapStyle = DEFAULT_MAP_STYLE;

    // 存档状态（用于“继续游戏”）
    private static boolean hasSavedGame = false;
    private static int savedRoundScore = 0;
    private static long savedRoundSeconds = 0;
    private static GameConfig savedConfig = GameConfig.normal();
    private static String savedMapStyle = DEFAULT_MAP_STYLE;
    private static int savedHeroX = 480;
    private static int savedHeroY = 580;
    private static int savedHeroDirect = 0;
    private static boolean savedHeroLive = true;
    private static int savedHeroHp = 3;
    private static final List<Node> savedEnemyNodes = new ArrayList<>();
    private static boolean hasSavedObstacles = false;
    private static final List<ObstacleNode> savedObstacleNodes = new ArrayList<>();
    private static final List<String> savedHitEnemyInfos = new ArrayList<>();

    // 指向MyPanel中的对象，用于退出时保存状态
    private static Vector<Enemy> enemies = null;
    private static Vector<Obstacle> obstacles = null;
    private static Hero hero = null;

    // 本局被击中敌方坦克坐标信息（时间 tankX tankY direct shotX shotY）
    private static final List<String> hitEnemyInfos = new ArrayList<>();

    // 历史每局成绩列表
    private static final List<String> roundHistory = new ArrayList<>();

    // 记录文件路径
    private static String recordFile = resolveDefaultRecordFile();

    private static String resolveDefaultRecordFile() {
        if (new File("src/com/wyz/tankgame5").isDirectory()) {
            return "src/myRecord.txt";
        }
        return new File(new File(System.getProperty("user.home"), ".tankgame5"), "myRecord.txt").getPath();
    }

    public static void setEnemies(Vector<Enemy> enemies) {
        Recorder.enemies = enemies;
    }

    public static void setObstacles(Vector<Obstacle> obstacles) {
        Recorder.obstacles = obstacles;
    }

    public static void setHero(Hero hero) {
        Recorder.hero = hero;
    }

    public static synchronized GameConfig getCurrentConfig() {
        return currentConfig;
    }

    public static synchronized void setCurrentConfig(GameConfig config) {
        if (config != null) {
            Recorder.currentConfig = config;
        }
    }

    public static synchronized String getWallpaperStyle() {
        return wallpaperStyle;
    }

    public static synchronized void setWallpaperStyle(String style) {
        if (style != null && !style.trim().isEmpty()) {
            Recorder.wallpaperStyle = style.trim();
        }
    }

    public static synchronized String getCustomWallpaperPath() {
        return customWallpaperPath;
    }

    public static synchronized void setCustomWallpaperPath(String path) {
        Recorder.customWallpaperPath = (path == null) ? "" : path.trim();
    }

    public static synchronized String getMapStyle() {
        return mapStyle;
    }

    public static synchronized void setMapStyle(String style) {
        if (style != null && !style.trim().isEmpty()) {
            Recorder.mapStyle = style.trim();
        }
    }

    public static synchronized void resetToDefaultSettings() {
        currentConfig = GameConfig.normal();
        wallpaperStyle = DEFAULT_WALLPAPER_STYLE;
        customWallpaperPath = "";
        mapStyle = DEFAULT_MAP_STYLE;
    }

    // 击毁一台敌方坦克：同时累加本局成绩与总成绩
    public static synchronized void addAllEnemyTankNum() {
        roundEnemyTankNum++;
        totalEnemyTankNum++;
    }

    public static synchronized int getAllEnemyTankNum() {
        return totalEnemyTankNum;
    }

    public static synchronized void setAllEnemyTankNum(int totalEnemyTankNum) {
        Recorder.totalEnemyTankNum = totalEnemyTankNum;
    }

    public static synchronized int getTotalEnemyTankNum() {
        return totalEnemyTankNum;
    }

    public static synchronized int getRoundEnemyTankNum() {
        return roundEnemyTankNum;
    }

    public static synchronized void setRoundEnemyTankNum(int roundEnemyTankNum) {
        Recorder.roundEnemyTankNum = roundEnemyTankNum;
    }

    public static synchronized long getCurrentRoundSeconds() {
        return currentRoundSeconds;
    }

    public static synchronized void setCurrentRoundSeconds(long currentRoundSeconds) {
        Recorder.currentRoundSeconds = currentRoundSeconds;
    }

    public static synchronized boolean hasSavedGame() {
        return hasSavedGame && !savedEnemyNodes.isEmpty() && savedHeroLive;
    }

    public static synchronized int getSavedHeroX() {
        return savedHeroX;
    }

    public static synchronized int getSavedHeroY() {
        return savedHeroY;
    }

    public static synchronized int getSavedHeroDirect() {
        return savedHeroDirect;
    }

    public static synchronized int getSavedHeroHp() {
        return savedHeroHp;
    }

    public static synchronized List<Node> getSavedEnemyNodes() {
        return new ArrayList<>(savedEnemyNodes);
    }

    public static synchronized boolean hasSavedObstacles() {
        return hasSavedObstacles;
    }

    public static synchronized List<ObstacleNode> getSavedObstacleNodes() {
        return new ArrayList<>(savedObstacleNodes);
    }

    public static synchronized List<String> getRoundHistory() {
        return new ArrayList<>(roundHistory);
    }

    // 记录一次敌方坦克被击中时的时间、坦克坐标、方向以及子弹命中点坐标
    public static synchronized void addHitEnemyInfo(Enemy enemy, Shot shot) {
        if (enemy != null && shot != null) {
            String time = LocalDateTime.now().format(SHORT_TIME_FMT);
            hitEnemyInfos.add(time + " " + enemy.getX() + " " + enemy.getY()
                    + " " + enemy.getDirect() + " " + shot.x + " " + shot.y);
        }
    }

    // 归档一局成绩到历史记录（如游戏结束、通关或重新开始时调用）
    public static synchronized void archiveCurrentRound(String resultTag) {
        String time = LocalDateTime.now().format(SHORT_TIME_FMT);
        String entry = time + " | " + currentConfig.getDifficultyName()
                + " | 成绩:" + roundEnemyTankNum
                + " | 用时:" + formatDuration(currentRoundSeconds)
                + (resultTag != null && !resultTag.isEmpty() ? " | " + resultTag : "");
        roundHistory.add(0, entry);
        // 最多保留最近30条历史每局记录
        while (roundHistory.size() > 30) {
            roundHistory.remove(roundHistory.size() - 1);
        }
        hasSavedGame = false;
        savedEnemyNodes.clear();
        savedMapStyle = mapStyle;
        hasSavedObstacles = false;
        savedObstacleNodes.clear();
        savedHitEnemyInfos.clear();
        savedRoundScore = 0;
        savedRoundSeconds = 0;
    }

    // 重置当前局状态（保留总成绩、历史每局成绩和当前难度配置）
    public static synchronized void resetCurrentRound() {
        roundEnemyTankNum = 0;
        currentRoundSeconds = 0;
        hitEnemyInfos.clear();
    }

    // 从文件读取总成绩、历史每局记录、难度与音效配置以及上次未完成存档
    public static synchronized void loadRecord() {
        File file = new File(recordFile);
        if (!file.exists()) {
            return;
        }

        totalEnemyTankNum = 0;
        hasSavedGame = false;
        savedRoundScore = 0;
        savedRoundSeconds = 0;
        savedConfig = GameConfig.normal();
        savedMapStyle = DEFAULT_MAP_STYLE;
        savedHeroX = 480;
        savedHeroY = 580;
        savedHeroDirect = 0;
        savedHeroLive = true;
        savedHeroHp = 3;
        savedEnemyNodes.clear();
        hasSavedObstacles = false;
        savedObstacleNodes.clear();
        savedHitEnemyInfos.clear();
        roundHistory.clear();

        String loadedDiffName = "普通";
        String loadedSavedDiffName = null;
        boolean hasSeparateSavedConfig = false;
        String section = "";
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if ("[ENEMIES]".equals(line) || "[OBSTACLES]".equals(line)
                        || "[HITS]".equals(line) || "[ROUNDS]".equals(line)) {
                    section = line;
                    continue;
                }
                if (section.isEmpty()) {
                    if (line.startsWith("TOTAL=")) {
                        totalEnemyTankNum = parseIntSafe(line.substring("TOTAL=".length()), 0);
                    } else if (line.startsWith("HAS_SAVE=")) {
                        hasSavedGame = Boolean.parseBoolean(line.substring("HAS_SAVE=".length()));
                    } else if (line.startsWith("ROUND_SCORE=")) {
                        savedRoundScore = parseIntSafe(line.substring("ROUND_SCORE=".length()), 0);
                    } else if (line.startsWith("ROUND_SECONDS=")) {
                        savedRoundSeconds = parseLongSafe(line.substring("ROUND_SECONDS=".length()), 0);
                    } else if (line.startsWith("SOUND_ENABLED=")) {
                        boolean enabled = Boolean.parseBoolean(line.substring("SOUND_ENABLED=".length()));
                        GameAudio.setEnabled(enabled, false);
                    } else if (line.startsWith("SOUND_VOLUME=")) {
                        int vol = parseIntSafe(line.substring("SOUND_VOLUME=".length()), 80);
                        GameAudio.setVolume(vol, false);
                    } else if (line.startsWith("WALLPAPER=")) {
                        String style = line.substring("WALLPAPER=".length()).trim();
                        if (!style.isEmpty()) {
                            wallpaperStyle = style;
                        }
                    } else if (line.startsWith("WALLPAPER_PATH=")) {
                        customWallpaperPath = line.substring("WALLPAPER_PATH=".length()).trim();
                    } else if (line.startsWith("MAP_STYLE=")) {
                        String ms = line.substring("MAP_STYLE=".length()).trim();
                        if (!ms.isEmpty()) {
                            mapStyle = ms;
                        }
                    } else if (line.startsWith("SAVED_MAP_STYLE=")) {
                        String sms = line.substring("SAVED_MAP_STYLE=".length()).trim();
                        if (!sms.isEmpty()) {
                            savedMapStyle = sms;
                        }
                    } else if (line.startsWith("HAS_SAVED_OBSTACLES=")) {
                        hasSavedObstacles = Boolean.parseBoolean(line.substring("HAS_SAVED_OBSTACLES=".length()));
                    } else if (line.startsWith("DIFFICULTY=")) {
                        loadedDiffName = line.substring("DIFFICULTY=".length()).trim();
                        if (loadedDiffName.isEmpty()) {
                            loadedDiffName = "普通";
                        }
                    } else if (line.startsWith("SAVED_DIFFICULTY=")) {
                        String sd = line.substring("SAVED_DIFFICULTY=".length()).trim();
                        if (!sd.isEmpty()) {
                            loadedSavedDiffName = sd;
                        }
                    } else if (line.startsWith("CONFIG=")) {
                        GameConfig parsed = parseConfigLine(loadedDiffName, line.substring("CONFIG=".length()));
                        if (parsed != null) {
                            currentConfig = parsed;
                            if (!hasSeparateSavedConfig) {
                                savedConfig = parsed;
                            }
                        }
                    } else if (line.startsWith("SAVED_CONFIG=")) {
                        String diff = (loadedSavedDiffName != null) ? loadedSavedDiffName : loadedDiffName;
                        GameConfig parsed = parseConfigLine(diff, line.substring("SAVED_CONFIG=".length()));
                        if (parsed != null) {
                            savedConfig = parsed;
                            hasSeparateSavedConfig = true;
                        }
                    } else if (line.startsWith("HERO=")) {
                        String[] parts = line.substring("HERO=".length()).split("\\s+");
                        if (parts.length >= 4) {
                            savedHeroX = parseIntSafe(parts[0], 480);
                            savedHeroY = parseIntSafe(parts[1], 580);
                            savedHeroDirect = parseIntSafe(parts[2], 0);
                            savedHeroLive = Boolean.parseBoolean(parts[3]);
                            savedHeroHp = (parts.length >= 5) ? Math.max(1, parseIntSafe(parts[4], 3)) : savedConfig.getHeroMaxHp();
                        }
                    } else if (line.matches("\\d+")) {
                        totalEnemyTankNum = parseIntSafe(line, 0);
                    }
                } else if ("[ENEMIES]".equals(section)) {
                    String[] parts = line.split("\\s+");
                    if (parts.length >= 3) {
                        savedEnemyNodes.add(new Node(
                                parseIntSafe(parts[0], 200),
                                parseIntSafe(parts[1], 0),
                                parseIntSafe(parts[2], 2)
                        ));
                    }
                } else if ("[OBSTACLES]".equals(section)) {
                    String[] parts = line.split("\\s+");
                    if (parts.length >= 4) {
                        savedObstacleNodes.add(new ObstacleNode(
                                parseIntSafe(parts[0], 0),
                                parseIntSafe(parts[1], 0),
                                parseIntSafe(parts[2], Obstacle.TYPE_BRICK),
                                parseIntSafe(parts[3], 2)
                        ));
                    }
                } else if ("[HITS]".equals(section)) {
                    savedHitEnemyInfos.add(line);
                } else if ("[ROUNDS]".equals(section)) {
                    roundHistory.add(line);
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    // 应用读取到的存档数据到当前局（继续游戏时调用）
    public static synchronized boolean applySavedGame() {
        loadRecord();
        if (!hasSavedGame()) {
            return false;
        }
        currentConfig = savedConfig;
        if (savedMapStyle != null && !savedMapStyle.isEmpty()) {
            mapStyle = savedMapStyle;
        }
        roundEnemyTankNum = savedRoundScore;
        currentRoundSeconds = savedRoundSeconds;
        hitEnemyInfos.clear();
        hitEnemyInfos.addAll(savedHitEnemyInfos);
        return true;
    }

    // 保存当前所有记录到文件
    public static void keepRecord() {
        List<String> aliveList = new ArrayList<>();
        Vector<Enemy> currentEnemies = enemies;
        if (currentEnemies != null) {
            synchronized (currentEnemies) {
                for (int i = 0; i < currentEnemies.size(); i++) {
                    Enemy enemy = currentEnemies.get(i);
                    if (enemy.isLive) {
                        aliveList.add(enemy.getX() + " " + enemy.getY() + " " + enemy.getDirect());
                    }
                }
            }
        }

        List<ObstacleNode> liveObstacleList = new ArrayList<>();
        Vector<Obstacle> currentObstacles = obstacles;
        if (currentObstacles != null) {
            synchronized (currentObstacles) {
                for (int i = 0; i < currentObstacles.size(); i++) {
                    Obstacle obs = currentObstacles.get(i);
                    if (obs != null && obs.isLive) {
                        liveObstacleList.add(new ObstacleNode(obs.getX(), obs.getY(), obs.getType(), obs.getHp()));
                    }
                }
            }
        }

        Hero currentHero = hero;
        int hX = 480;
        int hY = 580;
        int hDirect = 0;
        boolean hLive = false;
        int hHp = 3;
        if (currentHero != null) {
            hX = currentHero.getX();
            hY = currentHero.getY();
            hDirect = currentHero.getDirect();
            hLive = currentHero.isLive;
            hHp = currentHero.getHp();
        }

        int totalScore;
        int roundScore;
        long roundSec;
        GameConfig cfg;
        GameConfig sCfg;
        String wallpaper;
        String wallpaperPath;
        String map;
        String sMap;
        boolean canContinue;
        List<String> hitList;
        List<String> historyList;
        synchronized (Recorder.class) {
            totalScore = totalEnemyTankNum;
            roundScore = roundEnemyTankNum;
            roundSec = currentRoundSeconds;
            cfg = currentConfig;
            wallpaper = wallpaperStyle;
            wallpaperPath = customWallpaperPath;
            map = mapStyle;
            canContinue = hLive && !aliveList.isEmpty();
            hitList = new ArrayList<>(hitEnemyInfos);
            historyList = new ArrayList<>(roundHistory);
            hasSavedGame = canContinue;
            if (canContinue) {
                savedRoundScore = roundScore;
                savedRoundSeconds = roundSec;
                savedConfig = cfg;
                savedMapStyle = map;
                savedHeroX = hX;
                savedHeroY = hY;
                savedHeroDirect = hDirect;
                savedHeroLive = true;
                savedHeroHp = hHp;
                savedEnemyNodes.clear();
                for (String alive : aliveList) {
                    String[] p = alive.split("\\s+");
                    savedEnemyNodes.add(new Node(
                            Integer.parseInt(p[0]),
                            Integer.parseInt(p[1]),
                            Integer.parseInt(p[2])
                    ));
                }
                hasSavedObstacles = true;
                savedObstacleNodes.clear();
                savedObstacleNodes.addAll(liveObstacleList);
                savedHitEnemyInfos.clear();
                savedHitEnemyInfos.addAll(hitList);
            } else {
                hasSavedObstacles = false;
                savedObstacleNodes.clear();
                savedEnemyNodes.clear();
                savedHitEnemyInfos.clear();
            }
            sCfg = savedConfig;
            sMap = savedMapStyle;
        }

        List<Node> enemyNodes = new ArrayList<>();
        if (canContinue) {
            for (String alive : aliveList) {
                String[] p = alive.split("\\s+");
                enemyNodes.add(new Node(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])));
            }
        }
        writeRecordFile(totalScore, canContinue, roundScore, roundSec,
                wallpaper, wallpaperPath, map, sMap, cfg, sCfg,
                hX, hY, hDirect, hLive, hHp,
                enemyNodes, liveObstacleList, hitList, historyList);
    }

    // 仅保存用户偏好设置（未开局退出或点击默认设置时调用，保留已有对局存档与历史成绩）
    public static void savePreferencesOnly() {
        int totalScore;
        boolean canContinue;
        int roundScore;
        long roundSec;
        String wallpaper;
        String wallpaperPath;
        String map;
        String sMap;
        GameConfig cfg;
        GameConfig sCfg;
        int hX;
        int hY;
        int hDirect;
        boolean hLive;
        int hHp;
        List<Node> enemyNodes;
        List<ObstacleNode> obstacleNodes;
        List<String> hitList;
        List<String> historyList;
        synchronized (Recorder.class) {
            totalScore = totalEnemyTankNum;
            canContinue = hasSavedGame();
            roundScore = savedRoundScore;
            roundSec = savedRoundSeconds;
            wallpaper = wallpaperStyle;
            wallpaperPath = customWallpaperPath;
            map = mapStyle;
            sMap = savedMapStyle;
            cfg = currentConfig;
            sCfg = savedConfig;
            hX = savedHeroX;
            hY = savedHeroY;
            hDirect = savedHeroDirect;
            hLive = savedHeroLive;
            hHp = savedHeroHp;
            enemyNodes = new ArrayList<>(savedEnemyNodes);
            obstacleNodes = new ArrayList<>(savedObstacleNodes);
            hitList = new ArrayList<>(savedHitEnemyInfos);
            historyList = new ArrayList<>(roundHistory);
        }
        writeRecordFile(totalScore, canContinue, roundScore, roundSec,
                wallpaper, wallpaperPath, map, sMap, cfg, sCfg,
                hX, hY, hDirect, hLive, hHp,
                enemyNodes, obstacleNodes, hitList, historyList);
    }

    private static synchronized void writeRecordFile(
            int totalScore, boolean canContinue, int roundScore, long roundSec,
            String wallpaper, String wallpaperPath, String map, String sMap,
            GameConfig cfg, GameConfig sCfg,
            int hX, int hY, int hDirect, boolean hLive, int hHp,
            List<Node> enemyNodes, List<ObstacleNode> obstacleNodes,
            List<String> hitList, List<String> historyList) {
        File file = new File(recordFile);
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        try (BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
            bw.write("# 保存时间: " + LocalDateTime.now().format(TIME_FMT));
            bw.newLine();
            bw.write("TOTAL=" + totalScore);
            bw.newLine();
            bw.write("HAS_SAVE=" + canContinue);
            bw.newLine();
            bw.write("ROUND_SCORE=" + (canContinue ? roundScore : 0));
            bw.newLine();
            bw.write("ROUND_SECONDS=" + (canContinue ? roundSec : 0));
            bw.newLine();
            bw.write("SOUND_ENABLED=" + GameAudio.isEnabled());
            bw.newLine();
            bw.write("SOUND_VOLUME=" + GameAudio.getVolume());
            bw.newLine();
            bw.write("WALLPAPER=" + wallpaper);
            bw.newLine();
            bw.write("WALLPAPER_PATH=" + wallpaperPath);
            bw.newLine();
            bw.write("MAP_STYLE=" + map);
            bw.newLine();
            bw.write("SAVED_MAP_STYLE=" + (sMap != null && !sMap.isEmpty() ? sMap : map));
            bw.newLine();
            bw.write("HAS_SAVED_OBSTACLES=" + canContinue);
            bw.newLine();
            bw.write("DIFFICULTY=" + cfg.getDifficultyName());
            bw.newLine();
            bw.write("CONFIG=" + formatConfigLine(cfg));
            bw.newLine();
            bw.write("SAVED_DIFFICULTY=" + sCfg.getDifficultyName());
            bw.newLine();
            bw.write("SAVED_CONFIG=" + formatConfigLine(sCfg));
            bw.newLine();
            bw.write("HERO=" + hX + " " + hY + " " + hDirect + " " + hLive + " " + hHp);
            bw.newLine();
            bw.write("[ENEMIES]");
            bw.newLine();
            if (canContinue) {
                for (Node node : enemyNodes) {
                    bw.write(node.getX() + " " + node.getY() + " " + node.getDirect());
                    bw.newLine();
                }
            }
            bw.write("[OBSTACLES]");
            bw.newLine();
            if (canContinue) {
                for (ObstacleNode obs : obstacleNodes) {
                    bw.write(obs.getX() + " " + obs.getY() + " " + obs.getType() + " " + obs.getHp());
                    bw.newLine();
                }
            }
            bw.write("[HITS]");
            bw.newLine();
            for (String hit : hitList) {
                bw.write(hit);
                bw.newLine();
            }
            bw.write("[ROUNDS]");
            bw.newLine();
            for (String r : historyList) {
                bw.write(r);
                bw.newLine();
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static String formatConfigLine(GameConfig cfg) {
        return cfg.getEnemyCount() + " " + cfg.getEnemySpeed() + " "
                + cfg.getEnemyShotSpeed() + " " + cfg.getEnemyMaxShots() + " "
                + cfg.getHeroSpeed() + " " + cfg.getHeroShotSpeed() + " "
                + cfg.getHeroShotSize() + " " + cfg.getEnemyShotSize() + " "
                + cfg.getHeroMaxHp();
    }

    private static GameConfig parseConfigLine(String diffName, String text) {
        String[] p = text.split("\\s+");
        if (p.length < 6) {
            return null;
        }
        int heroSize = (p.length >= 7) ? parseIntSafe(p[6], Shot.SIZE_MEDIUM) : Shot.SIZE_MEDIUM;
        int enemySize = (p.length >= 8) ? parseIntSafe(p[7], Shot.SIZE_MEDIUM) : Shot.SIZE_MEDIUM;
        int heroMaxHp = (p.length >= 9) ? parseIntSafe(p[8], 3) : 3;
        return new GameConfig(
                diffName,
                parseIntSafe(p[0], 4),
                parseIntSafe(p[1], 2),
                parseIntSafe(p[2], 7),
                parseIntSafe(p[3], 1),
                parseIntSafe(p[4], 5),
                parseIntSafe(p[5], 7),
                heroSize,
                enemySize,
                heroMaxHp
        );
    }

    // 清除所有成绩与历史存档（保留当前所选难度与音效配置）
    public static synchronized void clearRecord() {
        totalEnemyTankNum = 0;
        roundEnemyTankNum = 0;
        currentRoundSeconds = 0;
        hasSavedGame = false;
        savedRoundScore = 0;
        savedRoundSeconds = 0;
        hasSavedObstacles = false;
        savedObstacleNodes.clear();
        savedEnemyNodes.clear();
        savedHitEnemyInfos.clear();
        hitEnemyInfos.clear();
        roundHistory.clear();

        File file = new File(recordFile);
        if (file.exists()) {
            file.delete();
        }
    }

    public static String formatDuration(long totalSeconds) {
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return String.format("%02d:%02d", minutes, seconds);
    }

    private static int parseIntSafe(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long parseLongSafe(String s, long fallback) {
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
