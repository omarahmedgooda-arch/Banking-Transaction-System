package com.ershak.qa.base;

import com.ershak.qa.utils.Config;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;

import java.time.Duration;

/** Opens Chrome on the app in English with the welcome tour and first setup already done. */
public abstract class BaseTest {
    protected WebDriver driver;

    @BeforeMethod(alwaysRun = true)
    public void openBrowser() {
        ChromeOptions o = new ChromeOptions();
        if (Config.headless()) o.addArguments("--headless=new");
        o.addArguments("--window-size=1280,900", "--lang=en");
        driver = new ChromeDriver(o);
        driver.manage().timeouts().pageLoadTimeout(Duration.ofSeconds(30));
        driver.get(Config.baseUrl() + "/login");
        // Fixed language = stable texts for assertions.
        ((JavascriptExecutor) driver).executeScript(
                "localStorage.setItem('ershak.prefs', JSON.stringify({lang:'en', theme:'light', onboarded:true, setupDone:true}));");
        driver.navigate().refresh();
    }

    @AfterMethod(alwaysRun = true)
    public void closeBrowser() {
        if (driver != null) driver.quit();
    }
}
