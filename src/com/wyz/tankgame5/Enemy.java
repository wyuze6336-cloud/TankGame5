package com.wyz.tankgame5;

import java.util.Vector;

public class Enemy extends Tank implements Runnable {

    Vector<Shot> shots = new Vector<>();
    //增加成员，Enemy可以得到敌人坦克的Vector
    Vector<Enemy> enemies = new Vector<>();
    Vector<Obstacle> obstacles = new Vector<>();
    private volatile Hero hero = null;
    private int shotSpeed = 7;
    private int maxShots = 1;
    private int shotSize = Shot.SIZE_MEDIUM;

    public Enemy(int x, int y) {
        super(x, y);
    }

    public void setEnemies(Vector<Enemy> enemies) {
        this.enemies = enemies;
    }

    public void setObstacles(Vector<Obstacle> obstacles) {
        this.obstacles = obstacles;
    }

    public void setHero(Hero hero) {
        this.hero = hero;
    }

    public int getShotSpeed() {
        return shotSpeed;
    }

    public void setShotSpeed(int shotSpeed) {
        this.shotSpeed = shotSpeed;
    }

    public int getMaxShots() {
        return maxShots;
    }

    public void setMaxShots(int maxShots) {
        this.maxShots = maxShots;
    }

    public int getShotSize() {
        return shotSize;
    }

    public void setShotSize(int shotSize) {
        this.shotSize = Shot.normalizeSize(shotSize);
    }

    //编写方法，判断下一步移动是否会与其他敌人坦克重叠碰撞
    public boolean isTouchEnemyTank() {
        int nextX = getX();
        int nextY = getY();
        int width;
        int height;

        switch (this.getDirect()) {
            case 0://上
                nextY -= getSpeed();
                width = 40;
                height = 60;
                break;
            case 1://右
                nextX += getSpeed();
                width = 60;
                height = 40;
                break;
            case 2://下
                nextY += getSpeed();
                width = 40;
                height = 60;
                break;
            case 3://左
                nextX -= getSpeed();
                width = 60;
                height = 40;
                break;
            default:
                return false;
        }
        return isOverlapWithOtherTanks(nextX, nextY, width, height);
    }

    private boolean isOverlapWithOtherTanks(int x, int y, int width, int height) {
        synchronized (enemies) {
            for (int i = 0; i < enemies.size(); i++) {
                Enemy enemy = enemies.get(i);
                if (enemy != this && enemy.isLive) {
                    if (Tank.rectsOverlap(x, y, width, height,
                            enemy.getX(), enemy.getY(), enemy.getWidth(), enemy.getHeight())) {
                        return true;
                    }
                }
            }
        }
        Vector<Obstacle> currentObstacles = this.obstacles;
        if (currentObstacles != null) {
            synchronized (currentObstacles) {
                for (int i = 0; i < currentObstacles.size(); i++) {
                    Obstacle obs = currentObstacles.get(i);
                    if (obs != null && obs.blocksTank()
                            && Tank.rectsOverlap(x, y, width, height,
                            obs.getX(), obs.getY(), obs.getWidth(), obs.getHeight())) {
                        return true;
                    }
                }
            }
        }
        Hero currentHero = this.hero;
        if (currentHero != null && currentHero.isLive) {
            if (Tank.rectsOverlap(x, y, width, height,
                    currentHero.getX(), currentHero.getY(), currentHero.getWidth(), currentHero.getHeight())) {
                return true;
            }
        }
        return false;
    }

    private void changeDirectSafely() {
        int[] dirs = {0, 1, 2, 3};
        for (int i = dirs.length - 1; i > 0; i--) {
            int j = (int) (Math.random() * (i + 1));
            int tmp = dirs[i];
            dirs[i] = dirs[j];
            dirs[j] = tmp;
        }
        synchronized (enemies) {
            for (int dir : dirs) {
                int width = (dir == 0 || dir == 2) ? 40 : 60;
                int height = (dir == 0 || dir == 2) ? 60 : 40;
                int maxBottom = MyPanel.getBattleBottom();
                if (getX() >= 0 && getY() >= 0
                        && getX() + width <= 1000 && getY() + height <= maxBottom
                        && !isOverlapWithOtherTanks(getX(), getY(), width, height)) {
                    setDirect(dir);
                    return;
                }
            }
        }
    }

