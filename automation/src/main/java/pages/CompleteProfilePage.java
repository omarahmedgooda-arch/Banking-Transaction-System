package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** Ready-made accounts: the owner adds their own e-mail and mobile, then confirms the code. */
public class CompleteProfilePage extends BasePage {

    public CompleteProfilePage(WebDriver driver) {
        super(driver);
    }

    private final By box = By.cssSelector("[data-testid='complete-profile']");

    public boolean isShown() {
        return isPresent(box);
    }

    public void send(String email, String mobile) {
        type(By.id("cp-email"), email);
        type(By.id("cp-phone"), mobile);
        myClick(By.xpath("//*[@data-testid='complete-profile']//button[normalize-space(.)='Continue']"));
    }

    /** A code step shows only when the app can send e-mails (the website). On a local copy the profile is saved at once. */
    public boolean codeAsked() {
        By codeBox = By.cssSelector("[data-testid='complete-profile'] input[inputmode='numeric']");
        wait.until(d -> !d.findElements(codeBox).isEmpty() || !d.getCurrentUrl().contains("/complete-profile"));
        return isPresent(codeBox);
    }

    public String testModeCode() {
        return getText(By.xpath("//*[contains(normalize-space(.),'Test mode') and not(*)]")).replaceAll("\\D", "");
    }

    public void confirm(String code) {
        type(By.cssSelector("[data-testid='complete-profile'] input[inputmode='numeric'], [data-testid='complete-profile'] input[aria-label]"), code);
        myClick(By.xpath("//*[@data-testid='complete-profile']//button[normalize-space(.)='Confirm']"));
    }
}
