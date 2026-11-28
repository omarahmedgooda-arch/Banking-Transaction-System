package com.ershak.qa.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

/** Explicit waits only: the app is React and elements appear after the API answers. */
public abstract class BasePage {
    protected final WebDriver driver;
    protected final WebDriverWait wait;

    protected BasePage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(10));
    }

    protected WebElement visible(By by) { return wait.until(ExpectedConditions.visibilityOfElementLocated(by)); }

    protected void click(By by) { wait.until(ExpectedConditions.elementToBeClickable(by)).click(); }

    protected void type(By by, String text) {
        WebElement e = visible(by);
        e.clear();
        e.sendKeys(text);
    }

    protected static By button(String text) {
        return By.xpath("//button[normalize-space(.)='" + text + "' or @aria-label='" + text + "']");
    }

    public String alertText() { return visible(By.cssSelector("[role='alert']")).getText(); }

    public boolean pageContains(String text) {
        return wait.until(d -> d.findElement(By.tagName("body")).getText().contains(text));
    }
}
