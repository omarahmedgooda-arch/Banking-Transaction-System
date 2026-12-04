package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class ChangePasswordPage extends BasePage {

    public ChangePasswordPage(WebDriver driver) {
        super(driver);
    }

    public ChangePasswordPage openPage() {
        open("/change-password");
        isDisplayed(By.id("current"));
        return this;
    }

    public void change(String current, String newPass, String repeat) {
        type(By.id("current"), current);
        type(By.id("new"), newPass);
        type(By.id("confirm"), repeat);
        myClick(By.cssSelector("form button.btn.primary"));
    }
}
