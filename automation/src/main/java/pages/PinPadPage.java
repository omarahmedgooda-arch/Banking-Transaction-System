package pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

/** The 6-digit PIN pad shown before every transfer. */
public class PinPadPage extends BasePage {

    public PinPadPage(WebDriver driver) {
        super(driver);
    }

    private final By pad = By.cssSelector("[data-testid='pinpad']");

    public boolean isOpen() {
        return isPresent(pad);
    }

    public void enter(String pin) {
        isDisplayed(pad);
        for (char d : pin.toCharArray()) {
            myClick(By.cssSelector("[data-testid='pinpad'] .pin-key[data-key='" + d + "']"));
        }
    }

    /** Waits for the server's answer to show under the dots. */
    public String error() {
        By err = By.cssSelector("[data-testid='pinpad'] .error-text");
        wait.until(d -> !d.findElements(err).isEmpty() && !d.findElements(err).get(0).getText().isBlank());
        return getText(err);
    }
}
