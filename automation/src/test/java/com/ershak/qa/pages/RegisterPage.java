package com.ershak.qa.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class RegisterPage extends BasePage {
    public RegisterPage(WebDriver driver) { super(driver); }

    public RegisterPage open(String baseUrl) {
        driver.get(baseUrl + "/register");
        visible(By.id("fullName"));
        return this;
    }

    public RegisterPage fill(String fullName, String email, String phone, String username, String password) {
        type(By.id("fullName"), fullName);
        type(By.id("email"), email);
        type(By.id("phone"), phone);
        type(By.id("username"), username);
        type(By.id("password"), password);
        return this;
    }

    public void submit() { click(By.cssSelector("form button.btn.primary")); }
}
