package com.wyz.tankgame5;

public class Shot implements Runnable {
    public static final int SIZE_SMALL = 6;
    public static final int SIZE_MEDIUM = 10;
    public static final int SIZE_LARGE = 16;

    volatile int x;//子弹x（中心点）
    volatile int y;//子弹y（中心点）
    volatile int prevX;//上一步x（用于防穿透碰撞检测）
    volatile int prevY;//上一步y
    int direct = 0;//方向
    int speed = 7;//速度
    int size = SIZE_SMALL;//子弹直径（6=小, 10=中, 16=大）
    volatile boolean isLive = true;//子弹是否存活

    public Shot(int x, int y, int direct) {
        this(x, y, direct, 7, SIZE_SMALL);
    }

    public Shot(int x, int y, int direct, int speed) {
        this(x, y, direct, speed, SIZE_SMALL);
    }

    public Shot(int x, int y, int direct, int speed, int size) {
        this.x = x;
        this.y = y;
        this.prevX = x;
        this.prevY = y;
        this.direct = direct;
        this.speed = speed;
        this.size = normalizeSize(size);
    }

    public static int normalizeSize(int size) {
        if (size >= SIZE_LARGE) {
            return SIZE_LARGE;
        } else if (size >= SIZE_MEDIUM) {
            return SIZE_MEDIUM;
        }
        return SIZE_SMALL;
    }

    public static String sizeLabel(int size) {
        int normalized = normalizeSize(size);
        if (normalized == SIZE_LARGE) {
            return "大";
        } else if (normalized == SIZE_MEDIUM) {
            return "中";
        }
        return "小";
    }

    @Override
    public void run() {
        while (isLive) {
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            if (MyPanel.isGameFrozen()) {
                continue;
            }

            prevX = x;
            prevY = y;

            switch (direct) {
                case 0://上
                    y -= speed;
                    break;
                case 1://右
                    x += speed;
                    break;
                case 2://下
                    y += speed;
                    break;
                case 3://左
                    x -= speed;
                    break;
            }
            //边界销毁
            if (!(x >= 0 && x <= 1000 && y >= 0 && y <= 750)) {
                isLive = false;
                break;
            }
        }
    }
}