    @Override
    public void run() {
        while (isLive) {
            if (MyPanel.isGameFrozen()) {
                sleep50ms();
                continue;
            }

            // 持续发射子弹（按难度配置限制同时在飞子弹数及子弹大小）
            Shot s = null;
            synchronized (shots) {
                if (shots.size() < maxShots) {
                    switch (getDirect()) {
                        case 0://上
                            s = new Shot(getX() + 20, getY(), 0, shotSpeed, shotSize);
                            break;
                        case 1://右
                            s = new Shot(getX() + 60, getY() + 20, 1, shotSpeed, shotSize);
                            break;
                        case 2://下
                            s = new Shot(getX() + 20, getY() + 60, 2, shotSpeed, shotSize);
                            break;
                        case 3://左
                            s = new Shot(getX(), getY() + 20, 3, shotSpeed, shotSize);
                            break;
                    }
                    if (s != null) {
                        shots.add(s);
                    }
                }
            }
            if (s != null) {
                new Thread(s).start();
                GameAudio.playShootSound(false);
            }

            // 根据坦克的方向持续移动30步（每步50ms，共约1.5秒），并做边界与碰撞限制
            int blockedTicks = 0;
            switch (getDirect()) {
                case 0://上
                    for (int i = 0; i < 30 && isLive; i++) {
                        if (MyPanel.isGameFrozen()) {
                            sleep50ms();
                            i--;
                            continue;
                        }
                        boolean moved = false;
                        synchronized (enemies) {
                            if (getY() - getSpeed() >= 0 && !isTouchEnemyTank()) {
                                moveUp();
                                moved = true;
                            }
                        }
                        blockedTicks = moved ? 0 : blockedTicks + 1;
                        if (blockedTicks >= 3) {
                            break;
                        }
                        sleep50ms();
                    }
                    break;
                case 1://右
                    for (int i = 0; i < 30 && isLive; i++) {
                        if (MyPanel.isGameFrozen()) {
                            sleep50ms();
                            i--;
                            continue;
                        }
                        boolean moved = false;
                        synchronized (enemies) {
                            if (getX() + 60 + getSpeed() <= 1000 && !isTouchEnemyTank()) {
                                moveRight();
                                moved = true;
                            }
                        }
                        blockedTicks = moved ? 0 : blockedTicks + 1;
                        if (blockedTicks >= 3) {
                            break;
                        }
                        sleep50ms();
                    }
                    break;
                case 2://下
                    for (int i = 0; i < 30 && isLive; i++) {
                        if (MyPanel.isGameFrozen()) {
                            sleep50ms();
                            i--;
                            continue;
                        }
                        boolean moved = false;
                        int maxBottom = MyPanel.getBattleBottom();
                        synchronized (enemies) {
                            if (getY() + 60 + getSpeed() <= maxBottom && !isTouchEnemyTank()) {
                                moveDown();
                                moved = true;
                            }
                        }
                        blockedTicks = moved ? 0 : blockedTicks + 1;
                        if (blockedTicks >= 3) {
                            break;
                        }
                        sleep50ms();
                    }
                    break;
                case 3://左
                    for (int i = 0; i < 30 && isLive; i++) {
                        if (MyPanel.isGameFrozen()) {
                            sleep50ms();
                            i--;
                            continue;
                        }
                        boolean moved = false;
                        synchronized (enemies) {
                            if (getX() - getSpeed() >= 0 && !isTouchEnemyTank()) {
                                moveLeft();
                                moved = true;
                            }
                        }
                        blockedTicks = moved ? 0 : blockedTicks + 1;
                        if (blockedTicks >= 3) {
                            break;
                        }
                        sleep50ms();
                    }
                    break;
            }

            if (!isLive) {
                break;
            }

            if (MyPanel.isGameFrozen()) {
                continue;
            }

            // 走完一段后随机改变坦克方向（避免转向后直接穿模或越界）
            changeDirectSafely();
        }
    }

    private void sleep50ms() {
        try {
            Thread.sleep(50);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }
}
