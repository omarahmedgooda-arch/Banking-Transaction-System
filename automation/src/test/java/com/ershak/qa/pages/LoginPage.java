package com.ershak.qa.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class LoginPage extends BasePage {
    private final By username = By.id("username");
    private final By password = By.id("password");
    private final By submit = By.cssSelector("form button.btn.primary");

    public LoginPage(WebDriver driver) { super(driver); }

    public LoginPage loginAs(String user, String pass) {
        type(username, user);
        type(password, pass);
        click(submit);
        return this;
    }
}
