package com.wyz.tankgame5;

import java.util.Vector;

public class Hero extends Tank {
    //可以发射多颗子弹
    Vector<Shot> shots = new Vector<>();
    private int shotSpeed = 7;
    private int shotSize = Shot.SIZE_MEDIUM;
    private int maxHp = 3;
    private volatile int hp = 3;
    private volatile long invincibleUntilMillis = 0;
    private volatile long shieldUntilMillis = 0;
    private volatile long speedBoostUntilMillis = 0;
    private volatile long rapidFireUntilMillis = 0;

    public Hero(int x, int y) {
        super(x, y);
    }

    public int getShotSpeed() {
        return shotSpeed;
    }

    public void setShotSpeed(int shotSpeed) {
        this.shotSpeed = shotSpeed;
    }

    public int getShotSize() {
        return shotSize;
    }

    public void setShotSize(int shotSize) {
        this.shotSize = Shot.normalizeSize(shotSize);
    }

    public int getMaxHp() {
        return maxHp;
    }

    public void setMaxHp(int maxHp) {
        this.maxHp = Math.max(1, Math.min(5, maxHp));
        if (this.hp > this.maxHp) {
            this.hp = this.maxHp;
        }
    }

    public int getHp() {
        return hp;
    }

    public void setHp(int hp) {
        this.hp = Math.max(0, Math.min(this.maxHp, hp));
        if (this.hp == 0) {
            this.isLive = false;
        }
    }

    public void heal(int amount) {
        if (!isLive || amount <= 0) {
            return;
        }
        this.hp = Math.min(this.maxHp, this.hp + amount);
    }

    public boolean isProtected(long now) {
        return now < shieldUntilMillis || now < invincibleUntilMillis;
    }

    public boolean hasShield(long now) {
        return now < shieldUntilMillis;
    }

    public boolean isHitInvincible(long now) {
        return now < invincibleUntilMillis;
    }

    public boolean hasSpeedBoost(long now) {
        return now < speedBoostUntilMillis;
    }

    public boolean hasRapidFire(long now) {
        return now < rapidFireUntilMillis;
    }

    public int getEffectiveSpeed(long now) {
        return hasSpeedBoost(now) ? Math.min(12, getSpeed() + 3) : getSpeed();
    }

    public void activateShield(long durationMs) {
        long target = System.currentTimeMillis() + durationMs;
        shieldUntilMillis = Math.max(shieldUntilMillis, target);
    }

    public void activateSpeedBoost(long durationMs) {
        long target = System.currentTimeMillis() + durationMs;
        speedBoostUntilMillis = Math.max(speedBoostUntilMillis, target);
    }

    public void activateRapidFire(long durationMs) {
        long target = System.currentTimeMillis() + durationMs;
        rapidFireUntilMillis = Math.max(rapidFireUntilMillis, target);
    }

    public void triggerHitInvincible(long durationMs) {
        long target = System.currentTimeMillis() + durationMs;
        invincibleUntilMillis = Math.max(invincibleUntilMillis, target);
    }

    public void shotEnemyTank() {
        Shot shot = null;
        int maxAllowed = hasRapidFire(System.currentTimeMillis()) ? 8 : 5;
        synchronized (shots) {
            if (shots.size() >= maxAllowed) {
                return;
            }
            switch (getDirect()) {
                case 0://上
                    shot = new Shot(getX() + 20, getY(), 0, shotSpeed, shotSize);
                    break;
                case 1://右
                    shot = new Shot(getX() + 60, getY() + 20, 1, shotSpeed, shotSize);
                    break;
                case 2://下
                    shot = new Shot(getX() + 20, getY() + 60, 2, shotSpeed, shotSize);
                    break;
                case 3://左
                    shot = new Shot(getX(), getY() + 20, 3, shotSpeed, shotSize);
                    break;
            }
            if (shot != null) {
                //把新创建的shot放入到shots
                shots.add(shot);
            }
        }

        if (shot != null) {
            //启动Shot线程
            new Thread(shot).start();
            GameAudio.playShootSound(true);
        }
    }
}
