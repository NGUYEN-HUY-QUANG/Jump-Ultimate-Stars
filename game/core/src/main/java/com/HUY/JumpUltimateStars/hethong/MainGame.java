package com.HUY.JumpUltimateStars.hethong;

import com.HUY.JumpUltimateStars.screen.AuthScreen;
import com.badlogic.gdx.Game;

public class MainGame extends Game {

    // Tên tài khoản đang đăng nhập, null = chưa đăng nhập
    private String loggedInUser;
    private int maxScore;
    private int maxTower;   // số ải đã vượt

    public MainGame() {
    }

    @Override
    public void create() {
        // Vào game phải đăng nhập trước, xong mới tới menu chính
        setScreen(new AuthScreen(this, AuthScreen.Mode.LOGIN));
    }

    public String getLoggedInUser() {
        return loggedInUser;
    }

    public void setLoggedInUser(String username) {
        this.loggedInUser = username;
    }

    public int getMaxScore() {
        return maxScore;
    }

    public void setMaxScore(int maxScore) {
        this.maxScore = maxScore;
    }

    public int getMaxTower() {
        return maxTower;
    }

    public void setMaxTower(int maxTower) {
        this.maxTower = maxTower;
    }

    @Override
    public void dispose() {
    }
}
