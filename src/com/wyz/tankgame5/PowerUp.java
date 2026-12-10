package com.wyz.tankgame5;

import java.awt.*;

public class PowerUp {
    public static final int TYPE_SHIELD = 0; // 护盾：6秒免疫伤害
    public static final int TYPE_SPEED = 1;  // 加速：8秒移动速度提升
    public static final int TYPE_RAPID = 2;  // 连发：8秒射速冷却减半、上限提升
    public static final int TYPE_REPAIR = 3; // 维修：恢复1点生命（满血时附带3秒短护盾）

    public static final int SIZE = 32;
    private static final long LIFETIME_MS = 12000L;

    private final int x;
    private final int y;
    private final int type;
    private final long spawnMillis;
    volatile boolean isLive = true;

    public PowerUp(int x, int y, int type) {
        this.x = Math.max(4, Math.min(1000 - SIZE - 4, x));
        this.y = Math.max(4, Math.min(750 - SIZE - 4, y));
        this.type = type;
        this.spawnMillis = System.currentTimeMillis();
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getSize() {
        return SIZE;
    }

    public int getType() {
        return type;
    }

    public boolean isExpired(long now) {
        return now - spawnMillis >= LIFETIME_MS;
    }

    public String getLabel() {
        switch (type) {
            case TYPE_SHIELD:
                return "护盾";
            case TYPE_SPEED:
                return "加速";
            case TYPE_RAPID:
                return "连发";
            case TYPE_REPAIR:
                return "维修";
            default:
                return "道具";
        }
    }

    public void draw(Graphics g, long now) {
        if (!isLive) {
            return;
        }
        long elapsed = now - spawnMillis;
        if (elapsed >= LIFETIME_MS) {
            isLive = false;
            return;
        }
        // 最后3秒闪烁提示即将消失
        if (elapsed > LIFETIME_MS - 3000L && ((elapsed / 180L) % 2 == 1)) {
            return;
        }

        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color baseColor;
            Color rimColor;
            String symbol;
            switch (type) {
                case TYPE_SHIELD:
                    baseColor = new Color(36, 130, 210);
                    rimColor = new Color(130, 225, 255);
                    symbol = "盾";
                    break;
                case TYPE_SPEED:
                    baseColor = new Color(36, 165, 92);
                    rimColor = new Color(150, 255, 185);
                    symbol = "速";
                    break;
                case TYPE_RAPID:
                    baseColor = new Color(215, 120, 24);
                    rimColor = new Color(255, 220, 120);
                    symbol = "火";
                    break;
                default:
                    baseColor = new Color(200, 48, 72);
                    rimColor = new Color(255, 168, 182);
                    symbol = "+";
                    break;
            }

            // 外圈呼吸光晕
            double pulse = 0.5 + 0.5 * Math.sin(elapsed / 160.0);
            int glowAlpha = (int) (75 + 75 * pulse);
            g2.setColor(new Color(rimColor.getRed(), rimColor.getGreen(), rimColor.getBlue(), glowAlpha));
            g2.fillOval(x - 3, y - 3, SIZE + 6, SIZE + 6);

            // 主体徽章
            g2.setPaint(new GradientPaint(x, y, baseColor.brighter(), x + SIZE, y + SIZE, baseColor.darker()));
            g2.fillRoundRect(x, y, SIZE, SIZE, 10, 10);
            g2.setColor(rimColor);
            g2.setStroke(new BasicStroke(2.0f));
            g2.drawRoundRect(x, y, SIZE, SIZE, 10, 10);

            g2.setColor(Color.WHITE);
            g2.setFont(new Font("宋体", Font.BOLD, type == TYPE_REPAIR ? 22 : 16));
            FontMetrics fm = g2.getFontMetrics();
            int tx = x + (SIZE - fm.stringWidth(symbol)) / 2;
            int ty = y + (SIZE - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(symbol, tx, ty);
        } finally {
            g2.dispose();
        }
    }
}
