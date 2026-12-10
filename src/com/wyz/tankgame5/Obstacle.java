package com.wyz.tankgame5;

import java.awt.*;

public class Obstacle {
    public static final int TYPE_BRICK = 0; // 砖墙：可破坏，阻挡坦克与子弹
    public static final int TYPE_STEEL = 1; // 钢墙：不可破坏，阻挡坦克与子弹
    public static final int TYPE_WATER = 2; // 河流：不可破坏，阻挡坦克，子弹可飞越

    public static final int TILE_SIZE = 40;

    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final int type;
    private int hp;
    volatile boolean isLive = true;

    public Obstacle(int x, int y, int type) {
        this(x, y, TILE_SIZE, TILE_SIZE, type, defaultHp(type));
    }

    public Obstacle(int x, int y, int type, int hp) {
        this(x, y, TILE_SIZE, TILE_SIZE, type, hp);
    }

    public Obstacle(int x, int y, int width, int height, int type, int hp) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.type = type;
        this.hp = (type == TYPE_BRICK) ? Math.max(1, hp) : defaultHp(type);
    }

    private static int defaultHp(int type) {
        return (type == TYPE_BRICK) ? 2 : Integer.MAX_VALUE;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getType() {
        return type;
    }

    public int getHp() {
        return hp;
    }

    public boolean blocksTank() {
        return isLive;
    }

    public boolean blocksShot() {
        return isLive && (type == TYPE_BRICK || type == TYPE_STEEL);
    }

    /**
     * 处理子弹命中障碍物，返回是否摧毁了该障碍物
     */
    public synchronized boolean hitByShot(int shotSize) {
        if (!isLive || type != TYPE_BRICK) {
            return false;
        }
        int damage = (Shot.normalizeSize(shotSize) >= Shot.SIZE_LARGE) ? 2 : 1;
        hp -= damage;
        if (hp <= 0) {
            hp = 0;
            isLive = false;
            return true;
        }
        return false;
    }

    public void draw(Graphics g) {
        if (!isLive) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (type == TYPE_BRICK) {
                drawBrick(g2);
            } else if (type == TYPE_STEEL) {
                drawSteel(g2);
            } else if (type == TYPE_WATER) {
                drawWater(g2);
            }
        } finally {
            g2.dispose();
        }
    }

    private void drawBrick(Graphics2D g2) {
        // 灰浆底色
        g2.setColor(new Color(82, 54, 42));
        g2.fillRect(x, y, width, height);

        int rows = 4;
        int rowH = height / rows;
        for (int r = 0; r < rows; r++) {
            int by = y + r * rowH;
            int offset = (r % 2 == 0) ? 0 : width / 4;
            int brickW = width / 2;
            for (int bx = -offset; bx < width; bx += brickW) {
                int drawX = Math.max(x + 1, x + bx + 1);
                int drawRight = Math.min(x + width - 1, x + bx + brickW - 1);
                int drawW = drawRight - drawX;
                if (drawW <= 2) {
                    continue;
                }
                g2.setColor((r + (bx / brickW)) % 2 == 0
                        ? new Color(176, 76, 48)
                        : new Color(156, 64, 40));
                g2.fillRect(drawX, by + 1, drawW, rowH - 2);
                g2.setColor(new Color(214, 114, 78, 120));
                g2.drawLine(drawX, by + 1, drawRight - 1, by + 1);
            }
        }

        // 受损裂纹提示（hp == 1）
        if (hp <= 1) {
            g2.setColor(new Color(32, 18, 14, 210));
            g2.setStroke(new BasicStroke(1.6f));
            g2.drawLine(x + 8, y + 6, x + 20, y + 18);
            g2.drawLine(x + 20, y + 18, x + 15, y + 32);
            g2.drawLine(x + 20, y + 18, x + 31, y + 24);
        }

        g2.setColor(new Color(62, 34, 24));
        g2.setStroke(new BasicStroke(1.0f));
        g2.drawRect(x, y, width - 1, height - 1);
    }

    private void drawSteel(Graphics2D g2) {
        g2.setPaint(new GradientPaint(x, y, new Color(168, 180, 194), x + width, y + height, new Color(92, 104, 118)));
        g2.fillRoundRect(x, y, width, height, 4, 4);

        // 内嵌装甲凸块
        g2.setPaint(new GradientPaint(x + 5, y + 5, new Color(202, 214, 226), x + width - 5, y + height - 5, new Color(118, 130, 145)));
        g2.fillRect(x + 6, y + 6, width - 12, height - 12);

        g2.setColor(new Color(54, 64, 76));
        g2.drawRoundRect(x, y, width - 1, height - 1, 4, 4);
        g2.drawRect(x + 6, y + 6, width - 13, height - 13);

        // 四角铆钉
        g2.setColor(new Color(235, 242, 248));
        g2.fillOval(x + 2, y + 2, 3, 3);
        g2.fillOval(x + width - 5, y + 2, 3, 3);
        g2.fillOval(x + 2, y + height - 5, 3, 3);
        g2.fillOval(x + width - 5, y + height - 5, 3, 3);
    }

    private void drawWater(Graphics2D g2) {
        g2.setPaint(new GradientPaint(x, y, new Color(24, 92, 152), x, y + height, new Color(14, 62, 116)));
        g2.fillRect(x, y, width, height);

        // 水波纹高光
        g2.setColor(new Color(125, 205, 250, 130));
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawArc(x + 4, y + 8, 14, 7, 10, 160);
        g2.drawArc(x + 19, y + 16, 15, 7, 190, 160);
        g2.drawArc(x + 7, y + 26, 16, 7, 10, 160);

        g2.setColor(new Color(12, 46, 86, 160));
        g2.setStroke(new BasicStroke(1.0f));
        g2.drawRect(x, y, width - 1, height - 1);
    }
}
