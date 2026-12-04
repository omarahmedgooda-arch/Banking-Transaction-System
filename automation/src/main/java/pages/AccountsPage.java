package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class AccountsPage extends BasePage {

    public AccountsPage(WebDriver driver) {
        super(driver);
    }

    public AccountsPage openPage() {
        open("/accounts");
        isDisplayed(By.xpath("//h1[normalize-space(.)='My accounts']"));
        return this;
    }

    public void action(String name) { // Transfer, Deposit, Withdraw, Statement
        myClick(By.xpath("//main//button[contains(@class,'action')][normalize-space(.)='" + name + "']"));
    }

    public boolean recentHas(String text) {
        return isPresent(By.xpath("//main//a[contains(@class,'tx')][contains(normalize-space(.),'" + text + "')]"));
    }

    public void openFirstRecent() {
        myClick(By.cssSelector("main a.tx[href^='/tx/']"));
    }
}
