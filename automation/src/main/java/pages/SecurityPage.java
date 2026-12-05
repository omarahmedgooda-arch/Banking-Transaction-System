package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** Login security: passkeys, authenticator app, remembered devices. */
public class SecurityPage extends BasePage {

    public SecurityPage(WebDriver driver) {
        super(driver);
    }

    public SecurityPage openPage() {
        open("/security");
        isDisplayed(By.cssSelector("[data-testid='devices']"));
        return this;
    }

    public String text() {
        return getText(By.cssSelector("main"));
    }

    public boolean hasSection(String testId) {
        return isPresent(By.cssSelector("[data-testid='" + testId + "']"));
    }
}
