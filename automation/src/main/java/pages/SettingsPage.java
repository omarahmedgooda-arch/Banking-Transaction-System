package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class SettingsPage extends BasePage {

    public SettingsPage(WebDriver driver) {
        super(driver);
    }

    public SettingsPage openPage() {
        open("/settings");
        isDisplayed(By.xpath("//button[normalize-space(.)='English']"));
        return this;
    }

    public void arabic() {
        myClick(By.xpath("//button[normalize-space(.)='عربي']"));
    }

    public void english() {
        myClick(By.xpath("//button[normalize-space(.)='English']"));
    }

    public String pageLanguage() {
        return driver.findElement(By.tagName("html")).getAttribute("lang");
    }

    public String pageDirection() {
        return driver.findElement(By.tagName("html")).getAttribute("dir");
    }
}
