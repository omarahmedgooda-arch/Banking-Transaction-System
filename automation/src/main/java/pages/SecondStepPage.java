package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/**
 * The step after the password: confirm the e-mail (new account) or prove it's you on a new device.
 * In local test mode (ERSHEIN_TEST_MODE) the code is shown on screen because no real e-mail is sent.
 */
public class SecondStepPage extends BasePage {

    public SecondStepPage(WebDriver driver) {
        super(driver);
    }

    private final By box = By.cssSelector("[data-testid='second-step']");

    public boolean isShown() {
        return isPresent(box);
    }

    public String title() {
        return getText(By.cssSelector("[data-testid='second-step'] h1"));
    }

    public String testModeCode() {
        String t = getText(By.xpath("//*[@data-testid='second-step']//*[contains(normalize-space(.),'Test mode code')]"));
        return t.replaceAll(".*?(\\d{6}).*", "$1");
    }

    public void chooseEmailCode() {
        By tab = By.xpath("//*[@data-testid='second-step']//button[@role='tab'][contains(normalize-space(.),'E-mail')]");
        if (isPresent(tab)) {
            myClick(tab);
        }
    }

    public void enterCode(String code) {
        type(By.id("step-code"), code);
        myClick(By.cssSelector("[data-testid='second-step'] form button.btn.primary"));
    }
}
