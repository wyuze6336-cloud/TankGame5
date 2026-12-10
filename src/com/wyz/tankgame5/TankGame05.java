package com.wyz.tankgame5;

import javax.swing.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

public class TankGame05 extends JFrame {

    //定义MyPanel
    MyPanel myPanel = null;

    public static void main(String[] args) {
        new TankGame05();
    }

    public TankGame05() {
        // 先读取历史战绩与存档状态，启动后进入待开始界面
        Recorder.loadRecord();

        myPanel = new MyPanel();
        new Thread(myPanel).start();
        this.add(myPanel);
        this.setSize(1320, 780);
        this.addKeyListener(myPanel);
        this.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        // 仅在已开局时于窗口关闭保存当前对局状态，并在退出前释放音频资源
        this.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (myPanel.isRoundStarted()) {
                    Recorder.keepRecord();
                } else {
                    Recorder.savePreferencesOnly();
                }
                GameAudio.close();
            }
        });
        this.setTitle("坦克大战 5.0");
        this.setVisible(true);
        this.requestFocusInWindow();
    }
}
